/* deepsky.h — what is to be seen past either end of the planets' calendar
 * (deeptime.h), in the same disc: Android's DeepDial and DeepGlobe, made for
 * a screen a tenth as wide.
 *
 * Whatever is round the middle of the disc, which is nearly all there is of
 * light in it — space, the cloud, the orbits, the Sun of any size, what it
 * lets go of, the last hole and its flash — is a colour by how far from the
 * middle it is, and painted all at once by that. Over it go the stars, the
 * grains of a galaxy, the planets; and at a stop, its story: most often the
 * world it happened to, which comes from its orbit to the middle, and then
 * what befell it, once.
 *
 * All of it is drawn again each time, and there is nothing to be put back. */
#ifndef DEEPSKY_H
#define DEEPSKY_H

#include "ball.h"
#include "deeptime.h"

#define DEEP_R ORRERY_R
#define DEEP_Y ORRERY_Y
#define DEEP_EDGE (DEEP_R + 2)       /* and with its edge */
#define TONES (4 * DEEP_EDGE + 4)

/* What it works in: some fifty thousand bytes, of whatever has no use for
 * them meanwhile. */
#define NEAR_WIDE 96
#define LITTLE_WIDE 48
#define RAIL 340
typedef struct {
    u32 tone[TONES], was[TONES];     /* by how far from the middle, in quarters of a pixel: 0xRRGGBB; and in the last picture */
    u16 dyed[4][TONES];              /* and as the screen has it, for each pixel of two by two */
    struct { short at; u16 share; } rail[RAIL];      /* the pixels its stops are on: from the middle; and how much, of 256 */
    int rails;
    OrbDyes dyes, little_dyes;       /* the world that is near, and a lesser one: what they are painted with, */
    u16 near[NEAR_WIDE * NEAR_WIDE]; /* and they */
    u16 little[LITTLE_WIDE * LITTLE_WIDE];
    int radius, row, little_radius;  /* of what is in those: how large; and which rows of it are the oldest */
    short covered, turned;           /* and what they were painted as */
    u32 rim, little_looks;
    signed char stop;                /* whose they are */
} DeepRoom;

typedef struct {
    int s;                           /* where on the road it is, Q16 */
    const u32 *turn;                 /* where the planets are at that end of the calendar (orrery.h) */
    int cx, was;                     /* the middle of the disc, an even one; and where it is on the picture there is */
    int swept;                       /* how far the Earth has gone round since that, Q16 of a turn */
    int stop;                        /* the stop whose story it is, or 0; */
    int since;                       /* ms since it was got to; and how much of the way it has come, */
    int near;                        /* Q12 */
    int told;                        /* and the last there was, whose story got to its end */
    short lit[8], sun_lit;           /* how much their rings are lit yet, for what they were singing, of 256 */
} DeepScene;

/* Of nothing in the room yet. */
void deep_room(DeepRoom *room);
/* The whole disc and what is round it that it has left. */
void deep_picture(u16 *fb, DeepRoom *room, const DeepScene *k);
/* What a story takes, ms: from then on, nothing in it moves. */
int deep_lasts(int stop);
/* What is to be heard of it between two moments of it. */
enum { DEEP_NOTHING, DEEP_BLOW, DEEP_GREAT_BLOW, DEEP_GLASS, DEEP_GLASSES, DEEP_LOW };
int deep_heard(int stop, int from, int to);

/* ---- between the two files of it ---------------------------------------------------- */

/* Where it is drawn: about the middle of the disc. */
typedef struct {
    u16 *fb, *mid;
    int cx;                          /* and that, Q8 */
    DeepRoom *room;
    const DeepScene *k;
    DeepLook look;
} Deep;

#define DEEP_CY (DEEP_Y * 256)
/* The light by how far it is from the middle, Q2: so much of an ink from
 * here to there, of 256 at one end and at the other; or going out, fast and
 * then slowly; or a line, a disc, both Q8. */
void tone_slope(u32 *tone, int from, int to, u32 ink, int a, int b);
void tone_soft(u32 *tone, int from, int to, u32 ink, int a);
void tone_line(u32 *tone, int r, int half, u32 ink, int a);
void tone_disc(u32 *tone, int r, u32 ink, int a);
/* Something small and round at (x, y) from the middle, Q8, if it is within
 * the disc; and something with no edge, as wide as r pixels, which may be
 * leaning, as what lies on a ball does: z of 16384 as deep as wide, towards
 * the middle of what is at (from_x, from_y). */
void deep_dot(const Deep *d, int x, int y, int r, u32 ink, int a);
void deep_glow(const Deep *d, int x, int y, int r, u32 ink, int a);
void deep_patch(const Deep *d, int x, int y, int towards_x, int towards_y, int z, int r, u32 ink, int a);
/* A galaxy's grains, about (x, y), pixels; so large, how deep it is of 256,
 * how it leans, and how far round it has gone, both of 256; how bright. */
void deep_galaxy(const Deep *d, int x, int y, int size, int deep, int lean, int round, int grains, int a);
/* So far out, Q8, that way, anticlockwise from the right; and where a planet
 * is. */
void deep_way(int r, u32 turn, int *x, int *y);
void deep_planet(const Deep *d, int body, int *x, int *y);
/* Two colours, and so much of 256 of the second. */
u32 deep_mix(u32 a, u32 b, int k);
u16 deep_ink(u32 c);                 /* as the screen has it */
/* Which way what there is by chance goes: three numbers of ±127, of 170. */
extern const s8 deep_motes[], deep_swimmers[];
extern const u16 deep_far[];
extern const u8 deep_maps[], deep_dyes[];
#define MOTES 170

/* The story: what it changes of the look, before anything is drawn; what of
 * its own is round the middle; what goes behind the planets, and over all. */
void story_look(Deep *d);
void story_tones(Deep *d);
void story_told(Deep *d);

#endif
