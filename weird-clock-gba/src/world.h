/* world.h — the world clock: up to four other cities, and what their clocks
 * say now (WorldClocks.kt), each shown its own way by the three faces that
 * have them: small dials in the corners the big one leaves, a row of small
 * readouts under the digits (digital.h), and dots on the earth
 * (hemisphere.h).
 *
 * The small dials are the clock's own (theme, shape and hours), with no
 * figures and no second hand; lighter where it is day. Over the clock's
 * card they come up from under the screen and bob into their places, and
 * that is gba/bubbles.c's; here is what each of them looks like. */
#ifndef WORLD_H
#define WORLD_H

#include "render.h"
#include "save.h"
#include "sun.h"

typedef struct {
    int slot;                    /* which of the four: its corner, and its colour */
    int place;
    int minute;                  /* of the day, by its clocks */
    int days;                    /* the day there from the one here: -1, 0, 1 */
    int zone;                    /* how far they are ahead of Greenwich's, minutes */
    int up;                      /* the sun is, there */
} City;

/* Those there are, at a universal time, from a clock that says local.
 * Returns how many. */
int world_cities(const SaveData *d, long long utc, u32 local, SunDay sun, City out[CITIES]);
int world_any(const SaveData *d);
/* A city's colour on the earth (HemisphereView.PLACE_COLOURS). */
u16 world_colour(int slot);
/* One to offer where there is none: of the app's own first ones, and some
 * more, the first that is neither there already nor has the clock's time
 * (WorldClocks.STARTERS). */
int world_offer(const SaveData *d);
/* Put a city in one of the four, or none (NO_CITY); it leaves any other it
 * was in. */
void world_put(SaveData *d, int slot, int place);
/* "Tokio", "Tokio +1": its name, and the day if it is another. */
char *world_say(char *p, const City *c);
/* How far a place's clocks are ahead of others: "+8 h", "-3:30 h". */
char *world_ahead(char *p, int min);
/* The day there, if it is another than here (days, -1 or 1): "ayer" or
 * "mañana"; or, where there is no room for that, in English or beside an hour
 * out of twelve, "Tue", which day of the week it is there. */
const char *world_day(int days, int wday);

/* ---- the small dials ------------------------------------------------------------ */

/* What one takes, its name and all, and where it is at rest: by turns on
 * the left and on the right, from the top (WorldBubbles.beside). The dial
 * itself is CITY_DIAL pixels across; its rectangle, with no name. */
#define CITY_W 80
#define CITY_H 57
#define CITY_DIAL 44
Rect world_rect(int slot);
Rect world_dial_rect(int slot);
/* A city's, over the page: its name; the dial with no hands, like that one,
 * with its middle anywhere; and the hands, over that where it is. The dials
 * are only two, the day's and the night's. */
void world_name(u16 *fb, const City *c);
void world_dial(u16 *fb, const Dial *like, int cx, int cy, int up);
void world_hands(u16 *fb, const Dial *like, const City *c);

#endif
