#!/usr/bin/env python3
"""The typefaces and the icons, rasterised once for a 240-pixel screen.

    python3 tools/gen_fonts.py src/fonttab.h assets/fonts.bin

The phone draws Weird Clock in Roboto, at a density where a letter is
thirty pixels tall. Here it is seven. What makes it read at seven is not
the drawing of the letters but where they are put: so each small face is
kept four times, moved right by nought, a quarter, a half and three
quarters of a pixel, and the text is set to the quarter pixel, with
Roboto's own widths, instead of being rounded letter by letter. Across,
nothing is snapped; up and down FreeType's light hinting puts the baseline,
the x-height and the capitals on whole rows, which is what keeps it crisp.

Four bits of coverage a pixel, in assets/fonts.bin; the header has where
each glyph is and how wide. The icons are the app's own drawables
(assets/icons, Android's vector XML, as they are in the app's res/), with a
few drawn here in the same hand: a 1.8 line in a box of 24. They are glyphs
of a face of their own, so that whatever draws a letter draws an icon.

Not run by the build: both files are kept in git. Needs freetype-py, numpy,
Pillow, rsvg-convert, and Debian's fonts-roboto-unhinted (Apache-2.0) and
fonts-noto-core (OFL 1.1).
"""
import io
import math
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

import freetype
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ICONS = os.path.join(HERE, "..", "assets", "icons")
ROBOTO = "/usr/share/fonts/truetype/roboto/unhinted/RobotoTTF/Roboto-%s.ttf"
SERIF = "/usr/share/fonts/truetype/noto/NotoSerif-%s.ttf"

ASCII = "".join(chr(c) for c in range(32, 127))
SPANISH = "ÁÉÍÓÚÜÑáãéíóúüñ¿¡ºª°·–—…‹›×−′″"
OTHERS = "Åçöø"                           # that the places' names have as well
ALL = ASCII + SPANISH + OTHERS
DIGITS = "0123456789"

# name, file, size in pixels, phases, characters
FACES = [
    # Capitals six pixels tall: the days of the week, the hints.
    ("F_TINY", ROBOTO % "Medium", 8.44, 4, ALL),
    # Seven: what is said about something, in grey.
    ("F_SMALL", ROBOTO % "Regular", 9.85, 4, ALL),
    # Eight, and an x-height of six: what things are called.
    ("F_TEXT", ROBOTO % "Medium", 11.25, 4, ALL),
    # Nine: the title of a screen.
    ("F_BOLD", ROBOTO % "Bold", 12.66, 4, ALL),
    # Eleven, and light: what somebody wrote, to be read from a chair.
    ("F_NOTE", ROBOTO % "Regular", 15.2, 4, ALL),
    # The dial's: numerals of 0.16 of a radius of 74 pixels, as Android.
    ("F_NUM", ROBOTO % "Regular", 12.0, 4, DIGITS + "IVX"),
    # Times one reads from across the table, and which half of the day the
    # largest are in; and the sums of an alarm that has to be earned.
    ("F_MID", ROBOTO % "Regular", 21.1, 4, DIGITS + ":-.,'\"hmsap +×√=x?"),
    # And between the two, the days of a calendar that is nothing else.
    ("F_DAY", ROBOTO % "Regular", 18.0, 4, DIGITS),
    ("F_BIG", ROBOTO % "Regular", 45.0, 1, DIGITS + ":- "),
    # The time beside a face that has moved aside: as wide as there is room.
    ("F_LIGHT", ROBOTO % "Light", 29.5, 4, DIGITS + ":"),
    # What is cut in stone, upright: the sundial's hours.
    ("F_CUT", SERIF % "Bold", 8.0, 4, "ABCDEFGHIJKLMNOPQRSTUVWXYZ "),
    # And over its calendar.
    ("F_CUT_L", SERIF % "Bold", 11.0, 4, "ABCDEFGHIJKLMNOPQRSTUVWXYZ "),
]

# ---- the icons -------------------------------------------------------------

STROKE = 'fill="none" stroke="#fff" stroke-width="%s" stroke-linecap="round" stroke-linejoin="round"'


def drawable(name):
    """The app's vector XML as the inside of an SVG: the same paths."""
    ns = "{http://schemas.android.com/apk/res/android}"
    root = ET.parse(os.path.join(ICONS, name + ".xml")).getroot()
    out = []
    for p in root.iter("path"):
        d = p.get(ns + "pathData")
        if p.get(ns + "fillColor"):
            out.append('<path d="%s" fill="#fff"/>' % d)
        else:
            out.append('<path d="%s" fill="none" stroke="#fff" stroke-width="%s" stroke-linecap="%s" stroke-linejoin="%s"/>'
                       % (d, p.get(ns + "strokeWidth"), p.get(ns + "strokeLineCap", "butt"),
                          p.get(ns + "strokeLineJoin", "miter")))
    return "".join(out)


def line(d, w=1.8):
    return '<path d="%s" %s/>' % (d, STROKE % w)


def fill(d):
    return '<path d="%s" fill="#fff"/>' % d


def bell():
    # DigitalClockView.drawBell, in a box of 24: the dome on its rim, and
    # the clapper under it.
    r, cx, cy = 13.2, 12, 11.4
    p = lambda x, y: "%.2f,%.2f" % (cx + r * x, cy + r * y)
    d = ("M" + p(-.72, .42) + "Q" + p(-.60, .30) + " " + p(-.56, -.10) + "Q" + p(-.50, -.86) + " " + p(0, -.86) +
         "Q" + p(.50, -.86) + " " + p(.56, -.10) + "Q" + p(.60, .30) + " " + p(.72, .42) + "Z")
    return fill(d) + '<circle cx="%.2f" cy="%.2f" r="%.2f" fill="#fff"/>' % (cx, cy + r * .62, r * .20)


def orrery():
    # The orrery has no icon on the phone, where it is behind the moon: a
    # sun, two orbits and what goes round them.
    return ('<circle cx="12" cy="12" r="2.6" fill="#fff"/>'
            '<circle cx="12" cy="12" r="5.9" fill="none" stroke="#fff" stroke-width="1.2"/>'
            '<circle cx="12" cy="12" r="10" fill="none" stroke="#fff" stroke-width="1.2"/>'
            '<circle cx="16.2" cy="7.9" r="1.9" fill="#fff"/><circle cx="3.6" cy="17.4" r="2.4" fill="#fff"/>')


# The bell of an alarm that rings, big, in the parts it is coloured by: the
# clapper apart, because it swings on its own.
BIG_BELL = 44
BELL = [
    ("BELL_BODY", '<circle cx="12" cy="2.9" r="1.7" fill="#fff"/>' + fill(
        "M3.4,17.8C5.7,15.8 5.9,13.6 5.9,10.4C5.9,6.2 8.4,3.6 12,3.6C15.6,3.6 18.1,6.2 18.1,10.4"
        "C18.1,13.6 18.3,15.8 20.6,17.8Z")),
    ("BELL_BAND", '<rect x="2.3" y="16.9" width="19.4" height="2.9" rx="1.45" fill="#fff"/>'),
    ("BELL_GLOW", line("M8.3,13.2C8.0,9.4 8.7,7.1 10.7,6.0", 1.15)),
    ("BELL_CLAPPER", '<circle cx="12" cy="20.5" r="2.2" fill="#fff"/>'),
]


# The chronographs' signs, as VolumeKeysHint draws them.
PLAYPAUSE = fill("M2.5,5.2L12.4,12L2.5,18.8Z") + fill("M14.4,5.2h3v13.6h-3Z") + fill("M19.6,5.2h3v13.6h-3Z")
PLAY = fill("M6.4,4L20.4,12L6.4,20Z")
PAUSE = fill("M6,4.4h4.2v15.2h-4.2Z") + fill("M13.8,4.4h4.2v15.2h-4.2Z")
# What was put away, back again (FlatGlyph.RESTORE).
RESTORE = line("M10.2,18.4H15.2A5.1,5.1 0 0,0 15.2,8.2H8.4", 2.2) + fill("M3.4,8.2L9.6,3.4V13Z")
FLAG = line("M6,3.4V20.6", 2) + fill("M6,3.4L19.6,7.4L6,11.6Z")
RESET = (line("M16.4,5.1A8.2,8.2 0 1,1 7.6,5.1", 2.2) + fill("M17.6,0.9L19.8,7.6L12.8,6.9Z"))
BACKSPACE = line("M8.6,5.4H20.4V18.6H8.6L3,12Z") + line("M11.4,9.4L16.6,14.6M16.6,9.4L11.4,14.6")
SHIFT = line("M12,4L4.6,12.4H9V19.6H15V12.4H19.4Z")
NOTE = (line("M5,3.6H14.6L19.4,8.4V20.4H5Z") + line("M14.2,3.8V8.8H19.2", 1.5) + line("M8.4,12.4H16M8.4,16.2H13.6", 1.6))
PENCIL = line("M4.4,19.6L5.6,14.8L15.8,4.6L19.4,8.2L9.2,18.4Z") + line("M13.4,7L17,10.6", 1.5)
TRASH = line("M5,7H19M9.4,7V4.4H14.6V7M7,7L7.8,20H16.2L17,7M10.4,10.6V16.6M13.6,10.6V16.6", 1.6)

# name, svg inside of a 24 box, sizes in pixels it is wanted at
SMALL_, DOCK_, BIG_ = 11, 14, 17
DRAWN = [
    ("CALENDAR", drawable("ic_calendar_card")),
    ("CLOCK", drawable("ic_clock_face")),
    ("ALARM", drawable("ic_alarm_clock")),
    ("HOURGLASS", drawable("ic_hourglass")),
    ("STOPWATCH", drawable("ic_stopwatch")),
    ("TIMER", drawable("ic_timer")),
    ("SETTINGS", drawable("ic_settings")),
    ("DIGITAL", drawable("ic_face_digital")),
    ("SUNDIAL", drawable("ic_face_sundial")),
    ("GLOBE", drawable("ic_face_globe")),
    ("ORRERY", orrery()),
    ("SNOOZE", drawable("ic_snooze")),
    ("BELL", bell()),
    ("PLAYPAUSE", PLAYPAUSE),
    ("FLAG", FLAG),
    ("RESET", RESET),
    ("LEFT", line("M14.6,5.4L8.4,12L14.6,18.6", 2.2)),
    ("RIGHT", line("M9.4,5.4L15.6,12L9.4,18.6", 2.2)),
    ("PLUS", line("M12,5V19M5,12H19", 2.4)),
    ("CHECK", line("M4.8,12.6L10,17.8L19.4,7", 2.4)),
    ("TRASH", TRASH),
    ("BACKSPACE", BACKSPACE),
    ("SHIFT", SHIFT),
    # What an alarm does, at a glance: before noon or after, a day that
    # breaks before it, a sum to be done.
    ("SUN", drawable("ic_sun")),
    ("MOON", drawable("ic_moon")),
    ("SUNRISE", drawable("ic_sunrise")),
    ("SIGMA", drawable("ic_sigma")),
    ("NOTE", NOTE),
    ("PENCIL", PENCIL),
    ("PLAY", PLAY),
    ("PAUSE", PAUSE),
    ("RESTORE", RESTORE),
]


def rasterise(svg, size):
    doc = ('<svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 24 24">%s</svg>'
           % (size, size, svg))
    png = subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(size)], input=doc.encode(),
                         stdout=subprocess.PIPE, check=True).stdout
    return np.asarray(Image.open(io.BytesIO(png)).convert("RGBA"))[:, :, 3] / 255.0


# ---- the console's keys -----------------------------------------------------
# Drawn as the ink with the letter cut out of it, so that one colour does: a
# disc for A and B, a tab for L and R, a pill for START and SELECT, and the
# cross with the arms that count lit and the others faint.

def letters(text, face, size):
    f = freetype.Face(face)
    f.set_char_size(int(round(size * 64)))
    big = np.zeros((40, 200))
    x = 40.0
    for ch in text:
        xi = int(x)
        f.set_transform(freetype.Matrix(0x10000, 0, 0, 0x10000), freetype.Vector(int((x - xi) * 64), 0))
        f.load_char(ch, freetype.FT_LOAD_TARGET_LIGHT | freetype.FT_LOAD_RENDER)
        g, b = f.glyph, f.glyph.bitmap
        a = np.array(b.buffer, dtype=float).reshape(b.rows, b.pitch)[:, :b.width] / 255 if b.rows else np.zeros((0, 0))
        y0, x0 = 20 - g.bitmap_top, xi + g.bitmap_left
        big[y0:y0 + b.rows, x0:x0 + b.width] = np.maximum(big[y0:y0 + b.rows, x0:x0 + b.width], a)
        x += g.linearHoriAdvance / 65536
    ys, xs = np.where(big > 0.08)
    return big[ys.min():ys.max() + 1, xs.min():xs.max() + 1]


def rounded(w, h, r, over=8):
    """Coverage of a rounded box of w by h, corners of radius r."""
    y, x = np.mgrid[0:h * over, 0:w * over]
    x = (x + .5) / over
    y = (y + .5) / over
    dx = np.maximum(np.maximum(r - x, x - (w - r)), 0)
    dy = np.maximum(np.maximum(r - y, y - (h - r)), 0)
    inside = (dx * dx + dy * dy <= r * r).astype(float)
    return inside.reshape(h, over, w, over).mean(axis=(1, 3))


def key(text, w, h, r, size=8.44):
    box = rounded(w, h, r)
    t = letters(text, ROBOTO % "Bold", size)
    y0 = (h - t.shape[0]) // 2
    x0 = (w - t.shape[1] + 1) // 2
    box[y0:y0 + t.shape[0], x0:x0 + t.shape[1]] *= 1 - t
    return box


def cross(up, down, left, right):
    """The control pad, eleven across: arms four wide."""
    n, over = 11, 8
    y, x = np.mgrid[0:n * over, 0:n * over]
    x = (x + .5) / over - n / 2
    y = (y + .5) / over - n / 2
    arm, reach = 1.85, 5.4
    out = np.zeros((n * over, n * over))
    faint = 0.34
    out[(abs(x) <= arm) & (y <= 0) & (y >= -reach)] = 1 if up else faint
    out[(abs(x) <= arm) & (y >= 0) & (y <= reach)] = 1 if down else faint
    out[(abs(y) <= arm) & (x < -arm) & (x >= -reach)] = 1 if left else faint
    out[(abs(y) <= arm) & (x > arm) & (x <= reach)] = 1 if right else faint
    mid = (abs(x) <= arm) & (abs(y) <= arm)
    out[mid] = faint if not (up and down) and not (left and right) else 1
    return out.reshape(n, over, n, over).mean(axis=(1, 3))


KEYS = [
    ("KEY_A", key("A", 11, 11, 5.5)),
    ("KEY_B", key("B", 11, 11, 5.5)),
    ("KEY_L", key("L", 13, 10, 3.0)),
    ("KEY_R", key("R", 13, 10, 3.0)),
    ("KEY_START", key("START", 34, 11, 5.5)),
    ("KEY_SELECT", key("SELECT", 40, 11, 5.5)),
    ("KEY_CROSS", cross(1, 1, 1, 1)),
    ("KEY_UPDOWN", cross(1, 1, 0, 0)),
    ("KEY_SIDES", cross(0, 0, 1, 1)),
    ("KEY_RIGHT", cross(0, 0, 0, 1)),
]

# ---- the readout --------------------------------------------------------------
# The chronographs' seven bars (ClockView.drawSevenSegment): lines with round
# ends, a tenth of the height thick, the marks of the minutes and the seconds
# thinner and over the colon. Set as text: 01':23":45, 02°:15':00".

SEVEN = {"0": "abcdef", "1": "bc", "2": "abged", "3": "abgcd", "4": "fgbc", "5": "afgcd",
         "6": "afgecd", "7": "abc", "8": "abcdefg", "9": "abcdfg", "-": "g"}


def strokes_cover(lines, w, h, over=12):
    """Lines (x0, y0, x1, y1, width) with round ends, as coverage."""
    y, x = np.mgrid[0:h * over, 0:w * over]
    x = (x + .5) / over
    y = (y + .5) / over
    out = np.zeros(x.shape, dtype=bool)
    for x0, y0, x1, y1, width in lines:
        dx, dy = x1 - x0, y1 - y0
        n = dx * dx + dy * dy
        t = np.clip(((x - x0) * dx + (y - y0) * dy) / n, 0, 1) if n else 0
        out |= (x - x0 - t * dx) ** 2 + (y - y0 - t * dy) ** 2 <= (width / 2) ** 2
    return out.astype(float).reshape(h, over, w, over).mean(axis=(1, 3))


def readout_table(H, thick):
    """The face for digits H tall between their middles; phases of a quarter."""
    w, s = H * .55, thick
    gap, tight = w * .45, w * .45 * .45
    mark, colon, e = w * .34, w * .34, s * .8
    top = 3.0                                    # room over it for the marks
    bars = {"a": (e, 0, w - e, 0), "b": (w, e, w, H / 2 - e), "c": (w, H / 2 + e, w, H - e),
            "d": (e, H, w - e, H), "e": (0, H / 2 + e, 0, H - e), "f": (0, e, 0, H / 2 - e),
            "g": (e, H / 2, w - e, H / 2)}
    thin = max(s * .6, .9)
    slash = lambda at: (at + mark * .62, -H * .09, at + mark * .38, H * .11, thin)
    glyphs = {}
    for ch, on in SEVEN.items():
        glyphs[ch] = ([bars[b] + (s,) for b in on], w + gap)
    m = tight * .6 - gap
    glyphs["'"] = ([slash(m)], tight + mark - gap)
    glyphs['"'] = ([slash(m), slash(m + mark * .75)], tight + mark * 1.55 - gap)
    ring = [(m + mark * .5 + mark * .42 * math.cos(k * math.pi / 4), H * .01 + mark * .42 * math.sin(k * math.pi / 4))
            for k in range(9)]
    glyphs["°"] = ([a + b + (thin * .8,) for a, b in zip(ring, ring[1:])], tight + mark * 1.1 - gap)
    glyphs[":"] = ([(colon / 2, H * .3, colon / 2, H * .3, s * 1.15), (colon / 2, H * .7, colon / 2, H * .7, s * 1.15)],
                   colon + tight)
    glyphs[" "] = ([], w * .7 + gap)
    codes, rows, advs = sorted(ord(c) for c in glyphs), [], []
    box_w, box_h, left = int(w + gap) + 8, int(H + s + top) + 3, 6
    for c in codes:
        lines, adv = glyphs[chr(c)]
        for p in range(4):
            a = strokes_cover([(x0 + left + p / 4, y0 + top + s / 2, x1 + left + p / 4, y1 + top + s / 2, t)
                               for x0, y0, x1, y1, t in lines], box_w + left, box_h) if lines else np.zeros((0, 0))
            a, dx, dy = trim(a) if lines else (a, 0, 0)
            # The baseline is under the bottom bar.
            rows.append((pack(a), dx - left, int(round(top + H + s)) - dy, a.shape[1] if a.size else 0, a.shape[0]))
        advs.append(int(round(adv * 64)))
    return codes, rows, [a & 0xFFFF for a in advs], 4, int(round(H + s))


# ---- what is engraved ----------------------------------------------------------
# Letters that do not stand upright: turning them on the console, pixel by
# pixel, was most of a second for a nocturnal. The mottoes round the
# sundial's rim, the nocturnal's cardinal points and the cheat's stamp are
# whole pictures, each drawn from where it goes on its dial's middle; the
# numerals of the nocturnal's ring, which turns with the date, are their
# three letters at every orientation they can have.

DIAL_R = 73                      # src/sundial.h
MOTTOES = [
    "HORAS NON NVMERO NISI SERENAS", "VLTIMA LATET", "TEMPVS FVGIT",
    "SOL ME PROBAT VNVM", "VMBRA SVMVS", "SINE SOLE SILEO",
    "HORA FVGIT STAT IVS", "LENTE HORA CELERITER ANNI", "DVM SPECTAS FVGIO",
    "SERIVS EST QVAM COGITAS", "NVNC EST BIBENDVM", "VITA IN MOTV",
]
RING_TURNS = 64                  # over the half turn they can lean
RING_LETTERS = "IVX"


class Engraver:
    """A face at a size, whose letters go anywhere at any angle."""

    def __init__(self, path, size):
        self.f = freetype.Face(path)
        self.f.set_char_size(int(round(size * 64)))
        self.f.load_char("H", freetype.FT_LOAD_NO_HINTING)
        self.cap = self.f.glyph.metrics.horiBearingY / 64

    def wide(self, ch):
        self.f.set_transform(freetype.Matrix(0x10000, 0, 0, 0x10000), freetype.Vector(0, 0))
        self.f.load_char(ch, freetype.FT_LOAD_NO_HINTING)
        return self.f.glyph.linearHoriAdvance / 65536

    def put(self, to, ch, x, y, degrees):
        """The middle of a letter (of its width and of a capital's height)
        at (x, y) from the middle of to, y down, turned clockwise."""
        a = math.radians(degrees)
        co, si = math.cos(a), math.sin(a)
        mx, my = self.wide(ch) / 2, self.cap / 2
        q = lambda v: int(round(v * 65536))
        self.f.set_transform(freetype.Matrix(q(co), q(si), q(-si), q(co)),
                             freetype.Vector(int(round((x - co * mx - si * my) * 64)),
                                             int(round((-y + si * mx - co * my) * 64))))
        self.f.load_char(ch, freetype.FT_LOAD_NO_HINTING | freetype.FT_LOAD_RENDER)
        b = self.f.glyph.bitmap
        if not b.rows:
            return
        c = np.array(b.buffer, dtype=float).reshape(b.rows, b.pitch)[:, :b.width] / 255
        h = to.shape[0] // 2
        y0, x0 = h - self.f.glyph.bitmap_top, h + self.f.glyph.bitmap_left
        to[y0:y0 + b.rows, x0:x0 + b.width] = np.minimum(1, to[y0:y0 + b.rows, x0:x0 + b.width] + c)


def picture(draw):
    """What is drawn from the middle of a square, as a glyph: its box's left
    from the middle, and how far its top is over it."""
    big = np.zeros((256, 256))
    draw(big)
    a, dx, dy = trim(big)
    return pack(a), int(dx) - 128, 128 - int(dy), a.shape[1], a.shape[0]


def round_rim(text, r, size):
    e = Engraver(SERIF % "Bold", size)

    def draw(big):
        at = -sum(e.wide(c) for c in text) / 2
        for c in text:
            w = e.wide(c)
            t = (at + w / 2) / r
            e.put(big, c, r * math.sin(t), -r * math.cos(t), math.degrees(t))
            at += w
    return picture(draw)


def straight(text, path, size, x, y, degrees):
    e = Engraver(path, size)

    def draw(big):
        a, at = math.radians(degrees), -sum(e.wide(c) for c in text) / 2
        for c in text:
            w = e.wide(c)
            e.put(big, c, x + (at + w / 2) * math.cos(a), y + (at + w / 2) * math.sin(a), degrees)
            at += w
    return picture(draw)


def ring_letters(size):
    """I, V and X, by orientation from a quarter turn left to a quarter turn
    right, and by half pixels across and down."""
    e, rows = Engraver(SERIF % "Bold", size), []
    for c in RING_LETTERS:
        for k in range(RING_TURNS + 1):
            for p in range(4):
                rows.append(picture(lambda big: e.put(big, c, (p & 1) / 2, (p >> 1) / 2, -90 + 180 * k / RING_TURNS)))
    return rows, [int(round(e.wide(c) * 256)) for c in RING_LETTERS]


MOON, MOON_AGES = (700 / 256, 15.5, 4140 / 256), 64


def moons(r, cx, cy, steps):
    """The calendar's: the whole of it, and then what is lit of it at each of
    so many ages from new (render.c, draw_moon), round (cx, cy) in its cell."""
    n, fine = 40, 16
    g = (np.arange(n * fine) + .5) / fine
    x, y = np.meshgrid(g - cx, g - cy)
    w = np.sqrt(np.maximum(0, r * r - y * y))
    disc = x * x + y * y < r * r
    out = []
    for k in range(-1, steps):
        t = w * math.cos(2 * math.pi * k / steps)
        a = disc if k < 0 else disc & (x >= t) if 2 * k < steps else disc & (x <= -t)
        a, dx, dy = trim(a.reshape(n, fine, n, fine).mean(axis=(1, 3)))
        out.append((pack(a), dx, -dy, a.shape[1], a.shape[0]))
    return out


# ---- writing it down ---------------------------------------------------------

data = bytearray()


def pack(a):
    """Rows of four-bit coverage, the left pixel in the low half; a byte a
    pair, and each row whole bytes."""
    h, w = a.shape
    q = np.clip(np.round(a * 15), 0, 15).astype(int)
    off = len(data)
    for y in range(h):
        for x in range(0, w, 2):
            data.append(int(q[y, x]) | (int(q[y, x + 1]) << 4 if x + 1 < w else 0))
    return off


def trim(a):
    ys, xs = np.where(np.round(a * 15) > 0)
    if len(ys) == 0:
        return a[:0, :0], 0, 0
    return a[ys.min():ys.max() + 1, xs.min():xs.max() + 1], xs.min(), ys.min()


def face_table(name, path, size, phases, chars):
    f = freetype.Face(path)
    f.set_char_size(int(round(size * 64)))
    codes = sorted(set(ord(c) for c in chars))
    rows, advs = [], []
    for c in codes:
        assert f.get_char_index(c), "no glyph for %r in %s" % (chr(c), path)
        for p in range(phases):
            f.set_transform(freetype.Matrix(0x10000, 0, 0, 0x10000), freetype.Vector(64 * p // phases, 0))
            f.load_char(chr(c), freetype.FT_LOAD_TARGET_LIGHT | freetype.FT_LOAD_RENDER)
            g, b = f.glyph, f.glyph.bitmap
            a = (np.array(b.buffer, dtype=float).reshape(b.rows, b.pitch)[:, :b.width] / 255
                 if b.rows else np.zeros((0, 0)))
            a, dx, dy = trim(a)
            rows.append((pack(a), g.bitmap_left + dx, g.bitmap_top - dy, a.shape[1] if a.size else 0, a.shape[0]))
        advs.append(int(round(f.glyph.linearHoriAdvance / 65536 * 64)))
    f.set_transform(freetype.Matrix(0x10000, 0, 0, 0x10000), freetype.Vector(0, 0))
    f.load_char("H" if ord("H") in codes else "0", freetype.FT_LOAD_TARGET_LIGHT)
    cap = f.glyph.metrics.horiBearingY // 64
    return codes, rows, advs, phases, cap


def emit(out, name, codes, rows, advs, phases, cap):
    out.append("static const u16 %s_CODES[] = {%s};" % (name, ",".join(str(c) for c in codes)))
    out.append("static const u16 %s_ADV[] = {%s};" % (name, ",".join(str(a) for a in advs)))
    out.append("static const Glyph %s_GLYPHS[] = {" % name)
    line_ = ""
    for off, x, y, w, h in rows:
        s = "{%d,%d,%d,%d,%d}," % (off, x, y, w, h)
        if len(line_) + len(s) > 110:
            out.append(line_)
            line_ = ""
        line_ += s
    out.append(line_ + "};")
    out.append("const Font %s = {%s_CODES, %s_ADV, %s_GLYPHS, %d, %d, %d};"
               % (name, name, name, name, len(codes), phases, cap))


def main():
    out = ["/* Written by tools/gen_fonts.py: do not edit. The coverage is in",
           " * assets/fonts.bin. Roboto is Google's, under the Apache licence 2.0;",
           " * Noto Serif is Google's, under the SIL Open Font Licence 1.1. */"]
    for name, path, size, phases, chars in FACES:
        emit(out, name, *face_table(name, path, size, phases, chars))
    emit(out, "F_SEG", *readout_table(14.0, 1.5))
    emit(out, "F_SEG_S", *readout_table(9.0, 1.05))
    # Alone in the middle of the rings (charts.h).
    emit(out, "F_SEG_L", *readout_table(18.0, 1.9))
    # The icons: a face each for the sizes, the codes those of the enum in
    # text.h, in the same order; y counts from the top.
    for face, size in (("F_ICON", SMALL_), ("F_DOCK", DOCK_), ("F_ICON_BIG", BIG_)):
        rows, advs, codes = [], [], []
        for i, (n, svg) in enumerate(DRAWN):
            a, dx, dy = trim(rasterise(svg, size))
            rows.append((pack(a), dx, size - dy, a.shape[1], a.shape[0]))
            advs.append(size * 64)
            codes.append(33 + i)
        emit(out, face, codes, rows, advs, 1, size)
    rows, advs, codes = [], [], []
    for i, (n, svg) in enumerate(BELL):
        a, dx, dy = trim(rasterise(svg, BIG_BELL))
        rows.append((pack(a), dx, BIG_BELL - dy, a.shape[1], a.shape[0]))
        advs.append(BIG_BELL * 64)
        codes.append(33 + i)
    emit(out, "F_BELL", codes, rows, advs, 1, BIG_BELL)
    rows, advs, codes = [], [], []
    for i, (n, a) in enumerate(KEYS):
        rows.append((pack(a), 0, a.shape[0] + (11 - a.shape[0]) // 2, a.shape[1], a.shape[0]))
        advs.append(a.shape[1] * 64)
        codes.append(33 + i)
    emit(out, "F_KEYS", codes, rows, advs, 1, 11)
    # What is engraved: codes from 1.
    rows = [round_rim(m, DIAL_R + 5.4, 7.66) for m in MOTTOES]
    emit(out, "F_MOTTO", list(range(1, len(rows) + 1)), rows, [0] * len(rows), 1, 0)
    low = DIAL_R * .84 * .885
    rows = [straight("SEPTENTRIO", SERIF % "Bold", 6.72, 0, low, 0), straight("MERIDIES", SERIF % "Bold", 6.72, 0, low, 0),
            straight("¡TRAMPOSO!", ROBOTO % "Bold", 17.66, 0, 0, -18), straight("CHEATER!", ROBOTO % "Bold", 17.66, 0, 0, -18),
            straight("Weird Clock", ROBOTO % "Bold", 26, 0, 0, 0),
            straight("¡TRAMPOSO!", ROBOTO % "Bold", 11, 0, 0, -12), straight("CHEATER!", ROBOTO % "Bold", 12.5, 0, 0, -12)]
    emit(out, "F_ENGRAVED", list(range(1, len(rows) + 1)), rows, [0] * len(rows), 1, 0)
    rows = moons(*MOON, MOON_AGES)
    emit(out, "F_MOON", list(range(1, len(rows) + 1)), rows, [0] * len(rows), 1, 0)
    rows, wide = ring_letters(7.03)
    line_ = "static const Glyph RING_GLYPHS[%d][%d][4] = {" % (len(RING_LETTERS), RING_TURNS + 1)
    out.append(line_)
    for i in range(len(RING_LETTERS)):
        out.append("{")
        for k in range(RING_TURNS + 1):
            out.append("{" + ",".join("{%d,%d,%d,%d,%d}" % r for r in rows[(i * (RING_TURNS + 1) + k) * 4:][:4]) + "},")
        out.append("},")
    out.append("};")
    out.append("static const u16 RING_ADV[%d] = {%s};" % (len(wide), ",".join(map(str, wide))))
    names = ["ICON_%s = %d" % (n, 33 + i) for i, (n, _) in enumerate(DRAWN)]
    keys = ["%s = %d" % (n, 33 + i) for i, (n, _) in enumerate(KEYS)]
    bell_ = ["%s = %d" % (n, 33 + i) for i, (n, _) in enumerate(BELL)]
    with open(sys.argv[1], "w") as fh:
        fh.write("\n".join(out) + "\n")
    with open(os.path.join(os.path.dirname(sys.argv[1]), "icontab.h"), "w") as fh:
        fh.write("/* Written by tools/gen_fonts.py: do not edit. */\n#ifndef ICONTAB_H\n#define ICONTAB_H\n"
                 "enum { %s };\nenum { %s };\nenum { %s };\n"
                 "/* The mottoes are F_MOTTO's 1 to this, for a dial of this radius. */\n"
                 "#define MOTTOES %d\n#define MOTTO_R %d\n#define RING_TURNS %d\n"
                 "/* F_MOON's: the whole moon, and from there what is lit of it by its age. */\n"
                 "enum { MOON_WHOLE = 1, MOON_NEW, MOON_AGES = %d };\n"
                 "enum { ENGRAVED_NORTH = 1, ENGRAVED_SOUTH, ENGRAVED_CHEATER, ENGRAVED_CHEATER_EN, ENGRAVED_NAME,\n"
                 "       ENGRAVED_CHEATER_S, ENGRAVED_CHEATER_S_EN };\n#endif\n"
                 % (",\n       ".join(names), ",\n       ".join(keys), ",\n       ".join(bell_),
                    len(MOTTOES), DIAL_R, RING_TURNS, MOON_AGES))
    with open(sys.argv[2], "wb") as fh:
        fh.write(bytes(data))
    print("%d bytes of coverage" % len(data))


main()
