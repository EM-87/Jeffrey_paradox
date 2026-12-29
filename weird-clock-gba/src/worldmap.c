/* worldmap.c — see worldmap.h. */
#include "worldmap.h"
#include "civil.h"
#include "earthtab.h"
#include "shape.h"
#include "sun.h"

#define YOU HEX(0xFF4B4B)

int map_top(const Place *p, int rows)
{
    int row = (9000 - p->lat) * MAP_H / 18000;
    return row < 6 + rows - 3 ? 6 : MAP_H - rows;
}

void map_spot(const Place *p, int y0, int top, int *x, int *y)
{
    *x = (p->lon + 18000) * (MAP_W * 32) / (36000 / 8);
    *y = (9000 - p->lat) * (MAP_H * 32) / (18000 / 8) + (y0 - top) * 256;
}

/* A row: where the sun is high enough, the day's; where it is low enough,
 * the night's; and in between, one into the other. a and b: the sine of the
 * sun's height is a + b cos(how far round from it). */
HOT_IN(PART_MAP) static void map_row(u16 *out, const unsigned char *day, const unsigned char *night, const u16 *colour,
                        const short *round, int a, int b)
{
    for (int x = 0; x < MAP_W; x++) {
        /* From some six degrees under the horizon to three over it. */
        int s = (a + (b * round[x] >> 14) + 1700) * 25;
        if (s <= 0) out[x] = colour[256 + night[x]];
        else if (s >= 65536) out[x] = colour[day[x]];
        else out[x] = blend(colour[256 + night[x]], colour[day[x]], s >> 8);
    }
}

void map_draw(u16 *fb, int y0, int y1, int top, long long utc)
{
    static const unsigned char *const DAY[12] = {
        map_day_01, map_day_02, map_day_03, map_day_04, map_day_05, map_day_06,
        map_day_07, map_day_08, map_day_09, map_day_10, map_day_11, map_day_12};
    int y, m, d;
    civil_from_days((int)(utc / 86400), &y, &m, &d);
    const unsigned char *day = DAY[m - 1];
    u16 colour[512];
    for (int i = 0; i < 256; i++) {
        const unsigned char *c = day + 4 * i, *n = map_night + 4 * i;
        colour[i] = HEX(c[0] << 16 | c[1] << 8 | c[2]);
        colour[256 + i] = HEX(n[0] << 16 | n[1] << 8 | n[2]);
    }
    SunDay sun = sun_at(utc);
    int from = (int)(sun_hour_angle(utc, 0, sun.eot) * (65536 / 360.0));
    int dec = (int)(sun.dec * (65536 / 360.0));
    int sd = isin((u16)dec), cd = icos((u16)dec);
    short round[MAP_W];
    for (int x = 0; x < MAP_W; x++) round[x] = (short)icos((u16)(from + (2 * x + 1) * 32768 / MAP_W - 32768));
    NEEDS(PART_MAP);
    for (int row = y0; row < y1; row++) {
        int k = top + row - y0, up = 16384 - (2 * k + 1) * 16384 / MAP_H;
        map_row(fb + row * SCR_W, day + 1024 + k * MAP_W, map_night + 1024 + k * MAP_W, colour, round,
                isin((u16)up) * sd >> 14, icos((u16)up) * cd >> 14);
    }
}

void map_dot(u16 *fb, Rect clip, int x, int y, u16 c)
{
    disc_put(fb, clip, x, y, 680, HEX(0x05070D), 170);
    disc_put(fb, clip, x, y, 440, c, 256);
}

void map_mark(u16 *fb, Rect clip, int x, int y, u32 ms)
{
#define ROUND 2200
    for (int k = 0; k < 2; k++) {
        int t = (int)((ms + (u32)k * ROUND / 2) % ROUND) * 256 / ROUND;        /* of 256 */
        int left = 256 - t, a = 200 * left / 256 * left / 256;
        if (a > 6) ring_put(fb, clip, x, y, 1000 + 10 * t, 150, YOU, a);
    }
    disc_put(fb, clip, x, y, 1150, HEX(0x05070D), 110);
    ring_put(fb, clip, x, y, 950, 140, INK, 256);
    disc_put(fb, clip, x, y, 480, YOU, 256);
}
