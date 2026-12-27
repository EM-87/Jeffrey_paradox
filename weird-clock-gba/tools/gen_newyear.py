#!/usr/bin/env python3
"""gen_newyear.py OUT.h [SHEET.png]: what there is to paint of the last night
of a year, as the app paints it (NewYearArt.kt, SnowArt.kt), at the console's
size: the grapes, by the hour they are at and by how much of one there is; the
ball; the flakes and the bits of paper, which are sprites.

A dial's grape is sixteen pixels by sixteen of a byte each: a colour of its
own sixteen, and how much of it. The rest are sprites, sixteen colours each:
the program works those out, which depend on what is behind."""
import sys
import numpy as np

OVER = 12                       # samples across a pixel
LONG = 1.10


def mix(a, b, t):
    return a + (b - a) * t


def rgb(c):
    return np.array([c >> 16 & 255, c >> 8 & 255, c & 255], float) / 255


class Canvas:
    """Premultiplied, OVER times as large, with units and an angle."""

    def __init__(self, w, h, cx, cy, unit):
        ys, xs = np.mgrid[0:h * OVER, 0:w * OVER]
        self.w, self.h = w, h
        self.x = ((xs + .5) / OVER - cx) / unit
        self.y = ((ys + .5) / OVER - cy) / unit
        self.p = np.zeros((h * OVER, w * OVER, 4))

    def put(self, colour, alpha):
        a = np.broadcast_to(alpha, self.x.shape)[..., None]
        c = np.broadcast_to(colour, self.p[..., :3].shape)
        self.p = self.p * (1 - a) + np.concatenate([c * a, a], -1)

    def small(self):
        q = self.p.reshape(self.h, OVER, self.w, OVER, 4).mean((1, 3))
        return q


def gradient(t, stops, colours):
    """colours: rows of any width."""
    c = np.array(colours, float)
    return np.stack([np.interp(t, stops, c[:, k]) for k in range(c.shape[1])], -1)


def shine(cv, x, y, wide, high, alpha):
    a = np.radians(-42)
    dx, dy = cv.x - x, cv.y - y
    u = (dx * np.cos(a) + dy * np.sin(a)) / wide
    v = (-dx * np.sin(a) + dy * np.cos(a)) / high
    t = np.hypot(u, v)
    cv.put(np.ones(3), np.interp(t, [0, .45, 1], [0xF2 / 255, 0x66 / 255, 0]) * alpha)


def near_curve(cv, x, y, p0, p1, p2, half):
    """Within half of a quadratic curve."""
    best = np.full(x.shape, 9.0)
    for t in np.linspace(0, 1, 40):
        qx = (1 - t) ** 2 * p0[0] + 2 * t * (1 - t) * p1[0] + t * t * p2[0]
        qy = (1 - t) ** 2 * p0[1] + 2 * t * (1 - t) * p1[1] + t * t * p2[1]
        best = np.minimum(best, np.hypot(x - qx, y - qy))
    return best <= half


def grape(radius, stalk_deg, seen):
    cv = Canvas(16, 16, 8, 8, radius)
    a = np.radians(stalk_deg)
    # In the grape's own way up: turned back.
    u = cv.x * np.cos(a) + cv.y * np.sin(a)
    v = -cv.x * np.sin(a) + cv.y * np.cos(a)
    t = np.hypot((cv.x - .16) / 1.22, (cv.y - .22) / 1.26)
    cv.put(np.zeros(3), np.interp(t, [0, .72, 1], [105 / 255, 58 / 255, 0]) * seen)
    cv.put(rgb(0x7A6A35), near_curve(cv, u, v, (0, -LONG + .06), (.03, -LONG - .14), (.16, -LONG - .26), .085) * seen)
    body = u * u + (v / LONG) ** 2 <= 1
    t = np.hypot(cv.x - .36, cv.y - .46) / 1.66
    flesh = gradient(t, [0, .28, .60, .88, 1], [rgb(c) for c in (0xFBFCD2, 0xE9EFA0, 0xC9D769, 0x97AE45, 0x6F8A2E)])
    cv.put(flesh, body * seen)
    for x0, y0, x1, y1 in ((-.30, -.34, -.06, .24), (.08, -.26, .32, .32)):
        pip = ((u - (x0 + x1) / 2) / ((x1 - x0) / 2)) ** 2 + ((v - (y0 + y1) / 2) / ((y1 - y0) / 2)) ** 2 <= 1
        cv.put(rgb(0x707A20), pip * (0x22 / 255) * seen)
    ring = np.abs(np.hypot(u, v / LONG) - .978) <= .05
    cv.put(rgb(0x50651F), ring * (120 / 255) * seen)
    shine(cv, -.40, -.46, .52, .36, seen * .5)
    shine(cv, -.42, -.50, .26, .17, seen)
    return cv.small()


def swell(t):
    u = t - 1
    return 1 + 2.4 * u ** 3 + 1.4 * u * u


GOLD = [0xFFFBE0, 0xF8DC7C, 0xD9A63A, 0x8E5F16, 0x5A3A0C]


def ball(radius):
    cv = Canvas(16, 16, 8, 8, radius)
    t = np.hypot(cv.x + .34, cv.y + .40) / 1.55
    cv.put(gradient(t, [0, .24, .55, .86, 1], [rgb(c) for c in GOLD]), (np.hypot(cv.x, cv.y) <= 1) * 1.0)
    band = np.abs(np.hypot(cv.x / .96, (cv.y + .08) / .22) - 1) <= .16
    cv.put(rgb(0x5A3A0C), (band & (cv.y < -.08) & (np.hypot(cv.x, cv.y) <= 1)) * (0x8C / 255))
    shine(cv, -.38, -.48, .34, .24, 1)
    return cv.small()


def cover(shape, w=8, h=8):
    """How much of each pixel a shape has: shape(x, y) in pixels."""
    ys, xs = np.mgrid[0:h * OVER, 0:w * OVER]
    q = shape((xs + .5) / OVER, (ys + .5) / OVER).astype(float)
    return q.reshape(h, OVER, w, OVER).mean((1, 3))


def star(x, y, size, wide, turn):
    """Six arms, two pairs of branches on each; narrower, seen from the side."""
    x = (x - 4) / (size * wide)
    y = (y - 4) / size
    a = np.radians(turn)
    x, y = x * np.cos(a) + y * np.sin(a), -x * np.sin(a) + y * np.cos(a)
    on = np.zeros(x.shape, bool)
    half = .46 / size

    def line(x0, y0, x1, y1, h):
        dx, dy = x1 - x0, y1 - y0
        t = np.clip(((x - x0) * dx + (y - y0) * dy) / (dx * dx + dy * dy), 0, 1)
        return np.hypot(x - x0 - t * dx, y - y0 - t * dy) <= h
    for arm in range(6):
        b = np.radians(60 * arm)
        on |= line(0, 0, np.cos(b), np.sin(b), half)
        for side in (-1, 1):
            c = b + side * np.radians(60)
            on |= line(.62 * np.cos(b), .62 * np.sin(b), .62 * np.cos(b) + .30 * np.cos(c),
                       .62 * np.sin(b) + .30 * np.sin(c), half * .7)
    return on


def paper(x, y, turn, tall):
    a = np.radians(turn)
    u = (x - 4) * np.cos(a) + (y - 4) * np.sin(a)
    v = -(x - 4) * np.sin(a) + (y - 4) * np.cos(a)
    return (np.abs(u) <= 2.1) & (np.abs(v) <= 2.1 * tall)


WAVE = 64                       # pixels, and the drift is as it was
DRIFT_TOP = 3                   # rows, in its picture


def bump(x):
    """How much higher or lower than level what lies is, pixels."""
    a = 2 * np.pi * x / WAVE
    return .75 * np.sin(a + .6) + .5 * np.sin(2 * a + 2.1) + .3 * np.sin(5 * a + 4.0)


def few(px, n):
    """n colours, and how much of each, for these: k-means, premultiplied."""
    q = np.concatenate([px[:, :3] * px[:, 3:], px[:, 3:] * .8], 1)
    c = q[np.argsort(q.sum(1))[np.linspace(0, len(q) - 1, n).astype(int)]].copy()
    for _ in range(60):
        who = ((q[:, None] - c[None]) ** 2).sum(-1).argmin(1)
        for k in range(n):
            if (who == k).any():
                c[k] = q[who == k].mean(0)
    who = ((q[:, None] - c[None]) ** 2).sum(-1).argmin(1)
    a = c[:, 3] / .8
    return who, np.clip(c[:, :3] / np.maximum(a, .02)[:, None], 0, 1), np.clip(a, 0, 1)


def tiles(img):
    """Eight by eight, four bits a pixel, as the console has them."""
    out = []
    for ty in range(0, img.shape[0], 8):
        for tx in range(0, img.shape[1], 8):
            for y in range(8):
                w = 0
                for x in range(8):
                    w |= int(img[ty + y, tx + x]) << 4 * x
                out.append(w)
    return out


def main():
    out = sys.argv[1]
    # ---- the grapes: how much there is of one, of ten; and what size that is
    n_steps = 10
    steps = [(swell(k / n_steps), min(1, k / n_steps * 2.5)) for k in range(1, n_steps + 1)]
    imgs = [[grape(6.4 * max(.12, z), 30 * k, a) for z, a in steps] for k in range(12)]
    big = np.array(imgs)                                # 12, steps, 16, 16, 4
    a = big[..., 3:]
    colour = np.where(a > 1e-3, big[..., :3] / np.maximum(a, 1e-3), 0)
    al = np.rint(a[..., 0] * 15).astype(int)
    used = colour[al > 0]
    weight = al[al > 0].astype(float)
    # Sixteen colours, by k-means from sixteen of them by lightness.
    order = np.argsort(used.sum(1))
    centres = used[order[np.linspace(0, len(order) - 1, 16).astype(int)]].copy()
    centres[0] = 0
    for _ in range(40):
        d = ((used[:, None] - centres[None]) ** 2).sum(-1)
        who = d.argmin(1)
        for c in range(1, 16):
            m = who == c
            if m.any():
                centres[c] = (used[m] * weight[m][:, None]).sum(0) / weight[m].sum()
    who = ((colour[..., None, :] - centres) ** 2).sum(-1).argmin(-1)
    grapes = (who << 4 | al) * (al > 0)
    # ---- the ball: eleven golds, and four steps of its edge
    b = ball(5.2)
    ba = b[..., 3]
    bc = np.where(ba[..., None] > 1e-3, b[..., :3] / np.maximum(ba[..., None], 1e-3), 0)
    light = bc @ np.array([.3, .59, .11])
    whole = ba > .94
    lo, hi = light[whole].min(), light[whole].max()
    golds = np.array([bc[whole & (np.abs(light - mix(lo, hi, (k + .5) / 11)) <= (hi - lo) / 11)].mean(0)
                      if (whole & (np.abs(light - mix(lo, hi, (k + .5) / 11)) <= (hi - lo) / 11)).any()
                      else rgb(0xD9A63A) for k in range(11)])
    ball_ix = np.zeros((16, 16), int)
    ball_ix[whole] = 5 + np.clip(((light[whole] - lo) / (hi - lo) * 11).astype(int), 0, 10)
    part = (ba > .06) & ~whole
    ball_ix[part] = np.clip(np.rint(ba[part] * 5).astype(int), 1, 4)
    # ---- the same, loose: fifteen colours, and how much there is of each
    one = grape(6.0, -14, 1)
    al1 = one[..., 3]
    m = al1 > .05
    px = np.concatenate([one[m][:, :3] / al1[m][:, None], al1[m][:, None]], 1)
    who, loose_c, loose_a = few(px, 15)
    loose = np.zeros((16, 16), int)
    loose[m] = who + 1
    # ---- the flakes: a ramp of four from what is behind. They fall over
    # bright things as well, where a faint edge would be a dark speck: what
    # there is little of is left out.
    def crisp(c, most, least):
        return np.where((c > .10) & (c >= .5 * c.max()), np.clip(np.rint(c * most), least, None), 0).astype(int)
    flakes = []
    for across, middle, most in ((1.35, 4.5, 3.4), (2.05, 4, 4.4)):
        for f in range(4):
            c = cover(lambda x, y: np.hypot(x - middle, y - 3.5 - f / 4) <= across / 2)
            flakes.append(np.minimum(crisp(c, most, 2), 4))
    for turn in (0, 30):
        for wide in (1.0, .82, .60, .42):
            c = cover(lambda x, y: star(x, y, 3.0, wide, turn))
            flakes.append(np.minimum(crisp(c, 4.8, 2), 4))
    # ---- the paper: seven steps of its bright side, seven of the other
    papers = []
    for f in range(16):
        lean = np.cos(2 * np.pi * f / 16)
        c = cover(lambda x, y: paper(x, y, 47 * f % 180, .12 + .50 * abs(lean)))
        whole = np.minimum(crisp(c, 7.6, 4), 7)
        papers.append(np.where(whole > 0, whole + (0 if lean > 0 else 7), 0))
    papers.append(np.where(cover(lambda x, y: paper(x, y, 12, .5)) > .3, 7, 0))        # one that lies
    papers.append(np.where(cover(lambda x, y: paper(x, y, -20, .5)) > .3, 7, 0))
    # ---- what lies along the foot of the screen, 64 by 16: its edge is the
    # flakes' ramp, and under it eleven shades, a row each
    c = cover(lambda x, y: y >= DRIFT_TOP - bump(x), WAVE, 16)
    down = np.clip(np.arange(16) - DRIFT_TOP, 0, 10).astype(int)
    drift = np.where(c > .94, 5 + down[:, None], np.clip(np.rint(c * 4), 0, 4).astype(int))

    def hex15(c):
        r, g, bl = (int(v * 255 + .5) >> 3 for v in c)
        return r | g << 5 | bl << 10

    said, data = [], []

    def rows(name, kind, v, per, form):
        said.append("extern const %s %s[%d];\n" % (kind, name, len(v)))
        data.append("const %s %s[%d] = {\n" % (kind, name, len(v)) +
                    "".join("    " + ",".join(form % x for x in v[i:i + per]) + ",\n" for i in range(0, len(v), per)) + "};\n")

    rows("GRAPE_COLOURS", "u16", [hex15(c) for c in centres], 8, "0x%04X")
    rows("GRAPES", "u8", list(grapes.reshape(-1)), 32, "%d")
    rows("BALL_COLOURS", "u16", [hex15(c) for c in golds], 11, "0x%04X")
    rows("LOOSE_COLOURS", "u16", [hex15(c) for c in loose_c], 15, "0x%04X")
    rows("LOOSE_COVER", "u8", [int(round(v * 32)) for v in loose_a], 15, "%d")
    rows("BUMP", "s8", [int(round(bump(x + .5) * 64)) for x in range(WAVE)], 16, "%d")
    lots = [("BALL", tiles(ball_ix), 4), ("LOOSE", tiles(loose), 4),
            ("DRIFT", tiles(drift[:, :32]) + tiles(drift[:, 32:]), 16),
            ("FLAKES", sum((tiles(t) for t in flakes), []), len(flakes)),
            ("PAPER", sum((tiles(t) for t in papers), []), len(papers))]
    at, pix, places = 0, [], ""
    for name, t, n in lots:
        places += "#define TILES_%s %d\n" % (name, at)
        at += n
        pix += t
    rows("NIGHT_PIX", "u32", pix, 8, "0x%08X")
    s = ("/* nighttab.h — generated by tools/gen_newyear.py: do not edit. What there\n"
         " * is to paint of the last night of a year (newyear.h). */\n#ifndef NIGHTTAB_H\n#define NIGHTTAB_H\n"
         "#include \"types.h\"\n\n"
         "/* A dial's grapes, sixteen by sixteen: which of their colours and how much\n"
         " * of it, of fifteen; by the hour each is at (0 is twelve), and by how much\n"
         " * of it there is. The ball's golds, after four steps of its edge. A loose\n"
         " * grape's colours, and how much of each, of 32. How much higher than level\n"
         " * what lies is, at each pixel along and over again, Q6. And the sprites'\n"
         " * tiles, 32 bytes each: the ball's four and a loose grape's; the drift's two\n"
         " * halves; a dot and a flake at each quarter of a pixel, and a star turned\n"
         " * two ways and at four widths; the paper as it tumbles, and as it lies. */\n"
         "#define GRAPE_STEPS %d\n#define GRAPE_SIZE 16\n#define BALL_GOLDS %d\n#define WAVE %d\n"
         "#define DRIFT_LEVEL %d             /* the row of its picture that is level */\n"
         "%s#define NIGHT_TILES %d\n%s\n#ifdef NIGHT_DATA\n%s#endif\n\n#endif\n"
         % (n_steps, len(golds), WAVE, DRIFT_TOP, places, at, "".join(said), "".join(data)))
    open(out, "w").write(s)

    if len(sys.argv) > 2:
        from PIL import Image
        face = np.array([24, 24, 40]) / 255
        W, H = 16 * n_steps + 60, 16 * 12
        im = np.ones((H, W, 3)) * face
        for k in range(12):
            for z in range(n_steps):
                g = grapes[k, z]
                c, aa = centres[g >> 4], (g & 15)[..., None] / 15
                im[k * 16:k * 16 + 16, z * 16:z * 16 + 16] = im[k * 16:k * 16 + 16, z * 16:z * 16 + 16] * (1 - aa) + c * aa
        x0 = 16 * n_steps + 4
        pal = np.concatenate([[mix(face, rgb(0x5A3A0C), k / 5) for k in range(5)], golds])
        m = ball_ix > 0
        im[0:16, x0:x0 + 16][m] = pal[ball_ix[m]]
        ink = rgb(0xEEF4FB)
        for i, t in enumerate(flakes):
            y, x = 20 + i // 4 * 10, x0 + i % 4 * 10
            for yy in range(8):
                for xx in range(8):
                    if t[yy, xx]:
                        im[y + yy, x + xx] = mix(face, ink, t[yy, xx] / 4)
        m = loose > 0
        im[0:16, x0 + 20:x0 + 36][m] = [mix(face, loose_c[k - 1], loose_a[k - 1]) for k in loose[m]]
        for yy in range(16):
            for xx in range(56):
                v = drift[yy, xx]
                if v:
                    im[130 + yy, x0 + xx] = mix(face, ink, v / 4) if v < 5 else mix(np.ones(3), rgb(0xAFC0D8), (v - 5) / 10)
        cols = [0xE8505B, 0xF5B82E, 0x2EB67D, 0x3C8DDE, 0xB565D9, 0xF4F1E8]
        for i, t in enumerate(papers):
            y, x = 64 + i // 4 * 10, x0 + i % 4 * 10
            for yy in range(8):
                for xx in range(8):
                    v = t[yy, xx]
                    if v:
                        c = rgb(cols[i % 6]) * (1 if v <= 7 else .7)
                        im[y + yy, x + xx] = mix(face, c, ((v - 1) % 7 + 1) / 7)
        im = Image.fromarray((np.clip(im, 0, 1) * 255).astype(np.uint8))
        im.resize((W * 5, H * 5), Image.NEAREST).save(sys.argv[2])


main()
