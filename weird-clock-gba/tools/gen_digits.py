#!/usr/bin/env python3
"""The digital face's numbers, rasterised once for a 240-pixel screen.

    python3 tools/gen_digits.py src/digitab.h assets/digits.bin

DigitalClockView (Android 40.40), laid out as it is on a phone on its side,
which has the shape of this screen: a digit's cell 43 pixels by 78. The
three kinds of number, each at the three sizes the face has them (the time,
the seconds, the next alarm):

  SEG   seven bars, the unlit ones faint: SegmentPainter's sliver
  NEON  the same bars as lamps: the glow in three strokes, the hot middle
  TYPE  Roboto Black, which is what "sans-serif-medium" in bold comes to;
        printed on the page, on the cards and on the drums

Each pixel is four bits, an index into sixteen colours that src/digital.c
works out (or, the neon's, are here). And the tables of a drum seen through
its window, row by row: where on the band each row looks, and how lit it is
there (rollerColumns, bandLight, plateShadow).

Not run by the build: both files are kept in git. Needs freetype-py, numpy,
Pillow, and Debian's fonts-roboto-unhinted (Apache-2.0).
"""
import math
import sys

import freetype
import numpy as np
from PIL import Image, ImageDraw

BLACK = "/usr/share/fonts/truetype/roboto/unhinted/RobotoTTF/Roboto-Black.ttf"
OVER = 16

data = bytearray()
out = []


def pack(a):
    """Rows of indices, the left pixel in the low half of each byte."""
    h, w = a.shape
    off = len(data)
    for y in range(h):
        for x in range(0, w, 2):
            data.append(int(a[y, x]) | (int(a[y, x + 1]) << 4 if x + 1 < w else 0))
    return off


def down(im):
    a = np.asarray(im).astype(float) / 255
    h, w = a.shape
    return a.reshape(h // OVER, OVER, w // OVER, OVER).mean(axis=(1, 3))


# ---- seven bars -------------------------------------------------------------

BARS = [(0, 0, 1, 0), (1, 0, 1, .5), (1, .5, 1, 1), (0, 1, 1, 1), (0, .5, 0, 1), (0, 0, 0, .5), (0, .5, 1, .5)]
DIGITS = [0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F]


def sliver(b, W, H, t):
    """SegmentPainter.sliver: a bar with its ends taken down to a flat."""
    x0, y0, x1, y1 = b[0] * W, b[1] * H, b[2] * W, b[3] * H
    n = math.hypot(x1 - x0, y1 - y0)
    ux, uy = (x1 - x0) / n, (y1 - y0) / n
    h, head = t / 2, t * .55
    ax, ay, bx, by = x0 + ux * head, y0 + uy * head, x1 - ux * head, y1 - uy * head
    run = max(n - 2 * head, t * .4)
    sh = min(t * .8, run * .32)
    nx, ny = -uy * h, ux * h
    fx, fy = nx * .42, ny * .42
    return [(ax + fx, ay + fy), (ax + ux * sh + nx, ay + uy * sh + ny), (bx - ux * sh + nx, by - uy * sh + ny),
            (bx + fx, by + fy), (bx - fx, by - fy), (bx - ux * sh - nx, by - uy * sh - ny),
            (ax + ux * sh - nx, ay + uy * sh - ny), (ax - fx, ay - fy)]


def cover(polys, w, h, ox, oy, grow=0.0):
    """The coverage of some bars, each grown by a line round it."""
    im = Image.new("L", (w * OVER, h * OVER), 0)
    d = ImageDraw.Draw(im)
    for p in polys:
        q = [((x + ox) * OVER - .5, (y + oy) * OVER - .5) for x, y in p]
        d.polygon(q, fill=255)
        if grow:
            r = grow * OVER
            for (xa, ya), (xb, yb) in zip(q, q[1:] + q[:1]):
                d.line([xa, ya, xb, yb], fill=255, width=int(round(2 * r)))
                d.ellipse([xa - r, ya - r, xa + r, ya + r], fill=255)
    return down(im)


def segments(name, W, H, t, m, half=0.0):
    """Ten digits and a blank: 0 the page, 1 to 3 an unlit bar, 4 to 15 a
    lit one. m, the margin round the cell; half, half a pixel for a bar that
    is an odd number of pixels thick."""
    w, h = int(W + 2 * m + 2 * half), int(H + 2 * m + 2 * half)
    polys = [sliver(b, W, H, t) for b in BARS]
    offs = []
    for bits in DIGITS + [0]:
        lit = cover([polys[i] for i in range(7) if bits >> i & 1], w, h, m + half, m + half)
        dark = cover([polys[i] for i in range(7) if not bits >> i & 1], w, h, m + half, m + half)
        a = np.where(np.round(lit * 12) > 0, np.round(lit * 12) + 3, np.round(dark * 3)).astype(int)
        offs.append(pack(a))
    out.append("static const DigitSet %s = {%d, %d, %d, %d, %d};" % (name, offs[0], w, h, m, m))


NEON = np.array([0xFF, 0x6A, 0x1E], float)
CORE = NEON + (255 - NEON) * .55
RAMP = None


def neon_image(polys, axes, bits, w, h, m, t, half):
    on = [polys[i] for i in range(7) if bits >> i & 1]
    off = [polys[i] for i in range(7) if not bits >> i & 1]
    a = np.zeros((h, w, 3))
    lay = lambda a, cov, c, alpha: a + (c - a) * (cov * alpha)[..., None]
    a = lay(a, cover(off, w, h, m + half, m + half), NEON, 34 / 255)
    for spread, alpha in ((1.0, 26), (.62, 46), (.32, 78)):
        a = lay(a, cover(on, w, h, m + half, m + half, t * 1.6 * spread / 2), NEON, alpha / 255)
    a = lay(a, cover(on, w, h, m + half, m + half), NEON, 1)
    im = Image.new("L", (w * OVER, h * OVER), 0)
    d = ImageDraw.Draw(im)
    for i in range(7):
        if not bits >> i & 1:
            continue
        x0, y0, x1, y1 = axes[i]
        n = math.hypot(x1 - x0, y1 - y0)
        ux, uy = (x1 - x0) / n, (y1 - y0) / n
        c = [((x0 + ux * t * .9 + m + half) * OVER, (y0 + uy * t * .9 + m + half) * OVER),
             ((x1 - ux * t * .9 + m + half) * OVER, (y1 - uy * t * .9 + m + half) * OVER)]
        r = max(t * .30, .8) / 2 * OVER
        d.line(c, fill=255, width=int(round(2 * r)))
        for x, y in c:
            d.ellipse([x - r, y - r, x + r, y + r], fill=255)
    return lay(a, down(im), CORE, 210 / 255)


def neon(name, W, H, t, m, half=0.0):
    global RAMP
    w, h = int(W + 2 * m + 2 * half), int(H + 2 * m + 2 * half)
    polys = [sliver(b, W, H, t) for b in BARS]
    axes = [(b[0] * W, b[1] * H, b[2] * W, b[3] * H) for b in BARS]
    pics = [neon_image(polys, axes, bits, w, h, m, t, half) for bits in DIGITS + [0]]
    if RAMP is None:
        # Sixteen colours from the dark through the lamp to its middle: the
        # page, the smoked glass of a lamp that is off, then even steps.
        ramp = [np.zeros(3), NEON * 34 / 255]
        ramp += [NEON * f for f in (.07, .12, .18, .26, .36, .48, .61, .74, .87, 1.0)]
        ramp += [NEON + (CORE - NEON) * 210 / 255 * f for f in (.25, .5, .75, 1.0)]
        RAMP = np.array(ramp)
    offs = []
    for a in pics:
        d = ((a[:, :, None, :] - RAMP[None, None]) ** 2).sum(-1)
        offs.append(pack(d.argmin(-1)))
    out.append("static const DigitSet %s = {%d, %d, %d, %d, %d};" % (name, offs[0], w, h, m, m))


# ---- type -------------------------------------------------------------------

def outline(ch, size):
    f = freetype.Face(BLACK)
    f.set_char_size(int(round(size * 64)))
    f.load_char(ch, freetype.FT_LOAD_NO_HINTING | freetype.FT_LOAD_RENDER)
    b = f.glyph.bitmap
    a = np.array(b.buffer, dtype=float).reshape(b.rows, b.pitch)[:, :b.width]
    return a, f.glyph.bitmap_top, f.glyph.bitmap_left, f.glyph.linearHoriAdvance / 65536


def type_(name, ink_wide, w, h):
    """Digits whose widest has ink_wide pixels of ink, each centred by its
    advance across and the tallest of them up and down (fitInk)."""
    big = 1000.0
    gs = [outline(c, big) for c in "0123456789"]
    size = big * ink_wide / max(g[0].shape[1] for g in gs)
    gs = [outline(c, size * OVER) for c in "0123456789"]
    top = max(g[1] for g in gs)
    bottom = min(g[1] - g[0].shape[0] for g in gs)
    offs = []
    for a, t, l, adv in gs:
        im = np.zeros((h * OVER, w * OVER))
        y = int(round(h * OVER / 2 + (top + bottom) / 2 - t))
        x = int(round(w * OVER / 2 - adv / 2 + l))
        im[y:y + a.shape[0], x:x + a.shape[1]] = a
        c = im.reshape(h, OVER, w, OVER).mean(axis=(1, 3)) / 255
        offs.append(pack(np.round(c * 15).astype(int)))
    out.append("static const DigitSet %s = {%d, %d, %d, %d, %d};" % (name, offs[0], w, h, w // 2, h // 2))
    return (top - bottom) / OVER


# ---- a drum through its window -------------------------------------------------

RADIUS, EYE, SPACING = .66, 4.0, 1.22
AMBIENT, LIGHT, LAMP = .35, math.radians(30), math.radians(9)
GLOSS, SHINE, GAP, THICK = .16, 80.0, .03, .05


def drum(name, h, tall):
    """Row by row of a window h pixels tall: how far round the band it looks,
    pixels in Q8 from the middle; how much of the light is there, of 256;
    what the lamp's reflection adds, of 255; and how much narrower the band
    is there, of 256 (rollerColumns, onRoller, bandLight)."""
    r, eye = h * RADIUS, h * EYE
    inner = (eye - (GAP + THICK) * h) / (eye - GAP * h)
    rows = []
    for i in range(h):
        y = ((i + .5) / h - .5) * h * inner
        phi = math.asin(max(-1, min(1, y / r)))
        for _ in range(8):
            c, sn = math.cos(phi), math.sin(phi)
            s = eye / (eye + r * (1 - c))
            f = r * sn * s - y
            df = r * c * s - r * sn * s * s * (r * sn) / eye
            phi = max(-math.pi / 2, min(math.pi / 2, phi - f / df))
        s = eye / (eye + r * (1 - math.cos(phi)))
        lit = AMBIENT + (1 - AMBIENT) * max(0, math.cos(phi + LIGHT))
        direct = (1 - AMBIENT) * max(0, math.cos(phi + LIGHT))
        up, back, front = -r * math.sin(phi), -r * (1 - math.cos(phi)), (GAP + THICK) * h
        edge, run = h / 2 * (eye - front) / eye, front - back
        low, high = up + run * math.tan(LIGHT - LAMP), up + run * math.tan(LIGHT + LAMP)
        hid = 0 if high <= edge else 1 if low >= edge else (lambda t: t * t * (3 - 2 * t))((high - edge) / (high - low))
        kept = (lit - direct * hid) / lit
        gloss = GLOSS * max(0, math.cos(phi + LIGHT / 2)) ** SHINE * (1 - hid)
        rows.append((round(r * phi * 256), round(256 * lit * kept), round(255 * gloss), round(256 * s)))
    out.append("static const DrumRow %s[%d] = {" % (name, h))
    line = "   "
    for v in rows:
        t = " {%d,%d,%d,%d}," % v
        if len(line) + len(t) > 108:
            out.append(line)
            line = "   "
        line += t
    out.append(line)
    out.append("};")
    out.append("#define %s_PITCH %d   /* from a number to the next, Q8 */" % (name, round(tall * SPACING * 256)))


# ---- the Lumitime's shutter and star ---------------------------------------------

NEON_CELL = (55, 90)          # a lamp's picture, NEON_BIG with its glow
STAR_W = 37                   # the star's window


def tear(rad, inner, strip, end, round_):
    """Half the width of a tear-shaped slot at a distance from the middle
    (all of them of a hundred of the star's radius); negative outside."""
    R = STAR_W // 2
    r = rad * 100 / R
    if r < inner or r > end + round_:
        return -1.0
    if r <= end:
        return (strip + (round_ - strip) * (r - inner) / (end - inner)) * R / 100
    return math.sqrt(max((round_ * R / 100) ** 2 - ((r - end) * R / 100) ** 2, 0))


def shutter_and_star():
    """The tables that would be thousands of arctangents on the console: the
    angle, clockwise from twelve, that uncovers each pixel of a lamp; and of
    each pixel of the star its angle, its distance from the middle and how
    much of it the plate that does not turn lets through."""
    turn = lambda dx, dy: math.atan2(dx, -dy) / (2 * math.pi) % 1.0
    w, h = NEON_CELL
    sweep = [int(turn(2 * x + 1 - w, 2 * y + 1 - h) * 256) & 255 for y in range(h) for x in range(w)]
    ang, rad, plate = [], [], []
    R = STAR_W // 2
    for y in range(STAR_W):
        for x in range(STAR_W):
            dx, dy = x + .5 - STAR_W / 2, y + .5 - STAR_W / 2
            a, r = turn(dx, dy), math.hypot(dx, dy)
            ang.append(round(a * 65536) & 0xFFFF)
            rad.append(round(r * 256))
            # Fourteen tears, long and short by turns, and a hole at each hour.
            j = round(a * 14) % 14
            across = abs((a - j / 14 + .5) % 1 - .5) * 2 * math.pi * r
            half = tear(r, 24, 1, 45, 2) if j & 1 else tear(r, 4, 1, 62, 3)
            light = half - across + .5 if half >= 0 else 0
            k = round(a * 12) % 12
            ap = ((a - k / 12 + .5) % 1 - .5) * 2 * math.pi * r
            light = max(light, R * .065 - math.hypot(ap, r - R * .89) + .5)
            if r < R * .06:
                light = 1
            plate.append(min(max(int(light * 256), 0), 255))
    # The disc that turns: its tears' halves in angle, and how many pixels an
    # angle is, by the quarter pixel out from the middle.
    longs, shorts, ppa = [], [], []
    for q in range(112):
        r = (q * 64 + 32) / 256
        for to, half in ((longs, tear(r, 4, 1, 62, 3)), (shorts, tear(r, 24, 1, 45, 3))):
            to.append(0 if half < 0 else min(int(half / (2 * math.pi * r) * 65536) + 1, 65535))
        ppa.append(int(r * 256 * 256 * 2 * math.pi / 65536))
    assert len(sweep) % 2 == 0
    out.append("#define SWEEP_OFF %d   /* a byte a pixel of a lamp */" % len(data))
    data.extend(sweep)
    for name, v in (("STAR_ANG_OFF", ang), ("STAR_RAD_OFF", rad)):
        if len(data) & 1:
            data.append(0)
        out.append("#define %s %d" % (name, len(data)))
        for n in v:
            data.extend((n & 255, n >> 8))
    out.append("#define STAR_PLATE_OFF %d" % len(data))
    data.extend(plate)
    for name, v in (("HALF_LONG", longs), ("HALF_SHORT", shorts), ("PPA", ppa)):
        out.append("static const unsigned short %s[%d] = {" % (name, len(v)))
        for i in range(0, len(v), 14):
            out.append("    " + ", ".join(map(str, v[i:i + 14])) + ",")
        out.append("};")


def main():
    out.append("/* Written by tools/gen_digits.py: do not edit. The images are in")
    out.append(" * assets/digits.bin. Roboto is Google's, under the Apache licence 2.0. */")
    out.append("#ifndef DIGITAB_H\n#define DIGITAB_H")
    out.append("/* Eleven images (0 to 9 and none; type has no none), w by h, one after\n"
               " * the other; x, y where in one its cell's corner is (type: its middle). */")
    out.append("typedef struct { unsigned off; unsigned char w, h, x, y; } DigitSet;")
    out.append("typedef struct { short arc, light, gloss, narrow; } DrumRow;")
    segments("SEG_BIG", 43, 78, 4.33, 3)
    segments("SEG_MID", 18, 34, 2.0, 2)
    segments("SEG_LOW", 10, 18, 1.25, 1, .5)
    neon("NEON_BIG", 43, 78, 4.33, 6)
    neon("NEON_LOW", 10, 18, 1.25, 2, .5)
    tall = [type_("TYPE_BIG", 35.5, 40, 52), type_("TYPE_MID", 15.2, 18, 24), type_("TYPE_LOW", 8.9, 12, 14)]
    drum("DRUM_BIG", 78, tall[0])
    drum("DRUM_MID", 34, tall[1])
    drum("DRUM_LOW", 19, tall[2])
    shutter_and_star()
    c = lambda v: int(v[0]) >> 3 | (int(v[1]) >> 3) << 5 | (int(v[2]) >> 3) << 10
    out.append("static const unsigned short NEON_RAMP[16] = {%s};" % ", ".join("0x%04X" % c(v) for v in RAMP))
    out.append("#endif")
    with open(sys.argv[1], "w") as fh:
        fh.write("\n".join(out) + "\n")
    with open(sys.argv[2], "wb") as fh:
        fh.write(bytes(data))
    print("%d bytes of digits; type %s tall" % (len(data), ", ".join("%.1f" % t for t in tall)))


main()
