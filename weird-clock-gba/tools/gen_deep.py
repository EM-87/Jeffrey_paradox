#!/usr/bin/env python3
"""What there is to be seen past either end of the planets' calendar
(src/deepsky.c), from assets/deep/.

    gen_deep.py build/deep.S build/deep.bin

The worlds are the Android app's own sheet (its tools/deep_worlds.py): the
Earth as it was at one time and another, and as it will be, and the other
worlds something happens to. Mars is Viking's, Mercury MESSENGER's and the
first light WMAP's, all of them NASA's and in the public domain; the coasts
of 540 and 66 million years ago are Merdith and others', 2021, CC BY 4.0,
simplified; the rest is made up, there being nobody who can say.

Each is in two halves, as the Earth's maps are (gen_earth.py), 128 by 128,
of 64 colours; two worlds to a sheet of 512 by 128, for a row of any of them
to be as far from the next as in those. Where one turns into another, a
colour of theirs is two: what it is in the first and in the second.

And the first light, as it is seen: flat, all over the disc. How far each
pixel of a quarter of the disc is from its middle, in quarters of a pixel.
And what is there by chance, always the same: the stars, a galaxy's grains,
the dust. All of it goes into the build, not into git."""
import math, os, sys
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
SHEET = os.path.join(HERE, "..", "assets", "deep", "deep_worlds.webp")
W, H = 256, 128
HALF, REACH, COLOURS = 128, 63.0, 64
ON_IT = ["FIRST_LIGHT", "OLD", "ALIVE", "ANIMALS", "DINOSAURS", "TODAY", "ICE_AGE", "FUTURE", "DRY", "MOLTEN",
         "MARS", "MERCURY", "MOON", "GIANT", "SATURN", "URANUS", "JUPITER"]
# In the order of src/deepsky.c, W_*.
WORLDS = [("MOLTEN", "MOLTEN"), ("OLD", "ALIVE"), ("ANIMALS", "ANIMALS"), ("DINOSAURS", "DINOSAURS"), ("ICE_AGE", "TODAY"),
          ("FUTURE", "DRY"), ("MARS", "MARS"), ("MERCURY", "MERCURY"), ("SATURN", "SATURN"), ("URANUS", "URANUS"),
          ("GIANT", "GIANT")]
R = 76                               # the disc; and with its edge
ROUND = 78
STARS, GRAINS, MOTES, SWIM = 160, (560, 860, 1100), 170, 64


def at(im, u, v):
    """A flat map between its pixels."""
    h, w = im.shape[:2]
    u, v = u - .5, np.clip(v - .5, 0, h - 1.001)
    i, j = np.floor(u).astype(int), np.floor(v).astype(int)
    f, g = (u - i)[..., None], (v - j)[..., None]
    return ((im[j, i % w] * (1 - f) + im[j, (i + 1) % w] * f) * (1 - g) +
            (im[j + 1, i % w] * (1 - f) + im[j + 1, (i + 1) % w] * f) * g)


def halves(im, sub=4):
    fine = (np.arange(HALF * sub) + .5) / sub - HALF / 2
    x, y = np.meshgrid(fine / REACH, fine / REACH)
    up = 1.0 - np.minimum(np.hypot(x, y), 1.0) ** 2
    lon, out = np.arctan2(y, x), []
    for south in (0, 1):
        lat = np.arcsin(-up if south else up)
        big = at(im, (lon / (2 * math.pi) + .5) * W, (.5 - lat / math.pi) * H)
        out.append(big.reshape(HALF, sub, HALF, sub, -1).mean(axis=(1, 3)))
    return out


def colours(px, n, seed=1):
    """n of them that are the nearest to all there are: Lloyd's, from a cut
    by the median."""
    boxes = [px]
    while len(boxes) < n:
        k = max(range(len(boxes)), key=lambda i: np.ptp(boxes[i], axis=0).max() * len(boxes[i]) ** .5)
        b = boxes.pop(k)
        b = b[np.argsort(b[:, np.ptp(b, axis=0).argmax()], kind="stable")]
        boxes += [b[:len(b) // 2], b[len(b) // 2:]]
    pal = np.array([b.mean(axis=0) for b in boxes])
    some = px[np.random.default_rng(seed).permutation(len(px))[:16384]]
    for _ in range(12):
        near = ((some[:, None] - pal[None]) ** 2).sum(-1).argmin(1)
        for i in range(n):
            mine = some[near == i]
            if len(mine):
                pal[i] = mine.mean(axis=0)
    return pal[np.argsort(pal[:, :3].sum(1), kind="stable")]


def nearest(px, pal):
    return np.concatenate([((p[:, None] - pal[None]) ** 2).sum(-1).argmin(1) for p in np.array_split(px, 16)])


def rgb0(pal):
    out = np.zeros((len(pal), 4), np.uint8)
    out[:, :3] = np.clip(pal + .5, 0, 255)
    return out.tobytes()


def worlds(sheet):
    """The sheets, two to each; and the colours of each world, first and
    second."""
    sheets, pals = [np.zeros((HALF, 4 * HALF), np.uint8) for _ in range((len(WORLDS) + 1) // 2)], bytearray()
    for k, names in enumerate(WORLDS):
        both = np.concatenate([sheet[ON_IT.index(n)] for n in names], axis=-1)
        north, south = halves(both)
        px = np.concatenate([north, south]).reshape(-1, 6)
        pal = colours(px, COLOURS)
        px = nearest(px, pal).reshape(2, HALF, HALF)
        sheets[k // 2][:, k % 2 * HALF:][:, :HALF] = px[0]
        sheets[k // 2][:, 2 * HALF + k % 2 * HALF:][:, :HALF] = px[1]
        pals += rgb0(pal[:, :3]) + rgb0(pal[:, 3:])
    return b"".join(s.tobytes() for s in sheets), bytes(pals)


def first_light(sheet):
    """The disc of it, 2 R across, in 32 colours: a little more of the ball
    than there is dial, for its edge not to be in it."""
    n, far = 2 * R, R * 1.09
    g = (np.arange(4 * n) + .5) / 4 - R
    x, y = np.meshgrid(g / far, -g / far)
    z = np.sqrt(np.clip(1 - x * x - y * y, 0, 1))
    im = at(sheet[0], (np.arctan2(x, z) / (2 * math.pi) + .5) * W, (.5 - np.arcsin(np.clip(y, -1, 1)) / math.pi) * H)
    im = im.reshape(n, 4, n, 4, 3).mean(axis=(1, 3)).reshape(-1, 3)
    pal = colours(im, 32)
    return rgb0(pal) + nearest(im, pal).astype(np.uint8).tobytes()


def far_table():
    i = np.arange(ROUND) + .5
    return np.minimum(np.round(np.hypot(i[None], i[:, None]) * 4), ROUND * 4).astype("<u2").tobytes()


def stars(dice):
    """Where each is, how bright and how warm: they come out in this order."""
    out, taken = bytearray(), []
    while len(taken) < STARS:
        r, a = .915 * R * math.sqrt(dice.random()), dice.random() * 2 * math.pi
        x, y = math.floor(r * math.cos(a)), math.floor(r * math.sin(a))
        if any(abs(x - u) + abs(y - v) < 5 for u, v in taken):
            continue
        taken.append((x, y))
        out += bytes((x & 255, y & 255, int(70 + 185 * dice.random() ** 2.2), int(255 * dice.random())))
    return bytes(out)


def grains(dice):
    """A galaxy's: two arms wound out from the middle, what is between them,
    and a heart that is older; how far out, and which way."""
    out = bytearray()
    for n in range(GRAINS[2]):
        if n < GRAINS[0]:
            r = .13 + .87 * dice.random() ** .75
            a = n % 2 * math.pi + 3.1 * math.log(r / .13) + .3 * dice.normal() * (1.3 - r)
            r += .04 * dice.normal()
        elif n < GRAINS[1]:
            r, a = .95 * math.sqrt(dice.random()), dice.random() * 2 * math.pi
        else:
            r, a = abs(.11 * dice.normal()), dice.random() * 2 * math.pi
        out += bytes((min(255, max(0, int(r * 240))), int(a / (2 * math.pi) * 256) & 255))
    return bytes(out)


def swimmers(sheet, dice):
    """Places in the shallow water by the shores there were (DeepGlobe.shallows),
    each as what it is of a ball's three ways: to 0 E, to 90 E, up."""
    im, out = sheet[ON_IT.index("ANIMALS")], bytearray()
    while len(out) < 3 * SWIM:
        up, lon = dice.random() * 2 - 1, dice.random() * 2 * math.pi - math.pi
        c = im[min(H - 1, int((.5 - math.asin(up) / math.pi) * H)), int((lon / (2 * math.pi) + .5) * W) % W]
        if c[1] < 104 or c[2] < c[0] + 60:
            continue
        o = math.sqrt(1 - up * up)
        out += bytes(int(round(127 * v)) & 255 for v in (o * math.cos(lon), o * math.sin(lon), up))
    return bytes(out)


def main():
    asm, binary = sys.argv[1:3]
    im = np.asarray(Image.open(SHEET).convert("RGB"), float)
    sheet = [im[i * H:(i + 1) * H] for i in range(len(ON_IT))]
    dice = np.random.default_rng(4510)
    maps, pals = worlds(sheet)
    pieces = [("deep_maps", maps), ("deep_dyes", pals), ("deep_first_light", first_light(sheet)), ("deep_far", far_table()),
              ("deep_stars", stars(dice)), ("deep_grains", grains(dice)),
              ("deep_motes", dice.integers(-127, 128, 3 * MOTES).astype(np.int8).tobytes()),
              ("deep_swimmers", swimmers(sheet, dice))]
    blob = bytearray()
    with open(asm, "w") as s:
        s.write("/* Generated by tools/gen_deep.py: do not edit. */\n    .section .rodata\n")
        for name, data in pieces:
            while len(blob) % 4:
                blob.append(0)
            s.write("    .global %s\n    .balign 4\n%s:\n    .incbin \"%s\", %d, %d\n" % (name, name, binary, len(blob), len(data)))
            blob += data
        s.write("#if defined(__linux__) && !defined(__arm__)\n    .section .note.GNU-stack,\"\",%progbits\n#endif\n")
    open(binary, "wb").write(blob)


main()
