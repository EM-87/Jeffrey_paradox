/* world.c — see world.h. */
#include "world.h"
#include "place.h"
#include "shape.h"
#include "text.h"
#include "words.h"

u16 world_colour(int slot)
{
    static const u16 COLOURS[CITIES] = {HEX(0xFF8C2B), HEX(0xA97BFF), HEX(0x2DE2C4), HEX(0xFF5CC8)};
    return COLOURS[slot & 3];
}

int world_any(const SaveData *d)
{
    for (int i = 0; i < CITIES; i++) if (d->city[i] < PLACE_COUNT) return 1;
    return 0;
}

/* The sine of the sun's height, Q14: from what is worked out once for the
 * whole world, a place is a few multiplications. */
static int sun_height(const Place *p, long long utc, SunDay s)
{
    u16 lat = (u16)(p->lat * 65536 / 36000), dec = (u16)(int)(s.dec * (65536 / 360.0));
    u16 round = (u16)(int)(sun_hour_angle(utc, p->lon / 100.0, s.eot) * (65536 / 360.0));
    int level = isin(lat) * isin(dec) >> 14, swing = icos(lat) * icos(dec) >> 14;
    return level + (swing * icos(round) >> 14);
}

int world_cities(const SaveData *d, long long utc, u32 local, SunDay sun, City out[CITIES])
{
    int n = 0;
    for (int i = 0; i < CITIES; i++) {
        if (d->city[i] >= PLACE_COUNT) continue;
        const Place *p = &PLACES[d->city[i]];
        City *c = &out[n++];
        c->slot = i;
        c->place = d->city[i];
        c->zone = place_offset_utc(p, utc);
        long long there = utc + c->zone * 60 + 86400;                        /* never before the first day */
        c->minute = (int)(there % 86400 / 60);
        c->days = (int)(there / 86400) - 1 - (int)(local / 86400u);
        c->up = sun_height(p, utc, sun) > -238;                              /* 0.833 of a degree under */
    }
    return n;
}

int world_offer(const SaveData *d)
{
    static const char *const FIRST[] = {"Nueva York", "Tokio", "Londres", "Sídney", "México", "Nueva Delhi",
                                        "Los Ángeles", "Dubái", "Pekín"};
    for (unsigned k = 0; k < sizeof FIRST / sizeof *FIRST; k++)
        for (int i = 0; i < PLACE_COUNT; i++) {
            if (!str_same(PLACES[i].names[SPANISH], FIRST[k])) continue;
            int there = PLACES[i].std == PLACES[d->place].std;
            for (int j = 0; j < CITIES; j++) there |= d->city[j] == i;
            if (!there) return i;
            break;
        }
    return PLACE_HOME;
}

void world_put(SaveData *d, int slot, int place)
{
    for (int i = 0; i < CITIES; i++) if (d->city[i] == place) d->city[i] = NO_CITY;
    d->city[slot] = (u16)place;
}

char *world_say(char *p, const City *c)
{
    p = w_str(p, place_name(&PLACES[c->place]));
    return c->days ? w_str(p, c->days < 0 ? " -1" : " +1") : p;
}

char *world_ahead(char *p, int min)
{
    *p++ = min < 0 ? '-' : '+';
    if (min < 0) min = -min;
    p = w_num(p, min / 60);
    if (min % 60) { *p++ = ':'; p = w_2(p, min % 60); }
    return w_str(p, " h");
}

const char *world_day(int days, int wday)
{
    if (!days) return "";
    return lang || hours12 ? DAY_3[lang][wday] : days < 0 ? "ayer" : "mañana";
}

/* ---- the small dials ------------------------------------------------------------ */

/* Its name is on the side of the edge of the screen, where the big dial
 * leaves the most room for it. */
#define SIDE 23                  /* a dial's middle, from the side: clear of whatever rings */
#define END 34                   /* round the big one, of any shape; and from the top or the foot */
#define NAME 9                   /* the name's baseline, or its other edge */
#define ROOM 66                  /* and how wide it may be, for the marks round the dial */

Rect world_rect(int slot)
{
    int x = slot & 1 ? SCR_W - CITY_W : 0, y = slot & 2 ? SCR_H - CITY_H : 0;
    return (Rect){x, y, x + CITY_W, y + CITY_H};
}

static int middle_x(int slot) { return slot & 1 ? SCR_W - SIDE : SIDE; }
static int middle_y(int slot) { return slot & 2 ? SCR_H - END : END; }

Rect world_dial_rect(int slot)
{
    int x = middle_x(slot), y = middle_y(slot), half = CITY_DIAL / 2 + 1;
    return (Rect){x - half, y - half, x + half, y + half};
}

void world_name(u16 *fb, const City *c)
{
    Rect r = world_rect(c->slot);
    int y = c->slot & 2 ? SCR_H - NAME + 6 : NAME;
    char s[48];
    *world_say(s, c) = 0;
    if (!(c->slot & 1)) text_fit(fb, r, 4, y, s, &F_TINY, INK_2, ROOM);
    else if (text_px(&F_TINY, s) <= ROOM) text_right(fb, r, SCR_W - 4, y, s, &F_TINY, INK_2);
    else text_fit(fb, r, SCR_W - 4 - ROOM, y, s, &F_TINY, INK_2, ROOM);
}

void world_dial(u16 *fb, const Dial *like, int cx, int cy, int up)
{
    dial_draw_mini(fb, like, cx, cy, CITY_DIAL / 2, up);
}

void world_hands(u16 *fb, const Dial *like, const City *c)
{
    dial_draw_mini_hands(fb, like, middle_x(c->slot), middle_y(c->slot), CITY_DIAL / 2, c->minute);
}
