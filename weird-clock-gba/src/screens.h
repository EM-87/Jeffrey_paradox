/* screens.h — what is on the screen: the clock card and the screen that
 * sets the time. Both are the layout the mockup settled on (PLAN.md): a
 * 160-pixel dial on the right, the full height of the screen, and an
 * 80-pixel panel on the left.
 *
 * A screen is drawn in two layers, as the mockup measured: what stands
 * still (page, dial without hands, fixed text) once into a cache, and what
 * changes (hands, the panel's figures, the date window) as rectangles over
 * it. This file only draws; gba/main.c decides when.
 */
#ifndef SCREENS_H
#define SCREENS_H

#include "render.h"
#include "civil.h"
#include "chrono.h"

/* The clock card, the screen that sets the time, and the chronographs'
 * row (SELECT): the stopwatch, the countdown and the hourglass. */
enum { MODE_CLOCK, MODE_SET, MODE_ALARMS, MODE_ALARM_EDIT, MODE_RING,
       MODE_CALENDAR, MODE_DAY, MODE_REM_EDIT, MODE_DIGITAL, MODE_SUNDIAL, MODE_HEMI, MODE_ORRERY, MODE_SETTINGS,
       MODE_STOPWATCH, MODE_COUNTDOWN, MODE_HOURGLASS };
/* The ones whose dial has no second hand: the time on them is being set. */
#define NO_SECONDS(m) ((m) == MODE_SET || (m) == MODE_ALARMS || (m) == MODE_ALARM_EDIT || \
                       (m) == MODE_DAY || (m) == MODE_REM_EDIT)
#define MAX_MARKS 8
#define IS_CHRONO(m) ((m) >= MODE_STOPWATCH)

/* Where the time comes from, which the clock card says: a cartridge clock
 * that is running, one that had lost power and is waiting to be set, or
 * none (the console's own count, set by hand at every start). */
enum { SOURCE_RTC, SOURCE_RTC_LOST, SOURCE_SOFT };

typedef struct {
    int mode, source;
    Dial dial;
    char label[12];              /* the date window's text */
    char note[16];               /* the clock's panel: the next alarm */
    u16 marks[MAX_MARKS];        /* the clock's dial: what rings, hour hand angles */
    int nmarks;
    int rem_from;            /* marks from here on are reminders' */
} Screen;

/* The dial every card is to wear from now on (settings.h). */
void screen_look(int sides, int hours, int numerals);
void screen_init(Screen *s, int mode, int source, const Theme *theme);

/* The date window's text for this date: "SAB 26". Returns whether it
 * changed (then the window needs redrawing). */
int screen_set_label(Screen *s, const DateTime *t);

/* Page, dial without hands, fixed text. */
/* The panels' big digits (22 pixels), copied from a strip drawn once:
 * digits, ':' and '-' only. */
void screen_big_digits(u16 *fb, Rect clip, int x, int y, const char *s);
void screen_prerender(u16 *fb, const Screen *s);

/* The panel's changing figures: all of them, or only the seconds, which is
 * all that changes most seconds. */
/* How much of the panel to draw: all of it, the time (hours, minutes and
 * seconds), or the seconds alone. The digits are copied whole over what
 * was there, so the smaller two need no clearing; the rectangle each one
 * touches is screen_panel_rect. */
enum { PANEL_ALL, PANEL_TIME, PANEL_SECONDS };
Rect screen_panel_rect(const Screen *s, int level);
Rect screen_seconds_rect(const Screen *s);
void screen_draw_panel(u16 *fb, const Screen *s, const DateTime *t, int level);

/* ---- the chronographs' panel --------------------------------------------
 * A title, the reading in seven segments (big: minutes and seconds, small:
 * hundredths; from the hour, hours and minutes and then seconds), and
 * under it the laps or what the countdown has run; the pushers at the foot.
 * The readout uses screen_panel_rect's PANEL_TIME and PANEL_SECONDS. */
void screen_draw_readout(u16 *fb, const Screen *s, ms_t ms, int level);
/* Which level a change from one reading to another needs, or -1. */
int screen_readout_level(ms_t a, ms_t b);
Rect screen_laps_rect(void);
/* The ladder of laps, newest first and brightest; faked ones in the second
 * hand's colour (ClockView.drawReadout). */
void screen_draw_laps(u16 *fb, const Screen *s, const Stopwatch *w);
/* One line under the reading: what the countdown has run. */
void screen_draw_under(u16 *fb, const Screen *s, const char *text);
Rect screen_help_rect(void);
/* What the pushers do now: R starts or stops, L laps or resets. */
void screen_draw_help(u16 *fb, const Screen *s, int running);

/* The hands for a chronograph's reading (ms, below zero too): hours on the
 * dial's twelve, minutes, seconds gliding, and the tenths hand once round
 * a second (ClockView.computeAngles with the fast hand on TENTHS). */
void chrono_angles(const Dial *d, ms_t v, u16 out[HANDS]);
/* What the stopwatch adds to its dial under the hands: the last seven
 * laps' ghosts (drawLapGhosts; on the phone all forty, which here would be
 * a hundred and twenty strokes at every lap), and the CHEATER stamp. */
void screen_draw_ghosts(u16 *fb, const Screen *s, const Stopwatch *w, ms_t now);
#define GHOSTS 7

/* ---- the hourglass --------------------------------------------------------
 * HourglassView's glass, the whole height on the right: the frame in the
 * prerender, the sand over it. The top bulb holds what is left, the bottom
 * what has run, at the levels of cones (chrono.h, hourglass_level), and a
 * stream falls between them while it runs, flickering every quarter of a
 * second. Returns the rectangle drawn. */
Rect screen_draw_sand(u16 *fb, const Screen *s, ms_t total, ms_t remaining, int stream);

/* Small formatting, with no printf on the GBA. */
void fmt_hhmm(char *buf, int hour, int min);
void fmt_date(char *buf, const DateTime *t);    /* "SAB 26 DIC" */

#endif
