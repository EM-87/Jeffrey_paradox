"""La pregunta de Kepler: ¿cuándo cantan los seis planetas un acorde?

    python3 buscar.py de406.bsp 625361.5 2816911.5 acordes.json

Las órbitas son las del JPL de la NASA (https://ssd.jpl.nasa.gov/ftp/eph/planets/bsp/): de406.bsp va del 3000 a. C. al 3000;
de441.bsp, del 13201 a. C. al 17191. Se le da el primer y el último día juliano, y escribe todos los momentos en que las seis
notas quedan a menos de 24 centésimas de semitono de un acorde puro. Partido en cuatro trozos tarda unos veinte segundos.
"""
import sys, json, math, struct
import numpy as np


# ---------- A small reader of JPL's SPK files: position and velocity from their Chebyshev series ----------
class Spk:
    def __init__(self, path):
        self.f = np.memmap(path, dtype='u1', mode='r'); head = bytes(self.f[:1024])
        assert head[:8] in (b'DAF/SPK ', b'NAIF/DAF'), head[:8]
        self.end = '<' if struct.unpack('<ii', head[8:16]) == (2, 6) else '>'  # the old files do not say it: the 2 and the 6 do
        nd, ni = struct.unpack(self.end + 'ii', head[8:16]); fward, bward, free = struct.unpack(self.end + 'iii', head[76:88])
        assert (nd, ni) == (2, 6); self.seg = []; rec = fward
        while rec:
            r = bytes(self.f[(rec - 1) * 1024: rec * 1024]); nxt, prv, n = struct.unpack(self.end + 'ddd', r[:24])
            for i in range(int(n)):
                q = r[24 + 40 * i: 64 + 40 * i]; a, b = struct.unpack(self.end + 'dd', q[:16]); ints = struct.unpack(self.end + '6i', q[16:40]); self.seg.append((a, b) + ints)
            rec = int(nxt)
        self.words = self.f[:len(self.f) // 8 * 8].view(self.end + 'f8'); self.cache = {}
    def of(self, target, centre):
        """The segments of a body, each with its first moment, its step and its coefficients."""
        if (target, centre) not in self.cache:
            out = []
            for a, b, t, c, frame, kind, first, last in self.seg:
                if (t, c) != (target, centre): continue
                assert kind == 2, kind
                init, step, size, n = self.words[last - 4: last]; size, n = int(size), int(n)
                co = np.asarray(self.words[first - 1: first - 1 + size * n]).reshape(n, size); out.append((init, step, n, co))
            assert out, (target, centre); out.sort(key=lambda s: s[0]); self.cache[(target, centre)] = out
        return self.cache[(target, centre)]
    def state(self, target, centre, jd):
        """Kilometres and kilometres a day, at an array of Julian dates (dynamical time)."""
        jd = np.atleast_1d(np.asarray(jd, float)); s = (jd - 2451545.0) * 86400.0; p = np.zeros((3, len(s))); v = np.zeros((3, len(s))); done = np.zeros(len(s), bool)
        for init, step, n, co in self.of(target, centre):
            here = ~done & (s >= init) & (s <= init + step * n)
            if not here.any(): continue
            q = s[here]; i = np.minimum(((q - init) / step).astype(int), n - 1); rows = co[i]; mid, rad = rows[:, 0], rows[:, 1]; x = (q - mid) / rad
            deg = (co.shape[1] - 2) // 3; c = rows[:, 2:].reshape(-1, 3, deg)
            t0, t1 = np.ones_like(x), x; d0, d1 = np.zeros_like(x), np.ones_like(x)
            P = c[:, :, 0] * t0[:, None] + c[:, :, 1] * t1[:, None]; V = c[:, :, 1] * d1[:, None]
            for k in range(2, deg):
                t2 = 2 * x * t1 - t0; d2 = 2 * t1 + 2 * x * d1 - d0; P += c[:, :, k] * t2[:, None]; V += c[:, :, k] * d2[:, None]; t0, t1, d0, d1 = t1, t2, d1, d2
            p[:, here] = P.T; v[:, here] = (V / rad[:, None] * 86400).T; done |= here
        assert done.all(), 'out of its range'
        return p, v


# ---------- The voice of a planet is Kepler's: how fast it goes round as seen from the Sun, in its own orbit ----------
NAMES = ['Saturno', 'Júpiter', 'Marte', 'Tierra', 'Venus', 'Mercurio']; CODES = [6, 5, 4, 399, 2, 1]
def speed(k, body, jd, sun=None):
    """Radians a day."""
    if sun is None: sun = k.state(10, 0, jd)
    if body == 399: a, b = k.state(3, 0, jd), k.state(399, 3, jd); p, v = a[0] + b[0], a[1] + b[1]
    else: p, v = k.state(body, 0, jd)
    r, u = p - sun[0], v - sun[1]; return np.linalg.norm(np.cross(r, u, axis=0), axis=0) / (r * r).sum(0)
def notes(k, jd, which=range(6)):
    """Cents, an octave being 1200: only the differences mean anything."""
    sun = k.state(10, 0, jd); return np.array([1200 * np.log2(speed(k, CODES[i], jd, sun)) for i in which])
JUST = {'mayor': np.array([0, 1200 * np.log2(5 / 4), 1200 * np.log2(3 / 2)]), 'menor': np.array([0, 1200 * np.log2(6 / 5), 1200 * np.log2(3 / 2)])}
def fit(n):
    """For notes [planet, moment]: the least that the worst voice is off from the nearest pure triad, its root and its mode.
    The best root puts the two worst voices as far on each side: try every way of giving each voice a tone, by sorting."""
    m = n.shape[0]; best = np.full(n.shape[1], 1e9); root = np.zeros(n.shape[1]); mode = np.zeros(n.shape[1], int)
    for j, tones in enumerate(JUST.values()):
        # each voice allows three roots; the chord is the shortest arc of the circle with one allowed root of every voice
        r = np.mod(n[:, None, :] - tones[None, :, None], 1200.0); allr = r.reshape(3 * m, -1); own = np.repeat(np.arange(m), 3)
        for s in range(3 * m):  # the arc starts at this allowed root
            ahead = np.mod(r - allr[s][None, None, :], 1200.0); reach = ahead.min(1); reach[own[s]] = 0; w = reach.max(0); better = w / 2 < best
            best = np.where(better, w / 2, best); root = np.where(better, np.mod(allr[s] + w / 2, 1200), root); mode = np.where(better, j, mode)
    return best, root, mode


# ---------- Dates ----------
def ymd(jd):
    """Julian calendar to 4 October 1582, Gregorian after; astronomical years (0 is 1 BC)."""
    z = math.floor(jd + .5); f = jd + .5 - z
    if z < 2299161: a = z
    else: al = int((z - 1867216.25) / 36524.25); a = z + 1 + al - al // 4
    b = a + 1524; c = math.floor((b - 122.1) / 365.25); d = math.floor(365.25 * c); e = int((b - d) / 30.6001); day = b - d - int(30.6001 * e); m = e - 1 if e < 14 else e - 13; y = c - 4716 if m > 2 else c - 4715
    return y, m, day, f * 24
def jd(y, m, d, h=0):
    if m <= 2: y, m = y - 1, m + 12
    a = y // 100; b = 2 - a + a // 4 if (y, m, d) >= (1582, 10, 15) or (y > 1582) else 0
    return math.floor(365.25 * (y + 4716)) + math.floor(30.6001 * (m + 1)) + d + b - 1524.5 + h / 24
def text(j): y, m, d, h = ymd(j); return f'{y:5d}-{m:02d}-{d:02d} {int(h):02d}h'


# ---------- The search: day by day for the five slow ones, then finely where Mercury may come in ----------
if __name__ == '__main__':
    k = Spk(sys.argv[1]); first, last, out = float(sys.argv[2]), float(sys.argv[3]), sys.argv[4]
    LOOSE = 24.0; found, five = [], np.zeros(400); days = 0
    for a in np.arange(first, last, 40000.0):
        t = np.arange(a, min(a + 40000, last)); n5 = notes(k, t, range(5)); d5, _, _ = fit(n5); five += np.histogram(d5, bins=400, range=(0, 400))[0]; days += len(t)
        near = t[d5 < LOOSE + 4]
        if not len(near): continue
        cut = np.flatnonzero(np.diff(near) > 1.5); begins = near[np.r_[0, cut + 1]] - 1; ends = near[np.r_[cut, len(near) - 1]] + 1
        for b, e in zip(begins, ends):
            b, e = max(b, first), min(e, last); s = np.linspace(b, e, int((e - b) / .02) + 2); d, _, _ = fit(notes(k, s)); low = np.flatnonzero((d[1:-1] <= d[:-2]) & (d[1:-1] < d[2:]) & (d[1:-1] < LOOSE)) + 1
            for i in low:
                u = np.linspace(s[i - 1], s[i + 1], 801); dd, rr, mm = fit(notes(k, u)); j = int(dd.argmin()); found.append((float(u[j]), float(dd[j]), float(rr[j]), int(mm[j])))
    found.sort(); keep = []
    for f in found:  # the same meeting found twice at the seam of two windows
        if keep and f[0] - keep[-1][0] < 1e-3: continue
        keep.append(f)
    json.dump(dict(first=first, last=last, days=days, five=five.tolist(), found=keep), open(out, 'w'))
    PIANO = (400 - JUST['mayor'][1] + JUST['mayor'][2] - 700) / 2  # how far off the worst voice of a piano's triad is: 7.82
    for t, d, r, m in keep:
        if d <= PIANO: print(text(t), '%.2f' % d, list(JUST)[m])
