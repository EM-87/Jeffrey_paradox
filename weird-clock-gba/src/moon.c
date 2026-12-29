/* moon.c — see moon.h. */
#include "moon.h"
#include "shape.h"
#include "skyevents.h"
#include "words.h"

/* ---- its ground, and its light ----------------------------------------------------
 *
 * All that is the same in every picture is worked out beforehand, and in the
 * cartridge (tools/gen_moon.py): the near side as from very far away, north
 * up, a halfword a texel, how light the ground is (six bits), its tint (two)
 * and how it leans to the east and to the south (four each); the ink of each
 * tint and how light, over the page's colour, two of them, for a chequer;
 * and what comes of so much light. */
#define TEX_W 256
#define TEX_H 228
#define TEX_R 111
#define LEVELS 64
#define GLOWS 256
#define SOFT 1024                    /* so that a peak's first light is not all of it */
#define OVERS 208                    /* a full sun, on a slope of the steepest, seen straight on */
#define FAR_SHIFT 6
#define FARS ((MOON_R * MOON_R >> FAR_SHIFT) + 4)
extern const u16 moon_ground[TEX_H * TEX_W];
extern const u32 moon_ink[4 * LEVELS];
extern const int moon_over[OVERS];               /* 1 / x, Q15 of x by 256 */
extern const u8 moon_glow[GLOWS];                /* what is seen of so much light, 64 all */
extern const short moon_lean[16];                /* what the places of a leaning stand for, by 1/256 */
extern const u16 moon_up[FARS];                  /* how much a ball faces us, by how far from its middle: Q14 */
extern const u8 moon_half[2 * MOON_R + 1][2];    /* of each row: how far it goes, and how far whole */

/* A picture's, on the stack, where it is at hand. */
typedef struct {
    int facing;                      /* how much of the sun a smooth ball gets there, and, in the
                                      * lower half, how much it faces us, and SOFT: Q14 */
    u32 nod;                         /* where its nodding takes the ground, as `at` */
} Far;

typedef struct {
    int lean[256];                   /* what light a leaning gives or takes */
    u32 ink[4 * LEVELS];
    int over[OVERS];
    Far by[FARS];
    u8 glow[GLOWS];
    u32 at, step;                    /* where on the ground: down and across, Q8 texels, in a word */
    int lit, dlit;                   /* the rest of the light of a smooth ball, Q20 */
    int far, dfar;                   /* from the middle, squared, and to the next */
} Row;

/* The ink of the pixel at a place on the ground. As dust is lit: when it is
 * full, as brightly all over. No light is none, and not less. */
static inline __attribute__((always_inline)) u32 ink_at(const Row *w, const u16 *ground, u32 at, int smooth, int up)
{
    u32 line = at >> 24;
    unsigned t = *(const u16 *)((const u8 *)ground + (line << 9) + ((at & 0xFF00) >> 7));
    int sun = smooth + w->lean[t & 255];
    sun = sun > 0 ? sun : 0;
    int glow = w->glow[(unsigned)(sun * w->over[(sun + up) >> 8]) >> 15];
    return w->ink[((t & 0x300) >> 2) + ((t >> 10) * glow >> 6)];
}

/* Two at a time, which are as far from the middle, or nearly, and face us as
 * much; or of each two, the first or the second. */
static inline __attribute__((always_inline)) void pairs_of(u16 *to, int pairs, const Row *w, const u16 *ground, int first, int second)
{
    u32 at = w->at, step = w->step;
    int lit = w->lit, far = w->far, dfar = w->dfar;
    do {
        const Far *f = &w->by[far >> FAR_SHIFT];
        u32 nod = f->nod;
        int facing = f->facing, smooth = (facing >> 16) + (lit >> 6), up = facing & 0xFFFF;
        if (first) *to = (u16)ink_at(w, ground, at + nod, smooth, up);
        at += step;
        if (second) to[1] = (u16)(ink_at(w, ground, at + nod, smooth, up) >> 16);
        at += step;
        to += 2;
        lit += w->dlit;
        far += dfar; dfar += 8;
    } while (--pairs);
}
HOT_IN(PART_MOON) static void moon_row(u16 *to, int pairs, const Row *w, const u16 *ground) { pairs_of(to, pairs, w, ground, 1, 1); }
HOT_IN(PART_MOON) static void moon_these(u16 *to, int pairs, const Row *w, const u16 *ground) { pairs_of(to, pairs, w, ground, 1, 0); }
HOT_IN(PART_MOON) static void moon_those(u16 *to, int pairs, const Row *w, const u16 *ground) { pairs_of(to, pairs, w, ground, 0, 1); }

static int dot3(const short *a, const short *b) { return (a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) >> 14; }

/* Turned clockwise, as it is looked at. */
static void turned(short *to, const short *v, int sn, int cs)
{
    to[0] = (short)((v[0] * cs + v[1] * sn) >> 14);
    to[1] = (short)((v[1] * cs - v[0] * sn) >> 14);
    to[2] = v[2];
}

/* The two in a word, to be added as one: what is across borrows, when it is
 * less than nothing, what it gives back when it is added to a place. */
static u32 packed(int across, int down) { return ((u32)down << 16) + (u32)across; }

/* All of it but where a row begins. */
static void prepare(Row *w, const short *sun, const short *east, const short *north)
{
    /* What the slopes to the east and to the south do with the light. */
    int se = dot3(sun, east), so = -dot3(sun, north), to_south[16];
    for (int i = 0; i < 16; i++) to_south[i] = moon_lean[i] * so;
    for (int i = 0; i < 256; i++) w->lean[i] = (moon_lean[i >> 4] * se + to_south[i & 15]) >> 8;
    for (int i = 0; i < FARS; i++) {
        int up = moon_up[i];
        w->by[i].facing = (int)((u32)(up * sun[2] >> 14) << 16) | (up + SOFT);
        w->by[i].nod = packed((up * east[2] >> 14) * TEX_R >> 6, -((up * north[2] >> 14) * TEX_R >> 6));
    }
    for (int i = 0; i < OVERS; i++) w->over[i] = moon_over[i];
    for (int i = 0; i < 4 * LEVELS; i++) w->ink[i] = moon_ink[i];
    /* What the Earth lights of the dark part: all of it when it is full there,
     * which is when the Moon is new here. */
    int earth = 1 + (10 * (16384 - sun[2]) >> 15);
    for (int i = 0; i < GLOWS; i++) w->glow[i] = (u8)(earth + ((64 - earth) * moon_glow[i] >> 6));
}

/* The edge of a row, by how much of each pixel the ball covers: from the
 * first that is not whole, on both sides; and only those whose turn it is,
 * if they go by turns. */
HOT_IN(PART_MOON) static void moon_edge(u16 *row, int x, int half, int left, int parity, int turns)
{
    for (; x <= half; x++) {
        int share = (((left - x * x) * (65536 / (2 * MOON_R)) >> 8) + 4) >> 3;
        if (((parity + x) & turns) != 0) continue;
        row[x] = blend_spread(MOON_PAGE, spread(row[x]), share);
        if (x) row[-x] = blend_spread(MOON_PAGE, spread(row[-x]), share);
    }
}

__attribute__((noinline)) static void moon_ball(u16 *fb, const MoonSky *s, u16 turn, int part)
{
    Row w;
    short sun[3], east[3], north[3];
    int sn = isin(turn), cs = icos(turn);
    turned(sun, s->sun, sn, cs);
    turned(east, s->east, sn, cs);
    turned(north, s->north, sn, cs);
    prepare(&w, sun, east, north);

    /* From a pixel to the next, on the ground: Q8 texels, and rounded, so the
     * row's start is worked out for its middle. */
    int eu = east[0] * TEX_R / (MOON_R * 64), ev = -north[0] * TEX_R / (MOON_R * 64);
    int du = -east[1] * TEX_R / (MOON_R * 4), dv = north[1] * TEX_R / (MOON_R * 4);
    int across = sun[0] * 64 / MOON_R, down = -sun[1] * 64 / MOON_R;
    w.step = packed(eu, ev);
    w.dlit = 2 * across;
    const int out = MOON_R * MOON_R + MOON_R;
    NEEDS(PART_MOON);
    for (int y = -MOON_R; y <= MOON_R; y += part == MOON_ROWS ? 2 : 1) {
        int half = moon_half[y + MOON_R][0];
        u16 *row = fb + (MOON_Y + y) * SCR_W + MOON_X, *from = row - half;
        /* From an even pixel of the chequer. */
        int x = -half - ((y + half) & 1);
        w.at = packed((TEX_W << 7) + (y * du >> 4) + x * eu, (TEX_H << 7) + (y * dv >> 4) + x * ev);
        w.lit = y * down + x * across;
        w.far = x * (x + 1) + y * y;
        w.dfar = 4 * x + 6;
        u16 before = from[-1];
        (part == MOON_THESE ? moon_these : part == MOON_THOSE ? moon_those : moon_row)(row + x, (half - x + 2) >> 1, &w, moon_ground);
        from[-1] = before;
        row[half + 1] = MOON_PAGE;
        moon_edge(row, moon_half[y + MOON_R][1], half, out - y * y, y + part, part >= MOON_THESE);
    }
}

/* ---- and the Earth's shadow over it ------------------------------------------------ */

#define SHADES 129
/* What is left of its light, by how far it is from the shadow's middle,
 * squared: from the nearest of the disc to the furthest. */
typedef struct {
    int first, shift;
    u32 left[SHADES];                /* red, green and blue, 256 all of it, ten bits each */
} Shade;

/* A row of it. Of what is less than a level, a half or none by turns, so that
 * it is as smooth as it was. */
HOT_NEAR_IN(PART_MOON) static void shade_row(u16 *p, int n, int far, int dfar, u32 odd, const Shade *s, int among, int wait)
{
    for (; n; n--, p++, odd = ~odd, among++) {
        if (among & wait) {
            far += dfar;
            dfar += 2;
            continue;
        }
        u32 c = *p, k = s->left[far >> s->shift], half = odd & 128;
        u32 r = ((c & 31) * (k & 1023) + 64 + half) >> 8;
        u32 g = ((c >> 5 & 31) * (k >> 10 & 1023) + 64 + half) >> 8;
        u32 b = ((c >> 10) * (k >> 20) + 64 + half) >> 8;
        *p = (u16)(r | g << 5 | b << 10);
        far += dfar;
        dfar += 2;
    }
}

static int mixed(int a, int b, int k) { return a + ((b - a) * k >> 8); }

/* What is left so far from the middle, pixels, of a shadow that is dark so far
 * and dusk so far; in is how much of the Moon is in the dark, 256 all. */
static u32 shade_left(int d, int dark, int dusk, int in)
{
    /* In the dark there is only what the air bends into it, which is red: the
     * more of it the nearer the edge, and at the edge itself paler. The eye
     * sees it better when nothing brighter is left. */
    static const short COPPER[4][4] = {{0, 176, 118, 96}, {30, 170, 84, 50}, {140, 136, 46, 26}, {257, 96, 26, 16}};
    int deep = d < dark ? 256 - d * 256 / dark : 0, i = 1;
    while (deep >= COPPER[i][0]) i++;
    int k = (deep - COPPER[i - 1][0]) * 256 / (COPPER[i][0] - COPPER[i - 1][0]), eye = 104 + (152 * in >> 8);
    /* In the dusk, as much as is seen of the Sun from there, which goes behind
     * the Earth's edge: and a third of it still dazzles. */
    int out = 0;
    if (d >= dark) {
        int x = d >= dusk ? 256 : (d - dark) * 256 / (dusk - dark);
        int sun = 3 * (x * 3 + (x * x * (768 - 2 * x) >> 16) * 7) / 10;
        out = moon_glow[sun > 255 ? 255 : sun] * 4;
    }
    u32 left = 0;
    for (int c = 3; c > 0; c--) left = left << 10 | (u32)mixed(mixed(COPPER[i - 1][c], COPPER[i][c], k) * eye >> 8, 256, out);
    return left;
}

__attribute__((noinline)) static void moon_shade(u16 *fb, const MoonSky *s, u16 turn, int part)
{
    Shade h;
    short at[3];
    turned(at, s->shade, isin(turn), icos(turn));
    int cx = at[0] * MOON_R >> 8, cy = -at[1] * MOON_R >> 8;
    int dark = s->dark * MOON_R >> 8, dusk = s->dusk * MOON_R >> 8, d = (int)isqrt((u32)(cx * cx + cy * cy));
    int near = d > MOON_R + 1 ? d - MOON_R - 1 : 0, far = d + MOON_R + 1;
    int in = (dark + MOON_R - d) * 256 / (2 * MOON_R);
    in = in < 0 ? 0 : in > 256 ? 256 : in;
    h.first = near * near;
    for (h.shift = 0; (far * far - h.first) >> h.shift >= SHADES - 1; h.shift++) {}
    for (int i = 0; i < SHADES; i++)
        h.left[i] = shade_left((int)isqrt((u32)(h.first + (i << h.shift) + (1 << h.shift >> 1))), dark, dusk, in);
    NEEDS(PART_MOON);
    for (int y = -MOON_R; y <= MOON_R; y += part == MOON_ROWS ? 2 : 1) {
        int half = moon_half[y + MOON_R][0], dx = -half - cx, dy = y - cy;
        shade_row(fb + (MOON_Y + y) * SCR_W + MOON_X - half, 2 * half + 1, dx * dx + dy * dy - h.first, 2 * dx + 1,
                  (half + y) & 1 ? ~0u : 0, &h, y - half + part, part < MOON_THESE ? 0 : 1);
    }
}

void moon_draw_part(u16 *fb, const MoonSky *s, u16 turn, int part)
{
    moon_ball(fb, s, turn, part);
    if (s->dusk) moon_shade(fb, s, turn, part);
}
void moon_draw(u16 *fb, const MoonSky *s, u16 turn) { moon_draw_part(fb, s, turn, MOON_ALL); }

Rect moon_rect(void) { return (Rect){MOON_X - MOON_R - 1, MOON_Y - MOON_R - 1, MOON_X + MOON_R + 2, MOON_Y + MOON_R + 2}; }

void moon_mark(Mask *m)
{
    for (int y = -MOON_R; y <= MOON_R; y++) {
        int half = moon_half[y + MOON_R][0] + 1;
        mask_add_rect(m, (Rect){MOON_X - half, MOON_Y + y, MOON_X + half + 1, MOON_Y + y + 1});
    }
}

/* ---- what is said round it ------------------------------------------------------ */

int moon_name(u16 phase)
{
    /* It goes a thirtieth of a turn in a day: the day nearest the instant. */
    const int DAY = 65536 / 59;
    int quarter = (u16)(phase + 8192) >> 14;
    int off = (short)(phase - (quarter << 14));
    if (off > -DAY && off < DAY) return quarter * 2;
    return (quarter * 2 + (off < 0 ? 7 : 1)) & 7;
}

const char *moon_called(int phase)
{
    static const char *const NAME[LANGUAGES][8] = {
        {"Luna nueva", "Creciente", "Cuarto creciente", "Gibosa creciente",
         "Luna llena", "Gibosa menguante", "Cuarto menguante", "Menguante"},
        {"New moon", "Waxing crescent", "First quarter", "Waxing gibbous",
         "Full moon", "Waning gibbous", "Last quarter", "Waning crescent"}};
    return NAME[lang][phase];
}

const char *moon_eclipsed(int grade)
{
    static const char *const SHADOW[LANGUAGES][EC_GRADES] = {
        {"Eclipse total", "", "Eclipse parcial", "Eclipse penumbral"},
        {"Total eclipse", "", "Partial eclipse", "Penumbral eclipse"}};
    return SHADOW[lang][grade];
}

const char *moon_wind(int az)
{
    static const char *const WIND[LANGUAGES][8] = {
        {"N", "NE", "E", "SE", "S", "SO", "O", "NO"}, {"N", "NE", "E", "SE", "S", "SW", "W", "NW"}};
    return WIND[lang][(az * 2 + 45) / 90 & 7];
}

int moon_write(u16 *fb, MoonNote *was, const MoonNote *now, Rect *dirty)
{
    const u16 page = MOON_PAGE;
    char buf[32], *p;
    int n = 0, all = !was->place;
    if (all || was->phase != now->phase || was->lit != now->lit || was->alt != now->alt || was->az != now->az ||
        was->eclipse != now->eclipse || was->eclipse_at != now->eclipse_at) {
        char lit[16], where[16];
        if (now->eclipse) p = w_hour(w_str(lit, T(hours12 ? "" : "a las ", "at ")), now->eclipse_at);
        else p = w_str(w_num(lit, now->lit), " %");
        *p = 0;
        p = where;
        if (now->alt > 0) p = w_str(w_str(w_num(p, now->alt), T("° al ", "° ")), moon_wind(now->az));
        *p = 0;
        around_title(fb, now->eclipse ? moon_eclipsed(now->eclipse - 1) : moon_called(now->phase), lit, where, INK, page, dirty);
        n = AROUND_PLACE;
    }
    int another = now->day != was->day || now->month != was->month || now->year != was->year;
    if (all || !was->days != !now->days || (now->days ? another : was->minute != now->minute)) {
        if (now->days) fmt_day(buf, now->year, now->month, now->day, 1);
        else *w_hour(buf, now->minute) = 0;
        dirty[n++] = around_line(fb, TOP_RIGHT, 3, 21, 17, buf, now->days ? &F_TEXT : &F_BOLD, now->days ? CYAN : INK, page);
    }
    if (all || was->days != now->days || was->place != now->place || was->other_year != now->other_year ||
        (now->other_year && was->year != now->year)) {
        /* Which day that is, or whose sky it is. */
        char year[8] = "";
        int d = now->days < 0 ? -now->days : now->days;
        p = w_str(buf, now->days > 0 ? "+" : "−");
        p = w_str(w_num(p, d), d == 1 ? T(" día", " day") : T(" días", " days"));
        *p = 0;
        if (now->other_year) *w_num(year, now->year) = 0;
        around_under(fb, now->days ? buf : now->place, year, page, dirty + n);
        n += 2;
    }
    if (all || was->rise != now->rise || was->set != now->set || was->next != now->next) {
        /* The last line and the one over it, which is not there if there is
         * but one of them to say. */
        char line[2][24];
        for (int k = 0; k < 2; k++) {
            int at = k ? now->rise : now->set;
            p = line[k];
            const char *does = !k ? T("se pone ", "sets ") : now->next == 0 ? T("salió ", "rose ") : T("sale ", "rises ");
            if (at >= 0) p = w_hour(w_str(p, does), at);
            else if (at == MOON_NEVER) p = w_str(p, k ? T("no sale", "won't rise") : T("no se pone", "won't set"));
            *p = 0;
        }
        int one = !*line[0];
        for (int k = 0; k < 2; k++) dirty[n++] = around_when(fb, k, line[k ^ one], now->next == (k ^ one) ? INK : INK_2, page);
    }
    *was = *now;
    return n;
}
