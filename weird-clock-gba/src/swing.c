/* swing.c — see swing.h. */
#include "swing.h"

/* The app's (WorldSpin): the spring, by how far it is, and what settles it;
 * the air; how slow it is when the one hands it over to the other; and what
 * is near enough to home, and slow enough. */
#define PULL 8.0f
#define SETTLING 2.6f
#define COASTING 1.1f
#define HANDOVER 90.0f
#define STILL_AT 0.5f
#define STILL_RATE 3.0f
#define TOP 1440.0f

/* A hand on it: what it has from the first, what it gains a second, and how
 * much sooner it is stopped than it gathers. */
#define SETS_OFF 40.0f
#define GAINS 460.0f
#define BRAKES 4.0f
/* On its own: for so many degrees left, so many times that a second; and
 * how long it takes to have the speed it wants, seconds. */
#define KEEN 5.0f
#define TAKES 0.09f

#define STEP 17                      /* ms, at the most, at a time */

static float within(float v, float most) { return v > most ? most : v < -most ? -most : v; }

void swing_roll(Swing *s, float at)
{
    s->at = at;
    s->how = SWING_ROLLS;
}

int swing_step(Swing *s, int way, float most, int ms)
{
    if (way) s->how = SWING_HELD;
    else if (s->how == SWING_HELD) s->how = s->rate > HANDOVER || s->rate < -HANDOVER ? SWING_COASTS : SWING_SPRINGS;
    if (s->how == SWING_HOME) return 0;
    float was = s->at;
    if (ms > 100) ms = 100;
    while (ms > 0) {
        float dt = (float)(ms > STEP ? STEP : ms) * 0.001f, v = s->rate;
        ms -= STEP;
        if (s->how == SWING_HELD) {
            v *= (float)way;
            if (v < 0) v += GAINS * BRAKES * dt;
            else v = (v < SETS_OFF ? SETS_OFF : v) + GAINS * dt;
            v = within(v, most) * (float)way;
        } else if (s->how == SWING_COASTS) {
            v -= COASTING * v * dt;
            if (v <= HANDOVER && v >= -HANDOVER) s->how = SWING_SPRINGS;
        } else if (s->how == SWING_SPRINGS) v = within(v - (PULL * s->at + SETTLING * v) * dt, TOP);
        else v += (within(-KEEN * s->at, most) - v) * (dt * (1 / TAKES));
        s->rate = v;
        s->at += v * dt;
    }
    if (s->how >= SWING_SPRINGS && s->at < STILL_AT && s->at > -STILL_AT && s->rate < STILL_RATE && s->rate > -STILL_RATE)
        *s = (Swing){0, 0, SWING_HOME};
    return s->at != was;
}
