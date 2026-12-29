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

/* A world that comes near (deepsky.h), of those of tools/gen_deep.py: small,
 * no more than 46 pixels of radius, every one of them by itself, in 64
 * colours of its own; which can be turning into others, have dust or steam
 * over them, and an edge of another. It is drawn apart, some of its rows at
 * a time, all of them being so many; and put, with its edge blended into
 * what is there. */
#define ORB_MOST 46
#define ORB_COLOURS 64
#define ORB_LIGHTS 12
typedef struct {
    const u8 *map, *colours;         /* the middle of its northern half, and those: first and last, four bytes each */
    int turned;                      /* how much of what it turns into there is, of 256 */
    u32 over, rim;                   /* what is over it, and at the edge, 0xRRGGBB; */
    int covered, rimmed;             /* and how much of them, of 256 */
    int glow;                        /* the least light on it, of 256 */
    int shines;                      /* it is lit by itself, and not by the sun */
} Orb;
typedef struct { u16 of[BALL_VEILS * ORB_LIGHTS * ORB_COLOURS]; BallPhase phase[4]; } OrbDyes;
/* What it is painted with, by its light: the first for each world, or when
 * where the light comes from changes; and the second when anything else does. */
void orb_shades(OrbDyes *to, const Orb *w);
void orb_dye(OrbDyes *to, const Orb *w);
/* Of its rows, one in so many, from which on, about mid, in a picture so
 * wide: of b, its radius, how it is turned and where the sun is. Or, of 0,
 * all of them two by two, each as the other: for one that is not to stay. */
void orb_draw(u16 *mid, int wide, const Ball *b, const OrbDyes *with, int from, int of);
/* Its middle at the corner of four pixels (x, y), an even x; and none of it
 * outside of the disc at (cx, cy) of radius r. */
void orb_put(u16 *fb, const u16 *mid, int wide, int radius, int x, int y, int cx, int cy, int r);

#endif
