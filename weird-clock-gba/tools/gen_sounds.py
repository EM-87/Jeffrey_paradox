#!/usr/bin/env python3
"""All that sounds, made here and played by the console (src/mix.h).

    python3 tools/gen_sounds.py src/soundtab.h assets/sounds.bin [WAVDIR]

The bells, the horn, the tick, the beep, the cards and the animals are
Android 40.40's own arithmetic (ChimePlayer.kt, Bells.kt, FlipSound.kt,
PuertaDelSol.kt), worked out at its 44,100 samples a second and brought
from there to the console's 16,384, or to half of that where all of a sound
is under 4,000 Hz. The wolves and the baby are the two recordings the phone
plays, both in the public domain (assets/sounds/, a stretch of each): the
wolves by the National Park Service and the MSU Acoustic Atlas, Jennifer
Jerrett, in Yellowstone.

A sound is kept in blocks of 64 samples: a byte that says how loud the block
is and 64 signed ones, each multiplied by it, so that a bell dying away is
as fine at its end as at its beginning.

Needs numpy, and ffmpeg for the recordings. What it writes is kept in git.
"""
import subprocess
import sys

import numpy as np

PHONE = 44100
RATE = 16384
BLOCK = 64
TOP = 127 * 255                  # the loudest a sample can be: 127 times 255


def resample(x, src, dst, reach=40):
    """By a windowed sinc, cut a little under the lower of the two halves."""
    if src == dst:
        return np.asarray(x, float)
    ratio = min(1.0, dst / src)
    cut = 0.94 * ratio
    wide = int(np.ceil(reach / ratio))
    n = int(len(x) * dst / src)
    x = np.concatenate([np.zeros(wide), np.asarray(x, float), np.zeros(wide + 2)])
    out = np.zeros(n)
    k = np.arange(-wide + 1, wide + 1)
    for a in range(0, n, 8192):
        t = np.arange(a, min(n, a + 8192)) * (src / dst)
        i = np.floor(t).astype(int)
        d = t[:, None] - (i[:, None] + k)
        h = cut * np.sinc(cut * d) * (0.5 + 0.5 * np.cos(np.pi * np.clip(d / wide, -1, 1)))
        out[a:a + len(t)] = (x[i[:, None] + k + wide] * h).sum(1)
    return out


def seconds(s):
    return np.arange(int(s * PHONE)) / PHONE


# ---- ChimePlayer.kt -----------------------------------------------------------

def strike(hz, ring):
    """addBellStrike: four partials dying, each faster than the one below."""
    t, out, slow = seconds(ring), 0.0, 2.5 / ring
    for times, loud, dies in ((1.0, 1.0, 1.8), (2.0, 0.6, 3.5), (2.92, 0.35, 5.0), (4.2, 0.15, 7.0)):
        out = out + loud * np.exp(-dies * slow * t) * np.sin(2 * np.pi * hz * times * t)
    out *= 0.22
    tail = len(out) // 8                         # let go of, and not cut
    out[-tail:] *= np.linspace(1, 0, tail) ** 0.5
    return out


def tick():
    t = seconds(0.030)
    return 0.9 * np.exp(-t * 260.0) * np.sin(2 * np.pi * 2100.0 * t)


def beep():
    long, up, down = 0.11, 0.014, 0.045
    t = seconds(long)
    swell = np.where(t < up, 0.5 - 0.5 * np.cos(np.pi * t / up), 1.0)
    left = long - t
    close = np.where(left < down, 0.5 - 0.5 * np.cos(np.pi * left / down), 1.0)
    return 0.6 * swell * close * np.sin(2 * np.pi * 700.0 * t)


def lowpassed(noise, k):
    out, y = np.zeros(len(noise)), 0.0
    for i, v in enumerate(noise):
        y += k * (v - y)
        out[i] = y
    return out


def horn(hz, long, which):
    """addHornBlast: the lips come up to the note, it is held, and let go."""
    t = seconds(long)
    left = long - t
    coming, going = np.clip(t / 0.07, 0, 1), np.clip(left / 0.11, 0, 1)
    blown = (0.5 - 0.5 * np.cos(np.pi * coming)) * (0.5 - 0.5 * np.cos(np.pi * going))
    wander = which * 2.399963
    held = 0.0030 * np.sin(2 * np.pi * 5.3 * t + wander) + 0.0020 * np.sin(2 * np.pi * 0.9 * t + wander * 2)
    bend = 1.0 - 0.06 * (1 - coming) ** 2 - 0.03 * (1 - going) ** 2 + held
    phase = np.cumsum(2 * np.pi * hz * bend / PHONE)
    out = 0.0
    for k, p in enumerate((1.0, 0.62, 0.46, 0.28, 0.17, 0.10, 0.06, 0.035)):
        out = out + p * blown ** (1.0 + 0.45 * k) * np.sin((k + 1) * phase)
    breath = np.random.default_rng(7919 + which).uniform(-1, 1, len(t))
    return 0.105 * (out + 0.35 * blown * lowpassed(breath, 0.12))


def rooster():
    out, noise = np.zeros(int(1.46 * PHONE)), np.random.default_rng(7)
    for at, long, a, b in ((0.00, 0.13, 720.0, 700.0), (0.20, 0.13, 760.0, 730.0),
                           (0.40, 0.15, 640.0, 620.0), (0.62, 0.80, 900.0, 520.0)):
        t = seconds(long)
        x = t / long
        phase = np.cumsum(2 * np.pi * (a + (b - a) * x) / PHONE)
        s = sum(p * np.sin(phase * (h + 1)) for h, p in enumerate((1.0, 0.85, 0.62, 0.44, 0.30, 0.20, 0.13)))
        s = np.tanh(s * 1.9) + noise.uniform(-1, 1, len(t)) * 0.10
        i = int(at * PHONE)
        out[i:i + len(t)] += 0.13 * s * np.clip(np.minimum(x / 0.04, 1) * np.minimum((1 - x) / 0.30, 1), 0, 1)
    return out


def rattle():
    long = 2.4
    t = seconds(long)
    x = t / long
    noise = np.random.default_rng(11).uniform(-1, 1, len(t))
    bright = noise - np.concatenate([[0.0], noise[:-1]])
    chop = (0.5 + 0.5 * np.sin(2 * np.pi * 58.0 * t)) ** 3
    swell = np.minimum(x / 0.12, 1) * np.minimum((1 - x) / 0.25, 1)
    return 0.40 * swell * (bright * chop * 0.55 + lowpassed(noise, 0.06) * 1.6 * (0.35 + 0.3 * np.sin(np.pi * x)))


def dog():
    out, noise = np.zeros(int(1.01 * PHONE)), np.random.default_rng(17)
    for at, base in ((0.00, 250.0), (0.34, 232.0), (0.80, 244.0)):
        t = seconds(0.19)
        x = t / 0.19
        hz = base * (1 - 0.22 * x)
        phase = np.cumsum(2 * np.pi * hz / PHONE)
        s = sum(np.sin(phase * h) / h / (1 + ((hz * h - 900.0) / 520.0) ** 2) for h in range(1, 11))
        burst = noise.uniform(-1, 1, len(t)) * np.exp(-t * 220.0) * 0.7
        i = int(at * PHONE)
        out[i:i + len(t)] += 0.27 * (np.tanh(s * 2.2) + burst) * np.minimum(x / 0.03, 1) * np.exp(-x * 3.2)
    return out


def blow():
    """A world struck: a crack, and the ground giving under it. Low as it is,
    there is enough of it above for so small a speaker."""
    t = seconds(1.4)
    noise = np.random.default_rng(23).uniform(-1, 1, len(t))
    falls = np.cumsum(2 * np.pi * (52.0 + 210.0 * np.exp(-t * 11.0)) / PHONE)
    ground = lowpassed(lowpassed(noise, 0.07), 0.10) * 7.0 * np.exp(-t * 4.2)
    crack = lowpassed(noise, 0.45) * 0.7 * np.exp(-t * 38.0)
    out = np.tanh(1.7 * (np.sin(falls) * np.exp(-t * 3.4) + ground + crack)) * np.minimum(t / 0.003, 1)
    return out * np.minimum((1.4 - t) / 0.35, 1)


def cuckoo():
    """The crown's bird: two notes, the second a major third below."""
    out = np.zeros(int(0.63 * PHONE))
    for at, hz, long in ((0.0, 740.0, 0.22), (0.32, 588.0, 0.30)):
        t = seconds(long)
        w = 2 * np.pi * hz * t
        i = int(at * PHONE)
        out[i:i + len(t)] += 0.22 * np.sin(np.pi * t / long) * (np.sin(w) + 0.35 * np.sin(2 * w) + 0.10 * np.sin(3 * w))
    return out


def recording(name, fade=0.12):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", name, "-ac", "1", "-ar", str(RATE), "-f", "s16le", "-"],
                         check=True, stdout=subprocess.PIPE).stdout
    x = np.frombuffer(raw, dtype="<i2") / 32768.0
    x = x - x.mean()
    n = int(fade * RATE)
    x[:n] *= np.linspace(0, 1, n)
    x[-n:] *= np.linspace(1, 0, n)
    return x


# ---- FlipSound.kt: a card that falls ---------------------------------------------

DIGIT_RATIO, LEAF_NUDGE, FLIP_MS, LANDS, BOUNCE, DAMP = 0.55, 0.03, 640.0, 0.64, 15.0, 2.5


def landings():
    """When the leaf meets its stop, ms, and how fast against the first time."""
    a = np.pi * np.arange(4097) / 4096
    rate = np.sqrt(2 * (1 + LEAF_NUDGE - np.cos(a)))
    total = np.sum((a[1] - a[0]) * (1 / rate[1:] + 1 / rate[:-1]) / 2)
    first = np.degrees(rate[-1]) * total / (LANDS * FLIP_MS)             # degrees a ms
    down = [(LANDS * FLIP_MS, 1.0)]
    for u in (0.5, 1.0):
        speed = BOUNCE * np.exp(-DAMP * u) * 2 * np.pi / ((1 - LANDS) * FLIP_MS)
        down.append(((LANDS + (1 - LANDS) * u) * FLIP_MS, speed / first))
    return down


def plate_notes():
    """The bending modes of the leaf, a thin plate held by the two pins of its
    axle, by Rayleigh and Ritz on Legendre polynomials (FlipSound.Plate): each
    one's pitch, how hard a blow in the middle of the edge that lands rings
    it, and how much air it moves."""
    from numpy.polynomial import legendre as leg
    wide, nu, across, up = 2 * DIGIT_RATIO, 0.37, [2 * i for i in range(6)], list(range(12))
    nodes, weights = leg.leggauss(max(across + up) + 2)

    def table(degrees, da, db):
        def on(d, order):
            c = np.zeros(d + 1)
            c[d] = 1
            return leg.legval(nodes, leg.legder(c, order) if order else c)
        return np.array([[np.sum(weights * on(i, da) * on(k, db)) for k in degrees] for i in degrees])

    x00, x11, x22, x20 = (table(across, *o) for o in ((0, 0), (1, 1), (2, 2), (2, 0)))
    y00, y11, y22, y20 = (table(up, *o) for o in ((0, 0), (1, 1), (2, 2), (2, 0)))
    cx, cy, area = 2 / wide, 2.0, wide / 4
    stiff = area * (cx ** 4 * np.kron(x22, y00) + cy ** 4 * np.kron(x00, y22)
                    + nu * cx ** 2 * cy ** 2 * (np.kron(x20, y20.T) + np.kron(x20.T, y20))
                    + 2 * (1 - nu) * cx ** 2 * cy ** 2 * np.kron(x11, y11))
    mass = area * np.kron(np.diag(x00), np.diag(y00))

    def at(xi, eta):
        one = lambda d, v: leg.legval(v, [0] * d + [1])
        return np.kron([one(d, xi) for d in across], [one(d, eta) for d in up])

    for pin in ((-1.0, -1.0), (1.0, -1.0)):
        stiff += 1e8 * np.outer(at(*pin), at(*pin))
    values, vectors = np.linalg.eigh(stiff / np.sqrt(np.outer(mass, mass)))
    vectors = vectors / np.sqrt(mass)[:, None]
    parameters = np.sqrt(np.maximum(values, 0))
    young, rho, thick, tall = 2.4e9, 1200.0, 0.5e-3, 0.025
    d = young * thick ** 3 / (12 * (1 - nu * nu))
    to_hz = np.sqrt(d / (rho * thick)) / tall ** 2 / (2 * np.pi)
    floor = 0.3 * np.sqrt(wide)
    notes = []
    for k in np.argsort(parameters):
        if parameters[k] <= 0.5 or parameters[k] * to_hz >= 12000:
            continue
        w = vectors[:, k]
        volume = wide * w[0]
        notes.append((parameters[k] * to_hz, float(w @ at(0.0, 1.0)),
                      (-1 if volume < 0 else 1) * np.hypot(volume, floor)))
    return np.array(notes)


def card(size, cut, notes):
    """One card turning, from the catch letting go to the leaf lying still:
    what the catch rings, which is under what eight bits can say and is left
    out, and what the three landings do."""
    n = int((FLIP_MS / 1000 + 0.09) * PHONE)
    shift = cut.uniform(-1, 1) * 0.002
    catch, landing = np.zeros(n), np.zeros(n)
    let_go = np.sqrt(LEAF_NUDGE / (2 + LEAF_NUDGE))
    for i, (at, speed) in enumerate([(2.0, let_go)] + landings()):
        speed *= 1 + 0.04 * cut.standard_normal()
        at = at / 1000 + (shift if i else 0)
        touch = 0.0003 * size ** 0.8 * speed ** -0.2
        peak = speed / (touch * 0.5564)
        first, last = int(at * PHONE), int(np.ceil((at + touch) * PHONE))
        for j in range(first, min(n, last + 1)):
            t = (j + (np.arange(8) + 0.5) / 8) / PHONE - at
            inside = (t >= 0) & (t <= touch)
            (landing if i else catch)[j] += peak * np.sum(np.sin(np.pi * t[inside] / touch) ** 1.5) / 8
    hz = notes[:, 0] * (1 + 0.012 * cut.standard_normal(len(notes))) / size
    keep = 2 * np.pi * hz < 0.9 * np.pi * PHONE
    w, struck, heard = 2 * np.pi * hz[keep], notes[keep, 1], notes[keep, 2]
    out = []
    for force, loss in ((catch, 0.03), (landing, 0.06)):
        sigma, dt = w * loss / 2, 1 / PHONE
        wd = np.sqrt(w * w - sigma * sigma)
        e, c, s = np.exp(-sigma * dt), np.cos(wd * dt), np.sin(wd * dt)
        a11, a12 = e * (c + sigma / wd * s), e * s / wd
        a21, a22 = -e * w * w / wd * s, e * (c - sigma / wd * s)
        b1, b2 = -(2 * sigma * a12 + a22 - 1) * struck / (w * w), a12 * struck
        q, v, one = np.zeros(len(w)), np.zeros(len(w)), np.zeros(n)
        for i, u in enumerate(force):
            one[i] = np.sum(heard * (struck * u - w * w * q - 2 * sigma * v))
            q, v = a11 * q + a12 * v + b1 * u, a21 * q + a22 * v + b2 * u
        out.append(one)
    return out


def cards():
    """The time's cards and the seconds', half as tall: five different ones
    and three, each as loud as its weight and its fall make it. The landing's
    sound begins LANDED ms after the leaf is let go."""
    notes, made = plate_notes(), []
    for size, cuts in ((1.0, 5), (0.5, 3)):
        made += [(size, card(size, np.random.default_rng(int(7919 * size * 2 + 104729 * k + 17)), notes))
                 for k in range(cuts)]
    energy = lambda x: float(np.sum(x[1] ** 2))
    whole = energy(made[0][1])
    for size in (1.0, 0.5):
        these = [m for m in made if m[0] == size]
        gain = np.sqrt(whole * size ** 5 / energy(these[0][1]))
        for m in these:
            for x in m[1]:
                x *= gain
    top = max(np.abs(m[1][1]).max() for m in made)
    for m in made:
        for x in m[1]:
            x *= 0.85 / top
    at = int(LANDED / 1000 * PHONE)
    return [m[1][1][at:] for m in made]


LANDED = 404.0

# ---- PuertaDelSol.kt: the last night of the year ------------------------------------

BALL = (786.0, 0.79, 3.5, 1110.0, 0.50, 3.7, 1474.0, 0.71, 4.0, 1553.0, 0.50, 4.0,
        1603.0, 0.28, 4.1, 1660.0, 0.35, 4.1, 1723.0, 0.50, 4.1, 1845.0, 0.50, 4.2,
        1874.0, 1.00, 4.2, 1949.0, 0.71, 4.3, 2109.0, 0.45, 4.4, 2298.0, 0.40, 4.5,
        2537.0, 0.28, 4.7, 2752.0, 0.45, 4.8, 2814.0, 0.32, 4.9, 3012.0, 0.22, 5.0,
        3192.0, 0.25, 5.1, 3248.0, 0.35, 5.2, 3424.0, 0.18, 5.3, 3695.0, 0.28, 5.5,
        4000.0, 0.16, 5.7, 4117.0, 0.20, 5.7, 4340.0, 0.18, 5.9, 4455.0, 0.22, 6.0,
        4832.0, 0.11, 6.2, 5240.0, 0.13, 6.5, 5910.0, 0.11, 6.9, 6511.0, 0.11, 7.3)
HIGH = (360.0, 0.15, 0.3, 581.0, 0.15, 0.5, 773.0, 0.44, 0.9, 1272.0, 1.00, 1.4,
        1867.0, 0.37, 1.3, 2531.0, 0.58, 1.7, 3248.0, 0.47, 1.7, 4001.0, 0.37, 2.2,
        4775.0, 0.20, 2.3, 5560.0, 0.10, 2.3, 6356.0, 0.04, 1.8)
LOW = (262.0, 0.07, 0.3, 460.0, 0.10, 0.5, 565.0, 0.29, 0.4, 930.0, 0.28, 1.0,
       1212.0, 0.21, 1.05, 1236.0, 0.11, 0.8, 1373.0, 1.00, 1.0, 1879.0, 0.39, 0.9,
       2436.0, 0.34, 1.6, 3033.0, 0.44, 1.4, 3656.0, 0.15, 2.0, 4300.0, 0.15, 1.9,
       4957.0, 0.10, 2.2, 5618.0, 0.05, 2.2)
HOURS = (176.0, 0.06, 0.25, 311.0, 0.17, 0.30, 381.0, 0.17, 0.35, 547.0, 0.13, 1.7,
         570.0, 0.11, 1.1, 622.0, 0.71, 0.86, 836.0, 0.25, 1.75, 919.0, 1.00, 0.70,
         1056.0, 0.25, 1.1, 1260.0, 0.50, 0.86, 1363.0, 0.10, 1.7, 1636.0, 0.31, 1.05,
         1818.0, 0.11, 1.4, 1870.0, 0.10, 1.3, 2043.0, 0.20, 0.95, 2223.0, 0.08, 1.2,
         2364.0, 0.14, 1.5, 2472.0, 0.36, 1.15, 2736.0, 0.07, 1.6, 2918.0, 0.35, 1.5,
         3375.0, 0.17, 1.35, 3674.0, 0.16, 1.1, 3840.0, 0.11, 1.2, 4230.0, 0.08, 1.5,
         4792.0, 0.06, 1.3, 5489.0, 0.03, 1.7, 5740.0, 0.04, 1.9, 6073.0, 0.04, 1.9,
         6217.0, 0.06, 2.5, 6693.0, 0.04, 1.8, 7101.0, 0.03, 2.0, 7560.0, 0.03, 2.4)
CLACK = (2310.0, 0.9, 2790.0, 0.9, 3350.0, 0.8, 3930.0, 0.8, 4560.0, 0.7, 5170.0, 0.7,
         5830.0, 0.6, 6470.0, 0.6, 7090.0, 0.5, 7760.0, 0.45, 8390.0, 0.4)
DRIVE = 0.186
HARD = 0.17 / 0.62


def cast(lines, long, clack):
    t = seconds(long)
    out = 0.0
    for hz, loud, dies in zip(lines[0::3], lines[1::3], lines[2::3]):
        out = out + loud * np.exp(-dies * t) * np.sin(2 * np.pi * hz * t)
    for hz, loud in zip(CLACK[0::2], CLACK[1::2]):
        out = out + loud * clack * np.exp(-34.0 * t) * np.sin(2 * np.pi * hz * t)
    tail = PHONE // 4
    out[-tail:] *= np.linspace(1, 0, tail)
    return out


def ball():
    """The bell the ball works as it comes down, two hammers by turns: as the
    first of them is dying; the same turn of both, over and over; and after
    the last. The turn is as long as this many blocks."""
    one = cast(BALL, 1.6, 0.25)
    half = BALL_TURN * BLOCK / RATE / 2
    n, h = len(one), half * PHONE
    turns = int(np.ceil(1.6 / (2 * half)))
    long = int((turns + 1) * 2 * h) + 1
    out = np.zeros(long + n + 8)
    for k in range(2 * (turns + 1)):
        i = int(round(k * h))
        out[i:i + n] += one * HARD * (1.0 if k % 2 == 0 else 0.62)
    out = resample(np.tanh(DRIVE * out), PHONE, RATE)
    turn = BALL_TURN * BLOCK
    return out[:turns * turn], out[turns * turn:(turns + 1) * turn], out[(turns + 1) * turn:(turns + 1) * turn + int(1.6 * RATE)]


BALL_TURN = 60                   # blocks: 0.2344 s, where it is 0.2350


# ---- the lot --------------------------------------------------------------------------

LOUDER = 1.8                     # than the phone's: bells near the top of what there is


def sounds():
    """(name, samples, half the rate, how loud its peak is, of 1)"""
    out = []

    def add(name, x, half=False, loud=None, at=PHONE):
        peak = np.abs(x).max()
        out.append((name, resample(x, at, RATE // 2 if half else RATE), half, peak * LOUDER if loud is None else loud))

    add("TICK", tick() * 0.263)
    add("BEEP", beep() * 0.105)
    for name, hz, ring, half in (("COUNT", 392.0, 3.0, 1), ("SHIP", 660.0, 2.0, 0), ("GONG", 262.0, 4.5, 1),
                                 ("HALF", 784.0, 1.5, 0), ("QUARTER_1", 1046.5, 0.55, 0), ("QUARTER_2", 1318.5, 0.55, 0),
                                 ("WOUND", 587.0, 0.9, 0), ("WOUND_DAY", 880.0, 0.8, 0), ("CHEAT", 110.0, 0.8, 1)):
        add(name, strike(hz, ring), half)
    for name, hz, long, which in (("HORN", 349.23, 0.62, 1), ("HORN_LAST", 349.23, 0.62 * 1.7, 2),
                                  ("HORN_HALF", 349.23 * 1.5, 0.42 * 1.7, 0), ("HORN_UP", 349.23 * 1.5, 0.26, 1),
                                  ("HORN_UP_LAST", 349.23 * 1.5, 0.26 * 1.7, 2)):
        add(name, horn(hz, long, which), True)
    add("CUCKOO", cuckoo(), True)
    # What wakes somebody is as loud as there is.
    for name, x, half, at in (("BELLS", strike(660.0, 1.6), 0, PHONE), ("RING", strike(1174.7, 3.4), 0, PHONE),
                              ("ROOSTER", rooster(), 0, PHONE), ("RATTLE", rattle(), 0, PHONE),
                              ("WOLVES", recording("assets/sounds/wolves.flac"), 1, RATE), ("DOG", dog(), 0, PHONE),
                              ("BABY", recording("assets/sounds/baby.flac"), 0, RATE)):
        add(name, x, half, 0.68 if name in ("BELLS", "RING") else 1.0, at)
    # The seconds' are nearer the time's than on the phone: of a sixth of it
    # nothing would be left by night.
    for i, x in enumerate(cards()):
        add("CARD_%d" % i if i < 5 else "CARD_SMALL_%d" % (i - 5), x * (0.166 if i < 5 else 0.3))
    rise, turn, fall = ball()
    loud = np.tanh(DRIVE * cast(HOURS, 7.0, 0.5))
    full = np.abs(loud).max()
    for name, x, at in (("BALL_COMES", rise, RATE), ("BALL", turn, RATE), ("BALL_DOWN", fall, RATE),
                        ("HIGH", np.tanh(DRIVE * cast(HIGH, 5.0, 0.5)), PHONE),
                        ("LOW", np.tanh(DRIVE * cast(LOW, 5.0, 0.5)), PHONE), ("HOUR", loud, PHONE)):
        add(name, x, False, 0.8 * np.abs(x).max() / full, at)
    # The console's own, for all the time there is (gba/beyond.c).
    add("BLOW", blow(), True, 0.75)
    return out


def pack(x):
    """In blocks: how loud, and 64 of them."""
    x = np.asarray(x) / np.abs(x).max() * TOP
    x = np.concatenate([x, np.zeros(-len(x) % BLOCK)]).reshape(-1, BLOCK)
    scale = np.maximum(1, np.ceil(np.abs(x).max(1) / 127)).astype(int)
    s = np.clip(np.rint(x / scale[:, None]), -127, 127).astype(np.int8)
    return b"".join(bytes([k]) + row.tobytes() for k, row in zip(scale, s))


def main():
    head, blob, wavs = sys.argv[1], sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else None
    made, data, rows = sounds(), b"", []
    for name, x, half, loud in made:
        p = pack(x)
        rows.append((name, len(data), len(p) // (BLOCK + 1), int(half), int(round(min(loud, 1.0) * 256))))
        data += p
        if wavs:
            import wave
            with wave.open("%s/%s.wav" % (wavs, name.lower()), "wb") as w:
                w.setnchannels(1)
                w.setsampwidth(2)
                w.setframerate(RATE // 2 if half else RATE)
                w.writeframes((np.asarray(x) / np.abs(x).max() * loud * 32000).astype("<i2").tobytes())
    with open(blob, "wb") as f:
        f.write(data)
    with open(head, "w", encoding="utf-8") as f:
        w = f.write
        w("/* soundtab.h — generated by tools/gen_sounds.py: do not edit. Every sound\n"
          " * there is, in assets/sounds.bin (mix.h). */\n#ifndef SOUNDTAB_H\n#define SOUNDTAB_H\n\nenum {\n")
        for name, *_ in rows:
            w("    SND_%s,\n" % name)
        w("    SOUNDS\n};\n#define CARD_CUTS 5\n#define CARD_SMALL_CUTS 3\n"
          "#define CARD_LANDS_MS %d         /* when to begin one, after the leaf is let go */\n"
          "#define BALL_TURN_BLOCKS %d\n\n#ifdef SOUND_DATA\n"
          "/* mix.c's: where it begins, how many blocks of 64, whether at half the\n"
          " * rate, and how loud it is, of 256. */\n"
          "typedef struct { u32 at; u16 blocks, half, loud; } Sound;\n"
          "static const Sound SOUND[SOUNDS] = {\n" % (round(LANDED), BALL_TURN))
        for name, at, blocks, half, loud in rows:
            w("    [SND_%s] = {%d, %d, %d, %d},\n" % (name, at, blocks, half, loud))
        w("};\n#endif\n\n#endif\n")
    for r in rows:
        print("%-14s %7d bytes %5.2f s%s loud %d" % (r[0], r[2] * (BLOCK + 1), r[2] * BLOCK / (RATE / 2 if r[3] else RATE),
                                                    " half" if r[3] else "", r[4]))
    print(len(data), "bytes")


main()
