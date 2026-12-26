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
typedef struct { short lo[SCR_H], hi[SCR_H]; int y0, y1; } Mask;

typedef struct {
    const char *name;
    u16 face, rim, tick, minor, numeral, hour, minute, second, center, mark;
    u16 decimal;         /* the chronograph's tenths hand and its scale */
} Theme;

enum { NUM_NONE, NUM_ARABIC, NUM_ROMAN };
enum { FONT_5X7, FONT_3X5 };

typedef struct {
    int cx, cy;          /* centre, pixels */
    int r;               /* radius, Q8: the Android DIAL_FILL radius */
    int sides;           /* 0 = round; otherwise a regular polygon, edge on top */
    int hours;           /* hours on the dial: 12 or 24 in the mockup */
    int numerals, font;
    const Theme *theme;
    int alarm_min;       /* minute of the day of an alarm mark, -1 none */
    const char *label;   /* printed on the dial (the date window), or 0 */
    int offset_min;      /* world clock: minutes added to the scene's time */
    int no_seconds;      /* hour and minute hands only (setting the time) */
    int fast;            /* the tenths hand too (the stopwatch) */
    /* Kept by the renderer between frames. */
    u16 ang[HANDS];      /* hour, minute, second, tenths: one turn = 65536 */
    Rect box[HANDS];
} Dial;

/* The page and the UI text, as on the Android app (values-night). */
#define PAGE_BG   HEX(0x10121A)
#define TEXT_1    HEX(0xE8E8E8)
#define TEXT_2    HEX(0x8A93A8)
#define ACCENT    HEX(0x00B8D4)

extern const Theme THEMES[];
extern const int THEME_COUNT;

/* Pixels and rectangles. */
HOT void fill_rect(u16 *fb, Rect r, u16 c);
/* a and b mixed: t of 256 of b. */
/* always_inline: the stroke loop runs from IWRAM, and a blend left behind
 * on the cartridge was a long call out of it for every antialiased pixel. */
static inline __attribute__((always_inline)) u16 blend(u16 dst, u16 src, int a) /* a: 0..256 */
{
    if (a >= 256) return src;
    if (a <= 0) return dst;
    int r = (dst & 31) + ((((src & 31) - (dst & 31)) * a) >> 8);
    int g = ((dst >> 5) & 31) + (((((src >> 5) & 31) - ((dst >> 5) & 31)) * a) >> 8);
    int b = ((dst >> 10) & 31) + (((((src >> 10) & 31) - ((dst >> 10) & 31)) * a) >> 8);
    return (u16)(r | (g << 5) | (b << 10));
}
u16 mix(u16 a, u16 b, int t);
/* The moon's age as a fraction of the month, Q16 (0 new, 32768 full). */
u16 moon_phase(u32 secs);
/* A small moon at (cx, cy), radius r, all Q8: lit and dark parts. */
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
/* Text in the pixel fonts, top-left at (x, y) in pixels. UTF-8: of what is
 * not ASCII, the 5x7 font has Ñ, Á, É, Í, Ó, Ú and the four arrows ←↑→↓. */
void draw_text(u16 *fb, Rect clip, int x, int y, const char *s, int font, u16 c);
int text_width(const char *s, int font);
/* The next character's seven rows in the 5x7 font (bit 4 the left
 * column); advances *s past it. */
const unsigned char *font_rows_5x7(const char **s);
const unsigned char *font_rows(const char **s, int font);
/* A seven-segment number: digits and ':' only. Height h pixels. */
void draw_segments(u16 *fb, Rect clip, int x, int y, int h, const char *s,
                   u16 lit, u16 unlit);
int segments_width(const char *s, int h);
/* The same digits, drawn once and then copied: a digit is fourteen strokes
 * (lit and unlit), and the panel's clock, redrawn every frame while the
 * hands are wound, cost more than a frame in strokes. The strip is a
 * screen-wide buffer (stride SCR_W); a height's twelve glyphs (0-9, ':', '-')
 * take its rows row .. row + h - 1 and segments_strip_width(h) columns.
 * The result is what draw_segments gives over a background of bg. */
int segments_strip_width(int h);
void segments_cache(u16 *strip, int row, int h, u16 lit, u16 unlit, u16 bg);
HOT void segments_blit(u16 *fb, Rect clip, int x, int y, int h, const char *s,
                       const u16 *strip, int row);

/* The dial: everything but the hands, drawn once into the cache. */
void dial_prerender(u16 *fb, const Dial *d);
/* Angles for a time of day; sweep = the second hand glides. */
void dial_angles(const Dial *d, int sec_of_day, int frac_q16, int sweep, u16 out[3]);
/* The bounding box of one hand at an angle. */
Rect hand_box(const Dial *d, int hand, u16 ang);
/* The date window: the rectangle it may cover (wide enough for any label
 * up to eight characters), and the label drawn there over a clean face.
 * Changing the date redraws only this, into the scene without hands. */
Rect dial_label_rect(const Dial *d);
void dial_draw_label(u16 *fb, const Dial *d);
/* All three hands and the centre boss, clipped to clip. */
void dial_draw_hands(u16 *fb, Rect clip, const Dial *d, const u16 ang[HANDS]);
/* The same, drawing only inside the mask. */
void dial_draw_hands_masked(u16 *fb, const Mask *m, const Dial *d, const u16 ang[HANDS]);
/* Which hands a dial has: whether hand h is drawn. */
int dial_has_hand(const Dial *d, int h);
/* A lap's ghost: the three hands where they were, at alpha (of 256), as
 * Android draws them (ClockView.drawLapGhosts). No boss. */
void dial_draw_ghost(u16 *fb, const Dial *d, const u16 ang[3], int alpha);
/* The ten divisions the tenths hand runs against (drawFastScale). */
/* A dot inside the rim at an angle (an alarm's hour, on the hour hand's
 * scale): the marks of what rings in the next turn of the hour hand. */
void dial_draw_mark(u16 *fb, const Dial *d, u16 ang, u16 c);
void dial_draw_fast_scale(u16 *fb, const Dial *d);
/* Text in the 5x7 font, scale times its size, centred on (cx, cy) and
 * turned by ang (65536 a turn, clockwise), antialiased, at alpha. The
 * CHEATER stamp. */
void draw_text_turned(u16 *fb, Rect clip, int cx, int cy, const char *s, int scale,
                      u16 ang, u16 c, int alpha, int font);
/* Adds to the mask every pixel the hand at that angle can touch: what it
 * draws there is exactly what dial_draw_hands draws. */
void hand_mask(const Dial *d, int hand, u16 ang, Mask *out);

void mask_clear(Mask *m);
void mask_add_rect(Mask *m, Rect r);
Rect mask_box(const Mask *m);

/* Fixed point helpers. */
int isin(u16 a);   /* Q14 */
int icos(u16 a);
HOT u32 isqrt(u32 v);

#endif
