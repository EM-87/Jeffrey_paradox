#!/usr/bin/env python3
"""The digital face's numbers, rasterised once for a 240-pixel screen.

    python3 tools/gen_digits.py src/digitab.h assets/digits.bin

DigitalClockView (Android 40.40), laid out as it is on a phone on its side,
which has the shape of this screen. The three kinds of number, each at the
sizes the face has them (the time, the seconds, the next alarm):

  SEG   seven bars, the unlit ones faint: SegmentPainter's sliver
  NEON  the same bars as lamps: the glow in three strokes, the hot middle
  TYPE  Roboto in three weights, medium, light and black; printed on the
        page, on the cards and on the drums, and one size more, for the time
        when there is all the screen for it

Each pixel is four bits, an index into sixteen colours that src/digital.c
works out. And the tables of a drum seen through its window, row by row:
where on the band each row looks, and how lit it is there (rollerColumns,
bandLight, plateShadow); and when a turning shutter's edge gets to each
pixel of a number made of bars.

Not run by the build: both files are kept in git. Needs freetype-py, numpy,
Pillow, and Debian's fonts-roboto-unhinted (Apache-2.0).
"""
import math
import sys

import freetype
import numpy as np
from PIL import Image, ImageDraw

ROBOTO = "/usr/share/fonts/truetype/roboto/unhinted/RobotoTTF/Roboto-%s.ttf"
WEIGHTS = ("Medium", "Light", "Black")           # in the order there is to choose them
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
    return w, h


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
    return w, h


# ---- type -------------------------------------------------------------------

def outline(ch, size, weight):
    f = freetype.Face(ROBOTO % weight)
    f.set_char_size(int(round(size * 64)))
    f.load_char(ch, freetype.FT_LOAD_NO_HINTING | freetype.FT_LOAD_RENDER)
    b = f.glyph.bitmap
    a = np.array(b.buffer, dtype=float).reshape(b.rows, b.pitch)[:, :b.width]
    return a, f.glyph.bitmap_top, f.glyph.bitmap_left, f.glyph.linearHoriAdvance / 65536


def type_(name, ink_wide, w, h):
    """Digits as large as leave the widest of the heaviest so many pixels of
    ink, in each weight; each centred by its advance across, and the tallest
    of them up and down (fitInk)."""
    big = 1000.0
    size = big * ink_wide / max(outline(c, big, "Black")[0].shape[1] for c in "0123456789")
    sets = []
    for weight in WEIGHTS:
        # So small, a light one would be hardly there.
        gs = [outline(c, size * OVER, "Regular" if weight == "Light" and h < 20 else weight) for c in "0123456789"]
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
        sets.append("{%d, %d, %d, %d, %d}" % (offs[0], w, h, w // 2, h // 2))
    out.append("static const DigitSet %s[WEIGHTS] = {%s};" % (name, ", ".join(sets)))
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


# ---- the shutter ---------------------------------------------------------------------

def shutter(name, size):
    """The angle, clockwise from twelve and of 256, at which its edge
    uncovers each pixel of a number: thousands of arctangents."""
    w, h = size
    out.append("#define %s_OFF %d   /* a byte a pixel */" % (name, len(data)))
    for y in range(h):
        for x in range(w):
            data.append(int(math.atan2(2 * x + 1 - w, h - 2 * y - 1) / (2 * math.pi) % 1.0 * 256) & 255)
    if len(data) & 1:
        data.append(0)


def main():
    out.append("/* Written by tools/gen_digits.py: do not edit. The images are in")
    out.append(" * assets/digits.bin. Roboto is Google's, under the Apache licence 2.0. */")
    out.append("#ifndef DIGITAB_H\n#define DIGITAB_H")
    out.append("/* Eleven images (0 to 9 and none; type has no none), w by h, one after\n"
               " * the other; x, y where in one its cell's corner is (type: its middle). */")
    out.append("typedef struct { unsigned off; unsigned char w, h, x, y; } DigitSet;")
    out.append("typedef struct { short arc, light, gloss, narrow; } DrumRow;")
    out.append("#define WEIGHTS %d" % len(WEIGHTS))
    bars = [segments("SEG_BIG", 43, 78, 4.33, 3), segments("SEG_MID", 18, 34, 2.0, 2)]
    segments("SEG_LOW", 10, 18, 1.25, 1, .5)
    lamps = [neon("NEON_BIG", 43, 78, 4.33, 6), neon("NEON_MID", 18, 34, 2.0, 3)]
    neon("NEON_LOW", 10, 18, 1.25, 1, .5)
    huge = type_("TYPE_HUGE", 43, 48, 64)
    tall = [type_("TYPE_BIG", 35.5, 40, 52), type_("TYPE_MID", 15.2, 18, 24), type_("TYPE_LOW", 8.9, 12, 14)]
    drum("DRUM_HUGE", 92, huge)
    drum("DRUM_BIG", 80, tall[0])
    drum("DRUM_MID", 34, tall[1])
    drum("DRUM_LOW", 19, tall[2])
    for name, size in zip(("SWEEP_BIG", "SWEEP_MID", "SWEEP_LAMP_BIG", "SWEEP_LAMP_MID"), bars + lamps):
        shutter(name, size)
    out.append("#endif")
    with open(sys.argv[1], "w") as fh:
        fh.write("\n".join(out) + "\n")
    with open(sys.argv[2], "wb") as fh:
        fh.write(bytes(data))
    print("%d bytes of digits; type %s tall" % (len(data), ", ".join("%.1f" % t for t in [huge] + tall)))


main()
