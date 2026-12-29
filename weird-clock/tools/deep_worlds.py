#!/usr/bin/env python3
"""The worlds of deep time, on one sheet: res/drawable-nodpi/deep_worlds.webp.

    python3 -I tools/deep_worlds.py <folder of what is fetched> <the app's June map> <out.webp>

Seventeen maps, one under another, each the whole of a sphere, 256 by 128,
north up and the middle of it the meridian of nought (see DeepGlobe.kt for
which is which). In the folder, and none of it kept in the repository:

  ilc.fits         the first light as WMAP measured it, nine years of it, the
                   foreground taken out: NASA / WMAP Science Team, public domain
                   lambda.gsfc.nasa.gov/data/map/dr5/dfp/ilc/wmap_ilc_9yr_v5.fits
  c_540.json       today's coastlines carried back to where their pieces were
  c_66.json        540 and 66 million years ago: Merdith and others, 2021,
                   "Extending full-plate tectonic models into deep time", by the
                   GPlates Web Service, CC BY 4.0
                   gws.gplates.org/reconstruct/coastlines/?time=540&model=MERDITH2021
  mars.png         Viking's, in colour, and MESSENGER's: NASA / JPL / USGS and
  mercury.png      NASA / JHUAPL / Carnegie, public domain, by Mars Trek's and
                   Mercury Trek's tiles, 512 by 256
  moon.jpg         LRO's: NASA / GSFC / ASU, public domain, the CGI Moon Kit
  jupiter.jpg      Cassini's: NASA / JPL / Space Science Institute, PIA07782

The Earth before anybody can say where its land was, molten, or dry, is made
up here, and so are the skins of a giant star, Saturn and Uranus.
"""
import json
import sys

import numpy as np
from PIL import Image, ImageDraw

W, H = 256, 128
lon = np.radians((np.arange(W) + 0.5) * 360 / W - 180)
lat = np.radians(90 - (np.arange(H) + 0.5) * 180 / H)
LON, LAT = np.meshgrid(lon, lat)
BALL = np.stack([np.cos(LAT) * np.cos(LON), np.cos(LAT) * np.sin(LON), np.sin(LAT)], -1)


def noise(seed, scale, octaves=4, fall=0.5, warp=0.0):
    """Smooth and the same all round a sphere, from nought to one."""
    dice = np.random.default_rng(seed)
    total, most = np.zeros((H, W)), 0.0
    p = BALL * scale
    if warp:
        p = p + warp * np.stack([noise(seed + 100 + k, scale * 1.3, 2) * 2 - 1 for k in range(3)], -1)
    for o in range(octaves):
        grid = dice.random((32, 32, 32))
        q = p * 2 ** o + 7.3 * (o + 1)
        i = np.floor(q).astype(int)
        f = q - i
        f = f * f * (3 - 2 * f)
        value = np.zeros((H, W))
        for dx in (0, 1):
            for dy in (0, 1):
                for dz in (0, 1):
                    w = np.where(dx, f[..., 0], 1 - f[..., 0]) * np.where(dy, f[..., 1], 1 - f[..., 1]) * np.where(dz, f[..., 2], 1 - f[..., 2])
                    value += w * grid[(i[..., 0] + dx) % 32, (i[..., 1] + dy) % 32, (i[..., 2] + dz) % 32]
        total += value * fall ** o
        most += fall ** o
    total /= most
    return (total - total.min()) / (total.max() - total.min())


def step(x, a, b):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def rgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float)


def mix(a, b, t):
    a = rgb(a) if isinstance(a, int) else a
    b = rgb(b) if isinstance(b, int) else b
    return a + (b - a) * np.asarray(t)[..., None]


def soft(mask, by):
    """Spread by so many texels, round the seam as well."""
    wide = np.concatenate([mask, mask, mask], 1)
    reach = int(4 * by) + 1
    bell = np.exp(-0.5 * (np.arange(-reach, reach + 1) / by) ** 2)
    bell /= bell.sum()
    tall = np.pad(np.clip(wide, 0, 1), ((reach, reach), (0, 0)), 'edge')
    out = np.apply_along_axis(lambda c: np.convolve(c, bell, 'valid'), 0, tall)
    return np.apply_along_axis(lambda c: np.convolve(c, bell, 'same'), 1, out)[:, W:2 * W]


# ------------------------------------------------------------ the first light

def first_light(path):
    raw = open(path, 'rb').read()
    at, heads = 0, []
    while len(heads) < 2:
        head = {}
        while True:
            block = raw[at:at + 2880]
            at += 2880
            cards = [block[k:k + 80].decode('latin1') for k in range(0, 2880, 80)]
            for c in cards:
                if c[8:10] == '= ':
                    head[c[:8].strip()] = c[10:].split('/')[0].strip().strip("'").strip()
            if any(c.startswith('END ') for c in cards):
                break
        heads.append(head)
    table = heads[1]
    side, wide, rows = int(table['NSIDE']), int(table['NAXIS1']), int(table['NAXIS2'])
    count = int(''.join(ch for ch in table['TFORM1'] if ch.isdigit()) or 1)
    cells = np.frombuffer(raw, np.uint8, wide * rows, at).reshape(rows, wide)
    map_ = np.ascontiguousarray(cells[:, :4 * count]).view('>f4').reshape(-1).astype(float)
    assert table['ORDERING'].startswith('NEST'), table['ORDERING']
    # As the sky is, seen from inside, in the galaxy's own coordinates.
    def nested(z, phi):
        tt = (phi % (2 * np.pi)) * 2 / np.pi
        za = np.abs(z)
        jp = np.floor(side * (0.5 + tt - z * 0.75)).astype(int)
        jm = np.floor(side * (0.5 + tt + z * 0.75)).astype(int)
        ifp, ifm = jp // side, jm // side
        face = np.where(ifp == ifm, (ifp % 4) + 4, np.where(ifp < ifm, ifp % 4, (ifm % 4) + 8))
        ix, iy = jm % side, side - jp % side - 1
        nt = np.minimum(np.floor(tt), 3).astype(int)
        tp = tt - nt
        tmp = side * np.sqrt(3 * (1 - za))
        cp = np.minimum(np.floor(tp * tmp), side - 1).astype(int)
        cm = np.minimum(np.floor((1 - tp) * tmp), side - 1).astype(int)
        cap = za > 2 / 3
        face = np.where(cap, np.where(z >= 0, nt, nt + 8), face)
        ix = np.where(cap, np.where(z >= 0, side - cm - 1, cp), ix)
        iy = np.where(cap, np.where(z >= 0, side - cp - 1, cm), iy)
        out = np.zeros_like(ix)
        for b in range(12):
            out |= ((ix >> b) & 1) << (2 * b) | ((iy >> b) & 1) << (2 * b + 1)
        return face * side * side + out
    # Turned, for the middle of the map to be by the cold spot of Eridanus
    # and the poles of it, where a map is all creases, off the dial.
    l0, b0 = np.radians(207.8 - 14), np.radians(-56.3 + 9)
    ahead = np.array([np.cos(b0) * np.cos(l0), np.cos(b0) * np.sin(l0), np.sin(b0)])
    east = np.array([-np.sin(l0), np.cos(l0), 0.0])
    north = np.cross(ahead, east)
    t, n = np.zeros((H, W)), 6
    for a in range(n):
        for b in range(n):
            y = np.radians(90 - (np.arange(H) + (a + 0.5) / n) * 180 / H)
            x = np.radians((np.arange(W) + (b + 0.5) / n) * 360 / W - 180)
            X, Y = np.meshgrid(x, y)
            p = (np.cos(Y) * np.cos(X))[..., None] * ahead + (np.cos(Y) * np.sin(X))[..., None] * east + np.sin(Y)[..., None] * north
            t += map_[nested(p[..., 2], np.arctan2(p[..., 1], p[..., 0]))]
    t /= n * n
    # As sharp as the eye can follow on a dial, and not a texel sharper.
    t = (t - np.median(t)) / np.std(t)
    t = soft(np.clip(t / 12 + 0.5, 0, 1), 1.0) * 12 - 6
    t = (t - np.median(t)) / np.std(t)
    # A lamp's colours, and many thousands of times as much of a difference as there is.
    warm = mix(mix(0xC65A1E, 0xFFAA5C, step(t, -2.6, 0.1)), 0xFFEBC8, step(t, 0.0, 2.6))
    return warm


# --------------------------------------------------------------- the Earth

def land_of(path):
    big = Image.new('L', (W * 8, H * 8))
    pen = ImageDraw.Draw(big)
    spot = lambda x, y: ((x + 180) / 360 * W * 8, (90 - y) / 180 * H * 8)
    for f in json.load(open(path))['features']:
        g = f['geometry']
        for poly in ([g['coordinates']] if g['type'] == 'Polygon' else g['coordinates']):
            ring = [tuple(p[:2]) for p in poly[0]]
            whole, turn = [], 0
            for k, (x, y) in enumerate(ring):
                if k and x - ring[k - 1][0] > 180: turn -= 360
                if k and x - ring[k - 1][0] < -180: turn += 360
                whole.append((x + turn, y))
            for shift in (-360, 0, 360):
                pts = [spot(x + shift, y) for x, y in whole]
                if max(p[0] for p in pts) > 0 and min(p[0] for p in pts) < W * 8 and len(pts) > 2:
                    pen.polygon(pts, fill=255)
    return np.asarray(big.resize((W, H), Image.BOX), float) / 255


def ground(land, dry, green, rough, sea=0x1D4C8C, shelf=0x3E86B8):
    """Seas shallower and lighter by the shore, and on land what grows, where it rains."""
    c = mix(sea, shelf, np.clip(soft(land, 2.2) * 1.9, 0, 1))
    c = c * (0.92 + 0.12 * rough)[..., None]
    earth = mix(green, dry, np.clip(1.6 * noise(5, 3.0) - 0.45, 0, 1) if isinstance(dry, int) else 0)
    earth = earth * (0.78 + 0.38 * rough)[..., None]
    return c * (1 - land[..., None]) + earth * land[..., None]


def main(folder, june, out):
    rough = noise(1, 9.0, 4, 0.6)
    fine = noise(2, 16.0, 3, 0.6)
    d = folder.rstrip('/') + '/'
    sheets = [first_light(d + 'ilc.fits')]

    # Before anybody can say: a few pieces of land, dark and bare, in a sea with iron in it.
    old = step(noise(31, 2.3, 5, 0.52, warp=0.5), 0.63, 0.66)
    sea = mix(0x24586B, 0x3F8C8C, np.clip(soft(old, 2.4) * 1.9, 0, 1))
    bare = mix(0x5E5148, 0x8C6B4F, rough)
    sheets.append(sea * (1 - old[..., None]) + bare * old[..., None])
    # And with the first of life by its shores.
    shore = np.clip(soft(old, 1.6) * 2.4, 0, 1) * step(fine, 0.38, 0.62)
    alive = mix(sea, 0x7FC86A, 0.9 * shore)
    sheets.append(alive * (1 - old[..., None]) + mix(bare, 0x6E7A4A, 0.25 * shore) * old[..., None])

    # The first animals': rock and sand, and nothing growing on it.
    first = land_of(d + 'c_540.json')
    sheets.append(ground(first, 0xB08A5E, rgb(0x94694A) * np.ones((H, W, 3)), rough, 0x1C4F8E, 0x46A0BE))

    # The last dinosaurs': forest to the poles, drier either side of the middle, and no ice.
    last = land_of(d + 'c_66.json')
    away = np.degrees(np.abs(LAT))
    arid = np.clip(step(away, 12, 22) * (1 - step(away, 32, 44)) * (0.35 + 0.9 * noise(8, 3.2)), 0, 1)
    forest = mix(0x2F6B35, 0x4F8A45, noise(9, 6.0)) * (0.8 + 0.35 * rough)[..., None]
    grown = mix(forest, 0xB79A62, arid * 0.85)
    water = mix(0x1D4C8C, 0x3E86B8, np.clip(soft(last, 2.2) * 1.9, 0, 1))
    sheets.append(water * (1 - last[..., None]) + grown * last[..., None])

    # Today's, off the clock's own map, a little lighter: it is a small globe.
    now = np.asarray(Image.open(june).convert('RGB').resize((W, H), Image.LANCZOS), float)
    dark = now.sum(-1) < 95
    now = np.clip(now * 1.28 + 8, 0, 255)
    now = np.where(dark[..., None], mix(now, 0x1D4C8C, np.full((H, W), 0.75)), now)
    sheets.append(now)

    # The last ice age, short of its worst: over the north of America, and of Europe.
    x, y = np.degrees(LON), np.degrees(LAT)
    ragged = 7 * (rough - 0.5)
    america = step(-np.hypot((x + 84) / 31, (y - 66 + ragged) / 15.5), -1.06, -0.94)
    europe = step(-np.hypot((x - 20) / 15, (y - 66 + ragged) / 7.5), -1.08, -0.92)
    north = step(y + ragged, 76, 80)
    south = step(-y + ragged, 62, 66)
    ice = np.clip(america + europe + north + south, 0, 1)
    sheets.append(mix(now, mix(0xDCE8F2, 0xFFFFFF, rough), ice * 0.96))

    # A thousand million years on: one land, parched, and then no sea.
    one = step(noise(57, 1.35, 6, 0.55, warp=0.4), 0.55, 0.575)
    sand = mix(0xA8794A, 0xD0A56C, rough)
    left = mix(0x1F5590, 0x3E8FBE, np.clip(soft(one, 2.2) * 1.9, 0, 1))
    sheets.append(left * (1 - one[..., None]) + sand * one[..., None])
    salt = mix(0xE6DAC2, 0xB48A5E, step(noise(58, 5.0, 5, 0.6), 0.35, 0.72))
    sheets.append(salt * (1 - one[..., None]) + sand * 0.86 * one[..., None])

    # Melted: a crust that floats on it, and where it parts.
    cells = np.abs(noise(71, 5.0, 4, 0.55, warp=0.6) - 0.5)
    seams = 1 - step(cells, 0.0, 0.085)
    pools = step(noise(72, 3.0, 4), 0.55, 0.74)
    hot = np.clip(seams + pools, 0, 1)
    crust = mix(0x2A1310, 0x5A2417, rough)
    sheets.append(mix(mix(crust, 0xD8481A, np.clip(hot * 1.5, 0, 1)), 0xFFC65A, np.clip(hot * 1.7 - 0.8, 0, 1)))

    def fetched(name, gain, lift):
        # Its pole's own last row is not to be trusted at this size.
        p = np.asarray(Image.open(d + name).convert('RGB').resize((W, H), Image.LANCZOS), float)
        return np.clip(p * gain + lift, 0, 255)
    mars = fetched('mars.png', 1.45, 6)
    mars[-3:] = mars[-4]
    # The wide basin is white with frost in the picture it comes from; as a rule it is sand.
    x0, y0 = np.degrees(LON), np.degrees(LAT)
    basin = 1 - step(np.hypot((x0 - 70) / 24, (y0 + 43) / 16) + 0.35 * (rough - 0.5), 0.62, 1.05)
    mars = mars * np.array([1.12, 0.93, 0.76])
    mars = mix(mars, mix(0xC98F62, 0xE8BE90, rough), basin * 0.92)
    sheets.append(mars)
    mercury = fetched('mercury.png', 1.5, 8) * np.array([1.0, 0.95, 0.88])
    mercury[:3], mercury[-3:] = mercury[3], mercury[-4]
    sheets.append(np.clip(mercury, 0, 255))
    sheets.append(fetched('moon.jpg', 1.12, 6))

    # A giant's skin: a few cells of it, each as wide as many suns.
    cell = noise(91, 3.4, 4, 0.5, warp=0.8)
    sheets.append(mix(mix(0xC22A0C, 0xF26A22, step(cell, 0.2, 0.55)), 0xFFC163, step(cell, 0.52, 0.86)))

    # Saturn's belts, and Uranus, which has next to none.
    s = np.sin(LAT)
    dice = np.random.default_rng(12)
    lane = np.interp(s, np.linspace(-1, 1, 23), dice.random(23))
    thin = np.interp(s, np.linspace(-1, 1, 61), dice.random(61))
    belts = 0.12 + 0.6 * lane + 0.25 * thin + 0.06 * (rough - 0.5)
    sheets.append(mix(0xB08D58, 0xF1DDA6, np.clip(belts, 0, 1)))
    sheets.append(mix(0x86C9D0, 0xC3EEF0, np.clip(0.5 + 0.5 * s + 0.05 * (rough - 0.5), 0, 1)))

    jupiter = fetched('jupiter.jpg', 1.12, 4)
    sheets.append(jupiter)

    whole = np.concatenate([np.clip(p, 0, 255) for p in sheets], 0).astype('uint8')
    assert whole.shape == (H * 17, W, 3), whole.shape
    Image.fromarray(whole).save(out, 'WEBP', quality=86, method=6)
    print(out, whole.shape)


if __name__ == '__main__':
    main(*sys.argv[1:4])
