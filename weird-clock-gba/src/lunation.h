/* lunation.h — the Moon's own calendar, which is not of months: a page of it
 * is a moon, from the day it is new to the one before it is new again, some
 * twenty-nine or thirty of them, in a wreath that is read as a clock is. New
 * at the top, full at the foot; the date of each inside it, Sundays in red
 * as they are anywhere; and in the middle the Moon of the day that is
 * chosen, by its own light and shadow (moon.h).
 *
 * It has a name, which is its full moon's of those the almanacs give each
 * month's, and a number, which is Ernest Brown's: from the first new moon
 * of 1923. South of the equator it is lit from the other side, and its
 * names are half a year away. */
#ifndef LUNATION_H
#define LUNATION_H

#include "moonsky.h"
#include "place.h"
#include "render.h"

enum { NEW_MOON, FIRST_QUARTER, FULL_MOON, LAST_QUARTER, QUARTERS };
typedef struct {
    int number;
    long long at[QUARTERS + 1];      /* when they are, seconds of UTC since 2000; and the next one's new moon */
    int on[QUARTERS + 1];            /* and on what days there, as civil.h counts them */
    int name;
    int south;
    int today;                       /* that day, on this page or not */
    u32 morning, evening, whole;     /* bit k, a note on its day k: before noon, or after; or with no hour */
} Lunation;

/* The one that a day is of, at a place. */
void lunation_of(int day, const Place *home, Lunation *l);
static inline int lunation_first(const Lunation *l) { return l->on[NEW_MOON]; }
static inline int lunation_days(const Lunation *l) { return l->on[QUARTERS] - l->on[NEW_MOON]; }

/* A day of it, to be told about. */
typedef struct {
    int day;
    int cross;                       /* the cursor is on it */
    int phase;                       /* as moon_name() has them: four of them have an hour */
    int minute;                      /* which is this, of the day; or -1 */
    int eclipse;                     /* SKY_*_ECLIPSE, and of the Moon's how much of it: EC_* */
    int grade;
    MoonSky sky;                     /* how it is: at that hour, or now, or at noon */
} MoonDay;
void lunation_day(const Lunation *l, const Place *home, int day, long long now, MoonDay *d);

/* The page, and its day. room: a screen's worth, to draw in. */
void lunation_draw(u16 *fb, u16 *room, const Lunation *l, const MoonDay *d);
/* Its parts. All but the Moon itself, in the middle, and its wreath; and that
 * one: or half as well in half the time, for one that is not to stay. And the
 * wreath's, k from 0, one after the other, and what each of them is drawn in. */
void lunation_draw_page(u16 *fb, const Lunation *l, const MoonDay *d);
Rect lunation_draw_hub(u16 *fb, u16 *room, const MoonDay *d, int fine);
Rect lunation_draw_moon(u16 *fb, const Lunation *l, int k, const MoonDay *d);
/* Another day of it, or the cursor put on it or taken away: what has
 * changed, but for the Moon itself, in up to so many rectangles. */
#define LUNATION_PARTS 5
int lunation_move(u16 *fb, const Lunation *l, const MoonDay *was, const MoonDay *d, Rect *dirty);

#endif
