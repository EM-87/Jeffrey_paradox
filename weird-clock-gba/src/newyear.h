/* newyear.h — the last night of a year, on the clock (NewYear.kt,
 * PuertaDelSol.kt).
 *
 * It snows on it all the thirty-first of December. In the last twelve
 * minutes the hours of the dial turn into grapes, one a minute, as they are
 * counted out on a plate; the ball comes down the hands, both on the twelve
 * by then and its mast; the quarters go, that are not to be eaten to; and at
 * each of the twelve strokes there is a grape less. The strokes, the pitch
 * of the bells and the time between them are the Puerta del Sol's, in
 * Madrid, measured on the phone from three broadcasts.
 *
 * All of it goes by how long ago the year began, in milliseconds: from the
 * first of the twelve, and before it less than nothing.
 *
 * That is so in Spanish. The grapes, the ball and those bells mean nothing
 * elsewhere: in another language the last ten seconds are counted down, and
 * the paper is thrown as the year begins. */
#ifndef NEWYEAR_H
#define NEWYEAR_H

#include "render.h"

#define NIGHT_FAR (-0x7FFFFFFF)      /* it is no such day */
#define STROKES 12
#define STROKE_EVERY 3120
#define LAST_STROKE ((STROKES - 1) * STROKE_EVERY)
#define BALL_LETS_GO (-26800)        /* the ball's way down */
#define BALL_LANDS (-17800)
#define NIGHT_OVER 600000            /* ten minutes in, it is a day like any other */

/* How long ago the year began, if it is the last day of one or the first
 * ten minutes of the next, or NIGHT_FAR; and which. */
int newyear_since(u32 secs, int ms, int *year);
/* Whether it is the one with the grapes and the bells, by the language. */
int newyear_rings(void);

/* How much there is of the grape at the hour k, 1 to 12: of 256. */
int newyear_grape(int k, int since);
/* Of the ball, of 256; and how far down its mast it is, Q12. */
int newyear_ball(int since);
int newyear_fall(int since);
/* What is said, and how much of it is there, of 16. */
enum { SAID_NOTHING, SAID_QUARTERS, SAID_HAPPY, SAID_COUNT };   /* and SAID_COUNT + n, n to go */
int newyear_said(int since, int *seen);
void newyear_words(char *buf, int said, int year);
char *said_split(char *words);       /* in two lines, after its colon: the second, or 0 */
/* What is in the air: snow until the last grape, and paper from then on.
 * Whether any falls by itself: at the beginning of each minute, and from
 * one before the first grape. And how much of the snow lies, of 4096: as
 * the day is gone. */
enum { AIR_CLEAR, AIR_SNOW, AIR_PAPER };
int newyear_air(int since);
int newyear_snows(int since);
int newyear_lying(int since);

/* The bells, in their order: which sounds (mix.h) and when. The ball's own
 * is a roll, which is one with the sounds it is made of: its beginning, so
 * many turns, and its end. */
typedef struct { int at; u8 what; } Stroke;
#define BELLS_RUNG (1 + 8 + STROKES)
Stroke newyear_bell(int i);
#define ROLL_TURNS 38                /* of BALL_TURN_BLOCKS (soundtab.h): the first seven are its beginning */
#define ROLL_FIRST 7

/* ---- on a dial ---------------------------------------------------------------
 * The grape of an hour stands where its numeral does, which goes as it
 * comes. What the two take of the screen; and so much of the grape, of
 * GRAPE_STEPS (nighttab.h), over the bare dial. */
Rect grape_rect(const Dial *d, int k);
void grape_draw(u16 *fb, const Dial *d, int k, int step);
int grape_step(int seen);            /* for so much of it, of 256 */
/* The snow that lies in the case; the deepest there is, the tip of the
 * second hand just touches it. */
int lying_depth(const Dial *d, int lying);
void lying_draw(u16 *fb, const Dial *d, int depth);
/* And what is said, under the middle. */
Rect said_rect(const Dial *d, int said);
void said_draw(u16 *fb, const Dial *d, int said, int year, int seen);
/* Whether a face is a pale one: the snow is to be darker, and the gold. */
int face_pale(const Theme *t);
#define GOLD       HEX(0xF0CB62)
#define GOLD_DARK  HEX(0x8A5E0C)
#define FLAKE      HEX(0xEEF4FB)
#define FLAKE_DARK HEX(0x90A7C3)

#endif
