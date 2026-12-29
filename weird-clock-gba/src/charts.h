/* charts.h — the stopwatch and the countdown of the faces that have no
 * hands: charts, and not instruments (ClockView.flatChrono, LogScale and
 * FlatGlyph in the app).
 *
 * There is no case, no pusher and no glass. Three rings, each a hand bent
 * into a bar, are lit from the top round to where it would point: the
 * seconds' outermost, the minutes', the hours'. The figures are in the
 * middle; and under them the whole of a day on one line, from a second on,
 * by its logarithm, for ten seconds and ten hours both to be somewhere that
 * can be pointed at: with each lap over it, or what a countdown was set to.
 * In the corners the circle leaves, what the two buttons would do now.
 *
 * It takes the 160 pixels there are of height, at the left; the laps, and
 * what is said of a countdown, go in the column beside it. */
#ifndef CHARTS_H
#define CHARTS_H

#include "render.h"
#include "chrono.h"
#include "screens.h"

/* What there is to see. */
typedef struct {
    ms_t ms;                     /* what it reads */
    ms_t ran;                    /* how long a countdown has been running, under it; or -1 */
    ms_t total;                  /* what it was set to; or 0 */
    const Lap *laps;
    int nlaps;
    u16 at[3];                   /* how far round each ring is lit: HAND_HOUR, _MINUTE, _SECOND */
    int bead;                    /* the one that up and down wind, which has a bead; or -1 */
    int start, back;             /* the signs of the two buttons, ICON_*; or 0 */
    int stamp;                   /* the cheater's, so strongly, of 256 */
} ChartLook;

/* And what there is on the screen. */
#define BEAD_BOX 18
typedef struct {
    ChartLook is;
    char reading[READING_LEN], ran[READING_LEN];
    int bar;                     /* how far it is lit, Q8 */
    Rect box;                    /* the bead's, and what is under it */
    u16 under[BEAD_BOX * BEAD_BOX];
} Chart;

/* All of it, on an empty page; and what is not as it was, which is added to
 * out. */
void chart_draw(u16 *fb, Chart *c, const ChartLook *l, const Theme *theme);
void chart_move(u16 *fb, Chart *c, const ChartLook *l, const Theme *theme, Mask *out);

/* How far along the bar a length is, Q8 pixels: nothing up to a second, all
 * of it from a day. */
int chart_along(ms_t ms);

/* The laps in the column, the newest first and brightest, with its number. */
#define CHART_LAPS 8
Rect chart_laps_rect(void);
void chart_draw_laps(u16 *fb, const Lap *laps, int nlaps, const Theme *theme);

#endif
