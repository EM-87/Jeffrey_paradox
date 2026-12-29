/* organ.h — what the planets sing on (KeplerOrgan and SkyChoir): six pipes,
 * worked out as they sound, a lot of the mixer's at a time (mix.h). Nothing
 * of it is recorded but one turn of each pipe's wave.
 *
 * No tremolo and no two pipes to a voice, for the reason Android's has: six
 * notes in tune stand still, and six nearly so beat, and the whole of it is
 * hearing the one turn into the other. A pipe slides from a note to the
 * next it is asked for, opens and closes, and the lamp over all of them is
 * a filter that lets through more of what is high the better in tune they
 * are.
 *
 * And they stand in a church, which is four echoes that feed one another:
 * what is sung comes back for some three seconds. */
#ifndef ORGAN_H
#define ORGAN_H

#include "song.h"

#define ECHOES 4
#define GLASSES 8
#define ECHO_ROOM (1129 + 1447 + 1787 + 2143)       /* what the four take, two bytes each */

typedef struct Organ {
    u32 at[PIPES], pace[PIPES];      /* where in its wave each is, and how far it goes a sample, of 2^32 */
    int high[PIPES];                 /* how loud the last lot left it */
    int asked[PIPES], chasing[PIPES], note[PIPES];           /* octaves, Q20 */
    int wide[PIPES], open[PIPES];    /* how far open it is to be, and is: Q20 */
    int lamp_asked, lamp;            /* Q20, from -1 to 1 */
    int loud, level;                 /* Q20 */
    int z[2];                        /* the filter's */
    short *room;                     /* the echoes', ECHO_ROOM of them, all nought to begin with; or 0, out in the open */
    short echo[ECHOES];              /* how far round its own each of them is */
    int dull[ECHOES], said;          /* and what it gave back last; and all of them */
    int left;                        /* lots it goes on being sung for */
    u32 glass_at[GLASSES], glass_pace[GLASSES];              /* what is struck, over it: as the pipes */
    int glass_high[GLASSES], glass_to[GLASSES];
    u8 glass_in[GLASSES];            /* lots until it is */
    u8 going;                        /* all of it is to be gone, and fast: lots left of that, + 1 */
    u8 on;                           /* there is something of it to be heard */
    u8 quiet;                        /* lots since there was */
} Organ;

/* This, from now on: for a minute and a half at most, for keys that never
 * come up are keys nobody has told of. */
void organ_sing(Organ *o, const Part *p);
/* What is being sung, for so long yet, ms; and then no more. */
void organ_rest(Organ *o, int ms);
/* So many glasses struck, one after another, so many ms apart: a chord from
 * the do in the middle of the piano's treble up, so loud of 256. */
void organ_glasses(Organ *o, int n, int minor, int ms, int loud);
/* All of it gone, the church too, in three hundredths of a second; and with
 * that it has no church. */
void organ_hush(Organ *o);
/* The next lot, added to acc, MIX_N of them, in which there is nothing
 * else yet. Whether there is any more to come. */
int organ_run(Organ *o, int *acc);

#endif
