/* sundial.c — see sundial.h. Sundial.kt and SundialView.kt (on a table,
 * horizontal, round). Geometry in doubles once a minute; the pixels in
 * integers, Q8 positions and Q14 directions. */
#include "sundial.h"
#include "around.h"
#include "civil.h"
#include "nocturnal.h"
#include "shape.h"
#include "words.h"
#include <math.h>

#define RAD (3.14159265358979323846 / 180.0)

/* ---- the arithmetic ------------------------------------------------------ */

int sundial_collapses(double lat) { return fabs(sin(lat * RAD)) < 0.09; }

double sundial_readable(double lat)
{
    double h = 6.0 + fabs(lat) / 15.0;
    return h < 6.0 ? 6.0 : h > 8.0 ? 8.0 : h;
}

double sundial_line_angle(double lat, double hours)
{
    double h = hours * 15.0 * RAD;
    double x = cos(h), y = sin(lat * RAD) * sin(h);
    if (fabs(x) < 1e-9 && fabs(y) < 1e-9) return 0.0;
    return atan2(y, x) / RAD;
}

int sundial_shadow(double lat, double hours, double alt, double *angle)
{
    if (alt <= 0.0 || fabs(hours) > sundial_readable(lat)) return 0;
    *angle = sundial_line_angle(lat, hours);
    return 1;
}

double sundial_reach(double alt)
{
    if (alt <= 0.0) return 0.0;
    double r = 1.0 / tan((alt < 4.0 ? 4.0 : alt) * RAD) / 6.0;
    return r < 0.28 ? 0.28 : r > 1.0 ? 1.0 : r;
}

/* One a day, in the order Android has them (Sundial.MOTTOES); they are
 * pictures, bent to the rim (tools/gen_fonts.py). */
int sundial_motto(int doy) { return (doy < 1 ? 0 : doy - 1) % MOTTOES + 1; }

/* ---- the plate ------------------------------------------------------------
 *
 * The motto stands round the rim, as it is cut on Android's, at 1.06 of the
 * plate. The gnomon's foot is 0.30 of the radius below the centre, so the
 * fan opens upwards across the plate.
 */
#define PX DIAL_X
#define PY DIAL_Y
#define R DIAL_R
#define FOOT_Y (PY + R * 0.30)
#define RIM 0.80                       /* where the hour lines stop */
#define FULL_REACH 1.45                /* the longest shadow, of the radius */
#define TIP_FADE 0.62                  /* where the shadow starts to go */

/* What it is cut in: slate, a tenth of the way from the night's face to
 * white; and by day limestone, on which the shadow is the darkest thing
 * there is, and blue, as they are under a sky. */
static const Stone STONE[2] = {
    {HEX(0x323443), HEX(0x4A5163), HEX(0xE8E8E8), HEX(0x6B7284), 0, HEX(0x2D6CDF), HEX(0x5C8DF6), 150, 150},
    {HEX(0xE6DDC6), HEX(0x8A7B5C), HEX(0x3A3226), HEX(0x8F815F), HEX(0x101830), HEX(0x2D6CDF), HEX(0x2E5FD0), 190, 130}};
const Stone *sundial_stone(void) { return &STONE[DAYLIT]; }
#define CUT_IN   (&STONE[DAYLIT])
#define PLATE    (CUT_IN->plate)
#define FACE_RIM (CUT_IN->rim)
#define TICK     (CUT_IN->tick)
#define MINOR    (CUT_IN->minor)
#define NUMERAL  TICK

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};
typedef char motto_fits[DIAL_R == MOTTO_R ? 1 : -1];      /* else draw them again */

Rect sundial_plate_rect(void) { return (Rect){PX - R - 11, 0, PX + R + 11, SCR_H}; }

static int q8(double v) { return (int)floor(v * 256.0 + 0.5); }
static inline __attribute__((always_inline)) int clamp256(int v) { return v < 0 ? 0 : v > 256 ? 256 : v; }

/* How much of a pixel (its centre in Q8) is on the plate, 0..256, and how
 * much under the rim's stroke (0.035 of the radius wide, on the edge). */
static inline __attribute__((always_inline)) void on_plate(int x, int y, int *plate, int *rim)
{
    int dx = x - PX * 256, dy = y - PY * 256;
    int d2 = (dx >> 2) * (dx >> 2) + (dy >> 2) * (dy >> 2);       /* Q6 squared */
    const int in = (R - 2) * 64, out = (R + 2) * 64;
    if (d2 < in * in) { *plate = 256; *rim = 0; return; }
    if (d2 > out * out) { *plate = 0; *rim = 0; return; }
    int d = (int)isqrt((u32)d2) << 2;                               /* Q8 */
    *plate = clamp256(R * 256 - d + 128);
    const int half = R * 35 * 128 / 1000;       /* in integers: this is every pixel */
    int off = d - R * 256;
    *rim = clamp256(half - (off < 0 ? -off : off) + 128);
}

static void draw_plate_disc(u16 *fb)
{
    disc_put(fb, SCREEN, PX * 256, PY * 256, R * 256, PLATE, 256);
    ring_put(fb, SCREEN, PX * 256, PY * 256, R * 256, R * 35 * 128 / 1000, FACE_RIM, 256);
}

/* From the foot along a line, to the circle of RIM of the plate round its
 * centre: |o + t·d| = radius. */
static double edge(double fx, double fy, double dx, double dy, double radius)
{
    double ox = fx - PX, oy = fy - PY;
    double b = ox * dx + oy * dy, c = ox * ox + oy * oy - radius * radius;
    double disc = b * b - c;
    return disc <= 0 ? radius : -b + sqrt(disc);
}

static void along(double degrees, double *dx, double *dy)
{
    double a = (degrees - 90.0) * RAD;
    *dx = cos(a);
    *dy = sin(a);
}

static void stroke_along(u16 *fb, double degrees, double from, double to, double hw, u16 c)
{
    double dx, dy;
    along(degrees, &dx, &dy);
    double fx = PX, fy = FOOT_Y;
    draw_stroke(fb, SCREEN, q8(fx + dx * from), q8(fy + dy * from), q8(fx + dx * to),
                q8(fy + dy * to), q8(hw), 0, c);
}

const char *roman_hour(int h)
{
    static const char *const N[] = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII",
                                    "IX", "X", "XI", "XII"};
    return N[h - 1];   /* Roman.of: IV */
}

static void draw_hours(u16 *fb, double lat)
{
    double most = sundial_readable(lat);
    int n = (int)most;
    u16 line = blend(PLATE, TICK, 190);
    for (int h = -n; h <= n; h++) {
        double a = sundial_line_angle(lat, h), dx, dy;
        along(a, &dx, &dy);
        double reach = edge(PX, FOOT_Y, dx, dy, R * RIM);
        stroke_along(fb, a, R * 0.05, reach, h ? 0.45 : R * 0.012, h ? line : TICK);
        /* The number past the line's end, if it is still on the stone. */
        double at = reach + R * 0.07;
        double x = PX + dx * at, y = FOOT_Y + dy * at;
        if (hypot(x - PX, y - PY) > R * 0.99) continue;
        const char *s = roman_hour(((12 + h) + 11) % 12 + 1);
        text_put(fb, SCREEN, q8(x) - text_wide(&F_CUT, s) / 2, (int)floor(y + 3.5), s, &F_CUT, NUMERAL, 256);
    }
    /* The half hours: short marks at the rim. */
    u16 minor = blend(PLATE, MINOR, 160);
    for (double h = -most + 0.5; h < most; h += 1.0) {
        double a = sundial_line_angle(lat, h), dx, dy;
        along(a, &dx, &dy);
        double to = edge(PX, FOOT_Y, dx, dy, R * RIM);
        stroke_along(fb, a, to - R * 0.10, to, 0.4, minor);
    }
}

/* A shadow, from the foot: three soft passes, each wider and lighter,
 * that go out at the far end instead of stopping (drawWedge). On the
 * plate only. darkest: 0..255, of the colour. */
typedef struct {
    int fx, fy, DX, DY, rq, spread[3], alpha[3], ginv, rinv, fade, x0, x1, y0, y1;
    u16 colour;
} Wedge;

HOT_IN(PART_SUNDIAL) static void wedge_rows(u16 *fb, const Wedge *w);

static void draw_wedge(u16 *fb, double angle, double share, u16 colour, int darkest)
{
    double dx, dy;
    along(angle, &dx, &dy);
    double reach = share * R * FULL_REACH;
    int fx = q8(PX), fy = q8(FOOT_Y);
    int DX = (int)floor(dx * 16384 + 0.5), DY = (int)floor(dy * 16384 + 0.5);
    int rq = q8(reach);
    int spread[3], alpha[3];
    for (int k = 0; k < 3; k++) {
        spread[k] = q8(R * (0.030 + k * 0.022));
        alpha[k] = (darkest - k * 18 * darkest / 70) * 256 / 255;
    }
    int ginv = (int)(65536.0 * 256.0 / ((1.0 - TIP_FADE) * rq));
    int rinv = (int)(65536.0 * 256.0 / rq);
    int fade = (int)(rq * TIP_FADE);
    /* The box: the foot and the tip, the widest pass round them, on the plate. */
    double tx = PX + dx * reach, ty = FOOT_Y + dy * reach, w = R * 0.08;
    int x0 = (int)floor((PX < tx ? PX : tx) - w), x1 = (int)ceil((PX > tx ? PX : tx) + w);
    int y0 = (int)floor((FOOT_Y < ty ? FOOT_Y : ty) - w), y1 = (int)ceil((FOOT_Y > ty ? FOOT_Y : ty) + w);
    if (x0 < PX - R - 1) x0 = PX - R - 1;
    if (x1 > PX + R + 1) x1 = PX + R + 1;
    if (y0 < PY - R - 1) y0 = PY - R - 1;
    if (y1 > PY + R + 1) y1 = PY + R + 1;
    Wedge wd = {fx, fy, DX, DY, rq, {spread[0], spread[1], spread[2]}, {alpha[0], alpha[1], alpha[2]},
                ginv, rinv, fade, x0, x1, y0, y1, colour};
    NEEDS(PART_SUNDIAL);
    wedge_rows(fb, &wd);
}

HOT_IN(PART_SUNDIAL) static void wedge_rows(u16 *fb, const Wedge *w)
{
    int fx = w->fx, fy = w->fy, DX = w->DX, DY = w->DY, rq = w->rq, fade = w->fade;
    for (int y = w->y0; y < w->y1; y++)
        for (int x = w->x0; x < w->x1; x++) {
            int rx = x * 256 + 128 - fx, ry = y * 256 + 128 - fy;
            int s = (rx * DX + ry * DY) >> 14;
            if (s < -256 || s > rq) continue;
            int n = (rx * -DY + ry * DX) >> 14;
            if (n < 0) n = -n;
            int p, rim;
            on_plate(x * 256 + 128, y * 256 + 128, &p, &rim);
            if (!p) continue;
            int t = s < 0 ? 0 : s;
            int fr = t * w->rinv >> 16;
            int g = s <= fade ? 256 : clamp256((rq - s) * w->ginv >> 16);
            int front = clamp256(s + 128);
            u16 *px = &fb[y * SCR_W + x];
            for (int k = 0; k < 3; k++) {
                int half = w->spread[k] * (141 + (115 * fr >> 8)) >> 8;
                int cov = clamp256(half - n + 128);
                if (cov > front) cov = front;
                int a = w->alpha[k] * cov >> 8;
                a = a * g >> 8;
                a = a * p >> 8;
                if (a) *px = blend(*px, w->colour, a);
            }
        }
}

/* A filled triangle, antialiased by each edge's distance. */
static void fill_tri(u16 *fb, const double v[3][2], u16 c, int alpha)
{
    int nx[3], ny[3], ox[3], oy[3];
    double minx = 1e9, maxx = -1e9, miny = 1e9, maxy = -1e9;
    for (int i = 0; i < 3; i++) {
        const double *a = v[i], *b = v[(i + 1) % 3], *o = v[(i + 2) % 3];
        double ex = b[0] - a[0], ey = b[1] - a[1], len = hypot(ex, ey);
        double mx = -ey / len, my = ex / len;
        if ((o[0] - a[0]) * mx + (o[1] - a[1]) * my < 0) { mx = -mx; my = -my; }
        nx[i] = (int)floor(mx * 16384 + 0.5);
        ny[i] = (int)floor(my * 16384 + 0.5);
        ox[i] = q8(a[0]);
        oy[i] = q8(a[1]);
        if (a[0] < minx) minx = a[0];
        if (a[0] > maxx) maxx = a[0];
        if (a[1] < miny) miny = a[1];
        if (a[1] > maxy) maxy = a[1];
    }
    for (int y = (int)floor(miny) - 1; y <= (int)ceil(maxy); y++)
        for (int x = (int)floor(minx) - 1; x <= (int)ceil(maxx); x++) {
            int cov = 256;
            for (int i = 0; i < 3; i++) {
                int d = ((x * 256 + 128 - ox[i]) * nx[i] + (y * 256 + 128 - oy[i]) * ny[i]) >> 14;
                int e = clamp256(d + 128);
                if (e < cov) cov = e;
            }
            if (cov) fb[y * SCR_W + x] = blend(fb[y * SCR_W + x], c, cov * alpha >> 8);
        }
}

static void draw_gnomon(u16 *fb)
{
    double longest = R * 0.52, wide = R * 0.055;
    double v[3][2] = {{PX - wide, FOOT_Y}, {PX, FOOT_Y - longest}, {PX + wide, FOOT_Y}};
    fill_tri(fb, v, FACE_RIM, 236);
    for (int i = 0; i < 3; i++) {
        const double *a = v[i], *b = v[(i + 1) % 3];
        draw_stroke(fb, SCREEN, q8(a[0]), q8(a[1]), q8(b[0]), q8(b[1]), q8(0.4), 1, TICK);
    }
    draw_stroke(fb, SCREEN, q8(PX), q8(FOOT_Y), q8(PX), q8(FOOT_Y), q8(R * 0.02), 1, TICK);
}

/* The motto of the day round the rim (drawEngraving). */
static void draw_motto(u16 *fb, const SunSky *k)
{
    icon_put(fb, SCREEN, PX, PY, sundial_motto(k->doy), &F_MOTTO, blend(PAGE_BG, INK_2, 210), 256);
}

static void centred(u16 *fb, int y, const char *s, u16 c)
{
    text_mid(fb, SCREEN, PX, y, s, &F_CUT, c);
}

int sundial_regime(const SunSky *k)
{
    double night = noct_nightness(k->alt);
    return night <= 0.0 ? SUN_DAY : night >= 1.0 ? SUN_NIGHT : SUN_TWILIGHT;
}

static NightSky night_of(const SunSky *k)
{
    NightSky ns = {k->utc, k->lat, k->lon, k->hours + 12.0, k->dec};
    if (ns.solar < 0) ns.solar += 24.0;
    return ns;
}

void sundial_draw_still(u16 *fb, const SunSky *k)
{
    fill_rect(fb, SCREEN, PAGE_BG);
    draw_motto(fb, k);
    int dial = !sundial_collapses(k->lat);
    if (sundial_regime(k) == SUN_NIGHT) {
        /* All night: the nocturnal covers the plate, which is not drawn;
         * the rim round it, and the motto, stay. */
        ring_put(fb, SCREEN, PX * 256, PY * 256, R * 256, q8(R * 0.0175), FACE_RIM, 256);
        noct_draw_still(fb, k->lat);
        return;
    }
    draw_plate_disc(fb);
    if (!dial) {
        /* A horizontal dial at the equator has every hour line on top of the
         * noon line. */
        centred(fb, PY - 2, T("AQVI ESTE RELOJ", "THIS DIAL IS"), blend(PLATE, NUMERAL, 190));
        centred(fb, PY + 9, T("ES PLANO", "FLAT HERE"), blend(PLATE, NUMERAL, 190));
        return;
    }
    draw_hours(fb, k->lat);
}

void sundial_draw_plate(u16 *fb, const u16 *still, u16 *scratch, const SunSky *k)
{
    if (still) around_restore(fb, still, sundial_plate_rect().x0, sundial_plate_rect().x1);
    int regime = sundial_regime(k);
    NightSky ns = night_of(k);
    if (regime == SUN_NIGHT) {
        noct_draw_moving(fb, &ns);
        return;
    }
    if (!sundial_collapses(k->lat)) {
        double a;
        /* The clock's shadow under the sun's, only while the real one is
         * up. Both darker than Android's (70 and 96 of 255): on the
         * console's screen, on a dark plate, those were hard to find. */
        if (k->civil && k->alt > 0.0 && sundial_shadow(k->lat, k->clock_hours, k->clock_alt, &a))
            draw_wedge(fb, a, sundial_reach(k->clock_alt), CUT_IN->clock, CUT_IN->clock_depth);
        if (sundial_shadow(k->lat, k->hours, k->alt, &a))
            draw_wedge(fb, a, sundial_reach(k->alt), CUT_IN->shadow, CUT_IN->depth);
        draw_gnomon(fb);
    }
    if (regime == SUN_DAY) return;
    /* After sunset there is no shadow and no time; a nocturnal stands
     * over the plate as the twilight goes (SundialView.drawNight), all of
     * it drawn each time: the twilight is an hour of the day. */
    Rect box = {PX - R - 1, PY - R - 1, PX + R + 2, PY + R + 2};
    copy_rect(scratch, fb, box);
    noct_draw(scratch, &ns);
    int al = (int)(noct_nightness(k->alt) * 256.0 + 0.5);
    for (int y = box.y0; y < box.y1; y++)
        for (int x = box.x0; x < box.x1; x++)
            fb[y * SCR_W + x] = blend(fb[y * SCR_W + x], scratch[y * SCR_W + x], al);
}

/* ---- the corners ------------------------------------------------------------ */

int sundial_write(u16 *fb, SunNote *was, const SunNote *now, Rect *dirty)
{
    char buf[24], *p;
    int n = 0, all = !was->name;
    if (was->name != now->name) {
        around_place(fb, now->name, now->lat, now->lon, now->there >= 0 ? CYAN : INK, PAGE_BG, dirty);
        n = AROUND_PLACE;
    }
    if (all || was->solar != now->solar) {
        if (now->solar < 0) buf[0] = 0;
        else *w_hour(buf, now->solar) = 0;
        dirty[n++] = around_line(fb, TOP_RIGHT, 3, 21, 17, buf, &F_BOLD, INK, PAGE_BG);
        if (all || (was->solar < 0) != (now->solar < 0))
            dirty[n++] = around_line(fb, TOP_RIGHT, 21, 30, 28, now->solar < 0 ? "" : T("hora solar", "solar time"), &F_TINY, INK_2, PAGE_BG);
    }
    if (all || was->clock != now->clock || was->there != now->there) {
        /* The clock's, in its shadow's blue; or, of somewhere else, whether
         * that shadow is shown or not; and that it is there, if there is
         * room to say so. */
        int own = now->clock >= 0;
        p = buf;
        if (now->there >= 0) p = w_hour(w_str(p, own || lang || hours12 ? "" : "allí "), now->there);
        else if (own) p = w_hour(p, now->clock);
        *p = 0;
        dirty[n++] = around_line(fb, TOP_RIGHT, 31, 43, 41, buf, &F_SMALL, own ? CUT_IN->clock_said : CYAN, PAGE_BG);
    }
    if (all || was->rise != now->rise || was->set != now->set || was->polar != now->polar) {
        for (int k = 0; k < 2; k++) {
            if (now->polar == 1) p = w_str(buf, k ? T("sol de", "midnight") : T("medianoche", "sun"));
            else if (now->polar) p = w_str(buf, k ? T("noche", "polar") : T("polar", "night"));
            else p = w_hour(w_str(buf, k ? T("sale ", "rises ") : T("se pone ", "sets ")), k ? now->rise : now->set);
            *p = 0;
            dirty[n++] = around_when(fb, k, buf, INK_2, PAGE_BG);
        }
    }
    *was = *now;
    return n;
}

/* ---- the sky, for both --------------------------------------------------- */

void sundial_sky(const Place *p, u32 local, SunDay sun, int civil, SunSky *k, SunNote *pn)
{
    long long utc = place_to_utc(p, local);
    double lat = p->lat / 100.0, lon = p->lon / 100.0;
    double ha = sun_hour_angle(utc, lon, sun.eot);
    DateTime t;
    civil_from_secs(local, &t);
    k->utc = utc;
    k->lat = lat;
    k->lon = lon;
    k->dec = sun.dec;
    k->hours = ha / 15.0;
    k->clock_hours = t.hour + t.min / 60.0 + t.sec / 3600.0 - 12.0;
    k->alt = sun_altitude(lat, ha, sun.dec);
    k->clock_alt = sun_altitude(lat, k->clock_hours * 15.0, sun.dec);
    k->doy = civil_days(t.year, t.month, t.day) - civil_days(t.year, 1, 1) + 1;
    k->civil = civil;
    pn->name = place_name(p);
    pn->lat = p->lat;
    pn->lon = p->lon;
    /* The sun's time: the shadow's by day, the nocturnal's by night, and
     * in the twilight between, when neither tells it, none. */
    int solar = (int)floor((ha / 15.0 + 12.0) * 60.0);
    pn->solar = k->alt > 0.0 || noct_nightness(k->alt) >= 0.5 ? (solar % 1440 + 1440) % 1440 : -1;
    pn->clock = civil && k->alt > 0.0 ? t.hour * 60 + t.min : -1;
    pn->there = -1;
    pn->polar = 0;
    if (!sun_rise_set(lat, lon, sun, place_offset_utc(p, utc), &pn->rise, &pn->set))
        pn->polar = (lat >= 0) == (sun.dec >= 0) ? 1 : 2;
}
