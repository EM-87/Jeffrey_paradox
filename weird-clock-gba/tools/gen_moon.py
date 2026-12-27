#!/usr/bin/env python3
"""gen_moon.py OUT.S OUT.bin: the side of the Moon that is seen from here, and
what its light comes to, for src/moon.c.

The ground is from NASA's CGI Moon Kit (svs.gsfc.nasa.gov/4720, public
domain), in assets/moon: the colour map made of the Lunar Reconnaissance
Orbiter's photographs and the heights its laser measured, both plates of
longitude by latitude with the middle of the near side in the middle.

It is the disc as from very far away, north up, W rows of WIDE texels with
it in the middle, a halfword each:

  bits 10-15   how light the ground is
  bits  8-9    its tint: 0 the bluest of the seas .. 3 the brownest
  bits  4-7    how much it leans to the east, bits 0-3 to the south, as
               places in LEAN: for the light to find the craters

The leanings are much exaggerated: at this size the real ones would only be
seen by who knew where to look."""
import math
import sys

import numpy as np
from PIL import Image

# The program's (moon.h, moon.c).
MOON_R = 76                          # on the screen, pixels
PAGE = 0x05, 0x07, 0x0D
OVERS, GLOWS, FAR = 208, 256, 64

R = 111                              # of the disc, texels: a pixel and a half to one of the screen
W = 2 * R + 6
WIDE = 256
SUPER = 4                            # samples a texel, each way
EXAGGERATED = 3.2
MOON_KM = 1737.4
LEVEL_KM = 0.128                     # what a level of the heights is
# What each place of a leaning stands for, by 1/256: closer together round 0.
LEAN = [-150, -100, -66, -43, -27, -15, -6, 0, 6, 15, 27, 43, 66, 100, 150, 210]
# The four tints, at their brightest.
TINT = [(230, 235, 246), (240, 241, 242), (247, 243, 235), (250, 240, 224)]


def plate(name):
    return np.asarray(Image.open(name).convert("RGB"), float)


def at(a, lon, lat):
    """A plate read between its pixels; lon, lat in radians."""
    h, w = a.shape[:2]
    x = (lon / (2 * np.pi) + 0.5) * w - 0.5
    y = (0.5 - lat / np.pi) * h - 0.5
    x0, y0 = np.floor(x).astype(int), np.floor(y).astype(int)
    fx, fy = x - x0, y - y0
    if a.ndim == 3:
        fx, fy = fx[..., None], fy[..., None]
    x1, y1 = (x0 + 1) % w, np.clip(y0 + 1, 0, h - 1)
    x0, y0 = x0 % w, np.clip(y0, 0, h - 1)
    return (a[y0, x0] * (1 - fx) + a[y0, x1] * fx) * (1 - fy) + (a[y1, x0] * (1 - fx) + a[y1, x1] * fx) * fy


def ground():
    colour, heights = plate("assets/moon/colour.jpg"), plate("assets/moon/heights.jpg")[..., 1] * LEVEL_KM
    # What is smaller than a pixel of the screen would only be noise there.
    k = np.exp(-0.5 * (np.arange(-5, 6) / 1.6) ** 2)
    for axis in (0, 1):
        heights = sum(w * np.roll(heights, i - 5, axis) for i, w in enumerate(k / k.sum()))
    n = W * SUPER
    g = (np.arange(n) + 0.5) / SUPER - W / 2
    x, y = np.meshgrid(g / R, -g / R)
    r2 = x * x + y * y
    # Past the edge it goes on as at the edge, for what is drawn half on it.
    k = np.where(r2 > 0.9999, np.sqrt(0.9999 / np.maximum(r2, 1e-9)), 1.0)
    x, y = x * k, y * k
    z = np.sqrt(np.maximum(0, 1 - x * x - y * y))
    lon, lat = np.arctan2(x, z), np.arcsin(np.clip(y, -1, 1))

    c = at(colour, lon, lat)
    # The slopes to the east and the north, over about a texel.
    d = 1.5 / R
    wide = d / np.maximum(np.cos(lat), 0.2)
    east = (at(heights, lon + wide, lat) - at(heights, lon - wide, lat)) / (2 * d * MOON_KM)
    top = math.pi / 2
    north = (at(heights, lon, np.clip(lat + d, -top, top)) - at(heights, lon, np.clip(lat - d, -top, top))) / (2 * d * MOON_KM)
    # On the disc: what rises to the east looks to the west.
    dx = -(east * np.cos(lon) - north * np.sin(lat) * np.sin(lon)) * EXAGGERATED
    dy = -(north * np.cos(lat)) * EXAGGERATED

    def down(a):
        s = a.reshape(W, SUPER, W, SUPER, -1).mean((1, 3))
        return s if a.ndim == 3 else s[..., 0]

    c, dx, dy = down(c), down(dx), down(dy)
    light = c @ [0.30, 0.59, 0.11]
    # From the darkest sea to the brightest ray.
    lo, hi = 22.0, 226.0
    level = np.rint(np.clip((light - lo) / (hi - lo), 0, 1) * 63).astype(int)
    warm = (c[..., 0] - c[..., 2]) / np.maximum(light, 1)
    tint = np.digitize(warm, [0.012, 0.045, 0.085])
    lean = np.array(LEAN) / 256.0

    def place(v):
        return np.abs(v[..., None] - lean).argmin(-1)

    out = level << 10 | tint << 8 | place(dx) << 4 | place(-dy)
    return np.pad(out, ((0, 0), ((WIDE - W) // 2,) * 2), mode="edge").astype("<u2")


def inks():
    """By tint and how light: a colour over the page's, rounded two ways, in
    the two halves of a word. The darkest is what the Earth lights, which is
    blue."""
    out = []
    for tint in TINT:
        for l in range(64):
            cold, ink = max(0, 14 - l), 0
            for c in range(3):
                v = min(247, (PAGE[c] >> 3) * 8 + tint[c] * l / 63 * (64 + (c - 1) * cold) / 64)
                ink |= (int(v + 1) >> 3 | int(v + 5) >> 3 << 16) << 5 * c
            out.append(ink)
    return np.array(out, "<u4")


def main():
    r2 = MOON_R * MOON_R
    # The eye's: half the light is not half as bright. 122 is a full moon.
    glow = [min(64, (math.sqrt(i * 34) * 3 + i * 17 / 32) / 4) for i in range(GLOWS)]
    # On the edge itself, as half a pixel within it.
    up = [math.sqrt(max(MOON_R, r2 - (i + 0.5) * FAR) / r2) * 16384 for i in range(r2 // FAR + 4)]
    # Of each row, the last pixel the disc touches, and the first it does not cover.
    half = []
    for y in range(-MOON_R, MOON_R + 1):
        within = r2 - MOON_R - y * y
        half += [math.isqrt(r2 + MOON_R - y * y), math.isqrt(within) + 1 if within >= 0 else 0]
    parts = [
        ("moon_ground", ground()),
        ("moon_ink", inks()),
        ("moon_over", np.array([65536 // (2 * i + 1) for i in range(OVERS)], "<i4")),
        ("moon_glow", np.array(glow, "u1")),
        ("moon_lean", np.array(LEAN, "<i2")),
        ("moon_up", np.array(np.rint(up), "<u2")),
        ("moon_half", np.array(half, "u1")),
    ]
    blob = b""
    with open(sys.argv[1], "w") as s:
        s.write("/* Generated by tools/gen_moon.py: do not edit. */\n    .section .rodata\n")
        for name, a in parts:
            data = a.tobytes()
            s.write("    .balign 4\n    .global %s\n%s:\n    .incbin \"%s\", %d, %d\n" %
                    (name, name, sys.argv[2], len(blob), len(data)))
            blob += data
        # As the earth's (gen_earth.py).
        s.write("#if defined(__linux__) && !defined(__arm__)\n"
                "    .section .note.GNU-stack,\"\",%progbits\n#endif\n")
    open(sys.argv[2], "wb").write(blob)


main()
