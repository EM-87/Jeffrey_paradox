/* setclock.c — see setclock.h. */
#include "setclock.h"
#include "keys.h"

void setclock_open(SetClock *s, u32 now)
{
    s->secs = now - now % 60;
    s->dir = 0;
    s->held = 0;
}

/* Whether a direction held for this many frames fires this frame: on the
 * press, then after a pause, then ever faster. At 60 frames a second. */
int key_repeat(int held)
{
    if (held == 0) return 1;
    if (held < 24) return 0;
    if (held < 60) return (held - 24) % 6 == 0;
    if (held < 120) return held % 3 == 0;
    return 1;
}

/* Minutes go five at a time once the hand has been spinning a while, so
 * that half a day round is a few seconds and not twelve. */
static int minute_step(int held) { return held >= 240 ? 5 : 1; }

static u32 add(u32 secs, long long delta)
{
    long long v = (long long)secs + delta;
    if (v < (long long)SETCLOCK_MIN) v = SETCLOCK_MIN;
    if (v > (long long)SETCLOCK_MAX) v = SETCLOCK_MAX;
    return (u32)v;
}

int setclock_step(SetClock *s, unsigned held, unsigned hit)
{
    if (hit & K_START) {
        s->secs -= s->secs % 60;
        return SC_SAVE;
    }
    if (hit & K_B) return SC_CANCEL;

    static const unsigned DIRS[] = {K_UP, K_DOWN, K_RIGHT, K_LEFT, K_R, K_L};
    unsigned dir = 0;
    for (unsigned i = 0; i < sizeof DIRS / sizeof *DIRS; i++)
        if (held & DIRS[i]) { dir = DIRS[i]; break; }
    if (!dir) { s->dir = 0; s->held = 0; return SC_EDITING; }
    dir |= held & K_A;
    if (dir != s->dir) { s->dir = dir; s->held = 0; }
    else s->held++;
    if (!key_repeat(s->held)) return SC_EDITING;

    int mod = (dir & K_A) != 0;
    switch (dir & ~(unsigned)K_A) {
    case K_UP:    s->secs = add(s->secs, mod ? 3600 : 60 * minute_step(s->held)); break;
    case K_DOWN:  s->secs = add(s->secs, mod ? -3600 : -60 * minute_step(s->held)); break;
    case K_RIGHT: s->secs = mod ? civil_add_months(s->secs, 1) : add(s->secs, 86400); break;
    case K_LEFT:  s->secs = mod ? civil_add_months(s->secs, -1) : add(s->secs, -86400); break;
    case K_R:     s->secs = civil_add_months(s->secs, 12); break;
    case K_L:     s->secs = civil_add_months(s->secs, -12); break;
    }
    return SC_EDITING;
}
