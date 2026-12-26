/* hemisphere.c — the earth as the clock (hemisphere.h). */
#include "hemisphere.h"
#include "sundial.h"
#include "civil.h"
#include "sintab.h"
#include "earthtab.h"
#include <math.h>

#define PI 3.14159265358979323846
#define RAD (PI / 180.0)
#define CX EARTH_CX
#define CY EARTH_CY

#define SPACE   HEX(0x05070D)
#define SUN     HEX(0xFFC93C)
#define YOU     HEX(0xFF4B4B)
#define OFFICIAL HEX(0x5AA9FF)
#define MOON    HEX(0xD8DEEA)
#define RIM     HEX(0x6F7F95)
#define TICK    HEX(0x8A93A8)
#define NUMERAL HEX(0xC8CDD8)
#define UNLIT   HEX(0x1C2030)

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

Rect hemi_rect(void) { return (Rect){86, 0, SCR_W, SCR_H}; }

Rect hemi_panel_rect(int level)
{
    if (level == HP_MINUTE) return (Rect){0, 22, 86, 109};
    return sundial_panel_rect(level);
}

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

void hemi_sky(const Place *p, u32 local, SunDay sun, int view, Earth *e, EarthPanel *pn)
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
    pn->clock = t.hour * 3600 + t.min * 60 + t.sec;
    double solar = 12.0 + wrap(e->lon - e->sub_lon) / 15.0;
    pn->solar = ((int)floor(solar * 60.0) % 1440 + 1440) % 1440;
    pn->view = view;
}

/* ---- drawing -------------------------------------------------------------- */

/* A round dot, antialiased, centre and radius in Q8, alpha of 256. */
static void dot(u16 *fb, int cx, int cy, int r, u16 c, int alpha)
{
    Rect box = hemi_rect();
    for (int y = (cy - r) >> 8; y <= (cy + r) >> 8; y++) {
        if (y < box.y0 || y >= box.y1) continue;
        for (int x = (cx - r) >> 8; x <= (cx + r) >> 8; x++) {
            if (x < box.x0 || x >= box.x1) continue;
            int dx = x * 256 + 128 - cx, dy = y * 256 + 128 - cy;
            int d = (int)isqrt((u32)(dx * dx + dy * dy));
            int cov = r - d + 128;
            if (cov <= 0) continue;
            if (cov > 256) cov = 256;
            fb[y * SCR_W + x] = blend(fb[y * SCR_W + x], c, cov * alpha >> 8);
        }
    }
}

/* A circle's line, half-width hw: everything Q8. Row by row, only the
 * band's pixels, in integers, in IWRAM. */
HOT static void circle(u16 *fb, int cx, int cy, int r, int hw, u16 c, int alpha)
{
    Rect box = hemi_rect();
    int out = r + hw + 256, in = r - hw - 256;
    u32 out2 = (u32)out * (u32)out, in2 = in > 0 ? (u32)in * (u32)in : 0;
    for (int y = (cy - out) >> 8; y <= (cy + out) >> 8; y++) {
        if (y < box.y0 || y >= box.y1) continue;
        int dy = y * 256 + 128 - cy;
        u32 dy2 = (u32)(dy * dy);
        if (dy2 > out2) continue;
        int xo = (int)isqrt(out2 - dy2), xi = dy2 < in2 ? (int)isqrt(in2 - dy2) : -1;
        for (int side = 0; side < 2; side++) {
            /* The band's two pieces on this row: left, then right. */
            int lo = side ? cx + (xi < 0 ? -xo : xi) : cx - xo;
            int hi = side ? cx + xo : (xi < 0 ? cx - xo - 1 : cx - xi);
            if (side == 0 && xi < 0) continue;          /* one piece: the right covers it */
            for (int x = (lo - 128) >> 8; x <= (hi + 128) >> 8; x++) {
                if (x < box.x0 || x >= box.x1) continue;
                int dx = x * 256 + 128 - cx;
                int d = (int)isqrt((u32)(dx * dx) + dy2) - r;
                if (d < 0) d = -d;
                int cov = hw - d + 128;
                if (cov <= 0) continue;
                if (cov > 256) cov = 256;
                fb[y * SCR_W + x] = blend(fb[y * SCR_W + x], c, cov * alpha >> 8);
            }
        }
    }
}

static const unsigned short *day_map(int month)
{
    static const unsigned short *const MAPS[12] = {
        earth_day_01, earth_day_02, earth_day_03, earth_day_04, earth_day_05, earth_day_06,
        earth_day_07, earth_day_08, earth_day_09, earth_day_10, earth_day_11, earth_day_12};
    return MAPS[(month - 1) % 12];
}

typedef struct {
    const short *spans;
    const unsigned short *turns;
    const unsigned char *rows, *dpix, *npix;
    const u16 *dpal, *npal;        /* the palettes, copied out of the cartridge */
    const int *lit_a, *lit_b;      /* by the map's row: the sun's height's two terms */
    int r, sub16;
} World;

/* The world, pixel by pixel: the map at the pixel's row and its column,
 * which is its angle from the sun and where the sun is overhead; the day
 * or the night of it by how high the sun is there. In IWRAM, in ARM: it
 * is fifteen thousand pixels. */
HOT static void world_rows(u16 *fb, const World *w)
{
    const unsigned char *dpix = w->dpix, *npix = w->npix;
    const u16 *dpal = w->dpal, *npal = w->npal;
    const int *lit_a = w->lit_a, *lit_b = w->lit_b;
    const unsigned short *turns = w->turns;
    const unsigned char *rows = w->rows;
    int sub = w->sub16 + 32768;
    for (int j = 0; j < 2 * w->r; j++) {
        int x0 = w->spans[2 * j], n = w->spans[2 * j + 1];
        u16 *px = fb + (CY - w->r + j) * SCR_W + x0;
        for (int i = 0; i < n; i++) {
            int t = *turns++, v = *rows++;
            int at = v * EARTH_W + (((t + sub) & 0xFFFF) >> 7);
            /* Android's twilight: lit down to the sun 0.03 up, in cosine,
             * and dark from 0.10 down; 123 / 1024 is 256 / (0.13 Q14). */
            int cz = lit_a[v] + (lit_b[v] * SINTAB[((t + 16384) & 0xFFFF) >> 6] >> 14);
            int dark = (492 - cz) * 123 >> 10;
            u16 c;
            if (dark <= 0) c = dpal[dpix[at]];
            else if (dark >= 256) c = npal[npix[at]];
            else c = blend(dpal[dpix[at]], npal[npix[at]], dark);
            px[i] = c;
        }
    }
}

static void draw_world(u16 *fb, const Earth *e)
{
    World w;
    if (e->view == HEMI_GLOBE) {
        w.spans = earth_globe_spans; w.turns = earth_globe_turns; w.rows = earth_globe_rows;
    } else if (e->view == HEMI_SOUTH) {
        w.spans = earth_south_spans; w.turns = earth_south_turns; w.rows = earth_south_rows;
    } else {
        w.spans = earth_north_spans; w.turns = earth_north_turns; w.rows = earth_north_rows;
    }
    /* Out of the cartridge and onto the stack, in IWRAM, what every pixel
     * reads: the two palettes, and the sun's height's terms by row. */
    const unsigned short *day = day_map(e->month);
    u16 dpal[256], npal[256];
    int lit_a[EARTH_H], lit_b[EARTH_H];
    for (int i = 0; i < 256; i++) { dpal[i] = day[i]; npal[i] = earth_night[i]; }
    int sin_s = (int)floor(sin(e->sub_lat * RAD) * 16384.0 + 0.5);
    int cos_s = (int)floor(cos(e->sub_lat * RAD) * 16384.0 + 0.5);
    for (int v = 0; v < EARTH_H; v++) {
        lit_a[v] = EARTH_SIN[v] * sin_s >> 14;
        lit_b[v] = EARTH_COS[v] * cos_s >> 14;
    }
    w.dpix = (const unsigned char *)(day + 256);
    w.npix = (const unsigned char *)(earth_night + 256);
    w.dpal = dpal;
    w.npal = npal;
    w.lit_a = lit_a;
    w.lit_b = lit_b;
    w.r = radius(e->view);
    w.sub16 = (int)floor(e->sub_lon / 360.0 * 65536.0 + 0.5);
    world_rows(fb, &w);
}

/* The beads from the middle out along a direction, from a share of the
 * radius to the rim, clear of the dot (HemisphereView.beads). */
static void beads(u16 *fb, double ux, double uy, int r, u16 c, double from, double skip, double seen)
{
    for (double t = from; t < 1.0; t += BEAD_STEP) {
        if (skip > 0 && fabs(t - skip) <= BEAD_CLEAR) continue;
        dot(fb, q8(CX + ux * r * t), q8(CY + uy * r * t), q8(0.75), c, (int)(210 * seen) * 256 / 255);
    }
}

static void at_bearing(double deg, double dist, int *x, int *y)
{
    *x = q8(CX + cos(deg * RAD) * dist);
    *y = q8(CY - sin(deg * RAD) * dist);
}

void hemi_draw_still(u16 *fb, int view)
{
    Rect box = hemi_rect();
    fill_rect(fb, box, SPACE);
    int r = radius(view), ring = ringed(view);
    /* The globe fills the height, with no room for the sun beside it: its
     * lit side says where the sun is, as on Android's globe opened out. */
    if (!ring) return;
    int x, y;
    /* The sun, on the right: nailed there, where noon would be. */
    at_bearing(0.0, r + MARKS_OUT, &x, &y);
    dot(fb, x, y, q8(3.0), SUN, 256);
    for (int i = 0; i < 8; i++) {
        double a = i * 45.0 * RAD;
        draw_stroke(fb, box, x + q8(cos(a) * 4.2), y + q8(sin(a) * 4.2),
                    x + q8(cos(a) * 6.0), y + q8(sin(a) * 6.0), q8(0.3), 0,
                    blend(SPACE, SUN, 150));
    }
    /* The twenty-four hours of the sun round the outside, on the views
     * from over a pole, where the angle round the disc is a longitude. */
    double rr = r + RING_IN;
    for (int hour = 0; hour < 24; hour++) {
        double a = hemi_bearing(view, hour) * RAD, dx = cos(a), dy = -sin(a);
        int major = hour % 6 == 0;
        double len = major ? 3.5 : 2.0;
        draw_stroke(fb, box, q8(CX + dx * rr), q8(CY + dy * rr), q8(CX + dx * (rr + len)),
                    q8(CY + dy * (rr + len)), q8(major ? 0.45 : 0.3), 0,
                    blend(SPACE, TICK, major ? 235 : 150));
        if (hour % 3 || hour == 12) continue;
        char s[3] = {0};
        if (hour >= 10) { s[0] = (char)('0' + hour / 10); s[1] = (char)('0' + hour % 10); }
        else s[0] = (char)('0' + hour);
        double na = r + MARKS_OUT;
        draw_text(fb, box, (int)floor(CX + dx * na - text_width(s, FONT_5X7) / 2.0 + 0.5),
                  (int)floor(CY + dy * na - 3.0), s, FONT_5X7, NUMERAL);
    }
}

void hemi_draw(u16 *fb, const u16 *still, const Earth *e)
{
    Rect box = hemi_rect();
    copy_rect(fb, still, box);
    int r = radius(e->view), ring = ringed(e->view);
    draw_world(fb, e);
    /* The rim, over the world's ragged edge. */
    circle(fb, CX * 256, CY * 256, r * 256, q8(0.45), RIM, 190 * 256 / 255);
    double marks = r + MARKS_OUT;
    int x, y;
    /* The moon, at the hour its own meridian keeps, with its phase. */
    if (ring) {
        at_bearing(hemi_bearing(e->view, 12.0 + e->moon_east / 15.0), marks, &x, &y);
        circle(fb, x, y, q8(2.6), q8(0.35), MOON, 200);
        draw_moon(fb, box, x, y, q8(2.6), e->moon_phase, MOON, SPACE);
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
    dot(fb, yx, yy, q8(r * 0.024 < 1.2 ? 1.2 : r * 0.024), YOU, (int)(256 * seen));
    circle(fb, yx, yy, q8(r * 0.055 < 3.0 ? 3.0 : r * 0.055), q8(0.4), YOU, (int)(256 * seen));
}

/* ---- the panel ------------------------------------------------------------ */

static char *put2(char *p, int v) { *p++ = (char)('0' + v / 10 % 10); *p++ = (char)('0' + v % 10); return p; }

static void hhmm(char *buf, int minutes)
{
    char *p = put2(buf, minutes / 60);
    *p++ = ':';
    p = put2(p, minutes % 60);
    *p = 0;
}

void hemi_draw_panel(u16 *fb, const EarthPanel *p, int level)
{
    Rect clip = hemi_panel_rect(level == HP_MINUTE ? SP_TIME : level);
    fill_rect(fb, clip, PAGE_BG);
    char buf[24];
    int x = 6;
    int big = segments_width("00:00", 22);
    if (level != SP_SECONDS) {
        hhmm(buf, p->clock / 60);
        draw_segments(fb, clip, x, 22, 22, buf, TEXT_1, UNLIT);
    }
    put2(buf, p->clock % 60)[0] = 0;
    draw_segments(fb, clip, x + big - segments_width(buf, 12), 50, 12, buf, TEXT_1, UNLIT);
    if (level == HP_MINUTE) {
        /* And the sun's time where you are, which changes with it. */
        Rect sol = {x + 48, 102, hemi_panel_rect(SP_ALL).x1, 109};
        fill_rect(fb, sol, PAGE_BG);
        hhmm(buf, p->solar);
        draw_text(fb, sol, x + 48, 102, buf, FONT_5X7, TEXT_1);
        return;
    }
    if (level != SP_ALL) return;
    static const char *const VIEW[HEMI_VIEWS] = {"NORTE", "SUR", "GLOBO"};
    draw_text(fb, clip, x, 8, "HORA", FONT_5X7, TEXT_2);
    draw_text(fb, clip, x, 70, p->name, FONT_5X7, TEXT_1);
    place_fmt_lat(buf, p->lat);
    draw_text(fb, clip, x, 80, buf, FONT_5X7, TEXT_2);
    place_fmt_lon(buf, p->lon);
    draw_text(fb, clip, x, 89, buf, FONT_5X7, TEXT_2);
    draw_text(fb, clip, x, 102, "SOL", FONT_5X7, TEXT_2);
    hhmm(buf, p->solar);
    draw_text(fb, clip, x + 48, 102, buf, FONT_5X7, TEXT_1);
    draw_text(fb, clip, x, 112, "VISTA", FONT_5X7, TEXT_2);
    draw_text(fb, clip, x + 36, 112, VIEW[p->view], FONT_5X7, TEXT_1);
    draw_text(fb, clip, x, 130, "↑↓ LUGAR", FONT_5X7, TEXT_2);
    draw_text(fb, clip, x, 140, "A VISTA", FONT_5X7, TEXT_2);
    draw_text(fb, clip, x, 150, "L R  ESFERA", FONT_5X7, TEXT_2);
}
