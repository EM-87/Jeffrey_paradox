/* screens.h — what is on the screen: the cards that are a dial, and the
 * hourglass (PLAN.md, "El aspecto").
 *
 * Each is one instrument on an empty page, as on the phone: the clock in
 * the middle, with nothing else; the chronographs with their readout and
 * their laps in a column beside them; the glass with its lengths on one
 * side and what is left on the other. What a button does is told by the
 * hints that come and go over it (gba/help.c), never by the card.
 *
 * A screen is drawn in two layers: what stands still (page, dial without
 * hands) once into a cache, and what changes as rectangles over it. This
 * file only draws; gba/main.c decides when. */
#ifndef SCREENS_H
#define SCREENS_H

#include "render.h"
#include "civil.h"
#include "chrono.h"

enum { MODE_CLOCK, MODE_SET, MODE_ALARMS, MODE_ALARM_EDIT, MODE_RING,
       MODE_CALENDAR, MODE_DAY, MODE_REM_EDIT, MODE_DIGITAL, MODE_SUNDIAL, MODE_HEMI, MODE_MOON, MODE_ORRERY, MODE_SETTINGS, MODE_PLACES,
       MODE_SLEEP, MODE_ASLEEP, MODE_DAWN, MODE_MISSION, MODE_HELLO, MODE_NOTE,
       MODE_STOPWATCH, MODE_COUNTDOWN, MODE_HOURGLASS };
#define IS_CHRONO(m) ((m) >= MODE_STOPWATCH)
/* The cards with a dial and hands on it. */
#define HAS_DIAL(m) ((m) == MODE_CLOCK || (m) == MODE_SET || (m) == MODE_ALARM_EDIT || \
                     (m) == MODE_SETTINGS || (m) == MODE_STOPWATCH || (m) == MODE_COUNTDOWN || (m) == MODE_HELLO)
/* The ones whose dial has no second hand: the time on them is being set. */
#define NO_SECONDS(m) ((m) == MODE_SET || (m) == MODE_ALARM_EDIT)
#define MAX_MARKS 8

/* Where the time comes from, which the settings say: a cartridge clock
 * that is running, one that had lost power and is waiting to be set, or
 * none (the console's own count, set by hand at every start). */
enum { SOURCE_RTC, SOURCE_RTC_LOST, SOURCE_SOFT };

typedef struct {
    int mode;
    Dial dial;
    char label[16];              /* the date on the dial */
    u16 marks[MAX_MARKS];        /* what rings, round the dial: hour hand angles */
    int nmarks;
    int rem_from;                /* marks from here on are reminders' */
    u32 late;                    /* a bit each: in the second half of the day */
} Screen;

/* The dial every card is to wear from now on (settings.h): its shape, its
 * hours, its numerals, and whether the clock's has the date on it and a
 * second hand. */
void screen_look(int sides, int hours, int numerals, int date, int seconds);
void screen_init(Screen *s, int mode, const Theme *theme);
/* The date on the dial. Whether it changed (then it is to be drawn). */
int screen_set_label(Screen *s, const DateTime *t);
/* Page, dial without hands, and the marks round it. */
void screen_prerender(u16 *fb, const Screen *s);

/* ---- the chronographs' column ------------------------------------------- */

/* The reading in seven bars, 01':23":45 (chrono.h, fmt_duration): of it,
 * what is not what was last drawn, which was is set to. Returns the
 * rectangle drawn, empty if nothing was. small: the glass's, minutes and
 * seconds. */
#define READING_LEN 16
Rect screen_draw_reading(u16 *fb, char was[READING_LEN], const char *now, int glass);
/* The ladder of laps, newest first and brightest; faked ones in the second
 * hand's colour (ClockView.drawReadout). */
#define LAPS_SHOWN 6
Rect screen_laps_rect(void);
void screen_draw_laps(u16 *fb, const Screen *s, const Stopwatch *w);
/* What it stands beside: a dial, the glass, or the rings (charts.h). */
enum { BY_DIAL, BY_GLASS, BY_RINGS };
/* The smaller row under the countdown's: how long it has run. */
Rect screen_under_rect(int by);
void screen_draw_under(u16 *fb, const char *text);
/* And there too, while it is stopped, what up and down set of it: HAND_*, or
 * -1 for nothing there. */
void screen_draw_unit(u16 *fb, int hand, int by);
/* When the countdown ran out, under its reading or the glass's, until it is
 * used again: "terminó", the day if it was not today's, "a las 21:40". No
 * at: nothing there. */
Rect screen_ended_rect(int by);
void screen_draw_ended(u16 *fb, int by, const char *day, const char *at);
/* What the glass's reading says: minutes and seconds, or hours. */
void fmt_glass(char *buf, ms_t left);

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
 * The glass and its sand are sand.h's. Beside it, the lengths it comes in,
 * the one it has lit: the app's row of four, stood on end. */
#define LENGTHS 4
extern const int GLASS_MINUTES[LENGTHS];
/* Which of them a length is, or -1. */
int glass_length(ms_t total);
Rect screen_lengths_rect(void);
void screen_draw_lengths(u16 *fb, ms_t total, int shown);

#endif
