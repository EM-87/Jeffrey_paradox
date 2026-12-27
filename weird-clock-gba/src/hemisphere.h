/* hemisphere.h — the earth as the clock: Android's Hemisphere.
 *
 * No dial and no hands. The sun is nailed to the right of the face and the
 * world turns under it, and the red dot where you are goes round once a
 * day: reading it is reading your own longitude against the sun, which is
 * what noon means. Seen from over the north pole the earth turns
 * anticlockwise, so the dot runs backwards round the face; from under the
 * south one, the other way.
 *
 * Three views, as Android: down on the north pole, up at the south one
 * (both orthographic, a hemisphere each, with the ring of the sun's hours
 * round them), and the globe, tipped 24° towards you. The maps are NASA's
 * Blue Marble of the month and the earth at night with its lamps. It is a
 * lit ball and not a map: the ground is darker and redder towards the
 * evening, the sun shines in the sea, and there is blue air at the edge
 * with the sun on it (GlobeLight, SeaGlint), all by where the sun is
 * overhead, with Android's twilight. The moon on the rim, with its phase;
 * you, with the red beads to your hour and the blue to your clock's.
 *
 * In the corners the place, and the two hours in their beads' colours.
 * The world clock's cities are each a dot of its own colour, with its name
 * and what its clocks say beside it.
 *
 * Cut from Android: the zoom, turning the world by hand, the clouds and
 * the satellite's photograph, the aurora, the moonlight, the view from
 * over you, the beads of the cities and the ping round the dot.
 */
#ifndef HEMISPHERE_H
#define HEMISPHERE_H

#include "render.h"
#include "place.h"
#include "sun.h"
#include "world.h"

enum { HEMI_NORTH, HEMI_SOUTH, HEMI_GLOBE, HEMI_VIEWS };

typedef struct {
    int view;
    double lat, lon;           /* you, degrees */
    double sub_lat, sub_lon;   /* where the sun is overhead */
    double moon_east;          /* how far east of the sun the moon is, degrees */
    u16 moon_phase;            /* Q16, 0 new */
    double zone_lon;           /* the meridian your clock keeps */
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
#define EARTH_BG HEX(0x05070D)

/* The face's rectangle: the world and its ring. */
Rect hemi_rect(void);

/* The earth for a place at a local time (the RTC's), and what to write. */
void hemi_sky(const Place *p, u32 local, SunDay sun, int view, Earth *e, EarthNote *n);

/* Where a place lands, in units of the world's radius from its middle (y
 * down), and a third number positive on the near side
 * (Hemisphere.project, the sun on the right). */
void hemi_project(int view, double lat, double lon_from_sun, double out[3]);
/* The bearing on the face of a time of the sun's, in hours: degrees
 * anticlockwise from the right (Hemisphere.bearingOfTime). */
double hemi_bearing(int view, double hours);
/* Whether the sun is up, as the cosine of its angle from straight up. */
double hemi_cos_zenith(double lat, double lon_from_sun, double sub_lat);

/* The face in two layers. What stands still for a view (space, the sun
 * and the ring of hours) into still, a screen, once; then each minute that
 * and the world over it, the moon, the n cities and you, into fb (still 0:
 * it is there). */
void hemi_draw_still(u16 *still, int view);
void hemi_draw(u16 *fb, const u16 *still, const Earth *e, const City *city, int n);
/* Where a city's word went, the last time. */
Rect hemi_word(int slot);
/* The corners (around.h), of them what is not as it was; what was drawn
 * into dirty, at most HEMI_LINES; returns how many. was is brought up to
 * date, and is all 0 the first time. */
#define HEMI_LINES 9
int hemi_write(u16 *fb, EarthNote *was, const EarthNote *now, Rect *dirty);

#endif
