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
 *   F_NOTE   capitals of 11: what somebody wrote
 *   F_NUM    the dial's numerals (Arabic and Roman)
 *   F_MID, F_LIGHT, F_BIG  times: digits, and little else
 *   F_CUT, F_CUT_L  what is cut in stone: a sundial's hours, its calendar
 *            and what is over it (capitals only)
 *   F_SEG, F_SEG_S, F_SEG_L  the chronographs' seven bars, 01':23":45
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

extern const Font F_TINY, F_SMALL, F_TEXT, F_BOLD, F_NOTE, F_NUM, F_MID, F_DAY, F_LIGHT, F_BIG, F_CUT, F_CUT_L;
extern const Font F_SEG, F_SEG_S, F_SEG_L;
extern const Font F_ICON, F_DOCK, F_ICON_BIG, F_KEYS, F_BELL;
/* What does not stand upright, as pictures drawn from the middle of its
 * dial (icon_put): the mottoes, by number from 1, and ENGRAVED_*. */
extern const Font F_MOTTO, F_ENGRAVED, F_MOON;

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

/* A text of more than one line, broken at its spaces: where the line that
 * starts at s ends, room pixels wide (*next: where the one after it starts,
 * or 0 if there is none); how many there are; and drawn, the first line's
 * baseline at y and the others so many pixels under one another, at most so
 * many of them, the last cut with an ellipsis if there are more. In the
 * middle: around x, and not from it. Returns how many it drew. */
const char *text_break(const Font *f, const char *s, int room, const char **next);
int text_lines(const Font *f, const char *s, int room);
int text_wrap(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c, int room, int leading, int most, int mid);

/* One icon (icontab.h), its box centred on (cx, cy). */
void icon_put(u16 *fb, Rect clip, int cx, int cy, int icon, const Font *f, u16 c, int alpha);

/* A numeral of the nocturnal's ring (I, V, X), its middle at (cx, cy), Q8,
 * leaning ang clockwise (65536 a turn), a quarter of one at most either way:
 * every letter is kept at every orientation (tools/gen_fonts.py). */
void numeral_turned(u16 *fb, Rect clip, int cx, int cy, const char *s, u16 ang, u16 c);

/* The same coverage handed out pixel by pixel instead of blended: for the
 * hints, which are sprites (gba/hints.c). a is 1 to 15. */
typedef void (*TextPlot)(void *to, int x, int y, int a);
int text_plot(TextPlot plot, void *to, int x, int y, const char *s, const Font *f);
void icon_plot(TextPlot plot, void *to, int cx, int cy, int icon, const Font *f);

/* The next character of a UTF-8 string, advancing it; 0 at the end. */
int utf8_next(const char **s);

#ifndef __arm__
/* For the tests, not on the console: the lines that did not fit, for they
 * were cut or went over a side of where they were put; those put on top of
 * another; and the last of either, and that other. */
extern int text_cuts, text_overs;
extern char text_bad[2][80];
/* How well the faintest line since the last time it was asked can be told
 * from what is under it, in hundredths: 100 not at all, 2100 black on white
 * (the contrast ratio of the WCAG); and what it said. */
enum { TEXT_CLEAR = 2100 };
int text_clarity(void);
extern char text_faintest[80];
void text_forget(void);          /* there are none on any screen */
void text_cut(const char *s);    /* and one more that was cut */
#endif

#endif
