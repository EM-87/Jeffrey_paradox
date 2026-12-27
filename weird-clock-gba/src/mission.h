/* mission.h — something to get right before an alarm will stop
 * (Mission.kt): a sum, which a hand that is only swatting at the noise
 * cannot do. Five rungs, from what a child does to a minute's thought: an
 * alarm that nobody can turn off at six in the morning would be worse than
 * one that is too easy.
 *
 * It is answered on a pad, as a phone's:
 *   the cross    from key to key, round the edges
 *   A            the key
 *   B            rubs out the last figure; with none, back to what rings
 *   START        that is the answer, as the pad's last key
 * A wrong one costs another sum. The phone shakes too, and counts it: there
 * is nothing here that would feel it. */
#ifndef MISSION_H
#define MISSION_H

#include "render.h"

#define MISSION_LEVELS 5
#define MISSION_LEVEL 3              /* the one an alarm gets if nobody says */

/* What is asked: what there is to work out, how the line of the answer
 * begins, and the answer. An equation takes two lines to ask. */
typedef struct {
    char text[12], more[12], ask[6];
    int answer;
} Problem;

/* One to be going on with; seed: where the last one left it, any number at
 * first. */
void mission_problem(Problem *p, int level, u32 *seed);

#define FIGURES 4
typedef struct {
    Problem p;
    int level;
    u32 seed;
    char typed[FIGURES + 1];
    int key;                         /* of the twelve, along the rows */
    unsigned dir;
    int held;
    int no;                          /* frames that it still says no for */
    int yes;                         /* and since it has been right */
} Mission;

/* What came of a button: nothing; something to be drawn; wrong; right; or
 * that it is to be left. */
enum { MS_NONE, MS_MOVED, MS_WRONG, MS_RIGHT, MS_LEFT };
#define NO_FRAMES 36
#define YES_FRAMES 40

void mission_open(Mission *m, int level, u32 seed);
int mission_step(Mission *m, unsigned held, unsigned hit);
/* So many frames go by. Whether something of it has moved. */
int mission_pass(Mission *m, int frames);

/* All of it, over what of it there was (form.h, form_forget); say: what it
 * rings for, or that it is only being tried. */
void mission_draw(u16 *fb, const Mission *m, const char *say);

#endif
