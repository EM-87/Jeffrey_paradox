/* place.h — where the clock is: the places it knows, and their clocks.
 *
 * A console has no position fix and no time zone database, so the places
 * are a list: a name, where it is, and the rule its clocks keep, standard
 * offset and summer time. The sundial needs the first two (the latitude is
 * the angle of its style and in every hour line; the longitude moves its
 * noon), and every sun needs the third, because the RTC keeps the local
 * time and the sky keeps universal time. The world clocks (phase 5d) need
 * all three of other places.
 *
 * The rules are today's, from the IANA database, only as far as a list of
 * cities needs: the summer time of the European Union, of the United
 * States and Canada, of south-east Australia, of New Zealand, of Chile and
 * of Egypt, and none. Change one and every year in the RTC's range changes
 * with it, which a clock that cannot download an update has to accept.
 *
 * The list only grows at the end: the save keeps a place by its index.
 */
#ifndef PLACE_H
#define PLACE_H

#include "types.h"

enum { DST_NONE, DST_EU, DST_US, DST_AU, DST_NZ, DST_CL, DST_EG };

typedef struct {
    const char *name;
    short lat, lon;       /* hundredths of a degree, north and east positive */
    short std;            /* standard offset from UTC, minutes east */
    u8 dst;
} Place;

extern const Place PLACES[];
extern const int PLACE_COUNT;
#define PLACE_HOME 0      /* Madrid, where the clock starts */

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
/* The offset a place's local time is in, for a clock just set to it. */
int place_zone_of(const Place *p, u32 local);

/* "40°25'N  3°42'O": a coordinate, whole degrees and minutes. */
void place_fmt_lat(char *buf, int lat);
void place_fmt_lon(char *buf, int lon);

#endif
