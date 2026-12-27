/* text.h — Roboto and the app's icons, on 240 pixels.
 *
 * The faces are rasterised beforehand (tools/gen_fonts.py): four bits of
 * coverage a pixel, and the small ones at four places within the pixel, so
 * that a line is set to the quarter pixel with the typeface's own widths.
 * Each face is used for one thing and there are no others:
 *
 *   F_TINY   capitals of 6: the days of the week, what a button does
 *   F_SMALL  capitals of 7: what is said about something
 *   F_TEXT   capitals of 8: what things are called
 *   F_BOLD   capitals of 9: the title of a screen
 *   F_NUM    the dial's numerals (Arabic and Roman)
 *   F_MID, F_BIG  times: digits, and little else
 *   F_SERIF  what is cut in stone or brass (capitals only)
 *   F_CUT    the same, smaller: a sundial's hours
 *   F_SEG, F_SEG_S  the chronographs' seven bars, 01':23":45
 *
 * and the icons, which are glyphs like any other (icontab.h): F_ICON at 11
 * pixels, F_DOCK at 14, F_ICON_BIG at 17; F_KEYS, the console's buttons;
 * F_BELL, the parts of the bell that rings (shape.h, bell_colour).
 *
 * Text is UTF-8. A character a face does not have is left out. */
#ifndef TEXT_H
#define TEXT_H

#include "render.h"
#include "icontab.h"

typedef struct { u32 off; signed char x, y; u8 w, h; } Glyph;  /* y: rows above the baseline */
typedef struct {
    const u16 *codes, *adv;      /* what it has, in order; widths, 1/64 of a pixel */
    const Glyph *glyphs;         /* phases of each */
    short n;
    u8 phases, cap;              /* the height of a capital */
} Font;

extern const Font F_TINY, F_SMALL, F_TEXT, F_BOLD, F_NUM, F_MID, F_BIG, F_SERIF, F_CUT;
extern const Font F_SEG, F_SEG_S;
extern const Font F_ICON, F_DOCK, F_ICON_BIG, F_KEYS, F_BELL;

/* How wide a line is, in Q8 pixels, and in whole ones, rounded up. */
int text_wide(const Font *f, const char *s);
static inline int text_px(const Font *f, const char *s) { return (text_wide(f, s) + 255) >> 8; }

/* A line with its left end at x (Q8) and its baseline on the bottom edge
 * of row y - 1 (so that a capital of a face stands on y - cap .. y - 1),
 * blended over what is there, alpha of 256. Returns where it ends. */
int text_put(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c, int alpha);

/* The three ways of placing one, x in pixels. */
void text_left(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c);
void text_mid(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c);
void text_right(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c);
/* As text_left, cut with an ellipsis if it is wider than room pixels. */
void text_fit(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c, int room);

/* One icon (icontab.h), its box centred on (cx, cy). */
void icon_put(u16 *fb, Rect clip, int cx, int cy, int icon, const Font *f, u16 c, int alpha);

/* A line turned by ang (65536 a turn, clockwise), its middle at (cx, cy),
 * Q8, both along it and up and down (the middle of a capital), scale of
 * 256 its size; sampled from the face's own coverage. For what is engraved
 * round a ring, and drawn once. */
void text_turned(u16 *fb, Rect clip, int cx, int cy, const char *s, const Font *f,
                 int scale, u16 ang, u16 c, int alpha);

/* A line round the top of a circle, a letter at a time, each turned to it:
 * r (Q8) is where the middle of the capitals goes. */
void text_arc(u16 *fb, Rect clip, int cx, int cy, int r, const char *s, const Font *f,
              int scale, u16 c, int alpha);

/* The same coverage handed out pixel by pixel instead of blended: for the
 * hints, which are sprites (gba/hints.c). a is 1 to 15. */
typedef void (*TextPlot)(void *to, int x, int y, int a);
int text_plot(TextPlot plot, void *to, int x, int y, const char *s, const Font *f);
void icon_plot(TextPlot plot, void *to, int cx, int cy, int icon, const Font *f);

/* The next character of a UTF-8 string, advancing it; 0 at the end. */
int utf8_next(const char **s);

#endif
