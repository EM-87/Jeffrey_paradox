/* wind.c — see wind.h. */
#include "wind.h"
#include "keys.h"
#include "spring.h"

void wind_reset(Wind *w)
{
    w->x = w->v = 0;
    w->winding = 0;
    w->hand = WIND_SECOND;
    w->dir = 0;
    w->held = 0;
    w->turns = 0;
    w->grabbed = 0;
}

/* Slow for half a second, so a tap moves the hand a little; then faster
 * until, at three seconds, two turns a second. In turns per frame, Q16. */
#define RATE_START (65536 / 480)          /* an eighth of a turn a second */
#define RATE_TOP   (65536 / 30)           /* two turns a second */
#define RAMP_FROM  30
#define RAMP_TO    180

int wind_rate(int held)
{
    if (held <= RAMP_FROM) return RATE_START;
    if (held >= RAMP_TO) return RATE_TOP;
    return RATE_START + (RATE_TOP - RATE_START) * (held - RAMP_FROM) / (RAMP_TO - RAMP_FROM);
}

/* The spring's end, as androidx decides it: the value within 0.75 of its
 * minimumVisibleChange (0.02) of rest, and the speed within 62.5 times
 * that. In Q8: 0.015 s is 3.84, and 0.9375 s/s is 240. */
#define REST_X 4
#define REST_V 240

void spring_step(long long *x, long long *v)
{
    long long nx = (SPRING_XX * *x + SPRING_XV * *v) >> 24;
    long long nv = (SPRING_VX * *x + SPRING_VV * *v) >> 24;
    *x = nx;
    *v = nv;
    if (nx > -REST_X && nx < REST_X && nv > -REST_V && nv < REST_V) *x = *v = 0;
}

void wind_step(Wind *w, unsigned keys, int live_q8, int hours)
{
    int dir = (keys & K_UP) ? 1 : (keys & K_DOWN) ? -1 : 0;
    if (!dir) {
        w->winding = 0;
        w->held = 0;
        if (w->x || w->v) spring_step(&w->x, &w->v);
        return;
    }
    int hand = (keys & K_B) ? WIND_HOUR : (keys & K_A) ? WIND_MINUTE : WIND_SECOND;
    if (!w->winding) { w->grabbed = 1; w->turns = 0; }
    if (!w->winding || hand != w->hand || dir != w->dir) w->held = 0;
    w->winding = 1;
    w->hand = hand;
    w->dir = dir;
    w->v = 0;                       /* caught: the spring lets go */
    /* One turn of each hand, in seconds. */
    long long turn = hand == WIND_SECOND ? 60 : hand == WIND_MINUTE ? 3600 : (long long)hours * 3600;
    w->x -= live_q8;
    w->x += dir * ((turn * 256 * wind_rate(w->held)) >> 16);
    w->turns += dir * wind_rate(w->held);
    if (w->x > WIND_MAX_Q8) w->x = WIND_MAX_Q8;
    if (w->x < -WIND_MAX_Q8) w->x = -WIND_MAX_Q8;
    w->held++;
}
