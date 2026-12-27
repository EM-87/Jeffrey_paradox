/* settings.h — what START opens on the clock's faces: a list on the left
 * and, on the right, the dial itself, which changes to what is chosen as it
 * is chosen.
 *
 *   UP / DOWN     the row
 *   LEFT / RIGHT  its value, held to repeat
 *   A             the same as RIGHT; on the time and the place, the screen
 *                 that sets it
 *   B, START      back to the clock (everything is kept as it changes)
 *
 * Android's settings are thirty kilobytes of XML; here, the ones that change
 * what is seen (PLAN.md, "Los ajustes"), by the names they have there. */
#ifndef SETTINGS_H
#define SETTINGS_H

#include "render.h"
#include "save.h"

enum { ST_TIME, ST_PLACE, ST_THEME, ST_SHAPE, ST_HOURS, ST_NUMERALS, ST_SECONDS, ST_DATE, ST_SKY, ST_ROWS };
enum { SET_NONE, SET_MOVED, SET_LOOK, SET_PLACE, SET_CLOCK, SET_BACK };

#define SHAPES 5
#define NUMERAL_STYLES 3

typedef struct {
    int row, top;
    unsigned dir;
    int held;
} SettingsUI;

void settings_open(SettingsUI *u);
/* One frame of buttons; what came of it. */
int settings_step(SettingsUI *u, unsigned held, unsigned hit, SaveData *d);
/* The list, and what there is to say of the row under the dial (which is on
 * the right and keeps to its own rectangle, screens.h). now: the local time;
 * source: where it comes from (screens.h). */
Rect settings_list_rect(void);
Rect settings_note_rect(void);
void settings_draw(u16 *fb, const SettingsUI *u, const SaveData *d, u32 now, int source);

/* What the saved choices mean to a dial. */
int settings_sides(const SaveData *d);
int settings_hours(const SaveData *d);
int settings_numerals(const SaveData *d);

#endif
