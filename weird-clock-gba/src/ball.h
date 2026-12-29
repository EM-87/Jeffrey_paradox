/* ball.h — a world as a ball: turned any way, north up, with the sun on it
 * from wherever that is. The Earth's card is of it (hemisphere.h).
 *
 * It is lit as a ball is, and not a map: the ground darker and redder
 * towards the evening, the sun shining in the sea, blue air at the edge with
 * the sun on it, and the night's map with its lamps where there is none, all
 * by how high the sun is over each place, with Android's twilight
 * (GlobeLight, SeaGlint).
 *
 * That takes some seven frames, and is for a world that stands still. For
 * one that turns there is another, in one: every colour of the map is worked
 * out beforehand under so many lights (ball_dye), a pixel stands for two
 * beside each other, or for four, and there is no sun in the sea. */
#ifndef BALL_H
#define BALL_H

#include "render.h"

#define SPACE HEX(0x05070D)          /* round it, which is black whatever the theme */

struct Dyes;
typedef struct {
    int cx, cy, r;                   /* where it is, and how large: pixels, and no more than 76 */
    u32 lon;                         /* the place in the middle of it: of a whole turn, Q32, */
    int lat;                         /* and of a whole turn, Q16, the same */
    int sun[3];                      /* which way the sun is: to the right, up and to you, Q14 */
    /* The maps of it by day and by night: the colours, red, green, blue and
     * whether it is water, 256 of them, and the two halves of the world
     * (tools/gen_earth.py). And what ball_dye made of them. */
    const u8 *day, *night;
    const struct Dyes *dyes;
} Ball;

/* Where on it a place is, from its middle, to the right, up and to you, Q14
 * of its radius: behind it, if that last is less than nought. */
void ball_at(const Ball *b, u32 lon, int lat, int at[3]);
/* The sun over a place: where that is from here. */
void ball_sun(Ball *b, u32 lon, int lat);

/* The ball and the air round it, standing still, and what is round that
 * stays as it is: of its rows, some, since it takes so long, from the first
 * of all there are, 0 to BALL_ROWS(r). */
#define BALL_AIR 3                   /* pixels round it that there is air in */
#define BALL_ROWS(r) (2 * ((r) + BALL_AIR))
void ball_draw(u16 *fb, const Ball *b, int from, int to);

/* On the move. The dyes are for one map of the day and one of the night:
 * the colours of them under so many lights and through so much air; and
 * which of those, for each of four phases of a dither, by how high the sun
 * is, and by how near to you it is. */
#define BALL_LIGHTS 24
#define BALL_VEILS 4
#define BALL_HIGHS 74
typedef struct { const u8 *map; const u16 *dye; } BallShade;
typedef struct { u16 veil[128]; BallShade by[BALL_HIGHS]; } BallPhase;
typedef struct Dyes {
    u16 of[BALL_VEILS * (BALL_LIGHTS + 1) * 256];
    BallPhase phase[4];
} Dyes;
void ball_dye(Dyes *to, const u8 *day, const u8 *night);
/* The picture is of pixels two across: of every other row, for the next one
 * to be of the others; or of two rows as one. It is worked out by itself,
 * out of sight, and then put on the screen in less than there is until the
 * beam comes, and faster than it goes down it. */
enum { BALL_EVEN, BALL_ODD, BALL_COARSE };
#define BALL_MOST 76                 /* rows of it, */
#define BALL_WIDE 80                 /* and as wide as that: all it takes, for the largest */
typedef struct {
    u16 px[BALL_MOST][BALL_WIDE];
    short cx, cy, r, how;
} BallQuick;
void ball_spin(BallQuick *q, const Ball *b, int how);
void ball_show(u16 *fb, const BallQuick *q);
/* The edge of it is apart, a row's two ends, for one row in so many, from
 * which on: the line round the world and the air. And the same from one
 * picture to another. */
void ball_edge(u16 *fb, const Ball *b, int which, int of);
void ball_edge_show(u16 *fb, const u16 *from, const Ball *b, int which, int of);

/* What they draw in: the rows of it, for them to go to the screen. */
void ball_mark(const Ball *b, Mask *m);

#endif
