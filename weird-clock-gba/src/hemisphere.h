/* hemisphere.h — the earth as the clock: Android's Hemisphere.
 *
 * No dial and no hands. Four ways of looking at the world as it is now, with
 * the sun on it, you on it, and north up; and all of them are one ball
 * (ball.h) seen from over somewhere else, so that from one to another it
 * turns:
 *
 *   HERE    from over you: you stay, and day and night go by;
 *   GLOBE   from the side, tipped 24° towards you, the sun nailed at one
 *           side of it, and the land going past under it. It is seen from
 *           the side you are on: in the morning the sun is on the right, and
 *           you go towards it, and in the afternoon on the left, and you go
 *           away from it;
 *   NORTH   down on the pole, the sun nailed to the right, and you round it
 *           once a day: reading it is reading your own longitude against the
 *           sun, which is what noon means. The earth turns anticlockwise, so
 *           you run backwards round the face;
 *   SOUTH   and up at the other, the other way.
 *
 * Those of the poles may have the ring of the sun's hours round them, the
 * moon on it with its phase, and red beads from the pole to your hour and
 * blue ones to your clock's; or be as large as the others without it.
 *
 * The maps are NASA's Blue Marble of the month and the earth at night with
 * its lamps. In the corners the place, and the two hours in their beads'
 * colours. The world clock's cities are each a dot of its own colour, with
 * its name and what its clocks say beside it while the world stands still.
 *
 * Cut from Android: the zoom, the clouds and the satellite's photograph, the
 * aurora, the moonlight, the beads of the cities and the ping round the dot. */
#ifndef HEMISPHERE_H
#define HEMISPHERE_H

#include "ball.h"
#include "place.h"
#include "sun.h"
#include "world.h"

enum { HEMI_NORTH, HEMI_SOUTH, HEMI_GLOBE, HEMI_HERE, HEMI_VIEWS };

/* The meridians, of a whole turn, Q32; and the parallels, Q16. */
typedef struct {
    u32 lon; int lat;          /* you */
    u32 sun; int sun_lat;      /* where the sun is overhead */
    u32 moon;                  /* and the moon, or nearly; */
    u16 moon_phase;            /* Q16, 0 new */
    u32 zone;                  /* the one your clock keeps */
    int month;                 /* 1..12, for the map */
} Earth;

/* What is written round it. */
typedef struct {
    const char *name;
    short lat, lon;            /* hundredths of a degree */
    int clock;                 /* the clock's time, minutes of the day */
    int solar;                 /* the sun's, where you are */
    int away;                  /* it is not where the clock is */
} EarthNote;

/* Space is black here whatever the theme. */
#define EARTH_BG SPACE

/* The face's rectangle: the world and its ring. */
Rect hemi_rect(void);

/* The earth for a place at a local time (the RTC's), and what to write; and
 * the same so many degrees of its turning later, or before, however many. */
void hemi_sky(const Place *p, u32 local, SunDay sun, Earth *e, EarthNote *n);
u32 hemi_turn(float degrees);
Earth hemi_later(const Earth *e, float degrees);
EarthNote hemi_note_later(const EarthNote *n, float degrees);

/* How it is looked at. */
typedef struct {
    u8 view;                   /* HEMI_* */
    u8 ring;                   /* with the ring of hours, if it is a pole */
    u8 left;                   /* the sun is on the left */
} Look;
/* Which side of the globe you are on, now: to be asked once a minute, and
 * not while a day is wound by hand. */
Look hemi_look(const Earth *e, int view, int ring);
/* From over where that is, how large; and the ball it makes. */
void hemi_over(const Earth *e, Look k, u32 *lon, int *lat);
int hemi_radius(Look k);
Ball hemi_ball(const Earth *e, u32 lon, int lat, int r);
/* The bearing on a pole's face of a meridian so far east of the sun, which
 * is an hour of the day: anticlockwise from the right, 65536 a turn. */
u16 hemi_bearing(int view, u32 from_sun);

/* ---- standing still --------------------------------------------------------------
 * In layers. What there is round the world: space, the sun and the ring of
 * hours; or, without any of it, space alone. Then the world, into the same
 * (ball_draw). And over that, in another, from which all but what is written
 * in the corners is taken out first: the moon, the cities with their names,
 * and you. */
void hemi_draw_round(u16 *still, Look k, int bare);
void hemi_dress(u16 *fb, const u16 *still, const Earth *e, const Ball *b, Look k, const City *city, int n);
/* Where a city's word went, the last time. */
Rect hemi_word(int slot);

/* ---- on the move -----------------------------------------------------------------
 * What was written over the world gone; the quick picture there is of it
 * (ball_spin) put on the screen, with some of its edge from another; and
 * over it the beads, and you and the cities, each a dot, and what is under
 * those kept, for them to be lifted before the next. */
#define DOT_BOX 12
typedef struct {
    struct { Rect r; u16 under[DOT_BOX * DOT_BOX]; } dot[CITIES + 1];
    int n;
} Dots;
void hemi_undress(u16 *fb, const u16 *still);
void hemi_lift(u16 *fb, Dots *d);
void hemi_show(u16 *fb, const u16 *from, const BallQuick *q, const Ball *b, int edge, int of);
void hemi_dots(u16 *fb, const Earth *e, const Ball *b, Look k, const City *city, int n, Dots *d);
/* What there is further out than so far from the middle, as it is in
 * another; or if there is no other, space. */
void hemi_round(u16 *fb, const u16 *still, int r);

/* The sun as it is drawn there, its middle at (x, y), Q8; and how far from
 * the world's it is where there is no ring, pixels. */
#define HEMI_SUN 88
void hemi_draw_sun(u16 *fb, int x, int y);

/* What the two hours are called is said in the colours of the beads that point
 * at them. */
#define HEMI_OFFICIAL HEX(0x5AA9FF)
#define HEMI_SOLAR blend(HEX(0xFF4B4B), paint->ink, 40)
/* The corners (around.h), of them what is not as it was; what was drawn
 * into dirty, at most HEMI_LINES; returns how many. was is brought up to
 * date, and is all 0 the first time. */
#define HEMI_LINES 9
int hemi_write(u16 *fb, EarthNote *was, const EarthNote *now, Rect *dirty);

#endif
