#!/usr/bin/env python3
"""The hemisphere's earth (src/hemisphere.c), from assets/earth/.

    gen_earth.py src/earthtab.h build/earth.S build/earth.bin

The maps: NASA's Blue Marble for each month and the Earth at night with its
lamps (both public domain, as the Android app has them), each in 256
colours of its own. The night is drawn as Android lays it: the night map
under a scrim that leaves 0x75 of 0xFF, and the lamps added over it
(HemisphereView.drawWorld).

Each is two halves of the world side by side, 256 by 256, as from over
either pole, and squeezed so that a texel is as much ground everywhere
(Lambert's): where a place is on them is what it is across the axis, by one
over the root of one more than how far it is along it; and that is what can
be worked out for ten thousand pixels while a world turns (src/ball.c). The
south is as seen through the world, with the same sides as the north.

And what makes a ball of it, as tables: how the sun lights the ground by how
high it is over it (GlobeLight.colour), the sun in the sea (SeaGlint) and the
air at the edge of the world with the sun on it (GlobeLight.air).

And the same maps again, small and flat, for the screen that chooses a city
(src/worldmap.c): the whole world, 240 by 120, each month and the night.

The header is small and kept in git; the binary, two megabytes, is made at
build time and put in the ROM by .incbin."""
import math, os, sys
import numpy as np
from PIL import Image, ImageEnhance, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "assets", "earth")
W, H = 1024, 512                     # of what there is
HALF = 256                           # a half of the world, across
REACH = 127.0                        # and from the pole to the equator
MAP_W, MAP_H = 240, 120
SCRIM = 0x75 / 255.0


AIR_REACH = 2.7                      # pixels, outside the world
RIM_FROM = 24                        # sixteenths of a pixel within the world that the edge's table begins
RIMS = 72
LIMB_HIGHS, LIMB_OUTS = 37, 48


def water(r, g, b):
    """SeaGlint.water: the sea, and what is as dark as no forest is."""
    return (b > r + 8 and max(r, g, b) < 110) or max(r, g, b) < 32


def palettised(im):
    """256 colours, each red, green, blue and whether it is water; and the pixels."""
    p = im.quantize(256, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.FLOYDSTEINBERG)
    pal = p.getpalette()[:768]
    pal += [0] * (768 - len(pal))
    out = bytearray()
    for i in range(256):
        r, g, b = pal[3 * i:3 * i + 3]
        out += bytes((r, g, b, 1 if water(r, g, b) else 0))
    return out + bytes(p.tobytes())


def small(im, lift):
    """A map for a screen: its colours a little further apart, since what
    makes a picture of a photograph this size is where the land is."""
    im = im.resize((MAP_W, MAP_H), Image.LANCZOS)
    curve = [min(255, int(round(255 * (i / 255.0) ** lift))) for i in range(256)]
    return ImageEnhance.Color(im.point(curve * 3)).enhance(1.15)


def night(w, h):
    base = Image.open(os.path.join(ASSETS, "earth_night.webp")).convert("RGB").resize((w, h), Image.LANCZOS)
    # The lamps are points; averaged down to a quarter they all but vanish,
    # so the brightest of each block counts as much as the mean.
    lamps = Image.open(os.path.join(ASSETS, "earth_lamps.webp")).convert("RGB")
    mean = np.asarray(lamps.resize((w, h), Image.BOX), float)
    peak = np.asarray(lamps.filter(ImageFilter.MaxFilter(3)).resize((w, h), Image.BOX), float)
    lit = np.asarray(base, float) * SCRIM + (0.5 * mean + 0.5 * peak) * SCRIM * 1.4 + 0.5
    return Image.fromarray(np.minimum(255, lit).astype(np.uint8))


def halves(im):
    """The two halves of the world, side by side, out of a flat map: each
    texel the mean of sixteen places in it."""
    im = np.asarray(im, float)
    h, w = im.shape[:2]
    fine = (np.arange(HALF * 4) + .5) / 4 - HALF / 2
    x, y = np.meshgrid(fine / REACH, fine / REACH)
    r = np.hypot(x, y)
    # Past the equator there is nothing, but a pixel may look there: more of it.
    up = 1.0 - np.minimum(r, 1.0) ** 2
    lon = np.arctan2(y, x)
    out = []
    for south in (0, 1):
        lat = np.arcsin(-up if south else up)
        v = np.clip(((math.pi / 2 - lat) / math.pi * h).astype(int), 0, h - 1)
        u = ((lon / (2 * math.pi) + .5) * w).astype(int) % w
        texels = im[v, u].reshape(HALF, 4, HALF, 4, 3).mean(axis=(1, 3))
        out.append(texels)
    return Image.fromarray(np.clip(np.concatenate(out, axis=1) + .5, 0, 255).astype(np.uint8))


def rim():
    """The edge of a world, by how far out a pixel is, in sixteenths of one
    from RIM_FROM within: how much air there is, of 256, how much of the line
    round the world, and how much of the world."""
    out = []
    for k in range(RIMS):
        off = (k - RIM_FROM + .5) / 16.0
        air = .55 * (1 - min(1.0, max(0.0, off) / AIR_REACH)) ** 2
        line = max(0.0, min(1.0, 1.0 - abs(off))) * 190 / 255
        world = max(0.0, min(1.0, .5 - off))
        out.append(int(round(air * 255)) | int(round(line * 255)) << 8 | int(round(world * 256)) << 16)
    return out


def limb():
    """The same for a world that turns, as colours: by how high the sun is,
    in 32nds from an eighth down, and how far out, in eighths of a pixel from
    three within; over a sea, which is what most of it is."""
    out = []
    for h in range(LIMB_HIGHS):
        s = min(1.0, -.125 + (h + .5) / 32.0)
        day = [c * k for c, k in zip((8, 20, 62), ground(s))]
        lit, colour = air(s)[0] / 256, air(s)[1:]
        dark = min(1.0, max(0.0, (.03 - s) / .13))
        sea = [d + (n - d) * dark for d, n in zip(day, (4, 4, 12))]
        for k in range(LIMB_OUTS):
            off = (k + .5) / 8.0 - 3
            line = max(0.0, 1.0 - abs(off)) * 190 / 255
            world = max(0.0, min(1.0, .5 - off))
            near = math.sqrt(max(0.0, 1 - ((76 + min(0.0, off)) / 76) ** 2))
            much = .55 * (1 - near) ** 3 if off < -1.5 else .55 * (1 - min(1.0, max(0.0, off) / AIR_REACH)) ** 2
            c = [sp + (g - sp) * world for sp, g in zip((5, 7, 13), sea)]
            c = [v + (l - v) * line for v, l in zip(c, (0x4A, 0x51, 0x63))]
            c = [v + (a - v) * much * lit for v, a in zip(c, colour)]
            r, g5, b = [min(31, int(v / 8.0)) for v in c]
            out.append(r | g5 << 5 | b << 10)
    return out


# ---- the light (GlobeLight, SeaGlint) ---------------------------------------

TAKEN, CLEAR, SKY = (0.188, 0.224, 0.321), (0.064, 0.097, 0.193), (0.85, 1.0, 1.25)
WHITE, CODE = 0.85, 1 / 2.2


def masses(deg):
    up = max(0.0, deg)
    return 1.0 / (math.sin(math.radians(up)) + 0.50572 * (up + 6.07995) ** -1.6364)


def light(deg):
    up = math.sin(math.radians(deg))
    m = masses(deg)
    sky = 0.0055 * math.exp(0.95 * deg) if deg < 0 else 0.0055 + 0.2 * up / (1 + up)
    through = m * math.exp(0.45 * max(0.0, -deg))
    facing, dusk = max(up, 0.25), math.exp(0.95 * min(0.0, deg))
    out = []
    for c in range(3):
        both = TAKEN[c] * (m + 1)
        air = CLEAR[c] * 0.75 * (1 + up * up) / 4 * (1 - math.exp(-both)) / both * dusk
        out.append(WHITE * (math.exp(-TAKEN[c] * through) * facing + sky * SKY[c]) + air)
    return out


def ground(cz):
    now, noon = light(math.degrees(math.asin(max(-1.0, min(1.0, cz))))), light(50.0)
    tint = [a / b for a, b in zip(now, noon)]
    whole = 0.2126 * tint[0] + 0.7152 * tint[1] + 0.0722 * tint[2]
    kept = 0.40 + 0.60 * math.sqrt(min(1.0, cz)) if cz > 0 else 0.40
    return [kept * (t / whole) ** CODE for t in tint]


def air(cz):
    """How lit the air is there, of 256, and its colour."""
    lit = max(0.0, min(1.0, (cz + 0.08) / 0.25))
    low = max(0.0, min(1.0, (0.14 - cz) / 0.22))
    c = [a + (b - a) * low for a, b in zip((0x78, 0xB6, 0xFF), (0xFF, 0xA0, 0x66))]
    return [lit * lit * (3 - 2 * lit) * 256] + c


def leaning(cos):
    """SeaGlint.LEANING: how much of a mirror's light comes off a sea that
    would have to lean this far, under all the winds there are."""
    sq = cos * cos
    total = often = 0.0
    for metre in range(30):
        wind = metre + .5
        blows = wind * math.exp(-math.pi / 4 * (wind / 7.0) ** 2)
        spread = 0.003 + 0.00512 * wind
        total += blows * math.exp(-(1 - sq) / sq / spread) / spread
        often += blows
    return (total / often / (4 * sq * sq)) ** CODE


def left(cosine):
    m = masses(math.degrees(math.asin(cosine)))
    return [math.exp(-t * m) for t in TAKEN]


def light_tables(h):
    word = lambda v: "0x%08Xu" % (int(round(v[0])) | int(round(v[1])) << 10 | int(round(v[2])) << 20)
    def table(kind, name, note, vals):
        if note:
            h.write("/* %s */\n" % note)
        h.write("static const %s %s[%d] = {" % (kind, name, len(vals)))
        h.write(",".join(str(v) for v in vals) + "};\n")
    # By the sun's height, its cosine in Q14 from -1/8, a step a 64th.
    high = [min(1.0, -0.125 + i / 64.0 + 1 / 128.0) for i in range(73)]
    table("unsigned", "EARTH_LIGHT", "What the ground keeps of its red, green and blue, of 256, ten bits each.",
          [word([min(1023, 256 * c) for c in ground(cz)]) for cz in high])
    table("unsigned", "EARTH_AIR", "The air's colour there; and how lit it is, of 256.",
          [word(air(cz)[1:]) for cz in high])
    table("short", "EARTH_AIR_LIT", "", [int(round(air(cz)[0])) for cz in high])
    down = []
    for cz in high:
        c = max(0.0, cz)
        w = light(math.degrees(math.asin(c)))
        down.append(word([min(1023, 256 * (a / b) ** CODE) for a, b in zip(left(c), w)]))
    table("unsigned", "EARTH_DOWN", "The sun in the sea: what is left of it on its way down, of 256;", down)
    up = []
    for i in range(48):
        f = (i + .5) / 48
        up.append(word([min(1023, 64 * (a / max(0.02, f)) ** CODE) for a in left(f)]))
    table("unsigned", "EARTH_UP", "on its way up to you, of 64, by how squarely the sea faces you, of 48;", up)
    table("short", "EARTH_LEAN", "and by how far from level the sea would have to be, 1 - cosine in 512ths, of 256.",
          [int(round(256 * leaning(1 - (i + .5) / 512))) for i in range(150)])


def main():
    header, asm, binary = sys.argv[1:4]
    pieces, flat = [], []
    for m in range(1, 13):
        im = Image.open(os.path.join(ASSETS, "earth_day_%02d.webp" % m)).convert("RGB")
        pieces.append(("earth_day_%02d" % m, palettised(halves(im))))
        flat.append(("map_day_%02d" % m, palettised(small(im, 0.80))))
    pieces.append(("earth_night", palettised(halves(night(W, H)))))
    pieces += flat + [("map_night", palettised(small(night(MAP_W, MAP_H), 0.85)))]
    blob = bytearray()
    with open(asm, "w") as s:
        s.write("/* Generated by tools/gen_earth.py: do not edit. */\n")
        s.write("    .section .rodata\n")
        for name, data in pieces:
            while len(blob) % 4:
                blob.append(0)
            s.write("    .global %s\n    .balign 4\n%s:\n    .incbin \"%s\", %d, %d\n"
                    % (name, name, binary, len(blob), len(data)))
            blob += data
        # The host's linker wants to be told the stack is not executable;
        # the cartridge's, told, wants it of newlib too.
        s.write("#if defined(__linux__) && !defined(__arm__)\n"
                "    .section .note.GNU-stack,\"\",%progbits\n#endif\n")
    open(binary, "wb").write(blob)

    with open(header, "w") as h:
        def table(kind, name, note, vals):
            h.write("/* %s */\nstatic const %s %s[%d] = {%s};\n" % (note, kind, name, len(vals), ",".join(map(str, vals))))
        h.write("/* Generated by tools/gen_earth.py: do not edit. */\n")
        h.write("/* Each map: 256 colours, red, green, blue and whether it is water, then\n"
                " * the pixels, a byte each: a row of the north's half of the world and the\n"
                " * same of the south's, BALL_HALF each. */\n")
        h.write("#define BALL_HALF %d\n#define BALL_REACH %d        /* from the pole to the equator */\n" % (HALF, REACH))
        h.write("extern const unsigned char earth_day_01[], earth_day_02[], earth_day_03[], earth_day_04[],\n"
                "    earth_day_05[], earth_day_06[], earth_day_07[], earth_day_08[], earth_day_09[],\n"
                "    earth_day_10[], earth_day_11[], earth_day_12[], earth_night[];\n")
        h.write("/* The same, small and flat: the whole world, MAP_W by MAP_H. */\n")
        h.write("#define MAP_W %d\n#define MAP_H %d\n" % (MAP_W, MAP_H))
        h.write("extern const unsigned char map_day_01[], map_day_02[], map_day_03[], map_day_04[], map_day_05[],\n"
                "    map_day_06[], map_day_07[], map_day_08[], map_day_09[], map_day_10[], map_day_11[],\n"
                "    map_day_12[], map_night[];\n")
        table("unsigned char", "BALL_NEAR", "How near to you a pixel of a ball is, of 256, by how far from its middle, squared, of 1024.",
              [min(255, int(round(256 * math.sqrt(1 - (i + .5) / 1024)))) for i in range(1024)] + [0] * 8)
        table("unsigned short", "BALL_SQUEEZE",
              "Where on its half of the map a place is, by how far along the axis: 1 / sqrt(1 + i / 256), Q15;\n"
              " * and a little further, for the air round it.",
              [int(round(32768 / math.sqrt(1 + i / 256.0))) for i in range(276)])
        table("unsigned char", "BALL_SQUEEZED", "The same of 256, for one that turns.",
              [min(255, int(256 / math.sqrt(1 + i / 256.0) + .5)) for i in range(260)])
        table("unsigned char", "EARTH_VEIL", "How much air there is over a place, of 256, by how near to you it is.",
              [int(round(.55 * (1 - (i + .5) / 256) ** 3 * 255)) for i in range(256)])
        h.write("#define EARTH_RIM_FROM %d\n" % RIM_FROM)
        table("unsigned", "EARTH_RIM", "The edge, by how far out, in 16ths of a pixel from EARTH_RIM_FROM within: the air, the line and the world.", rim())
        h.write("#define LIMB_HIGHS %d\n#define LIMB_OUTS %d\n" % (LIMB_HIGHS, LIMB_OUTS))
        table("unsigned short", "EARTH_LIMB",
              "And for a world that turns: the colour, by how high the sun is, in 32nds from an eighth down,\n"
              " * and by how far out, in eighths of a pixel from three within.", limb())
        light_tables(h)


main()
