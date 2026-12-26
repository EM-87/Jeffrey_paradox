/* scenes.h — the five screens the mockup compares.
 *
 * Each is a layout question from the evaluation (PLAN.md): one 160-pixel
 * dial with an 80-pixel panel, the same with an 80-pixel subdial, two
 * 120-pixel dials side by side, a 24-hour dial with 3x5 numerals, and a
 * polygonal dial with Roman numerals.
 */
#ifndef SCENES_H
#define SCENES_H

#include "render.h"

typedef struct {
    int year, month, day, wday;  /* month 1..12, wday 0 = Sunday */
    int sec;                     /* second of the day */
    int frac;                    /* fraction of the second, Q16 */
} Clock;

typedef struct Scene {
    const char *name;
    int ndials;
    Dial dials[2];
    int layout;                  /* which panel drawing it uses */
    u16 panel_lit;               /* the colour of the panel's digits */
    Rect panel;                  /* the part of the panel that changes */
    int overlay_y;               /* where the ROM prints its measurements */
} Scene;

extern Scene SCENES[];
extern const int SCENE_COUNT;

/* The starting time: Friday 18 December 2026, 10:09:30. */
void clock_init(Clock *c);
/* Moves on by whole seconds, rolling the date over at midnight. */
void clock_add_seconds(Clock *c, int n);

/* The whole screen as it stands still: page, dials without hands, the
 * panel's fixed text. */
void scene_prerender(u16 *fb, const Scene *s, const Clock *c);
/* The panel's changing text: all of it, or (seconds_only) just the
 * rectangle the seconds are in, which is all that changes most seconds. */
void scene_draw_panel(u16 *fb, const Scene *s, const Clock *c, int seconds_only);
/* That rectangle, empty when the layout shows no seconds. */
Rect scene_seconds_rect(const Scene *s);

#endif
