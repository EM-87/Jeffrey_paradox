/* deepstory.c — see deepsky.h: what happened at each stop, or is to, once.
 *
 * Most of them are of a world: it comes near, turning slower and slower, and
 * a second later it is struck, or changes. */
#include "deepsky.h"
#include "shape.h"
#include "turns.h"

#define LASTS 5200
#define STRUCK 950                   /* ms */
#define NOT(a) (ALL_OF - (a))
#define SHARE(a, b) ((a) * (b) >> 12)
#define OF_256(a) ((a) >> 4)
#define DARK 0x05070D
#define WHITE 0xF8F8F8
#define AIR 0x9CCBF8

static const Rect ALL = {0, 0, SCR_W, SCR_H};

/* From one moment to another: a share. */
static int over(int t, int from, int to) { return t <= from ? 0 : t >= to ? ALL_OF : deep_eased((t - from) * ALL_OF / (to - from)); }
/* The same, evenly. */
static int even(int t, int from, int to) { return t <= from ? 0 : t >= to ? ALL_OF : (t - from) * ALL_OF / (to - from); }

/* ---- the worlds --------------------------------------------------------------- */

/* tools/gen_deep.py, WORLDS; the old one turns into the living one, the last
 * ice into today, and the one there is to be into a dry one. */
enum { W_MOLTEN, W_OLD, W_ANIMALS, W_DINOSAURS, W_ICE, W_FUTURE, W_MARS, W_MERCURY, W_SATURN, W_URANUS, W_GIANT };

#define T16(deg) ((int)((deg) / 360.0 * 65536.0))
typedef struct {
    signed char stop, body;          /* which planet it is, or the Sun */
    u8 world, radius, night;         /* its map; how large it gets; whether what is in the middle is in the dark */
    int lat, lon;                    /* from over where it is seen, in the end */
    u32 rim;
    int rimmed;                      /* of 256 */
    int at_lat, at_lon;              /* the place it happens at; */
    int rock, mark;                  /* how large what strikes it is, Q8, and what it leaves, pixels */
} Tale;

static const Tale TALES[] = {
    {DEEP_MOON, OR_EARTH, W_MOLTEN, 34, 0, T16(-0.9), T16(-23.3), 0xF07A30, 179, T16(6), T16(-14), 0, 13},
    {DEEP_URANUS, OR_URANUS, W_URANUS, 32, 0, T16(-3.6), T16(-11.7), 0xD0F0F8, 60, T16(8), 0, 2900, 11},
    {DEEP_HELLAS, OR_MARS, W_MARS, 46, 0, T16(-28.4), T16(58), 0xE8A888, 90, T16(-42.4), T16(70.5), 900, 14},
    {DEEP_CALORIS, OR_MERCURY, W_MERCURY, 46, 0, T16(17.3), T16(151.9), 0, 0, T16(31.5), T16(162.7), 900, 13},
    {DEEP_LIFE, OR_EARTH, W_OLD, 46, 0, T16(2), T16(28), 0xF8B070, 150, 0, 0, 0, 0},
    {DEEP_OXYGEN, OR_EARTH, W_OLD, 46, 0, T16(4), T16(-118), AIR, 204, 0, 0, 0, 0},
    {DEEP_VREDEFORT, OR_EARTH, W_OLD, 46, 0, T16(2.3), T16(24.7), AIR, 204, T16(8), T16(34), 520, 6},
    {DEEP_ANIMALS, OR_EARTH, W_ANIMALS, 46, 0, T16(-30), T16(100), AIR, 204, 0, 0, 0, 0},
    {DEEP_RINGS, OR_SATURN, W_SATURN, 30, 0, T16(17.5), 0, 0xF0E0B0, 60, 0, 0, 0, 0},
    {DEEP_CHICXULUB, OR_EARTH, W_DINOSAURS, 46, 0, T16(14.7), T16(-72.3), AIR, 204, T16(24.9), T16(-62.1), 520, 6},
    {DEEP_PEOPLE, OR_EARTH, W_ICE, 46, 1, T16(23.5), T16(-17), AIR, 204, T16(31.9), T16(-8.9), 0, 0},
    {DEEP_ARIZONA, OR_EARTH, W_ICE, 46, 0, T16(20.9), T16(-122.3), AIR, 204, T16(35), T16(-111), 260, 3},
    {DEEP_TEMPLE, OR_EARTH, W_ICE, 46, 1, T16(26), T16(28.8), AIR, 204, T16(37.2), T16(38.9), 0, 0},
    {DEEP_VEGA, OR_EARTH, W_ICE, 30, 0, T16(25), T16(-30), AIR, 204, 0, 0, 0, 0},
    {DEEP_PHOBOS, OR_MARS, W_MARS, 32, 0, T16(17.5), T16(-62), 0xE8A888, 90, 0, 0, 0, 0},
    {DEEP_SEAS, OR_EARTH, W_FUTURE, 46, 0, T16(4), T16(-95), AIR, 204, 0, 0, 0, 0},
    {DEEP_GIANT, OR_SUN, W_GIANT, 29, 0, 0, 0, 0xF8D080, 130, 0, 0, 0, 0},
};

static const Tale *tale_of(int stop)
{
    for (unsigned i = 0; i < sizeof TALES / sizeof *TALES; i++)
        if (TALES[i].stop == stop) return &TALES[i];
    return 0;
}

static Orb orb_of(int world)
{
    return (Orb){.map = deep_maps + (world >> 1) * 128 * 512 + 64 * 512 + (world & 1) * 128 + 64, .colours = deep_dyes + world * 512, .glow = 13};
}

/* The light comes from the upper left; and by night, from behind. */
static const int BY_DAY[3] = {-10140, 8500, 9650}, BY_NIGHT[3] = {-13900, 5000, -7050};

/* It, where it is by then, from the middle; its own is on an even column. */
static void put(const Deep *p, const u16 *mid, int wide, int r, int x, int y)
{
    NEEDS(PART_ORB);
    orb_put(p->fb, mid, wide, r, (p->cx + x) >> 9 << 1, (DEEP_CY + y) >> 8, p->cx >> 8, DEEP_Y, DEEP_R - 1);
}

/* Which way it is by then: sixteen degrees to go, slower and slower. */
static int facing(const Tale *w, int t)
{
    int left = NOT(even(t, 0, LASTS));
    return w->lon + (T16(16) * SHARE(left, left) >> 12);
}

/* What dust there is of what struck it: all round, and then less. */
static int dust(int t) { return SHARE(over(t, 1300, 2950), NOT(over(t, 3550, LASTS) * 5 / 8)); }

/* What it is like by then. */
static void dress(const Tale *w, const DeepScene *k, Orb *o)
{
    int t = k->since;
    switch (w->stop) {
    case DEEP_MOON:
        o->glow = 100;
        o->over = 0x1A0C0A;
        o->covered = OF_256(t < STRUCK ? 2540 : 2540 - SHARE(2540, over(t, STRUCK, STRUCK + 300)) + SHARE(1200, over(t, 3000, LASTS)));
        break;
    case DEEP_LIFE:
        o->turned = OF_256(over(t, 400, 4400));
        o->over = 0xD98F4A;
        o->covered = 80;
        break;
    case DEEP_OXYGEN: {
        int clear = over(t, 500, 4200);
        o->turned = 256;
        o->over = 0xD98F4A;
        o->covered = OF_256(SHARE(2458, NOT(clear)));
        o->rim = deep_mix(0xF8B070, AIR, OF_256(clear));
        break;
    }
    case DEEP_VREDEFORT:
        o->turned = 256;
        o->over = 0x3E3027;
        o->covered = OF_256(SHARE(1640, dust(t)));
        break;
    case DEEP_CHICXULUB:
        o->over = 0x3E3027;
        o->covered = OF_256(SHARE(3200, dust(t)));
        break;
    case DEEP_PEOPLE: case DEEP_VEGA:
        o->turned = 256;
        break;
    case DEEP_TEMPLE:
        o->turned = OF_256(over(t, 600, 4200));
        break;
    case DEEP_SEAS:
        o->turned = OF_256(over(t, 1300, 3600));
        o->over = 0xF4F1EA;
        o->covered = OF_256(SHARE(SHARE(3520, over(t, 300, 1700)), NOT(over(t, 3000, 4900))));
        break;
    case DEEP_GIANT:
        /* The Sun is there already, and has only to be seen closer. */
        o->shines = 1;
        o->over = 0xF07A34;
        o->covered = OF_256(NOT(k->near));
        break;
    }
}

/* ---- what strikes them -------------------------------------------------------------- */

static void place(const Ball *b, const Tale *w, int *x, int *y, int *z)
{
    int at[3];
    ball_at(b, (u32)w->at_lon << 16, w->at_lat, at);
    *x = at[0] * b->r >> 6;
    *y = -at[1] * b->r >> 6;
    *z = at[2];
}

/* Something falls from the upper right, the faster the nearer, to (x, y);
 * how much of the way it has yet. */
static int falling(int t) { int q = even(t, 250, STRUCK); return NOT((SHARE(q, q) + q) >> 1); }

/* The light of it, a ring that goes out over the ground, and what is thrown
 * up: so long after. great: 256, or more, or less. */
static void blow(const Deep *p, int x, int y, int after, int great)
{
    if (after < 800) {
        int left = NOT(even(after, 0, 800)), r = (10 + (30 * NOT(left) >> 12)) * great >> 8;
        deep_glow(p, x, y, r, 0xF8E8C0, OF_256(SHARE(left, left)) * 5 / 4);
        deep_glow(p, x, y, r / 2, WHITE, OF_256(left) * 5 / 4);
    }
    if (after < 1500) {
        int q = over(after, 60, 1500), r = (3 + (40 * q >> 12)) * great;
        if (r < (DEEP_R - 14) * 256) ring_put(p->fb, ALL, p->cx + x, DEEP_CY + y, r, 200, deep_ink(0xF8D8A8), OF_256(NOT(q)) * 5 / 8);
    }
    if (after < 1700) {
        int a = OF_256(NOT(even(after, 500, 1700)));
        for (int i = 0; i < 26; i++) {
            const s8 *m = deep_motes + 3 * i;
            int fast = (110 + m[2] / 2) * great >> 8, out = after * (3400 - after) >> 10;
            deep_dot(p, x + m[0] * fast * out / 14000, y + (m[1] - 30) * fast * out / 14000 + (after * after >> 9), 260, i & 1 ? 0xF8D090 : 0xF08848, a);
        }
    }
}

/* What is left of it on the ground, hot, and then not. */
static void mark(const Deep *p, int x, int y, int z, int r, int after)
{
    int hot = NOT(over(after, 300, 3900)), a = OF_256(over(after, 0, 200));
    u32 ink = hot > 2048 ? deep_mix(0xE8501C, 0xF8E0A0, OF_256(2 * hot - ALL_OF)) : deep_mix(0x241814, 0xE8501C, OF_256(2 * hot));
    if (z < 2000) return;
    deep_patch(p, x, y, 0, 0, z, r, ink, a * 5 / 4);
    deep_patch(p, x, y, 0, 0, z, r * 5 / 8, ink, a);
}

/* ---- things that go round them --------------------------------------------------------- */

/* So many of a ring seen from a little over it, as much as deep, of 256,
 * from one place of it on, so much of it, both of a turn, Q16; those behind
 * the world, or those in front. Turned over by so much, for a world that is. */
static void beads(const Deep *p, int r, int deep, int from, int all, int many, u32 over_by, int front, int size, u32 ink, int a)
{
    int c = cosq(over_by) >> 16, s = sinq(over_by) >> 16;
    for (int i = 0; i < many; i++) {
        u32 at = (u32)(from + all / many * i) << 16;
        int along = mulq30(r, cosq(at)), up = mulq30(r, sinq(at));
        if ((up < 0) != front) continue;
        up = up * deep >> 8;
        deep_dot(p, (along * c + up * s) >> 14, (along * s - up * c) >> 14, size, ink, a);
    }
}

/* Saturn's: by how far out in them, how much there is and how light it is;
 * a half of them, behind it or before. */
HOT_IN(PART_DEEP) static void band_rows(u16 *mid, const u16 *far, const u8 *share, const u16 *ink, int from, int to, int before)
{
    for (int row = 0; row < 20; row++) {
        const u16 *f = far + ((2 * row + 1) * 5 / 3) * DEEP_EDGE;
        u16 *p = mid + (before ? row : -1 - row) * SCR_W;
        for (int x = 0; x < DEEP_EDGE - 10; x++) {
            int d = f[x];
            if (d < from) continue;
            if (d >= to) break;
            if (!share[d]) continue;
            u32 c = spread(ink[d]);
            p[x] = blend_spread(p[x], c, share[d]);
            p[-1 - x] = blend_spread(p[-1 - x], c, share[d]);
        }
    }
}

static void bands(const Deep *p, int r, int t, int before)
{
    /* From how far out to how far, of 256ths of its radius; how light and
     * how thick. */
    static const struct { short from, to; u8 light, much; } BAND[5] = {
        {322, 353, 26, 100}, {353, 399, 150, 216}, {399, 445, 243, 255}, {445, 476, 180, 243}, {488, 528, 115, 192}};
    u8 share[TONES];
    u16 ink[TONES];
    int from = TONES, to = 0;
    for (int i = 0; i < TONES; i++) share[i] = 0;
    for (int k = 0; k < 5; k++) {
        int a = SHARE(over(t, 1500 + 420 * k, 2700 + 420 * k), p->k->near), lo = BAND[k].from * r * 4 >> 8, hi = BAND[k].to * r * 4 >> 8;
        u16 c = deep_ink(deep_mix(0x4A3C2C, 0xF0E4C8, BAND[k].light));
        if (!a) continue;
        for (int i = lo; i < hi && i < TONES; i++) { share[i] = (u8)(BAND[k].much * a >> 15); ink[i] = c; }
        if (lo < from) from = lo;
        to = hi < TONES ? hi : TONES;
    }
    if (!to) return;
    NEEDS(PART_DEEP);
    band_rows(p->mid, deep_far, share, ink, from, to, before);
}

/* What was a moon goes round in pieces, each at its own pace. */
static void pieces(const Deep *p, int r, int t, int front, u32 ink)
{
    int broken = over(t, 1400, 2600), a = SHARE(over(t, 0, 500), NOT(over(t, 3000, 4600)));
    if (!a) return;
    if (t < 1500) beads(p, r * 256 * 476 / 256, 77, T16(200) + t * 5, 1, 1, 0, front, 900, 0xD8D0C0, OF_256(a));
    if (t > 1400) for (int i = 0; i < 60; i++) {
        const s8 *m = deep_motes + 3 * i;
        int out = r * (476 + (m[0] * broken * 3 >> 14)), at = T16(200) + t * 5 + (m[1] * (broken * 2) >> 2) + (m[2] * (t - 1400) >> 8);
        beads(p, out, 77, at, 1, 1, 0, front, 200, ink, OF_256(a) * 3 / 4);
    }
}

/* ---- the one there is by then --------------------------------------------------------------- */

#define FIRE 0xF8A040
/* A fire, at night, that is not still. */
static void fire(const Deep *p, int x, int y, int t)
{
    int a = OF_256(over(t, 700, 1700)), flare = isin((u16)(t * 97)) / 512 + isin((u16)(t * 211)) / 800;
    if (t >= LASTS) flare = 0;
    deep_glow(p, x, y, 11, 0xE06820, a * (120 + flare) >> 8);
    deep_glow(p, x, y, 4, FIRE, a);
    deep_dot(p, x, y, 220, 0xF8F0C0, a);
}

/* The animals there are of a sudden, in the water by the shores. */
static void swimmers(const Deep *p, const Ball *b, int t)
{
    static const u32 HUE[5] = {0xF8C050, 0xF07060, 0xF8F0D0, 0x90F0B0, 0xF098C8};
    int s = sinq((u32)b->lat << 16) >> 16, c = cosq((u32)b->lat << 16) >> 16, lc = cosq(b->lon) >> 16, ls = sinq(b->lon) >> 16;
    for (int i = 0; i < 64; i++) {
        const s8 *m = deep_swimmers + 3 * i;
        int a = OF_256(over(t, 300 + 58 * i, 700 + 58 * i));
        if (!a) break;
        /* To 0° E, to 90° E, up: turned as the world is. */
        int on = (m[0] * lc + m[1] * ls) >> 14, x = (m[1] * lc - m[0] * ls) >> 14;
        int y = (m[2] * c - on * s) >> 14, z = (m[2] * s + on * c) >> 14;
        if (z < 24) continue;
        int stir = isin((u16)(t * 40 + i * 9000)) >> 7;
        deep_dot(p, (x * b->r * 258 >> 7) + (t < LASTS ? stir : 0), -(y * b->r * 258 >> 7), 250, HUE[i % 5], a * z >> 7);
    }
}

/* A world the size of Mars, and then the Moon, out of what it threw up. */
static void theia(const Deep *p, const Tale *w, const Ball *b, int t)
{
    DeepRoom *room = p->room;
    u16 *mid = room->little + LITTLE_WIDE * LITTLE_WIDE / 2 + LITTLE_WIDE / 2;
    Ball small = {.lat = T16(20), .lon = TURN(40), .sun = {BY_DAY[0], BY_DAY[1], BY_DAY[2]}};
    int x, y, z;
    place(b, w, &x, &y, &z);
    if (t < STRUCK) {
        if (room->little_looks != 1) {
            Orb o = orb_of(W_MARS);
            o.rim = 0xF07A30;
            o.rimmed = 120;
            small.r = 18;
            orb_shades(&room->little_dyes, &o);
            orb_dye(&room->little_dyes, &o);
            orb_draw(mid, LITTLE_WIDE, &small, &room->little_dyes, 0, 1);
            room->little_looks = 1;
        }
        int left = falling(t);
        x += 104 * left >> 4;
        y -= 72 * left >> 4;
        put(p, mid, LITTLE_WIDE, 18, x, y);
        return;
    }
    int after = t - STRUCK, mx, my, r = 2 + (7 * over(t, 2300, 3900) >> 12);
    if (after < 3000) mark(p, x, y, z, w->mark + 4, after);
    /* It is not far: and all that is up there goes that way. */
    deep_way(b->r * 256 * 334 / 256, TURN(-52) + (u32)(t - STRUCK) * 90000u, &mx, &my);
    for (int i = 0; i < 56; i++) {
        const s8 *m = deep_motes + 3 * (i + 30);
        int in = over(after, 900 + 22 * i, 1900 + 22 * i), a = OF_256(SHARE(over(after, 40, 400), NOT(over(after, 1500 + 22 * i, 1950 + 22 * i))));
        int out = over(after, 0, 700), dx, dy;
        if (!a) continue;
        deep_way(b->r * (268 + (m[0] + 128) * out / 9000), (u32)i * 76695845u + (u32)after * (90000u + (u32)(m[1] + 127) * 300u), &dx, &dy);
        deep_dot(p, dx + ((mx - dx) * (in >> 4) >> 8), dy + ((my - dy) * (in >> 4) >> 8), 200 + m[2], i & 1 ? 0xF8A050 : 0xE06030, a);
    }
    blow(p, x, y, after, 360);
    if (t > 2300) {
        int cool = over(t, 3300, LASTS);
        u32 looks = 2u | (u32)r << 8 | (u32)(cool >> 7) << 16;
        if (looks != room->little_looks) {
            Orb o = orb_of(W_MERCURY);
            if (!(room->little_looks & 2)) orb_shades(&room->little_dyes, &o);
            o.over = 0xE06028;
            o.covered = OF_256(NOT(cool)) * 7 / 8;
            o.glow = 13 + OF_256(NOT(cool)) / 2;
            small.r = r;
            orb_dye(&room->little_dyes, &o);
            orb_draw(mid, LITTLE_WIDE, &small, &room->little_dyes, 0, 1);
            room->little_looks = looks;
        }
        put(p, mid, LITTLE_WIDE, r, mx, my);
    }
}

/* What turned Uranus over: a ring is what shows it. */
static void overturned(const Deep *p, const Ball *b, int t, int front)
{
    u32 by = TURN(-7) + (u32)((s64)TURN(98) * over(t, STRUCK + 100, STRUCK + 2400) >> 12);
    beads(p, b->r * 256 * 440 / 256, 66, 0, 65536, 96, by, front, 170, 0xB8D8E0, OF_256(p->k->near) * 5 / 8);
    /* And its axis. */
    int x, y;
    if (front) return;
    deep_way(b->r * 256 * 360 / 256, TURN(90) - by, &x, &y);
    x = x * (p->k->near >> 4) >> 8;
    y = y * (p->k->near >> 4) >> 8;
    draw_stroke(p->fb, ALL, p->cx - x, DEEP_CY - y, p->cx + x, DEEP_CY + y, 130, 1, deep_ink(0x7898A8));
}

/* The stars go round the way the axis does, in twenty-six thousand years. */
static void another_pole(const Deep *p, const Ball *b, int t)
{
    int near = OF_256(p->k->near), top = -(b->r * (cosq((u32)b->lat << 16) >> 16) >> 6), tip = -57 * 256;
    int gone = over(t, 500, 2900), x, y;
    /* From the pole up, in dashes. */
    for (int i = 0; i < 5; i++) {
        int from = top + (tip - top) * (2 * i + 1) / 11, to = top + (tip - top) * (2 * i + 2) / 11;
        draw_stroke(p->fb, ALL, p->cx, DEEP_CY + from, p->cx, DEEP_CY + to, 110, 0, mix(deep_ink(DARK), deep_ink(0x88B0D0), near));
    }
    for (int i = 0; i < 40; i++) {
        deep_way(22 * 256, (u32)i * 107374182u, &x, &y);
        deep_dot(p, x + 22 * 256, tip + y * 5 / 16, 130, 0x7088A0, near / 2);
    }
    /* Polaris, which was over it, and Vega, which is to be. */
    deep_way(22 * 256, TURN(180) + (u32)((s64)TURN(179.9) * gone >> 12), &x, &y);
    deep_glow(p, x + 22 * 256, tip + y * 5 / 16, 4, 0xF8E8B0, near * 3 / 4);
    deep_dot(p, x + 22 * 256, tip + y * 5 / 16, 270, 0xF8F0D0, near);
    int shines = OF_256(SHARE(over(t, 2500, 3000), NOT(over(t, 3000, 4600) * 5 / 8)));
    x = 22 * 256 - x;
    deep_glow(p, x, tip - y * 5 / 16, 6 + shines / 24, 0xA8C8F8, near * 3 / 4);
    deep_dot(p, x, tip - y * 5 / 16, 400, WHITE, near);
}

/* Fobos, and what comes of it: a piece of a ring that gets to be all of it. */
static void ring_of_mars(const Deep *p, const Ball *b, int t, int front)
{
    int near = OF_256(p->k->near), apart = over(t, 1500, 4600), out = b->r * (525 - (90 * over(t, 300, 4600) >> 12)), at = T16(-60) + t * 7;
    if (t < 1900) beads(p, out, 77, at, 1, 1, 0, front, 560, 0xC09880, near);
    if (apart) for (int lane = -1; lane <= 1; lane++)
        beads(p, out + lane * 300, 77, at + lane * 900, T16(6) + (int)((s64)T16(354) * apart >> 12), 84 + 10 * lane, 0, front, 190, lane ? 0x9A7060 : 0xD0A088, near * 5 / 8);
}

/* Nothing is left of the Earth but a light on the Sun, and then not that. */
static void swallowed(const Deep *p, int t)
{
    int x, y, in = over(t, 300, 3000);
    if (!p->look.there[OR_EARTH] && in >= ALL_OF) return;
    deep_way((3300 + 30 * 256 - SHARE(3300 + 12 * 256, in)), TURN(-35) + (u32)t * 400000u, &x, &y);
    int a = OF_256(SHARE(p->k->near, NOT(over(t, 2200, 3000))));
    deep_glow(p, x, y, 5, 0xF8F0C0, a);
    deep_dot(p, x, y, 300, WHITE, a);
}

static void world_told(const Deep *p, const Tale *w)
{
    const DeepScene *k = p->k;
    DeepRoom *room = p->room;
    int t = k->since, near = deep_eased(k->near), x = 0, y = 0;
    int r = 2 + ((w->radius - 2) * near >> 12);
    const int *sun = w->night ? BY_NIGHT : BY_DAY;
    Ball b = {.r = r, .lat = w->lat, .lon = (u32)facing(w, t) << 16, .sun = {sun[0], sun[1], sun[2]}};
    Orb o = orb_of(w->world);
    o.rim = w->rim;
    o.rimmed = w->rimmed;
    dress(w, k, &o);
    if (o.shines) { b.sun[0] = b.sun[1] = 0; b.sun[2] = 16384; b.r = r = w->radius; }
    else if (near < ALL_OF) {
        deep_planet(p, w->body, &x, &y);
        x = x * (NOT(near) >> 4) >> 8;
        y = y * (NOT(near) >> 4) >> 8;
    }
    if (room->stop != k->stop) {
        deep_room(room);
        room->stop = (signed char)k->stop;
        orb_shades(&room->dyes, &o);
    }
    /* What it is painted with: so much more of it, or less, or none. */
    int by = o.covered - room->covered, on = o.turned - room->turned, all = r != room->radius;
    by = (by < 0 ? -by : by) + (on < 0 ? -on : on);
    if (room->covered < 0 || by >= 3 || (by && (t >= LASTS || !o.covered)) || o.rim != room->rim) {
        orb_dye(&room->dyes, &o);
        all |= room->covered < 0 || by > 12;
        room->covered = (short)o.covered;
        room->turned = (short)o.turned;
        room->rim = o.rim;
    }
    /* While it grows, all of it anew, and not so fine; and then a fourth of
     * its rows each time. */
    u16 *mid = room->near + NEAR_WIDE * NEAR_WIDE / 2 + NEAR_WIDE / 2;
    if (all) { orb_draw(mid, NEAR_WIDE, &b, &room->dyes, 0, 0); room->radius = r; room->row = 0; }
    else { orb_draw(mid, NEAR_WIDE, &b, &room->dyes, room->row, 4); room->row = (room->row + 3) & 3; }

    if (w->stop == DEEP_URANUS) overturned(p, &b, t, 0);
    if (w->stop == DEEP_RINGS) { bands(p, r, t, 0); pieces(p, r, t, 0, 0xE8D8B8); }
    if (w->stop == DEEP_PHOBOS) ring_of_mars(p, &b, t, 0);
    put(p, mid, NEAR_WIDE, r, x, y);
    if (w->stop == DEEP_URANUS) overturned(p, &b, t, 1);
    if (w->stop == DEEP_RINGS) { bands(p, r, t, 1); pieces(p, r, t, 1, 0xE8D8B8); }
    if (w->stop == DEEP_PHOBOS) ring_of_mars(p, &b, t, 1);
    if (k->near < ALL_OF && w->stop != DEEP_GIANT) return;

    int z;
    place(&b, w, &x, &y, &z);
    if (w->stop == DEEP_MOON) theia(p, w, &b, t);
    else if (w->rock) {
        int after = t - STRUCK, great = w->rock > 2000 ? 300 : w->rock < 300 ? 130 : 220;
        if (after < 0) {
            int left = falling(t), dx = x + (106 * left >> 4), dy = y - (78 * left >> 4);
            if (t > 250) {
                deep_glow(p, dx + 400, dy - 300, 5, 0xE07030, 90);
                deep_dot(p, dx, dy, w->rock, 0x9A8C80, 256);
                deep_dot(p, dx - w->rock / 4, dy - w->rock / 4, w->rock / 2, 0xC8BCB0, 160);
            }
        } else {
            mark(p, x, y, z, w->mark, after);
            blow(p, x, y, after, great);
        }
    }
    if (w->stop == DEEP_ANIMALS) swimmers(p, &b, t);
    if (w->stop == DEEP_PEOPLE || w->stop == DEEP_TEMPLE) fire(p, x, y, t);
    if (w->stop == DEEP_VEGA) another_pole(p, &b, t);
    if (w->stop == DEEP_GIANT) swallowed(p, t);
}

/* ---- the others -------------------------------------------------------------------------------- */

/* The light, on its way. */
static void let_go(const Deep *p, int t)
{
    for (int i = 0; i < 48; i++) {
        const s8 *m = deep_motes + 3 * i;
        int q = even(t, 200 + 62 * i, 2000 + 62 * i), x, y;
        if (q <= 0 || q >= ALL_OF) continue;
        for (int j = 0; j < 4; j++) {
            int out = (6 + (m[2] + 128) / 6) * 256 + (SHARE(q, q) * (DEEP_R - 6) >> 4) - j * (60 + (q >> 3));
            deep_way(out, (u32)i * 1640531527u + (u32)m[0] * 1000000u, &x, &y);
            deep_dot(p, x, y, 210 - 30 * j, WHITE, OF_256(SHARE(over(q, 0, 700), NOT(over(q, 3300, ALL_OF)))) * (4 - j) / 4);
        }
    }
}

/* One among the first, so far off that it is red, and what found it. */
static void a_smudge(const Deep *p, int t, int near)
{
    int a = SHARE(near, over(t, 500, 1400)), x = 23 * 256, y = -20 * 256, q = over(t, 1500, 2500);
    deep_patch(p, x, y, x - 700, y - 500, 9000, 9, 0xB83820, OF_256(a));
    deep_dot(p, x, y, 260, 0xF88860, OF_256(a));
    if (q) ring_put(p->fb, ALL, p->cx + x, DEEP_CY + y, 26 * 256 - (14 * 256 * q >> 12), 130, deep_ink(0x40D8E8), OF_256(SHARE(near, q)) * 3 / 4);
}

/* A small galaxy, and what it leaves on its way into ours. */
static void swallowed_galaxy(const Deep *p, int t, int near)
{
    int in = even(t, 300, 4400);
    for (int i = 70; i >= 0; i--) {
        int at = in - i * 30, x, y, u, v;
        if (at < 0) continue;
        int left = NOT(at), r = 60 * 256 * (SHARE(left, left) + left) / (2 * ALL_OF);
        const s8 *m = deep_motes + 3 * i;
        deep_way(r, TURN(205) + (u32)at * 1100000u, &u, &v);
        v = v * 133 >> 8;
        x = (u * 234 + v * 104) >> 8;
        y = (v * 234 - u * 104) >> 8;
        if (i) deep_dot(p, x + m[0] * i / 7, y + m[1] * i / 9, 170, 0xF0C0E0, OF_256(near) * (90 - i) / 130);
        else {
            int a = OF_256(SHARE(near, NOT(over(t, 3800, 4500))));
            deep_glow(p, x, y, 9, 0xE8A8D8, a);
            deep_dot(p, x, y, 330, 0xF8E8F8, a);
        }
    }
    deep_glow(p, 0, 0, 24, 0xF8E8D0, OF_256(SHARE(over(t, 4000, 4500), NOT(over(t, 4500, LASTS)))));
}

/* A cloud that falls into its middle, all of it going round. */
static void falling_in(const Deep *p, int t, int near)
{
    for (int i = 0; i < 90; i++) {
        const s8 *m = deep_motes + 3 * i;
        int turn = (t + (m[2] + 127) * 24) % 6000, left = NOT(even(turn, 0, 6000)), r = 12 * 256 + (54 * 256 * left >> 12), x, y;
        if (t >= LASTS) break;
        deep_way(r, (u32)m[0] * 33554432u + (u32)turn * (u32)(260000 + 700 * (12 * 256 * 64 / (r >> 2))), &x, &y);
        int a = SHARE(SHARE(near, over(turn, 0, 700)), SHARE(over(NOT(left), 0, 400) , over(LASTS - t, 0, 900)));
        deep_dot(p, x, y, 150 + (m[1] & 63), i % 3 ? 0xE8B080 : 0xF8E0B8, OF_256(a) * 3 / 4);
    }
    /* And Jupiter, before a million years are gone. */
    int x, y, r = 700 * over(t, 2600, 4800) >> 12;
    deep_planet(p, OR_JUPITER, &x, &y);
    if (r > 100) { deep_glow(p, x, y, 6, 0xC08050, OF_256(near) / 2); deep_dot(p, x, y, r, 0xC09A74, OF_256(near)); }
}

/* An orange star, and some of the comets there are that far out. */
static void passer_by(const Deep *p, int t, int near)
{
    int x = -78 * 256 + (int)((s64)156 * 256 * even(t, 200, 5000) >> 12), y = -46 * 256 + (x >> 8) * (x >> 8) * 256 / 420;
    deep_glow(p, x, y, 13, 0xE07828, OF_256(near) * 5 / 8);
    deep_glow(p, x, y, 5, 0xF8B060, OF_256(near));
    deep_dot(p, x, y, 420, 0xF8E8C8, OF_256(near));
    for (int i = 0; i < 9; i++) {
        /* From where it goes by, one after another. */
        int from = 900 + 380 * i, gone = even(t, from, from + 2600), sx = (-58 + 14 * i) * 256, sy = -(int)isqrt((u32)(66 * 66 - (sx >> 8) * (sx >> 8))) * 256;
        int a = OF_256(SHARE(near, SHARE(over(gone, 0, 500), NOT(over(gone, 3000, ALL_OF)))));
        if (!a) continue;
        for (int j = 5; j >= 0; j--) {
            int q = SHARE(gone, gone) - j * 45;
            if (q < 0) continue;
            q = q * 5 / 6;
            deep_dot(p, sx - (int)((s64)sx * q >> 12) + (q * (i & 1 ? 9 : -9) >> 4), sy - (int)((s64)sy * q >> 12), j ? 150 : 240, 0xC8E0F0, a * (6 - j) / 6);
        }
    }
}

/* The Moon goes before the Sun, and there is some of it left all round. */
static void not_quite(const Deep *p, int t, int near)
{
    int q = over(t, 700, 3300), x = (int)((s64)62 * 256 * NOT(q) >> 12), y = -x / 5;
    if (near < ALL_OF) x += (int)((s64)90 * 256 * NOT(near) >> 12);
    int far = (int)isqrt((u32)((x >> 4) * (x >> 4) + (y >> 4) * (y >> 4))) << 4;
    if (far > (DEEP_R - 22) * 256) return;
    /* The Earth has some light on it yet. */
    disc_put(p->fb, ALL, p->cx + x, DEEP_CY + y, 21 * 256, deep_ink(0x0A0C14), 256);
}

/* A round thing seen from the side: so many rows, each as wide as it is there
 * and as it has turned. */
static void a_side(const Deep *p, int x, int y, int r, int wide, int thick, u16 c)
{
    for (int j = -r; j < r; j++) {
        int half = (int)isqrt((u32)(4 * r * r - (2 * j + 1) * (2 * j + 1)) << 14), w = (half * wide >> 8) + thick;
        draw_stroke(p->fb, ALL, x - w, y + j * 256 + 128, x + w, y + j * 256 + 128, 128, 0, c);
    }
}

/* To say which of the two, there is a coin in the air. */
static void a_coin(const Deep *p, int t, int near)
{
    /* Over and over, slower and slower, and it comes to rest on its edge. */
    if (near < ALL_OF) return;
    int left = NOT(even(t, 600, LASTS)), gone = NOT(left);
    u32 at = TURN(90) + (u32)(SHARE(left, left) * 3) * 1048576u;
    int c = cosq(at) >> 22, wide = c < 0 ? -c : c, x = p->cx + 27 * 256, up = SHARE(left, gone) * 4;
    int y = DEEP_CY + 42 * 256 - (up * 34 >> 4), r = 12 * over(t, 400, 700) >> 12;
    u16 face = deep_ink(c > 0 ? 0xE8C060 : 0xD0A848), dark = deep_ink(0x8A6424);
    a_side(p, x, y, r, wide, 220, dark);
    a_side(p, x, y, r - 2, wide, 0, face);
    if (wide < 60 || r < 12) return;
    /* Heads, one galaxy; tails, two. */
    if (c > 0) { a_side(p, x, y, 5, wide * 9 / 8, 0, dark); a_side(p, x, y, 2, wide, 0, face); }
    else for (int k = -1; k <= 1; k += 2) a_side(p, x + k * 1050 * wide / 256, y + k * 512, 3, wide, 0, dark);
}

/* It beats, it is so small; and goes out. */
static void last_star(const Deep *p, int t, int near)
{
    int left = NOT(over(t, 2600, 4400)), beat = isin((u16)(t * 80)) >> 8, a = SHARE(p->look.last_star, NOT(SHARE(near, NOT(left))));
    if (t > 4400) beat = 0;
    deep_glow(p, 14 * 256, -9 * 256, 15, 0xA02010, OF_256(a) * (180 + beat) >> 8);
    deep_glow(p, 14 * 256, -9 * 256, 6, 0xE05028, OF_256(a) * (200 + beat) >> 8);
    deep_dot(p, 14 * 256, -9 * 256, 300, 0xF8B890, OF_256(a));
}

/* What the planets were, in grains, and those in nothing. */
static void undone(const Deep *p, int t, int near)
{
    int out = over(t, 900, 4600), a = OF_256(SHARE(near, SHARE(over(t, 700, 1200), NOT(over(t, 2600, 4800)))));
    if (!a) return;
    for (int b = OR_MARS; b <= OR_NEPTUNE; b++) {
        int x, y, r = ORRERY_INK[b];
        u32 ink = (u32)(r & 31) << 19 | (u32)(r >> 5 & 31) << 11 | (u32)(r >> 10 & 31) << 3;
        deep_planet(p, b, &x, &y);
        for (int i = 0; i < 26; i++) {
            const s8 *m = deep_motes + 3 * ((b * 26 + i) % MOTES);
            int far = 2 + (out * 22 >> 12);
            deep_dot(p, x + m[0] * far, y + m[1] * far, 160, ink, a);
        }
    }
}

/* ---- between them all ------------------------------------------------------------------------------ */

void story_look(Deep *p)
{
    const DeepScene *k = p->k;
    DeepLook *d = &p->look;
    int near = k->near, t = k->since;
    if (k->told == DEEP_LAST_HOLE && k->s > DEEP_LAST_HOLE * A_STOP) d->flash = d->hole = 0;
    if (!k->stop) return;
    if ((tale_of(k->stop) && k->stop != DEEP_GIANT) || k->stop == DEEP_ECLIPSE) {
        /* What is in the sky goes down for it, but for the stars. */
        for (int b = 0; b < OR_BODIES; b++) d->there[b] = SHARE(d->there[b], NOT(near));
        d->sun = SHARE(d->sun, NOT(near));
        d->disc = SHARE(d->disc, NOT(near));
    }
    switch (k->stop) {
    case DEEP_SUN:
        if (t < 1300) d->sun = SHARE(d->sun, NOT(near * 7 / 8));
        break;
    case DEEP_DWARF:
        d->veil = SHARE(d->veil, NOT(SHARE(near, NOT(over(t, 0, LASTS))) / 5));
        break;
    case DEEP_MATTER:
        /* They are there yet, to begin with. */
        for (int b = OR_MARS; b <= OR_NEPTUNE; b++) d->there[b] = SHARE(near, NOT(over(t, 800, 1500)));
        d->adrift = 0;
        break;
    case DEEP_LAST_HOLE:
        d->hole_size = SHARE(d->hole_size, NOT(over(t, 500, 2900)));
        if (t > 2900) { d->hole = 0; d->flash = SHARE(over(t, 2900, 2990), NOT(over(t, 2990, 4600))); }
        break;
    }
}

void story_tones(Deep *p)
{
    const DeepScene *k = p->k;
    u32 *tone = p->room->tone;
    int near = k->near, t = k->since;
    switch (k->stop) {
    case DEEP_BEGINNING:
        /* Everywhere at once, and none of it still. */
        for (int i = 0; i < 4; i++) {
            int q = even(t, 300 + 700 * i, 1900 + 700 * i), at = q * (DEEP_R + 8) >> 10, a = OF_256(SHARE(4 * q < ALL_OF ? 4 * q : ALL_OF, NOT(q))) * 7 / 8;
            tone_slope(tone, at - 34, at, 0xA8B8E8, 0, a);
            tone_slope(tone, at, at + 34, 0xA8B8E8, a, 0);
        }
        break;
    case DEEP_SUN: {
        /* It lights. */
        int lit = SHARE(over(t, 1250, 1400), NOT(over(t, 1400, 2900)));
        tone_soft(tone, 0, 160 + (lit >> 6), 0xF8F0D0, OF_256(lit));
        break;
    }
    case DEEP_ECLIPSE: {
        int r = ORRERY_SUN + SHARE(24 * 256 - ORRERY_SUN, near), all = OF_256(near), ring = SHARE(over(t, 2900, 3300), NOT(over(t, 3300, LASTS) * 5 / 8));
        tone_soft(tone, r >> 6, (r + (18 + (16 * ring >> 12)) * 256) >> 6, 0xF8D890, all * (90 + (110 * ring >> 12)) >> 8);
        tone_disc(tone, r, 0xF8E090, all);
        break;
    }
    }
}

void story_told(Deep *p)
{
    const DeepScene *k = p->k;
    const Tale *w = tale_of(k->stop);
    int t = k->since, near = k->near;
    if (p->look.last_star && k->stop != DEEP_LAST_STAR) last_star(p, 0, 0);
    if (w) world_told(p, w);
    switch (k->stop) {
    case DEEP_FIRST_LIGHT: let_go(p, t); break;
    case DEEP_FIRST_GALAXIES: a_smudge(p, t, near); break;
    case DEEP_SWALLOWED: swallowed_galaxy(p, t, near); break;
    case DEEP_SUN: falling_in(p, t, near); break;
    case DEEP_GLIESE: passer_by(p, t, near); break;
    case DEEP_ECLIPSE: not_quite(p, t, near); break;
    case DEEP_ANDROMEDA: a_coin(p, t, near); break;
    case DEEP_LAST_STAR: last_star(p, t, near); break;
    case DEEP_MATTER: undone(p, t, near); break;
    }
}

int deep_lasts(int stop) { return stop == DEEP_DARK ? 600 : LASTS; }

int deep_heard(int stop, int from, int to)
{
    static const struct { signed char stop; short at; u8 what; } HEARD[] = {
        {DEEP_FIRST_GALAXIES, 2400, DEEP_GLASS}, {DEEP_SWALLOWED, 4300, DEEP_GLASSES}, {DEEP_SUN, 1250, DEEP_GLASSES},
        {DEEP_MOON, STRUCK, DEEP_GREAT_BLOW}, {DEEP_MOON, 3900, DEEP_GLASS}, {DEEP_URANUS, STRUCK, DEEP_GREAT_BLOW},
        {DEEP_HELLAS, STRUCK, DEEP_BLOW}, {DEEP_CALORIS, STRUCK, DEEP_BLOW}, {DEEP_VREDEFORT, STRUCK, DEEP_BLOW},
        {DEEP_ANIMALS, 1200, DEEP_GLASS}, {DEEP_ANIMALS, 2200, DEEP_GLASS}, {DEEP_ANIMALS, 3300, DEEP_GLASSES},
        {DEEP_RINGS, 1400, DEEP_BLOW}, {DEEP_RINGS, 4200, DEEP_GLASSES}, {DEEP_CHICXULUB, STRUCK, DEEP_GREAT_BLOW},
        {DEEP_ARIZONA, STRUCK, DEEP_BLOW}, {DEEP_VEGA, 2850, DEEP_GLASS}, {DEEP_PHOBOS, 4400, DEEP_GLASSES},
        {DEEP_ECLIPSE, 3200, DEEP_GLASSES}, {DEEP_GIANT, 2900, DEEP_BLOW}, {DEEP_LAST_STAR, 4300, DEEP_LOW},
        {DEEP_LAST_HOLE, 2900, DEEP_GREAT_BLOW}};
    for (unsigned i = 0; i < sizeof HEARD / sizeof *HEARD; i++)
        if (HEARD[i].stop == stop && HEARD[i].at > from && HEARD[i].at <= to) return HEARD[i].what;
    return DEEP_NOTHING;
}
