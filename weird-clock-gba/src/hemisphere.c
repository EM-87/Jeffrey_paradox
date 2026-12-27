/* hemisphere.c — the earth as the clock (hemisphere.h). */
#include "hemisphere.h"
#include "around.h"
#include "civil.h"
#include "shape.h"
#include "words.h"
#include "earthtab.h"
#include <math.h>

#define PI 3.14159265358979323846
#define RAD (PI / 180.0)
#define CX EARTH_CX
#define CY EARTH_CY

#define SPACE   EARTH_BG
#define SUN     HEX(0xFFC93C)
#define YOU     HEX(0xFF4B4B)
#define OFFICIAL HEX(0x5AA9FF)
#define MOON    HEX(0xD8DEEA)
#define RIM     0x4A5163           /* the theme's */
#define TICK    HEX(0x8A93A8)
#define NUMERAL HEX(0xE8E8E8)

/* Round the world, in pixels: at the console's size Android's
 * proportions (the ring at 1.06 of the radius, the marks and numbers at
 * 1.22) left the world too small, so the ring hugs it. */
#define RING_IN 1.5                /* the ticks, from the rim out */
#define MARKS_OUT 9.0              /* the numbers, the sun and the moon */
#define BEAD_STEP 0.062
#define BEAD_CLEAR 0.05
#define YOURS_FROM 0.16
#define OFFICIAL_FROM 0.10
#define BEHIND 0.35

static int q8(double v) { return (int)floor(v * 256.0 + 0.5); }
static double wrap(double d) { return d - 360.0 * floor((d + 180.0) / 360.0); }

Rect hemi_rect(void) { return (Rect){34, 0, 218, SCR_H}; }

static int radius(int view) { return view == HEMI_GLOBE ? EARTH_R_GLOBE : EARTH_R_NORTH; }
static int ringed(int view) { return view != HEMI_GLOBE; }

/* ---- the arithmetic (Hemisphere) ------------------------------------------ */

void hemi_project(int view, double lat, double lon_from_sun, double out[3])
{
    double la = lat * RAD;
    if (view == HEMI_GLOBE) {
        double t = lon_from_sun * RAD, tilt = 24.0 * RAD;
        double x = cos(la) * cos(t), z = -cos(la) * sin(t), y = sin(la);
        out[0] = x;
        out[1] = -(y * cos(tilt) - z * sin(tilt));
        out[2] = y * sin(tilt) + z * cos(tilt);
        return;
    }
    int north = view == HEMI_NORTH;
    double t = (north ? lon_from_sun : -lon_from_sun) * RAD, rho = cos(la);
    out[0] = rho * cos(t);
    out[1] = -rho * sin(t);
    out[2] = north ? sin(la) : -sin(la);
}

double hemi_bearing(int view, double hours)
{
    double d = wrap((hours - 12.0) * 15.0);
    return view == HEMI_SOUTH ? -d : d;
}

double hemi_cos_zenith(double lat, double lon_from_sun, double sub_lat)
{
    return sin(lat * RAD) * sin(sub_lat * RAD) + cos(lat * RAD) * cos(sub_lat * RAD) * cos(lon_from_sun * RAD);
}

void hemi_sky(const Place *p, u32 local, SunDay sun, int view, Earth *e, EarthNote *pn)
{
    long long utc = place_to_utc(p, local);
    DateTime t;
    civil_from_secs(local, &t);
    e->view = view;
    e->lat = p->lat / 100.0;
    e->lon = p->lon / 100.0;
    e->sub_lat = sun.dec;
    /* Solar noon is where the hour angle is nought: the hour angle at
     * Greenwich, negated, is the longitude under the sun. */
    e->sub_lon = wrap(-sun_hour_angle(utc, 0.0, sun.eot));
    e->moon_phase = moon_phase((u32)(utc < 0 ? 0 : utc));
    e->moon_east = e->moon_phase / 65536.0 * 360.0;
    e->zone_lon = wrap(place_offset_utc(p, utc) / 4.0);
    e->month = t.month;
    pn->name = p->name;
    pn->lat = p->lat;
    pn->lon = p->lon;
    pn->clock = t.hour * 60 + t.min;
    double solar = 12.0 + wrap(e->lon - e->sub_lon) / 15.0;
    pn->solar = ((int)floor(solar * 60.0) % 1440 + 1440) % 1440;
}

/* ---- drawing -------------------------------------------------------------- */

static const unsigned char *day_map(int month)
{
    static const unsigned char *const MAPS[12] = {
        earth_day_01, earth_day_02, earth_day_03, earth_day_04, earth_day_05, earth_day_06,
        earth_day_07, earth_day_08, earth_day_09, earth_day_10, earth_day_11, earth_day_12};
    return MAPS[(month - 1) % 12];
}

/* A colour with its three channels ten bits apart, so that a dither is
 * added to all of them at once; the maps' with the top bit for water. */
#define TEN(r, g, b) ((u32)(r) | (u32)(g) << 10 | (u32)(b) << 20)

/* What every pixel reads, out of the cartridge and onto the stack, which
 * is in the memory without waits: the two palettes, the sun's height's two
 * terms by the map's row, and what the ground keeps of the light. */
typedef struct {
    u32 night[256], day[256];
    u32 lit[EARTH_H];              /* in the low half what is the same round the row */
    u32 light[73];
    const unsigned char *npix, *dpix;
    const u32 *edges;              /* by an edge's code */
    int lx, ly, lz, turned;        /* the way a mirror would have to lean, and what it would give */
} World;

/* Android's twilight: lit down to the sun 0.03 up, in cosine (Q14), and
 * dark from 0.10 down. */
#define DAY 492
#define NIGHT (DAY - 2132)

/* What there is at a place on the map: the ground in the sun, with the sun
 * itself in it if it is sea; the night's; or between the two. */
HOT_NEAR static u32 ground(const World *w, int at, int cz, int k, int lean)
{
    if (cz <= NIGHT) return w->night[w->npix[at]];
    u32 c = w->day[w->dpix[at]];
    int hi = cz < -2048 ? 0 : (cz + 2048) >> 8;
    int r = c & 255, g = c >> 10 & 255, b = c >> 20 & 255;
    if (c >> 31 && cz > 0) {
        int f = k < EARTH_BESIDE ? 0 : k - EARTH_BESIDE;
        int far = (16384 - (lean >> 8) - (f * w->lz >> 8)) >> 5;
        if (far < 150) {
            int s = EARTH_LEAN[far < 0 ? 0 : far] * w->turned >> 8;
            u32 d = EARTH_DOWN[hi], u = EARTH_UP[f >> 2];
            int gr = s * (int)(d & 1023) * (int)(u & 1023) >> 14;
            int gg = s * (int)(d >> 10 & 1023) * (int)(u >> 10 & 1023) >> 14;
            int gb = s * (int)(d >> 20) * (int)(u >> 20) >> 14;
            int most = gr > gg ? gr : gg;
            if (gb > most) most = gb;
            if (most > 256) most = 256;
            r += ((gr > 256 ? 256 : gr) * 255 - r * most) >> 8;
            g += ((gg > 256 ? 256 : gg) * 255 - g * most) >> 8;
            b += ((gb > 256 ? 256 : gb) * 255 - b * most) >> 8;
        }
    }
    u32 l = w->light[hi];
    r = r * (int)(l & 1023) >> 8;
    g = g * (int)(l >> 10 & 1023) >> 8;
    b = b * (int)(l >> 20) >> 8;
    if (cz < DAY) {
        int dark = (DAY - cz) * 123 >> 10;             /* 256 over 0.13 in Q14 */
        c = w->night[w->npix[at]];
        r += ((int)(c & 255) - r) * dark >> 8;
        g += ((int)(c >> 10 & 255) - g) * dark >> 8;
        b += ((int)(c >> 20 & 255) - b) * dark >> 8;
    }
    return TEN(r, g, b);
}

/* The air over it, with the sun on it. */
static inline __attribute__((always_inline)) u32 airy(u32 c, int air, int cz)
{
    int hi = cz < -2048 ? 0 : (cz + 2048) >> 8;
    int a = air * EARTH_AIR_LIT[hi] >> 8;
    if (!a) return c;
    u32 s = EARTH_AIR[hi];
    int r = c & 1023, g = c >> 10 & 1023, b = c >> 20;
    r += ((int)(s & 1023) - r) * a >> 8;
    g += ((int)(s >> 10 & 1023) - g) * a >> 8;
    b += ((int)(s >> 20) - b) * a >> 8;
    return TEN(r, g, b);
}

/* The edge: space where the world leaves off, the line round it, the air. */
HOT_NEAR static u32 rim(const World *w, int at, int cz, u32 pixel, int lean)
{
    int k = pixel >> 8 & 255;
    u32 e = w->edges[k];
    int on = (int)(e >> 16), line = e >> 8 & 255, r = 5, g = 7, b = 13;
    if (on) {
        u32 c = ground(w, at, cz, k, lean);
        on += on >> 7;
        r += ((int)(c & 1023) - 5) * on >> 8;
        g += ((int)(c >> 10 & 1023) - 7) * on >> 8;
        b += ((int)(c >> 20 & 1023) - 13) * on >> 8;
    }
    r += ((RIM >> 16) - r) * line >> 8;
    g += ((RIM >> 8 & 255) - g) * line >> 8;
    b += ((RIM & 255) - b) * line >> 8;
    return airy(TEN(r, g, b), pixel >> 16 & 255, cz);
}

/* The world, pixel by pixel: the map at the pixel's row and its column,
 * which is its angle from the sun and where the sun is overhead; and what
 * is there by how high the sun is over it. In IWRAM, in ARM: it is
 * thirteen thousand pixels, or nineteen the globe, and all that is not
 * plain night or plain day is out of the way of those two. Worked out in
 * eight bits and dithered to the screen's five, or the evening would be in
 * stripes. */
HOT static void world_rows(u16 *fb, const World *w, const short *spans, const u32 *pixels, int r, int sub)
{
    static const u32 BAYER[4] = {0x05010400, 0x03070206, 0x04000501, 0x02060307};      /* a byte a column */
    for (int y = CY - r - 3; y < CY + r + 3; y++, spans += 2) {
        int x = spans[0];
        u16 *p = fb + y * SCR_W + x, *end = p + spans[1];
        u32 dither = BAYER[(y - (CY - r - 3)) & 3];
        dither = x & 3 ? dither >> 8 * (x & 3) | dither << (32 - 8 * (x & 3)) : dither;
        int lean = ((2 * (x - CX) + 1) * w->lx + (2 * (y - CY) + 1) * w->ly) >> 1;
        for (; p < end; p++, pixels += 2, lean += w->lx) {
            u32 a = pixels[0], b = pixels[1], c;
            int row = b & 255, l = (int)w->lit[row];
            int cz = (short)l + ((l >> 16) * ((int)a >> 16) >> 14);
            int at = row << 9 | (a + (u32)sub) << 16 >> 23;
            if (b >> 24) c = rim(w, at, cz, b, lean);
            else if (cz <= NIGHT) c = w->night[w->npix[at]];
            else {
                int k = b >> 8 & 255;
                c = w->day[w->dpix[at]];
                if (cz < DAY || (c >> 31 && 16384 - (lean >> 8) - ((k - EARTH_BESIDE) * w->lz >> 8) < 150 * 32))
                    c = ground(w, at, cz, k, lean);
                else {
                    u32 kept = w->light[(cz + 2048) >> 8];
                    c = TEN((c & 255) * (kept & 1023) >> 8, (c >> 10 & 255) * (kept >> 10 & 1023) >> 8,
                            (c >> 20 & 255) * (kept >> 20) >> 8);
                }
                if (b >> 16) c = airy(c, (int)(b >> 16), cz);
            }
            u32 d = dither & 255;
            dither = dither >> 8 | dither << 24;
            c += d | d << 10 | d << 20;
            /* Over 255: all that there is of it. */
            u32 over = c & 0x10040100;
            if (over) c |= over - (over >> 5);
            *p = (u16)((c >> 3 & 0x001F) | (c >> 8 & 0x03E0) | (c >> 13 & 0x7C00));
        }
    }
}

static void draw_world(u16 *fb, const Earth *e)
{
    World w;
    const short *spans = e->view == HEMI_GLOBE ? earth_globe_spans : e->view == HEMI_SOUTH ? earth_south_spans : earth_north_spans;
    const u32 *pixels = e->view == HEMI_GLOBE ? earth_globe_pixels : e->view == HEMI_SOUTH ? earth_south_pixels : earth_north_pixels;
    const unsigned char *day = day_map(e->month), *night = earth_night;
    for (int i = 0; i < 256; i++) {
        const unsigned char *d = day + 4 * i, *n = night + 4 * i;
        w.day[i] = TEN(d[0], d[1], d[2]) | (u32)d[3] << 31;
        w.night[i] = TEN(n[0], n[1], n[2]);
    }
    for (int i = 0; i < 73; i++) w.light[i] = EARTH_LIGHT[i];
    int sin_s = (int)floor(sin(e->sub_lat * RAD) * 16384.0 + 0.5);
    int cos_s = (int)floor(cos(e->sub_lat * RAD) * 16384.0 + 0.5);
    for (int v = 0; v < EARTH_H; v++)
        w.lit[v] = (u32)(EARTH_COS[v] * cos_s >> 14) << 16 | ((u32)(EARTH_SIN[v] * sin_s >> 14) & 0xFFFF);
    w.dpix = day + 1024;
    w.npix = night + 1024;
    w.edges = (const u32 *)(e->view == HEMI_GLOBE ? EARTH_EDGE_BALL : EARTH_EDGE_DISC);
    int r = radius(e->view), sub = (int)floor(e->sub_lon / 360.0 * 65536.0 + 0.5) + 32768;
    /* Half way between the sun and the eye: how a mirror has to lean; and
     * by Fresnel, how much water gives back of a light that comes at it so
     * (SeaGlint.paint, mirrored). */
    double sun[3];
    hemi_project(e->view, e->sub_lat, 0.0, sun);
    double far = sqrt(2.0 + 2.0 * sun[2]), c = far / 2.0;
    double in = sqrt(1.0 - (1.0 - c * c) / (1.34 * 1.34));
    double across = (c - 1.34 * in) / (c + 1.34 * in), along = (1.34 * c - in) / (1.34 * c + in);
    w.turned = (int)(256.0 * pow((across * across + along * along) / 2.0, 1.0 / 2.2) + 0.5);
    w.lx = (int)floor(sun[0] / far / r * 4194304.0 + 0.5);            /* Q22 a pixel */
    w.ly = (int)floor(sun[1] / far / r * 4194304.0 + 0.5);
    w.lz = (int)floor((sun[2] + 1.0) / far * 16384.0 * 256.0 / (255 - EARTH_BESIDE) + 0.5);
    world_rows(fb, &w, spans, pixels, r, sub);
}

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* The beads from the middle out along a direction, from a share of the
 * radius to the rim, clear of the dot (HemisphereView.beads). */
static void beads(u16 *fb, double ux, double uy, int r, u16 c, double from, double skip, double seen)
{
    for (double t = from; t < 1.0; t += BEAD_STEP) {
        if (skip > 0 && fabs(t - skip) <= BEAD_CLEAR) continue;
        disc_put(fb, SCREEN, q8(CX + ux * r * t), q8(CY + uy * r * t), q8(0.72), c, (int)(230 * seen));
    }
}

static void at_bearing(double deg, double dist, int *x, int *y)
{
    *x = q8(CX + cos(deg * RAD) * dist);
    *y = q8(CY - sin(deg * RAD) * dist);
}

void hemi_draw_still(u16 *fb, int view)
{
    fill_rect(fb, SCREEN, SPACE);
    int r = radius(view), ring = ringed(view);
    int x, y;
    /* The sun, on the right: nailed there, where noon would be. */
    at_bearing(0.0, r + (ring ? MARKS_OUT : MARKS_OUT + 3), &x, &y);
    disc_put(fb, SCREEN, x, y, q8(3.4), SUN, 256);
    for (int i = 0; i < 8; i++) {
        double a = i * 45.0 * RAD;
        draw_stroke(fb, SCREEN, x + q8(cos(a) * 4.7), y + q8(sin(a) * 4.7),
                    x + q8(cos(a) * 6.5), y + q8(sin(a) * 6.5), q8(0.35), 0,
                    blend(SPACE, SUN, 150));
    }
    /* The globe has no ring: the angle round it is no longitude. */
    if (!ring) return;
    /* The twenty-four hours of the sun round the outside, on the views
     * from over a pole, where the angle round the disc is a longitude. */
    double rr = r + RING_IN;
    for (int hour = 0; hour < 24; hour++) {
        double a = hemi_bearing(view, hour) * RAD, dx = cos(a), dy = -sin(a);
        int major = hour % 6 == 0;
        double len = major ? 3.5 : 2.0;
        draw_stroke(fb, SCREEN, q8(CX + dx * rr), q8(CY + dy * rr), q8(CX + dx * (rr + len)),
                    q8(CY + dy * (rr + len)), q8(major ? 0.45 : 0.3), 0,
                    blend(SPACE, TICK, major ? 235 : 150));
        if (hour % 3 || hour == 12) continue;
        char s[4];
        *w_num(s, hour) = 0;
        double na = r + MARKS_OUT + 1.0;
        text_put(fb, SCREEN, q8(CX + dx * na) - text_wide(&F_SMALL, s) / 2, (int)floor(CY + dy * na + 3.8),
                 s, &F_SMALL, NUMERAL, 230);
    }
}

void hemi_draw(u16 *fb, const u16 *still, const Earth *e)
{
    if (still) copy_rect(fb, still, hemi_rect());
    int r = radius(e->view), ring = ringed(e->view);
    draw_world(fb, e);
    double marks = r + MARKS_OUT;
    int x, y;
    /* The moon, at the hour its own meridian keeps, with its phase. */
    if (ring) {
        at_bearing(hemi_bearing(e->view, 12.0 + e->moon_east / 15.0), marks, &x, &y);
        disc_put(fb, SCREEN, x, y, q8(4.6), SPACE, 256);          /* over a number, if it is on one */
        ring_put(fb, SCREEN, x, y, q8(3.0), q8(0.35), MOON, 120);
        draw_moon(fb, SCREEN, x, y, q8(3.0), e->moon_phase, MOON, SPACE);
    }

    /* You: the dot and its ring, faint round the back of the world. */
    double at[3];
    hemi_project(e->view, e->lat, wrap(e->lon - e->sub_lon), at);
    double seen = at[2] < 0 ? BEHIND : 1.0;
    if (ring) {
        double len = hypot(at[0], at[1]);
        if (len > 0.02) beads(fb, at[0] / len, at[1] / len, r, YOU, YOURS_FROM, len, seen);
        double of[3];
        hemi_project(e->view, e->lat, wrap(e->zone_lon - e->sub_lon), of);
        double l2 = hypot(of[0], of[1]);
        if (l2 > 1e-6) beads(fb, of[0] / l2, of[1] / l2, r, OFFICIAL, OFFICIAL_FROM, 0, seen);
    }
    int yx = q8(CX + at[0] * r), yy = q8(CY + at[1] * r);
    disc_put(fb, SCREEN, yx, yy, q8(r * 0.024 < 1.3 ? 1.3 : r * 0.024), YOU, (int)(256 * seen));
    ring_put(fb, SCREEN, yx, yy, q8(r * 0.055 < 3.3 ? 3.3 : r * 0.055), q8(0.45), YOU, (int)(256 * seen));
}

/* ---- the corners ------------------------------------------------------------ */

int hemi_write(u16 *fb, EarthNote *was, const EarthNote *now, Rect *dirty)
{
    char buf[24];
    int n = 0, all = !was->name;
    if (was->name != now->name) {
        dirty[n++] = around_name(fb, now->name, INK, SPACE);
        place_fmt_lat(buf, now->lat);
        dirty[n++] = around_about(fb, 0, buf, SPACE);
        place_fmt_lon(buf, now->lon);
        dirty[n++] = around_about(fb, 1, buf, SPACE);
    }
    /* The two hours, in the colours of the beads that point at them. */
    if (all || was->clock != now->clock) {
        *w_hhmm(buf, now->clock) = 0;
        dirty[n++] = around_line(fb, TOP_RIGHT, 3, 21, 17, buf, &F_BOLD, INK, SPACE);
    }
    if (all) dirty[n++] = around_line(fb, TOP_RIGHT, 21, 31, 28, "hora oficial", &F_TINY, OFFICIAL, SPACE);
    if (all || was->solar != now->solar) {
        *w_hhmm(buf, now->solar) = 0;
        dirty[n++] = around_line(fb, LOW_RIGHT, 134, 148, 146, buf, &F_BOLD, INK, SPACE);
    }
    if (all) dirty[n++] = around_line(fb, LOW_RIGHT, 148, 158, 156, "hora solar", &F_TINY, blend(YOU, INK, 40), SPACE);
    *was = *now;
    return n;
}
