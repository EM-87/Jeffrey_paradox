/* flight.c — see flight.h. */
#include "flight.h"
#include <math.h>

#define YEAR 365.25f
#define SETS_OFF 4.0f                /* days a second, at the least */
#define GROWS 650.0f                 /* ms, for a hand to have it e times as fast */
#define HOLDS 260                    /* ms from which a press is more than one */
/* A coast's last stretch: so fast, and so many days of it, which are three
 * seconds and a half; and a chord's, eleven. */
#define LANDS_AT 400.0f
#define LANDS_IN 467.0f
#define CHORD_AT 9.24f
#define CHORD_IN 45.0f

/* The Centuries' of the app: up to three a second; held six seconds, to
 * nine. */
float flight_centuries(int held)
{
    float x = (float)(held - 6000) * (1 / 3000.0f);
    x = x < 0 ? 0 : x > 1 ? 1 : x;
    return (300 + 600 * x * x * (3 - 2 * x)) * YEAR;
}

/* How fast it goes with so many days to go. */
static float with_left(int how, float left)
{
    if (how == FLY_A_DAY) return left * 14 + 0.5f;
    if (how == FLY_SHADOW && left < 100) return left < 0.125f ? left * 0.5f + 0.03f : (left - 0.125f) * 3 + 0.0925f;
    float at = how == FLY_CHORD ? CHORD_AT : LANDS_AT, in = how == FLY_CHORD ? CHORD_IN : LANDS_IN;
    if (left > in) return at + (left - in) * 5;
    float x = left / in;
    /* A third law for a coast; the app's for a chord, the 1.3 of 2.3. */
    return how == FLY_CHORD ? at * powf(x, 0.5652f) : at * powf(x, 0.6667f);
}

static s64 whole(float days) { return (s64)floorf(days + 0.5f) * A_DAY; }

/* From here on by itself: how far it gets. */
static void coast(Flight *f)
{
    float v = f->speed < 0 ? -f->speed : f->speed, far;
    if (v > LANDS_AT) far = LANDS_IN + (v - LANDS_AT) * 0.2f;
    else { float u = sqrtf(v / LANDS_AT); far = LANDS_IN * u * u * u; }
    float at = (float)(f->at >> 8) * (1 / 256.0f);
    f->goal = whole(f->speed < 0 ? at - far : at + far);
    /* No less than to the next whole one that way. */
    s64 by = f->goal - f->at;
    if (f->speed > 0 && by <= 0) f->goal += A_DAY;
    if (f->speed < 0 && by >= 0) f->goal -= A_DAY;
    f->how = FLY_COASTS;
}

void flight_wound(Flight *f, int way)
{
    if (way == f->way) return;
    if (way) {
        /* A day, from whatever whole one it is at or was going to by days;
         * which, if it is held, becomes a run. */
        f->held = 0;
        if (f->how == FLY_STILL || f->how == FLY_A_DAY) {
            s64 from = f->how == FLY_A_DAY ? f->goal : (f->at + A_DAY / 2) & ~(s64)(A_DAY - 1);
            f->goal = from + way * A_DAY;
            f->how = FLY_A_DAY;
        } else f->how = FLY_HELD;
    } else if (f->how == FLY_HELD) coast(f);
    f->way = (signed char)way;
}

void flight_to(Flight *f, s64 goal, int how)
{
    f->goal = goal;
    f->how = goal == f->at ? FLY_STILL : (u8)how;
}

int flight_step(Flight *f, int ms, float most, s64 first, s64 last)
{
    if (f->way) {
        if (f->held < 30000) f->held = (short)(f->held + ms);
        if (f->how <= FLY_A_DAY && f->held >= HOLDS) f->how = FLY_HELD;
    }
    if (f->how == FLY_STILL) return 0;
    if (ms > 100) ms = 100;
    float s = (float)ms * 0.001f, v = f->speed;
    s64 was = f->at;
    if (f->how == FLY_HELD) {
        v *= f->way;
        if (v < 0) { v *= expf(-s * 9); if (v > -SETS_OFF) v = SETS_OFF; }
        else v = v < SETS_OFF ? SETS_OFF : v * expf((float)ms * (1 / GROWS));
        if (v > most) v = most;
        f->speed = v * f->way;
        f->at += (s64)(f->speed * s * A_DAY);
    } else {
        s64 by = f->goal - f->at;
        float left = (float)((by < 0 ? -by : by) >> 4) * (16.0f / A_DAY);
        float v1 = with_left(f->how, left);
        /* Off again from whatever it was doing: against it, it is stopped
         * first; and so many times as fast in each like time. */
        v = by < 0 ? -v : v;
        if (f->how >= FLY_THERE) {
            if (v < 0) { v *= expf(-s * 12); if (v > -SETS_OFF) v = SETS_OFF; }
            else v = (v < SETS_OFF ? SETS_OFF : v) * expf(s * 5.5f);
            if (v > v1) v = v1;
        } else v = v1;
        f->speed = by < 0 ? -v : v;
        if (v * s >= left - 1 / 64.0f) {
            f->at = f->goal;
            f->speed = 0;
            f->how = FLY_STILL;
        } else f->at += (s64)(f->speed * s * A_DAY);
    }
    if (f->at < first || f->at > last) {
        f->at = f->at < first ? first : last;
        f->speed = 0;
        f->how = FLY_STILL;
    }
    return f->at != was;
}
