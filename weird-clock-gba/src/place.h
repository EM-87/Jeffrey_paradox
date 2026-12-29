/* place.h — where the clock is: the places it knows, and their clocks.
 *
 * A console has no position fix and no time zone database, so the places
 * are a list: a name, where it is, and the rule its clocks keep, standard
 * offset and summer time. The sundial needs the first two (the latitude is
 * the angle of its style and in every hour line; the longitude moves its
 * noon), and every sun needs the third, because the RTC keeps the local
 * time and the sky keeps universal time. The world clocks (world.h) need
 * all three of other places.
 *
 * There are some seven hundred, made with their rules from the IANA
 * database by tools/gen_places.py (tools/cities.txt has the list). The
 * rules are today's: change one and every year in the RTC's range changes
 * with it, which a clock that cannot download an update has to accept.
 *
 * The list only grows at the end: the save keeps a place by its index. It
 * is shown in the order of its names, which is another table.
 */
#ifndef PLACE_H
#define PLACE_H

#include "words.h"

/* Summer time: it starts on the w1-th d1 (0 Sunday; the fifth is the last)
 * of month m1, t1 minutes into it by the clock there was, and ends so too;
 * and is by minutes. Or, until they run out, at n changes written out. */
typedef struct {
    signed char m1, w1, d1, m2, w2, d2;
    short t1, t2, by;
    short from, n;
} DstRule;

typedef struct {
    const char *names[LANGUAGES];
    short lat, lon;       /* hundredths of a degree, north and east positive */
    short std;            /* standard offset from UTC, minutes east */
    u8 rule, land;
} Place;

extern const Place PLACES[];
extern const int PLACE_COUNT;
#define PLACE_HOME 0      /* Madrid, where the clock starts */
/* The one of that name in Spanish, or -1. */
int place_named(const char *name);
/* What it is called, and its country, in the language it speaks. */
static inline const char *place_name(const Place *p) { return p->names[lang]; }
const char *place_land(const Place *p);
/* Whether the hours are written there out of twelve. */
int place_twelve(const Place *p);

/* By name, which in each language is another order: the places in it, the
 * letters any of them starts with, and where each letter starts in it (and,
 * last, where it ends). */
extern const u16 *const PLACE_ORDER[LANGUAGES];
extern const char *const PLACE_LETTERS[LANGUAGES];
extern const u16 *const PLACE_AT[LANGUAGES];
int place_rank(int place);                /* where one is in that order */

/* Round the world: the next of some fifty well-known ones to the east (dir
 * 1) or to the west (-1) of a place; home is one of them. */
int place_tour(int place, int home, int dir);

/* Minutes east of UTC at a universal time, summer time included. Times
 * are seconds since 2000-01-01 00:00, as everywhere in the clock; here
 * signed, since a local midnight of the first day is before it in UTC. */
int place_offset_utc(const Place *p, long long utc);
/* The universal time of a local one. In the hour that a clock going back
 * shows twice, the first; in the one it skips, as if it had not. */
long long place_to_utc(const Place *p, u32 local);
/* The summer time, kept. The RTC holds a local time and knows nothing of
 * summer, so the clock remembers which offset that local time is in (zone,
 * minutes east of UTC). With it the instant is known, and the offset the
 * place should be in then: the minutes to move the clock by, 0 most of the
 * time, ±60 the minute after a change. *want gets the offset to keep. */
int place_zone_fix(const Place *p, u32 local, int zone, int *want);
/* When that will next be wanted: the first instant after utc at which the
 * offset is another, or until, if there is none before it. */
long long place_next_change(const Place *p, long long utc, long long until);
/* The offset a place's local time is in, for a clock just set to it. */
int place_zone_of(const Place *p, u32 local);

/* "40°25'N  3°42'O", or 'W': a coordinate, whole degrees and minutes. */
void place_fmt_lat(char *buf, int lat);
void place_fmt_lon(char *buf, int lon);

#endif
