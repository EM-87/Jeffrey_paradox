/* settings.h — the settings card, START from the faces: what the clock
 * looks like and where it is, as buttons in and a panel out (no platform:
 * tests/ drives it). The dial on the right is the clock, live, wearing
 * what is chosen as it is chosen.
 *
 *   UP / DOWN     the row
 *   LEFT / RIGHT  its value, held to repeat
 *   A             on the time: the screen that sets it
 *   B, START      back to the clock (everything is kept as it changes)
 *
 * Android's settings are thirty kilobytes of XML; here, the ones the dial
 * already draws (PLAN.md, "Los ajustes"). */
#ifndef SETTINGS_H
#define SETTINGS_H

#include "render.h"
#include "save.h"

enum { ST_TIME, ST_PLACE, ST_THEME, ST_SHAPE, ST_HOURS, ST_NUMERALS, ST_ROWS };
enum { SET_NONE, SET_MOVED, SET_LOOK, SET_PLACE, SET_CLOCK, SET_BACK };

#define SHAPES 5
#define NUMERAL_STYLES 3

typedef struct {
    int row;
    unsigned dir;
    int held;
} SettingsUI;

void settings_open(SettingsUI *u);
/* One frame of buttons; what came of it. */
int settings_step(SettingsUI *u, unsigned held, unsigned hit, SaveData *d);
Rect settings_panel(void);
void settings_draw(u16 *fb, const SettingsUI *u, const SaveData *d);

/* What the saved choices mean to a dial. */
int settings_sides(const SaveData *d);
int settings_hours(const SaveData *d);
int settings_numerals(const SaveData *d);

#endif
