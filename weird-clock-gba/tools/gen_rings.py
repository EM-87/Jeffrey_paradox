#!/usr/bin/env python3
"""What the chronographs that are charts are made of (src/charts.c): their
three rings, pixel by pixel in the order they are lit, from the top round;
and where a length of time is on their bar, which is logarithmic.

Each ring is a hand bent into a bar, the seconds' outermost, cut in twelve.
A pixel is where it is on the screen (16 bits), at what angle (12, a turn is
4096) and how much of it the ring covers (4), which is its antialiasing."""
import math, sys

W, H = 240, 160
CX = CY = 80                            # the middle, between pixels
# As ClockView has them, of a unit of 82 pixels: with it the outermost ring
# and the bead that rides it go from one edge of the screen to the other.
UNIT = 82.0
RINGS = [("hours", .750, .036), ("minutes", .840, .064), ("seconds", .930, .036)]     # as HAND_* (render.h)
GAP = .012 * UNIT + .2
N = 8
# LogScale: from a second to a day, half of it either side of the middle.
LOG_HALF, DAY = .56, 86400


def cover(x, y, r, thick):
    """How much of the pixel is in the ring and not in one of its gaps."""
    n = 0
    for j in range(N):
        for i in range(N):
            dx, dy = x - CX + (i + .5) / N, y - CY + (j + .5) / N
            d = math.hypot(dx, dy)
            if abs(d - r) > thick / 2:
                continue
            a = math.degrees(math.atan2(dx, -dy)) % 30
            if d * math.radians(min(a, 30 - a)) > GAP / 2:
                n += 1
    return n * 15 / (N * N)


out = ["/* Written by tools/gen_rings.py: do not edit. */",
       "#define CHART_UNIT %d" % UNIT, "#define CHART_C %d" % CX,
       "static const u32 RING_PIXELS[] = {"]
sectors, rounds = [], []
total = 0
for name, r, thick in RINGS:
    r, thick, px = r * UNIT, thick * UNIT, []
    for y in range(H):
        for x in range(W):
            dx, dy = x + .5 - CX, y + .5 - CY
            if abs(math.hypot(dx, dy) - r) > thick / 2 + 1:
                continue
            c = round(cover(x, y, r, thick))
            if c:
                px.append((int(math.atan2(dx, -dy) % (2 * math.pi) / (2 * math.pi) * 4096) & 4095, y * W + x, c))
    px.sort()
    out.append("    /* the %s' */" % name)
    line = "    "
    for a, at, c in px:
        word = "0x%X," % (at | a << 16 | c << 28)
        if len(line) + len(word) > 118:
            out.append(line)
            line = "    "
        line += word
    out.append(line)
    k = 0
    for s in range(64):
        while k < len(px) and px[k][0] < s * 64:
            k += 1
        sectors.append(total + k)
    total += len(px)
    sectors.append(total)
    rounds.append(round(2 * math.pi * r))
out.append("};")
out.append("/* Where each ring's starts at every sixty-fourth of a turn, and where it ends. */")
out.append("static const u16 RING_AT[3][65] = {")
for k in range(3):
    out.append("    {" + ",".join(map(str, sectors[65 * k:65 * k + 65])) + "},")
out.append("};")
out.append("/* How many pixels round each is; and how far out, Q8. */")
out.append("static const u16 RING_ROUND[3] = {" + ", ".join(map(str, rounds)) + "};")
out.append("static const u16 RING_OUT[3] = {" + ", ".join(str(round(r * UNIT * 256)) for _, r, _ in RINGS) + "};")

# The bar.
long_ = 2 * LOG_HALF * UNIT
along = lambda s: math.log(s) / math.log(DAY) * long_
out.append("/* The bar is so long, Q8; and a length on it, by its logarithm in base two: of a second, */")
out.append("#define BAR_LONG %d" % round(long_ * 256))
out.append("/* of the thirty-seconds of an octave, Q12, and what an octave takes of the bar, Q8. */")
out.append("static const u16 LOG2[33] = {" + ",".join(str(round(math.log2(1 + i / 32) * 4096)) for i in range(33)) + "};")
out.append("#define BAR_FIRST %d" % round(math.log2(1000) * 4096))
out.append("#define BAR_OCTAVE %d" % round(long_ * 256 / math.log2(DAY)))
marks = []
for unit in (1, 60, 3600):
    marks += [unit * n for n in (2, 3, 4, 5, 20, 30, 40, 50)]
named = [(1, "1s"), (10, "10s"), (60, "1m"), (600, "10m"), (3600, "1h"), (36000, "10h")]
marks = sorted(m for m in marks if m < DAY)
out.append("/* The ruler's: the lengths it only marks, and those it names too. */")
out.append("static const u16 BAR_NOTCHES[] = {" + ",".join(str(round(along(m) * 256)) for m in marks) + "};")
out.append("static const struct { u16 x; char name[4]; } BAR_NAMES[] = {" +
           ", ".join('{%d, "%s"}' % (round(along(m) * 256), n) for m, n in named) + "};")
open(sys.argv[1], "w").write("\n".join(out) + "\n")
print(total, "pixels")
