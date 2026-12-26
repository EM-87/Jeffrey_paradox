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

enum { MODE_CLOCK, MODE_SET };

/* Where the time comes from, which the clock card says: a cartridge clock
 * that is running, one that had lost power and is waiting to be set, or
 * none (the console's own count, set by hand at every start). */
enum { SOURCE_RTC, SOURCE_RTC_LOST, SOURCE_SOFT };

typedef struct {
    int mode, source;
    Dial dial;
    char label[12];              /* the date window's text */
} Screen;

void screen_init(Screen *s, int mode, int source, const Theme *theme);

/* The date window's text for this date: "SAB 26". Returns whether it
 * changed (then the window needs redrawing). */
int screen_set_label(Screen *s, const DateTime *t);

/* Page, dial without hands, fixed text. */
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

/* Small formatting, with no printf on the GBA. */
void fmt_hhmm(char *buf, int hour, int min);
void fmt_date(char *buf, const DateTime *t);    /* "SAB 26 DIC" */

#endif
