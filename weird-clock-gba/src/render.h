/* render.h — the mockup's drawing core.
 *
 * Plain C99 with no idea it is on a GBA: the same code fills a 240x160
 * RGB555 buffer for the host tool (which writes PNGs) and for the ROM
 * (which copies it to the screen). Everything is integer: coordinates are
 * Q8 (1/256 of a pixel), sines are Q14 from a table, and there is no
 * floating point anywhere, because the GBA has no FPU.
 *
 * Antialiasing is by coverage: each shape knows, for a pixel centre, how
 * far it is from its edge, and blends its colour over what is there by
 * that much. That is why the mockup draws in RGB555 (mode 3) rather than
 * in a 256-colour palette: a palette cannot blend a red second hand over a
 * white minute hand. What that costs in memory is in PLAN.md.
 */
#ifndef RENDER_H
#define RENDER_H

/* The inner loop of every drawing, on the GBA, lives in the 32 KB of
 * internal WRAM as ARM code: 32-bit and without wait states, where the
 * cartridge is a 16-bit bus with them. long_call because WRAM is further
 * from the cartridge than a branch reaches. Nothing on the host, and
 * nothing with NO_IWRAM, to measure the difference. */
#if defined(__arm__) && !defined(NO_IWRAM)
#define HOT __attribute__((section(".iwram"), target("arm"), noinline, long_call))
#else
#define HOT
#endif
/* The same for what only that calls: a plain branch reaches it. */
#if defined(__arm__) && !defined(NO_IWRAM)
#define HOT_NEAR __attribute__((section(".iwram"), target("arm"), noinline))
#else
#define HOT_NEAR
#endif
/* And the inner loops of one card alone, which take turns at the same place
 * there (gba.ld): whoever calls one of a part's says NEEDS(part) first, and
 * it is brought in if it is not the one that is (gba/parts.c). */
enum { PART_NONE, PART_DIGITS, PART_SUNDIAL, PART_EARTH, PART_MOON, PART_SAND, PART_DAWN, PART_MAP, PART_PLANETS, PART_SPIN, PART_ORB, PART_DEEP, PART_ASIDE, PARTS };
#if defined(__arm__) && !defined(NO_IWRAM)
#define HOT_IN(part) __attribute__((section(".part." #part), target("arm"), noinline, long_call))
#define HOT_NEAR_IN(part) __attribute__((section(".part." #part), target("arm"), noinline))
void part_in(int part);
#define NEEDS(part) part_in(part)
#else
#define HOT_IN(part)
#define HOT_NEAR_IN(part)
#define NEEDS(part) ((void)0)
#endif
/* Big buffers go to the 256 KB of external RAM; the 32 KB inside are for
 * the stack and the code that has to be fast. */
#if defined(__arm__)
#define EWRAM_BSS __attribute__((section(".ewram"), aligned(4)))
#else
#define EWRAM_BSS
#endif

#include "types.h"

#define SCR_W 240
#define SCR_H 160
#define Q8 256

/* 0xRRGGBB to the GBA's 15-bit colour (blue in the high bits). */
#define HEX(c) ((u16)(((((c) >> 3) & 31) << 10) | (((((c) >> 8) & 255) >> 3) << 5) | ((((c) >> 16) & 255) >> 3)))

typedef struct { int x0, y0, x1, y1; } Rect;  /* pixels, half-open */

/* Hour, minute, second, and the chronograph's tenths. */
enum { HAND_HOUR, HAND_MINUTE, HAND_SECOND, HAND_FAST, HANDS };

/* A region made of one run of pixels per row, lo..hi inclusive (lo > hi:
 * none), between rows y0 and y1. What the hands cover: winding, all three
 * move every frame across most of the dial, and their bounding rectangle
 * is twenty thousand pixels to restore and copy where the hands are two
 * thousand. */
typedef struct { short lo[SCR_H], hi[SCR_H]; int y0, y1; } __attribute__((aligned(4))) Mask;

typedef struct {
    u16 face, rim, tick, minor, numeral, hour, minute, second, center;
    u16 decimal;         /* the chronograph's tenths hand and its scale */
    u16 am, pm;          /* a mark of the first half of the day, and of the second */
} Theme;

enum { NUM_NONE, NUM_ARABIC, NUM_ROMAN };

/* The sky, small, on the lower half of the dial (SkyGlyph): the sun while
 * it is up, the moon and its phase when it is not, and in between the sun
 * going down through the horizon, sunk 0 to 256. */
enum { SKY_OFF, SKY_SUN, SKY_SETTING, SKY_MOON };
typedef struct { u8 kind; short sunk; u16 phase; } DialSky;

/* What a mark outside the rim is. */
enum { MARK_ALARM, MARK_REMINDER };

typedef struct {
    int cx, cy;          /* centre, pixels */
    int r;               /* radius, Q8, of the round dial: a polygon's corners
                          * are further out (ClockView.shapeBoost) */
    int sides;           /* 0 = round; otherwise a regular polygon, edge on top */
    int hours;           /* hours on the dial: 12 or 24 */
    int numerals;
    const Theme *theme;
    const char *label;   /* the date, over the centre, or 0 */
    int no_seconds;      /* hour and minute hands only (setting the time) */
    int fast;            /* the tenths hand too (the stopwatch) */
    int watch;           /* a stopwatch's case: the crown and the two pushers */
    DialSky sky;
    /* Kept by the renderer between frames. */
    u16 ang[HANDS];      /* hour, minute, second, tenths: one turn = 65536 */
    Rect box[HANDS];
} Dial;

/* What everything is painted in, by the part each colour plays: the app's
 * own (res/values-night/colors.xml), and by day its other ones, for ink on
 * paper (res/values). Screens name the part (here, and in shape.h), never
 * the colour; and one of the two is on. */
typedef struct {
    u16 page, digits, ink, ink_2, ink_3, accent;
    u16 card, card_line, card_up, pill;
    u16 cyan, primary, on_primary, primary_box, on_box, quiet_box, knob;
    u16 red, morning, evening, amber, gold;
    u16 minor, moon_lit, moon_dark;
    u16 paper, paper_fold, paper_ink, paper_ink_2;      /* a note's */
} Paint;
extern const Paint PAINTS[2];
extern const Paint *paint;
#define DAYLIT (paint != PAINTS)
void paint_take(int daylit);

#define PAGE_BG   (paint->page)
#define ACCENT    (paint->accent)

extern const Theme THEMES[];
extern const int THEME_COUNT;
/* The first of them is the night's; and by day it is the last, its twin. */
const Theme *theme_worn(int theme);

/* Pixels and rectangles. */
HOT void fill_rect(u16 *fb, Rect r, u16 c);
/* a and b mixed: t of 256 of b. */
/* All three channels in one multiplication: red and blue in the low half of
 * a word and green in the high one, with five free bits over each, and the
 * share in thirty-seconds, which is all that a channel of five bits can
 * tell. always_inline: the stroke loop runs from IWRAM, and a blend left
 * behind on the cartridge was a long call out of it for every antialiased
 * pixel. */
#define SPREAD 0x03E07C1Fu
static inline __attribute__((always_inline)) u32 spread(u16 c) { return (c | (u32)c << 16) & SPREAD; }
/* share: 0..32, of ink, which is a colour spread. */
static inline __attribute__((always_inline)) u16 blend_spread(u16 dst, u32 ink, int share)
{
    u32 d = spread(dst);
    d = (d + (((ink - d) * (u32)share + 0x02004010u) >> 5)) & SPREAD;      /* and a half, each */
    return (u16)(d | d >> 16);
}
static inline __attribute__((always_inline)) u16 blend(u16 dst, u16 src, int a) /* a: 0..256 */
{
    if (a >= 252) return src;
    if (a < 4) return dst;
    return blend_spread(dst, spread(src), (a + 4) >> 3);
}
u16 mix(u16 a, u16 b, int t);
/* A small moon at (cx, cy), radius r, all Q8, in a phase (moonsky.h): lit
 * and dark parts. */
void draw_moon(u16 *fb, Rect clip, int cx, int cy, int r, u16 phase, u16 lit, u16 dark);
void copy_rect(u16 *dst, const u16 *src, Rect r);
Rect rect_union(Rect a, Rect b);
/* Inline, because the stroke loop calls them and it may be running from a
 * part of memory that cannot reach the cartridge with a plain branch. */
static inline int rect_empty(Rect r) { return r.x0 >= r.x1 || r.y0 >= r.y1; }
static inline Rect rect_clip(Rect a, Rect b)
{
    Rect c = { a.x0 > b.x0 ? a.x0 : b.x0, a.y0 > b.y0 ? a.y0 : b.y0,
               a.x1 < b.x1 ? a.x1 : b.x1, a.y1 < b.y1 ? a.y1 : b.y1 };
    return c;
}

/* A stroke from A to B (Q8) of half-width hw (Q8), round or square ends. */
HOT void draw_stroke(u16 *fb, Rect clip, int ax, int ay, int bx, int by, int hw,
                     int round, u16 c);
/* The dial: everything but the hands, drawn once into the cache. Its
 * proportions are ClockView's, on the circle that fits inside it. */
void dial_prerender(u16 *fb, const Dial *d);
/* How far from the centre it reaches, pixels: rim, case and marks. */
int dial_reach(const Dial *d);
/* And how far to either side its edge is, so many rows up or down from it; or
 * a line round it, so many pixels outside. */
int dial_half(const Dial *d, int out, int dy);
/* Angles for a time of day; sweep = the second hand glides. */
void dial_angles(const Dial *d, int sec_of_day, int frac_q16, int sweep, u16 out[3]);
/* The bounding box of one hand at an angle. */
Rect hand_box(const Dial *d, int hand, u16 ang);
/* The date: the rectangle it may cover, and the label drawn there over a
 * clean face. Changing the date redraws only this, into the scene without
 * hands. And the same of the little sky. */
Rect dial_label_rect(const Dial *d);
void dial_draw_label(u16 *fb, const Dial *d);
Rect dial_sky_rect(const Dial *d);
void dial_draw_sky(u16 *fb, const Dial *d);
/* The pusher that starts and stops it, lit while it runs. */
Rect dial_pusher_rect(const Dial *d);
void dial_draw_pusher(u16 *fb, const Dial *d, int running);
/* All three hands and the centre boss, clipped to clip. */
void dial_draw_hands(u16 *fb, Rect clip, const Dial *d, const u16 ang[HANDS]);
/* The same, drawing only inside the mask. */
void dial_draw_hands_masked(u16 *fb, const Mask *m, const Dial *d, const u16 ang[HANDS]);
/* Which hands a dial has: whether hand h is drawn. */
int dial_has_hand(const Dial *d, int h);
/* A lap's ghost: the three hands where they were, at alpha (of 256), as
 * Android draws them (ClockView.drawLapGhosts). No boss. */
void dial_draw_ghost(u16 *fb, const Dial *d, const u16 ang[3], int alpha);
/* A dot outside the rim at an angle (an alarm's hour, on the hour hand's
 * scale): what rings in the next turn of the hour hand. A reminder's is
 * hollow. */
void dial_draw_mark(u16 *fb, const Dial *d, u16 ang, int kind, u16 c);
/* The ten divisions the tenths hand runs against (drawFastScale). */
void dial_draw_fast_scale(u16 *fb, const Dial *d);
/* A dial the size of a coin, whole: an alarm's hour in a list. */
void dial_draw_coin(u16 *fb, Rect clip, int cx, int cy, int r, int minute_of_day, int faint);
/* Another clock's, beside the clock's own: of its theme, its shape and its
 * hours, half pixels either side of (cx, cy), with no figures and no second
 * hand; its face lighter by day. And its two hands, over it. */
void dial_draw_mini(u16 *fb, const Dial *like, int cx, int cy, int half, int day);
void dial_draw_mini_hands(u16 *fb, const Dial *like, int cx, int cy, int half, int minute_of_day);
/* ---- what the last night of a year puts on it (newyear.h) ----
 * The middle of the numeral on the k-th twelfth of the round, 0 on top, or
 * of where it would be, Q8; what that numeral takes, or nothing if there is
 * none; and how far from the centre the marks round the edge begin, Q8. */
void dial_twelfth(const Dial *d, int k, int *x, int *y);
Rect dial_numeral_rect(const Dial *d, int k);
int dial_marks_from(const Dial *d);
int dial_apothem(const Dial *d);
/* Of each column of the screen, the first row and the last that are so far
 * within the rim, Q8; or 1 and 0. */
void dial_room(const Dial *d, int in, u8 top[SCR_W], u8 foot[SCR_W]);
/* What lies at the bottom of the case, so deep, Q8: what it takes of the
 * screen, and it, over everything but the rim. shade: of its rows, the
 * lowest the last. bump: how much higher it is than level, Q6, over and
 * over, no more than two pixels. */
Rect dial_lying_rect(const Dial *d, int depth);
void dial_draw_lying(u16 *fb, const Dial *d, int depth, const u16 shade[16], const s8 bump[64]);

/* Adds to the mask every pixel the hand at that angle can touch: what it
 * draws there is exactly what dial_draw_hands draws. */
void hand_mask(const Dial *d, int hand, u16 ang, Mask *out);

HOT void mask_clear(Mask *m);
void mask_add_rect(Mask *m, Rect r);
Rect mask_box(const Mask *m);

/* Fixed point helpers. */
int isin(u16 a);   /* Q14 */
int icos(u16 a);
HOT u32 isqrt(u32 v);

#endif
