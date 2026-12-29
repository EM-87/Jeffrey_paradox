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

/* The longest motto goes this far down on either side. */
#define MOTTO_FOOT 46
Rect sundial_row(int y)
{
    int far = R + (y < MOTTO_FOOT ? 11 : 2), near = y < PY ? PY - y - 1 : y - PY;
    int w = near >= far ? 0 : (int)isqrt((u32)(far * far - near * near)) + 1;
    return (Rect){PX - w, y, PX + w, y + 1};
}

static int q8(double v) { return (int)floor(v * 256.0 + 0.5); }
#define Q8_(v) ((int)((v) * 256.0 + 0.5))        /* of what is known beforehand */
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
 * that go out at the far end instead of stopping (drawWedge). It widens on
 * the way; so how dark it is across is worked out once, in eighths of a
 * pixel of its far end, and where it is narrower those are smaller. On the
 * plate only. */
#define ACROSS 50
typedef struct {
    int fx, fy, DX, DY, long_, fade, ginv, rinv, most;
    Rect box;
    u16 colour;
    short dark[ACROSS];
} Wedge;

HOT_IN(PART_SUNDIAL) static void wedge_rows(u16 *fb, const Wedge *w);

/* darkest: 0..255, of the colour. Returns the box of it. */
static Rect draw_wedge(u16 *fb, double angle, double share, u16 colour, int darkest)
{
    double dx, dy;
    along(angle, &dx, &dy);
    double reach = share * R * FULL_REACH;
    Wedge w = {.fx = q8(PX), .fy = q8(FOOT_Y), .DX = (int)floor(dx * 16384 + 0.5), .DY = (int)floor(dy * 16384 + 0.5),
               .long_ = q8(reach), .colour = colour};
    static const int WIDE[3] = {Q8_(R * 0.030), Q8_(R * 0.052), Q8_(R * 0.074)};
    const int alpha[3] = {darkest * 257 >> 8, darkest * 52 * 257 / 70 >> 8, darkest * 34 * 257 / 70 >> 8};
    for (int i = 0; i < ACROSS; i++) {
        int light = 256;
        for (int k = 0; k < 3; k++) light = light * (256 - (clamp256(WIDE[k] - i * 32 + 112) * alpha[k] >> 8)) >> 8;
        w.dark[i] = (short)(256 - light);
        if (light < 256) w.most = i * 32 + 64;
    }
    w.fade = (int)(w.long_ * TIP_FADE);
    w.ginv = 65536 * 256 / (w.long_ - w.fade);
    w.rinv = 65536 * 64 / w.long_;
    /* The box: the foot and the tip, the widest pass round them, on the plate. */
    double tx = PX + dx * reach, ty = FOOT_Y + dy * reach, air = R * 0.08;
    Rect box = {(int)floor((PX < tx ? PX : tx) - air), (int)floor((FOOT_Y < ty ? FOOT_Y : ty) - air),
                (int)ceil((PX > tx ? PX : tx) + air), (int)ceil((FOOT_Y > ty ? FOOT_Y : ty) + air)};
    w.box = rect_clip(box, (Rect){PX - R - 1, PY - R - 1, PX + R + 1, PY + R + 1});
    NEEDS(PART_SUNDIAL);
    wedge_rows(fb, &w);
    return w.box;
}

HOT_IN(PART_SUNDIAL) static void wedge_rows(u16 *fb, const Wedge *w)
{
    /* How much smaller the eighths are, every 64th of the way: it goes from
     * 0.55 of its width to all of it. Q8. */
    static const u16 SMALLER[65] = {
        465, 460, 454, 448, 443, 438, 433, 428, 423, 418, 413, 409, 404, 400, 395, 391, 387, 383, 379, 375, 371, 368,
        364, 360, 357, 353, 350, 346, 343, 340, 337, 334, 331, 327, 325, 322, 319, 316, 313, 310, 308, 305, 302, 300,
        297, 295, 292, 290, 288, 285, 283, 281, 278, 276, 274, 272, 270, 268, 266, 264, 262, 260, 258, 256, 256};
    const int DX = w->DX, DY = w->DY, most = w->most << 14;
    for (int y = w->box.y0; y < w->box.y1; y++) {
        int ry = y * 256 + 128 - w->fy, x0 = w->box.x0, x1 = w->box.x1;
        if (DY) {
            /* What of the row is near enough to the line of it. */
            int a = (ry * DX - most) / DY, b = (ry * DX + most) / DY;
            if (a > b) { int t = a; a = b; b = t; }
            a = (a + w->fx) >> 8;
            b = ((b + w->fx) >> 8) + 1;
            if (a > x0) x0 = a;
            if (b < x1) x1 = b;
        }
        /* All of it is on the plate if both its ends are: in half pixels. */
        int left = 2 * (x0 - PX), right = 2 * (x1 - PX), up = 2 * (y - PY) + 1, room = 4 * (R - 2) * (R - 2) - up * up;
        int whole = left * left < room && right * right < room, rx = x0 * 256 + 128 - w->fx;
        int far = rx * DX + ry * DY, off = ry * DX - rx * DY;
        for (int x = x0; x < x1; x++, far += DX * 256, off -= DY * 256) {
            int s = far >> 14, n = off >> 14;
            if (s < -128 || s >= w->long_) continue;
            int i = (n < 0 ? -n : n) * SMALLER[s < 0 ? 0 : s * w->rinv >> 16] >> 13;
            if (i >= ACROSS) continue;
            int dark = w->dark[i];
            if (s < 128) dark = dark * (s + 128) >> 8;
            else if (s > w->fade) dark = dark * ((w->long_ - s) * w->ginv >> 16) >> 8;
            if (!whole) {
                int p, rim;
                on_plate(x * 256 + 128, y * 256 + 128, &p, &rim);
                dark = dark * p >> 8;
            }
            if (dark) fb[y * SCR_W + x] = blend(fb[y * SCR_W + x], w->colour, dark);
        }
    }
}

/* The gnomon in plan, a sharp triangle on its foot, and the line round it. */
enum { GN_TOP = Q8_(FOOT_Y - R * 0.52), GN_FOOT = Q8_(FOOT_Y), GN_WIDE = Q8_(R * 0.055), GN_LINE = Q8_(0.4) };

HOT_IN(PART_SUNDIAL) static void gnomon_rows(u16 *fb, u16 c, u16 line)
{
    for (int y = GN_TOP >> 8; y < (GN_FOOT + 128) >> 8; y++) {
        int half = (y * 256 + 128 - GN_TOP) * (GN_WIDE * 65536 / (GN_FOOT - GN_TOP)) >> 16;
        if (half < 0) half = 0;
        for (int at = 128, x = 0; at < half + GN_LINE + 128; at += 256, x++) {
            int in = clamp256(half + 128 - at), edge = clamp256(GN_LINE + 128 - (at > half ? at - half : half - at));
            if (edge > 2 * GN_LINE) edge = 2 * GN_LINE;
            u16 *right = &fb[y * SCR_W + PX + x], *left = &fb[y * SCR_W + PX - 1 - x];
            *right = blend(blend(*right, c, in * 236 >> 8), line, edge);
            *left = blend(blend(*left, c, in * 236 >> 8), line, edge);
        }
    }
}

static void draw_gnomon(u16 *fb)
{
    enum { X = PX * 256 };
    NEEDS(PART_SUNDIAL);
    gnomon_rows(fb, FACE_RIM, TICK);
    draw_stroke(fb, SCREEN, X - GN_WIDE, GN_FOOT, X + GN_WIDE, GN_FOOT, GN_LINE, 1, TICK);
    draw_stroke(fb, SCREEN, X, GN_FOOT, X, GN_FOOT, Q8_(R * 0.02), 1, TICK);
}
static const Rect GNOMON = {PX - 6, PY - 18, PX + 6, PY + 25};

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

static void page(u16 *fb, const SunSky *k)
{
    fill_rect(fb, SCREEN, PAGE_BG);
    draw_motto(fb, k);
}

void sundial_draw_day(u16 *fb, const SunSky *k)
{
    page(fb, k);
    draw_plate_disc(fb);
    if (sundial_collapses(k->lat)) {
        /* A horizontal dial at the equator has every hour line on top of the
         * noon line. */
        centred(fb, PY - 2, T("AQVI ESTE RELOJ", "THIS DIAL IS"), blend(PLATE, NUMERAL, 190));
        centred(fb, PY + 9, T("ES PLANO", "FLAT HERE"), blend(PLATE, NUMERAL, 190));
        return;
    }
    draw_hours(fb, k->lat);
    draw_gnomon(fb);
}

void sundial_draw_night(u16 *fb, const SunSky *k)
{
    page(fb, k);
    ring_put(fb, SCREEN, PX * 256, PY * 256, R * 256, q8(R * 0.0175), FACE_RIM, 256);
    NightSky ns = night_of(k);
    noct_draw_still(fb, &ns);
}

/* ---- what moves on it ----------------------------------------------------------
 *
 * All of it is within so far of the middle: the plate, its rim, and the light
 * at the edge of that. The nocturnal opens on it, and closes, in so many
 * milliseconds at the least. */
#define FAR (R + 3)
#define OPENS_IN 320

/* How far either side of the middle a disc so large goes, on a row: from how
 * far it went on the one before. */
static inline __attribute__((always_inline)) int wide_at(int w, int y, int r)
{
    int dy = 2 * (y - PY) + 1, room = 4 * r * r - dy * dy;
    if (room <= 0) return 0;
    while ((2 * w - 1) * (2 * w - 1) > room) w--;
    while ((2 * w + 1) * (2 * w + 1) <= room) w++;
    return w;
}

/* What there is in a picture as far from the middle as r, or in a box of it;
 * and what there is from there to as far as anything goes. */
HOT_IN(PART_SUNDIAL) static void within(u16 *fb, const u16 *from, int r, Rect box, Mask *out)
{
    for (int y = PY - r, w = 0; y < PY + r && y < box.y1; y++) {
        w = wide_at(w, y, r);
        if (y < box.y0) continue;
        int x0 = PX - w > box.x0 ? PX - w : box.x0, x1 = PX + w < box.x1 ? PX + w : box.x1;
        copy_rect(fb, from, (Rect){x0, y, x1, y + 1});
        if (x0 < out->lo[y]) out->lo[y] = (short)x0;
        if (x1 - 1 > out->hi[y]) out->hi[y] = (short)(x1 - 1);
    }
    if (PY - r < out->y0) out->y0 = PY - r;
    if (PY + r > out->y1) out->y1 = PY + r;
}

static void without(u16 *fb, const u16 *from, int r, Mask *out)
{
    for (int y = PY - FAR, in = 0, w = 0; y < PY + FAR; y++) {
        in = wide_at(in, y, r);
        w = wide_at(w, y, FAR);
        copy_rect(fb, from, (Rect){PX - w, y, PX - in, y + 1});
        copy_rect(fb, from, (Rect){PX + in, y, PX + w, y + 1});
        mask_add_rect(out, (Rect){PX - w, y, PX + w, y + 1});
    }
}

/* The shadows, and the gnomon over them; where they are. The clock's under
 * the sun's, and only while the real one is up. Both darker than Android's
 * (70 and 96 of 255): on the console's screen, on a dark plate, those were
 * hard to find. */
static Rect shadows(u16 *fb, const SunSky *k)
{
    Rect at = GNOMON;
    double a;
    if (sundial_collapses(k->lat) || k->alt <= 0.0) return at;
    if (k->civil && sundial_shadow(k->lat, k->clock_hours, k->clock_alt, &a))
        at = rect_union(at, draw_wedge(fb, a, sundial_reach(k->clock_alt), CUT_IN->clock, CUT_IN->clock_depth));
    if (sundial_shadow(k->lat, k->hours, k->alt, &a))
        at = rect_union(at, draw_wedge(fb, a, sundial_reach(k->alt), CUT_IN->shadow, CUT_IN->depth));
    draw_gnomon(fb);
    return at;
}

int sundial_wants(const SunRun *r, const SunSky *k)
{
    int regime = sundial_regime(k), wants = 0;
    if (regime != SUN_NIGHT || (r->on && r->open < FAR * 256)) wants |= WANTS_DAY;
    if (regime != SUN_DAY || (r->on && r->open > 0)) wants |= WANTS_NIGHT;
    return wants;
}

int sundial_draw_plate(u16 *fb, SunRun *r, const u16 *day, const u16 *night, const SunSky *k, int ms, Mask *out)
{
    /* How far the nocturnal has to be open, and how far it is: it does not
     * go from the one end to the other in less than so long. */
    int to = (int)(noct_nightness(k->alt) * (FAR * 256) + 0.5), by = r->on ? ms * (FAR * 256 / OPENS_IN) : FAR * 256;
    r->open += to > r->open + by ? by : to < r->open - by ? -by : to - r->open;
    int open = (r->open + 128) >> 8;
    NEEDS(PART_SUNDIAL);
    if (!open) {
        /* Of the plate, only where the shadows were and are. */
        within(fb, day, FAR, r->on == ON_PLATE ? r->at : SCREEN, out);
        r->at = shadows(fb, k);
        r->on = ON_PLATE;
        mask_add_rect(out, r->at);
        return r->open != to;
    }
    /* After sunset there is no shadow, and no time until it is open. */
    NightSky ns = night_of(k);
    within(fb, night, r->on == ON_RING && open == FAR ? NOCT_FAR : open, SCREEN, out);
    noct_draw_moving(fb, &ns);
    r->on = open == FAR ? ON_RING : ON_BOTH;
    if (open < FAR) {
        without(fb, day, open, out);
        ring_put(fb, SCREEN, PX * 256, PY * 256, r->open, Q8_(0.8), FACE_RIM, 256);
    }
    return r->open != to;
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

static double hour_of(double h) { return h >= 12.0 ? h - 24.0 : h < -12.0 ? h + 24.0 : h; }
static int minute_of(int m, int more) { m = (m + more) % 1440; return m < 0 ? m + 1440 : m; }

void sundial_clock_at(SunSky *k, double hours)
{
    k->civil = 1;
    k->clock_hours = hour_of(hours);
    k->clock_alt = sun_altitude(k->lat, k->clock_hours * 15.0, k->dec);
}

void sundial_later(SunSky *k, SunNote *n, float degrees)
{
    int minutes = (int)(degrees * 4.0f);
    k->utc += (int)(degrees * 240.0f);
    k->hours = hour_of(k->hours + degrees / 15.0);
    k->alt = sun_altitude(k->lat, k->hours * 15.0, k->dec);
    if (k->civil) sundial_clock_at(k, k->clock_hours + degrees / 15.0);
    n->solar = (int)((k->hours + 12.0) * 60.0) % 1440;
    if (k->civil) n->clock = (int)((k->clock_hours + 12.0) * 60.0 + 1e-6) % 1440;
    if (n->there >= 0) n->there = minute_of(n->there, minutes);
}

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
