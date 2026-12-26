/* digital.h — the face with no hands (DigitalClockView, DigitalReadout).
 *
 * The time, big, as one of the mechanisms of Android 40.40: lit bars with
 * the unlit ones faint behind them, plain type, hinged cards that fall
 * (FLIP_MS 640), drums that turn on a spring (ROLL_MS 520), and the
 * Lumitime: neon uncovered by a turning shutter (SWEEP_MS 540), with the
 * seconds a star two pierced discs make of the light (NeonStar). Under it
 * the date and the next alarm.
 *
 * It draws into three screens: `now` holds the face as it is to be (every
 * cell at its new number), `was` the cells that are changing as they were,
 * and `out` what is shown, put together from the two while they move.
 * Cut: the comet panel (its curved nine bars), bedside zoom, cities,
 * burning out bars, setting the time on the drums.
 */
#ifndef DIGITAL_H
#define DIGITAL_H

#include "render.h"

enum { DS_SEGMENT, DS_PLAIN, DS_CARD, DS_ROLLER, DS_LUMITIME, DSTYLES };
extern const char *const DS_NAME[DSTYLES];

#define DCELLS 6                 /* HH MM SS */

typedef struct {
    int style;
    char shown[DCELLS];          /* what each cell shows, or is turning to */
    char from[DCELLS];           /* and what it was */
    int t0[DCELLS];              /* when its change began, ms; -1 still */
    int star_ms;                 /* the star's time, last drawn */
} Digital;

/* The cells' places. */
Rect digital_cell(int i);
/* The star's window, the Lumitime's seconds. */
Rect digital_star_rect(void);
/* The line with the alarm, to be written again on its own. */
Rect digital_note_rect(void);

/* Once, before anything: the shutter's and the star's tables. */
void digital_init(void);

/* The whole face into `now` and `out`: hhmmss the time, date and note the
 * lines under it. */
void digital_open(Digital *d, int style, const char *hhmmss, const char *date,
                  const char *note, u16 *now, u16 *out);
void digital_draw_note(u16 *now, u16 *out, const char *note);

/* A frame at ms (any clock that goes on: the cells keep when they began on
 * it): cells whose number changed begin to change, those changing move.
 * What was drawn in `out` is added to dirty (at most DCELLS + 1 rects);
 * returns how many. */
int digital_step(Digital *d, const char *hhmmss, int ms, int sec_ms,
                 u16 *now, u16 *was, u16 *out, Rect *dirty);

/* For the tests: how far over a falling leaf is (degrees x 256), and how
 * far a drum has turned (x 256, past 256 when it overshoots). */
int digital_leaf_angle(int t, int of);
int digital_drum_turn(int t, int of);
/* And the shutter's share of a turn, 0..65536. */
int digital_sweep(int t, int of);

#endif
