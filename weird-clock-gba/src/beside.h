/* beside.h — what is said beside a face, once it has stood aside.
 *
 * In the middle of the screen a face is as large as it goes, and there is but
 * the corners it leaves to say anything in. On its way to the card next door
 * it first makes room (gba/aside.c): it moves over to one side, and in what
 * it leaves on the other comes up, towards the calendar, all there is to
 * know of the day, of that Moon or of that place; and towards the alarms, the
 * time in large, what rings next and what o'clock it is in the other cities.
 *
 * It is a column against the edge of the screen, the same for all of them:
 * something large over the middle, where a face is at its widest, and a few
 * lines under it. A line that needs more room than the column takes it from
 * what the face leaves it at that height. Each is drawn when it says
 * something else than it did (form.h). */
#ifndef BESIDE_H
#define BESIDE_H

#include "civil.h"
#include "daynight.h"
#include "form.h"
#include "moon.h"
#include "render.h"
#include "world.h"

/* Where a face stands: on the left, with the day beside it; in the middle; or
 * on the right, with the time. */
enum { ASIDE_DAY = -1, ASIDE_NOT, ASIDE_TIME };
/* How far that is from the middle, pixels: a disc (around.h); and a dial of
 * so many sides, for the marks round it to be on the screen yet. */
#define ASIDE_DISC 40
int aside_by(int sides);

/* It stands on that side, or in the middle: a dial, as it is in the middle, or,
 * 0, a disc; with that behind it. All of what is beside it is to be drawn the
 * next time, on a clean page. */
void beside_open(int side, const Dial *dial, u16 page);
/* What there is for it between two rows, clear of the face; and what the
 * face has of a row, with whatever there is round it. */
Rect beside_room(int y0, int y1);
Rect beside_face(int y);
/* What the last of these drew over what there was, one rectangle at a time. */
#define beside_changed form_changed

/* Towards the calendar, a dial's: the day. */
typedef struct {
    DateTime t;
    const DayNight *sun;
    u16 phase;                   /* the Moon's, */
    int lit;                     /* and how much of it is, hundredths */
    const char *note;            /* the first of what is noted down for it, or 0; */
    int notes;                   /* of so many */
    const char *sky, *when;      /* or else, what there is next to be seen in the sky, or "": */
    int tonight;                 /* and that is today */
} BesideDay;
void beside_day(u16 *fb, const BesideDay *d);

/* The Moon's: what its own corners say (moon.h), and how far it is, and on
 * what days it is new and full next, as civil.h counts them; those two
 * once it is still, and until then NO_DAY. */
#define NO_DAY (-1000000)
void beside_moon(u16 *fb, const MoonNote *m, int km, int renewed, int full);

/* A place's, on the earth or on the sundial: its two hours, the one its card
 * is about before the other; and its sun. shines: the globe's is on
 * that side of it, and is drawn where it would be. */
typedef struct {
    const char *name;
    short lat, lon;              /* hundredths of a degree */
    int away, ahead;             /* it is not where the clock is, and its clocks are so many
                                  * minutes ahead of those; or if it is, of Greenwich's */
    int solar, clock;            /* minutes of the day; or -1, no sun to tell it */
    int solar_first, shines;
    u16 solar_ink, clock_ink;    /* what they are called is said in */
    DateTime t;                  /* the day there */
    const DayNight *sun;
} BesidePlace;
void beside_place(u16 *fb, const BesidePlace *p);

/* Towards the alarms, on all of them. */
enum { RINGS_NOTHING, RINGS_ALARM, RINGS_NOTE, RINGS_TIMER };
typedef struct {
    DateTime t;                  /* the clock's */
    const char *place;           /* where that is; or away, where or when it is that the face */
    int away;                    /* shows, if it is somewhere else, */
    const char *about;           /* and what there is to say of that; or 0, how long there is sun, */
    const DayNight *sun;         /* that day, */
    int again;                   /* and when it will come up on the next, minutes of the day; or -1 */
    int rings;                   /* RINGS_* */
    u32 at, in;                  /* when, local seconds, and in how long, */
    const char *what;            /* and what it is called */
    const City *city;
    int cities;
} BesideTime;
void beside_time(u16 *fb, const BesideTime *b);

/* The week of the year a day is of, as ISO 8601 counts them. */
int week_of(int day);

#endif
