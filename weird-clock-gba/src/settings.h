/* settings.h — what START opens on the clock's faces: a page of rows on the
 * left, by what they are about, and on the right the dial itself, which
 * changes to what is chosen as it is chosen.
 *
 *   L / R         the page
 *   UP / DOWN     the row
 *   LEFT / RIGHT  its value, held to repeat
 *   A             the same as RIGHT; on a row that opens a screen, that;
 *                 and on the bells, to hear them
 *   SELECT        the console to sleep, from any of them
 *   B, START      back to the clock (everything is kept as it changes)
 *
 * Android's settings are thirty kilobytes of XML; here, the ones that change
 * what is seen or heard (PLAN.md, "Los ajustes"), by the names they have
 * there. No page is longer than the screen. */
#ifndef SETTINGS_H
#define SETTINGS_H

#include "render.h"
#include "save.h"

enum { ST_TIME, ST_PLACE, ST_CITY, ST_CITY_2, ST_CITY_3, ST_CITY_4, ST_LANG,
       ST_THEME, ST_SHAPE, ST_HOURS, ST_NUMERALS, ST_SECONDS, ST_DATE, ST_SKY,
       ST_CHIMES, ST_BELL, ST_TICK, ST_BEEP, ST_FLIPS, ST_SONG, ST_RISE,
       ST_LOOK, ST_DIM, ST_HUSH, ST_FROM, ST_TO,
       ST_SLEEP, ST_NAP, ST_SAVER,
       ST_ROWS };
enum { TAB_CLOCK, TAB_DIAL, TAB_SOUND, TAB_NIGHT, TAB_BATTERY, TABS };
/* What came of a button: nothing; another row; another dial; something else
 * was changed; the same, and it is to be heard; only to be heard; a screen
 * to open; or back. And all of it in other colours. */
enum { SET_NONE, SET_MOVED, SET_LOOK, SET_PAINT, SET_KEPT, SET_HEARD, SET_HEAR, SET_PLACE, SET_CITY, SET_CLOCK,
       SET_SLEEP, SET_BACK };

#define SHAPES 5
#define NUMERAL_STYLES 3

typedef struct {
    int row;
    u8 at[TABS];                 /* the row each page was left at */
    u16 gone[CITIES];            /* a city taken away, to be put back */
    unsigned dir;
    int held;
} SettingsUI;

void settings_open(SettingsUI *u);
int settings_tab(int row);
/* One frame of buttons; what came of it. */
int settings_step(SettingsUI *u, unsigned held, unsigned hit, SaveData *d);
/* The pages' names over it all, the rows, and what there is to say of the
 * row under the dial (which is on the right and keeps to its own rectangle,
 * screens.h). now: the local time; source: where it comes from (screens.h). */
Rect settings_list_rect(void);
Rect settings_note_rect(void);
void settings_draw(u16 *fb, const SettingsUI *u, const SaveData *d, u32 now, int source);

/* What the saved choices mean to a dial. */
int settings_sides(const SaveData *d);
int settings_hours(const SaveData *d);
int settings_numerals(const SaveData *d);
/* And to a night: whether it is one, how much darker it is then, of 16, and
 * after how long untouched the console sleeps, in minutes, or 0. */
int settings_night(const SaveData *d, u32 now);
int settings_dim(const SaveData *d);
int settings_nap(const SaveData *d);

#endif
