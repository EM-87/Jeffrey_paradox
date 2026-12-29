/* swing.h — what a hand sends round and lets go of, and comes home by
 * itself: Android's WorldSpin, for the turning Earth.
 *
 * Held, it gathers speed. Let go of while it goes fast, nothing pulls at
 * it: it goes round, losing a little all the time to the air, until it is
 * slow enough for a spring to catch it, which brings it home, a touch past
 * it, and to rest. And it can be sent home from anywhere without a push: at
 * a steady pace and slowing down, and somewhere else on the way there. */
#ifndef SWING_H
#define SWING_H

typedef struct {
    float at, rate;                  /* how far from home it is, degrees; and a second */
    unsigned char how;               /* SWING_* */
} Swing;
enum { SWING_HOME, SWING_HELD, SWING_COASTS, SWING_SPRINGS, SWING_ROLLS };

/* So many milliseconds later: pushed one way, 1, or the other, -1, or not,
 * and going no faster than most. Whether it has moved. */
int swing_step(Swing *s, int way, float most, int ms);
/* It is so far from home, and goes there, with whatever speed it has. */
void swing_roll(Swing *s, float at);

#endif
