#!/usr/bin/env python3
"""The hemisphere's earth (src/hemisphere.c), from assets/earth/.

    gen_earth.py src/earthtab.h build/earth.S build/earth.bin

The maps: NASA's Blue Marble for each month and the Earth at night with its
lamps (both public domain, as the Android app has them), 512 by 256, each
in 256 colours of its own. The night is drawn as Android lays it: the night
map under a scrim that leaves 0x75 of 0xFF, and the lamps added over it
(HemisphereView.drawWorld).

And for each view, the world as the disc shows it with the sun on the right
(Hemisphere.unproject, sunAt 0), and a little of the air round it: for every
pixel, in two words, how far round from the sun it is, in turns of 65536,
with the cosine of that; and the row of the map it falls in, how near the
edge it is, how much air there is over it and whether it is on the edge.
The world going round is only the column changing.

And what makes a ball of it, as tables: how the sun lights the ground by how
high it is over it (GlobeLight.colour), the sun in the sea (SeaGlint) and the
air at the edge of the world with the sun on it (GlobeLight.air).

And the same maps again, small and flat, for the screen that chooses a city
(src/worldmap.c): the whole world, 240 by 120, each month and the night.

The header is small and kept in git; the binary, two megabytes, is made at
build time and put in the ROM by .incbin."""
import math, os, sys
from PIL import Image, ImageEnhance, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "assets", "earth")
W, H = 512, 256
CX, CY = 120, 80
MAP_W, MAP_H = 240, 120
VIEWS = [("NORTH", 62), ("SOUTH", 62), ("GLOBE", 76)]
TILT = 24.0
SCRIM = 0x75 / 255.0


AIR_REACH = 0.035                    # of the radius, outside the world
BESIDE = 64                          # an edge's code: from here on, on the world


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


def night(w=W, h=H):
    base = Image.open(os.path.join(ASSETS, "earth_night.webp")).convert("RGB").resize((w, h), Image.LANCZOS)
    # The lamps are points; averaged down to a quarter they all but vanish,
    # so the brightest of each block counts as much as the mean.
    lamps = Image.open(os.path.join(ASSETS, "earth_lamps.webp")).convert("RGB")
    mean = lamps.resize((w, h), Image.BOX).load()
    peak = lamps.filter(ImageFilter.MaxFilter(3)).resize((w, h), Image.BOX).load()
    b = base.load()
    out = Image.new("RGB", (w, h))
    o = out.load()
    for y in range(h):
        for x in range(w):
            px = []
            for c in range(3):
                lamp = 0.5 * mean[x, y][c] + 0.5 * peak[x, y][c]
                px.append(min(255, int(b[x, y][c] * SCRIM + lamp * SCRIM * 1.4 + 0.5)))
            o[x, y] = tuple(px)
    return out


def unproject(view, x, y):
    """Hemisphere.unproject with the sun at nought: latitude, and longitude
    from the sun, in degrees; None off the world."""
    rho = math.hypot(x, y)
    if rho > 1.0:
        return None
    if view == "NORTH":
        theta = math.degrees(math.atan2(-y, x))
        return 90.0 - math.degrees(math.asin(min(rho, 1.0))), theta
    if view == "SOUTH":
        theta = math.degrees(math.atan2(-y, x))
        return math.degrees(math.asin(min(rho, 1.0))) - 90.0, -theta
    z = math.sqrt(max(0.0, 1.0 - rho * rho))
    t = math.radians(TILT)
    up = -y
    y2 = up * math.cos(t) + z * math.sin(t)
    z2 = -up * math.sin(t) + z * math.cos(t)
    return math.degrees(math.asin(max(-1.0, min(1.0, y2)))), math.degrees(math.atan2(-z2, x))


def disc(view, r):
    """Spans (x0, count) for each row of the world and its air, and per
    pixel two words: the angle from the sun and its cosine in Q14; then the
    row of the map, the edge's code (BESIDE and up, how squarely it faces
    you; under it, how far out it is, in sixteenths of a pixel down from
    BESIDE - 1), the air over it, of 256, and 1 on the edge."""
    out = r + max(1.0, r * AIR_REACH)
    spans, pixels, codes = [], bytearray(), edges(r)
    for y in range(CY - r - 3, CY + r + 3):
        xs = [x for x in range(CX - r - 3, CX + r + 3) if math.hypot(x + .5 - CX, y + .5 - CY) <= out]
        spans.append((xs[0], len(xs)) if xs else (0, 0))
        for x in xs:
            u, v = (x + 0.5 - CX) / r, (y + 0.5 - CY) / r
            rho = math.hypot(u, v)
            if rho > 1.0:
                code = max(0, BESIDE - 1 - int((rho - 1.0) * r * 16))
                u, v = u / rho * .99999, v / rho * .99999
            else:
                code = BESIDE + int(round(math.sqrt(1.0 - rho * rho) * (255 - BESIDE)))
            lat, lon = unproject(view, u, v)
            row = min(H - 1, max(0, int((90.0 - lat) / 180.0 * H)))
            t = int(round(lon / 360.0 * 65536.0)) & 0xFFFF
            cosine = int(round(math.cos(t * 2 * math.pi / 65536.0) * 16384)) & 0xFFFF
            depth, line, world = codes[code] & 255, codes[code] >> 8 & 255, codes[code] >> 16
            on_edge = line > 0 or world < 255
            if depth <= 2 and not on_edge:
                depth = 0                    # less than the screen can show
            pixels += (t | cosine << 16).to_bytes(4, "little")
            pixels += (row | code << 8 | depth << 16 | on_edge << 24).to_bytes(4, "little")
    sp = bytearray()
    for x0, n in spans:
        sp += bytes((x0 & 0xFF, x0 >> 8, n & 0xFF, n >> 8))
    return sp, pixels


def edges(r):
    """By an edge's code, in a word: how much air there is (of 256), how
    much of the line round the world (of 256), and how much of the world."""
    out = []
    half = max(r * 0.012, 1.0) / 2
    for k in range(256):
        if k < BESIDE:
            d = (BESIDE - 1 - k + .5) / 16.0
            o = min(1.0, d / (AIR_REACH * r))
            depth, off = (1 - o) * (1 - o), d
        else:
            f = (k - BESIDE) / float(255 - BESIDE)
            depth, off = (1 - f) ** 3, -r * (1 - math.sqrt(max(0.0, 1 - f * f)))
        line = max(0.0, min(1.0, half + .5 - abs(off))) * 190 / 255
        world = max(0.0, min(1.0, .5 - off))
        out.append(int(round(.55 * depth * 255)) | int(round(line * 255)) << 8 | int(round(world * 255)) << 16)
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
        pieces.append(("earth_day_%02d" % m, palettised(im.resize((W, H), Image.LANCZOS))))
        flat.append(("map_day_%02d" % m, palettised(small(im, 0.80))))
    pieces.append(("earth_night", palettised(night())))
    pieces += flat + [("map_night", palettised(small(night(MAP_W, MAP_H), 0.85)))]
    for name, r in VIEWS:
        sp, pixels = disc(name, r)
        pieces += [("earth_%s_spans" % name.lower(), sp), ("earth_%s_pixels" % name.lower(), pixels)]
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

    q = lambda v: int(round(v * 16384))
    with open(header, "w") as h:
        h.write("/* Generated by tools/gen_earth.py: do not edit. */\n")
        h.write("#define EARTH_W %d\n#define EARTH_H %d\n" % (W, H))
        h.write("#define EARTH_CX %d\n#define EARTH_CY %d\n" % (CX, CY))
        for name, r in VIEWS:
            h.write("#define EARTH_R_%s %d\n" % (name, r))
        h.write("#define EARTH_BESIDE %d   /* an edge's code from here on is on the world */\n" % BESIDE)
        h.write("/* Each map: 256 colours, red, green, blue and whether it is water, then\n"
                " * the pixels, a byte each. */\n")
        h.write("extern const unsigned char earth_day_01[], earth_day_02[], earth_day_03[], earth_day_04[],\n"
                "    earth_day_05[], earth_day_06[], earth_day_07[], earth_day_08[], earth_day_09[],\n"
                "    earth_day_10[], earth_day_11[], earth_day_12[], earth_night[];\n")
        h.write("/* The same, small and flat: the whole world, MAP_W by MAP_H. */\n")
        h.write("#define MAP_W %d\n#define MAP_H %d\n" % (MAP_W, MAP_H))
        h.write("extern const unsigned char map_day_01[], map_day_02[], map_day_03[], map_day_04[], map_day_05[],\n"
                "    map_day_06[], map_day_07[], map_day_08[], map_day_09[], map_day_10[], map_day_11[],\n"
                "    map_day_12[], map_night[];\n")
        h.write("/* Each view: for each row from EARTH_CY - r - 3, its first x and how\n"
                " * many; then, pixel by pixel, two words: the angle from the sun and its\n"
                " * cosine; the map's row, the edge's code, the air and whether it is on\n"
                " * the edge; and by that code, the air, the line and the world. */\n")
        for name, r in VIEWS:
            n = name.lower()
            h.write("extern const short earth_%s_spans[];\nextern const unsigned earth_%s_pixels[];\n" % (n, n))
        for name, r in (("DISC", 62), ("BALL", 76)):
            h.write("static const unsigned EARTH_EDGE_%s[256] = {" % name)
            h.write(",".join(str(v) for v in edges(r)) + "};\n")
        h.write("/* The sine and cosine of the latitude of each row of the maps, Q14. */\n")
        h.write("static const short EARTH_SIN[%d] = {" % H)
        h.write(",".join(str(q(math.sin(math.radians(90 - (v + 0.5) * 180.0 / H)))) for v in range(H)))
        h.write("};\nstatic const short EARTH_COS[%d] = {" % H)
        h.write(",".join(str(q(math.cos(math.radians(90 - (v + 0.5) * 180.0 / H)))) for v in range(H)))
        h.write("};\n")
        light_tables(h)


main()
