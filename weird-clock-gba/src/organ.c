/* organ.c — see organ.h. */
#define SONG_DATA
#include "organ.h"
#include "mix.h"
#include "render.h"
#include <math.h>

extern const u8 SONG_BYTES[];        /* fonts.S */

#define ONE (1 << 20)
#define LOTS(ms) ((ms) * 16 / 125)   /* of 7.8 ms */
/* The share of what is left that is made up in a lot, for a step of e in so
 * many of them: Q15. */
#define GLIDE 14015                  /* 14 ms, twice over */
#define OPENS 3049                   /* 80 */
#define LIGHTS 723                   /* 350 */
#define COMES 4000                   /* 60 */
#define GOES 462                     /* 550, as in a church */
#define LEAVES 4                     /* lots, when it has to be gone */
#define NOTHING (ONE >> 12)
#define GLASS SING_MERCURY           /* the pipe they are blown of */

void organ_sing(Organ *o, const Part *p)
{
    int fresh = !o->on || (!o->level && o->left <= 0);
    for (int i = 0; i < PIPES; i++) {
        o->asked[i] = p->note[i];
        o->wide[i] = p->open[i] * (ONE >> 14);
        /* One that was shut has nothing to slide from. */
        if (fresh || o->open[i] < NOTHING) o->chasing[i] = o->note[i] = p->note[i];
        if (fresh) { o->open[i] = o->wide[i]; o->high[i] = 0; }
    }
    o->lamp_asked = p->bright * (ONE >> 14);
    if (fresh) { o->lamp = o->lamp_asked; o->level = 0; o->z[0] = o->z[1] = 0; }
    o->loud = p->loud * (ONE >> 14);
    o->left = LOTS(90000);
    if (o->going) { o->going = 0; o->room = 0; }
    o->quiet = 0;
    o->on = 1;
}

void organ_rest(Organ *o, int ms) { if (o->left > LOTS(ms)) o->left = LOTS(ms); }

void organ_glasses(Organ *o, int n, int minor, int ms, int loud)
{
    static const u8 STEP[2][3] = {{0, 4, 7}, {0, 3, 7}};
    if (n > GLASSES) n = GLASSES;
    for (int i = 0; i < n; i++) {
        int half = STEP[minor][i % 3] + i / 3 * 12;
        /* 523.25 Hz, as how far a sample goes in 2^32 of them: 2^27.03. */
        o->glass_pace[i] = (u32)(pow(2, 27.03136 + half / 12.0));
        o->glass_at[i] = 0;
        o->glass_high[i] = 0;
        o->glass_to[i] = PIPE_LOUD[GLASS] * loud >> 8;
        o->glass_in[i] = (u8)(i * LOTS(ms) + 1);
    }
    if (o->going) { o->going = 0; o->room = 0; }
    if (!o->on) { o->level = 0; o->left = 0; o->z[0] = o->z[1] = 0; o->lamp = o->lamp_asked = 0; }
    for (int i = 0; i < PIPES && !o->on; i++) o->open[i] = o->high[i] = 0;
    o->quiet = 0;
    o->on = 1;
}

void organ_hush(Organ *o) { if (o->on && !o->going) o->going = LEAVES + 1; }

#if defined(__arm__) && !defined(NO_IWRAM)
/* A pipe's share of a lot, each four of them a little louder and a little
 * higher than the four before: fourteen cycles a sample. */
HOT_NEAR_IN(PART_PLANETS) static u32 pipe(int *acc, const u8 *wave, u32 at, u32 pace, int higher, int high, int louder)
{
    int *end = acc + MIX_N;
    u32 v;
#define SAMPLE(r) "ldrb %[v], [%[wave], %[at], lsr %[to]]\n add %[at], %[at], %[pace]\n mla " r ", %[high], %[v], " r "\n"
    __asm__ volatile(
        "1: ldmia %[acc], {r4-r7}\n"
        SAMPLE("r4") SAMPLE("r5") SAMPLE("r6") SAMPLE("r7")
        "add %[pace], %[pace], %[higher]\n"
        "add %[high], %[high], %[louder]\n"
        "stmia %[acc]!, {r4-r7}\n"
        "cmp %[acc], %[end]\n"
        "bne 1b\n"
        : [acc] "+r" (acc), [at] "+r" (at), [pace] "+r" (pace), [high] "+r" (high), [v] "=&r" (v)
        : [wave] "r" (wave), [higher] "r" (higher), [louder] "r" (louder), [end] "r" (end), [to] "i" (32 - WAVE_BITS)
        : "r4", "r5", "r6", "r7", "cc", "memory");
    return at;
}
#else
static u32 pipe(int *acc, const u8 *wave, u32 at, u32 pace, int higher, int high, int louder)
{
    for (int k = 0; k < MIX_N; k++) {
        acc[k] += wave[at >> (32 - WAVE_BITS)] * high;
        at += pace;
        if ((k & 3) == 3) { pace += (u32)higher; high += louder; }
    }
    return at;
}
#endif

/* The filter over them all, of two poles; and the middle of the waves,
 * which are bytes from nought up, taken away. */
HOT_NEAR_IN(PART_PLANETS) static void shine(int *acc, int middle, int step, const int *by, int *z)
{
    int b0 = by[0], a1 = by[1], a2 = by[2], z1 = z[0], z2 = z[1];
    const int *end = acc + MIX_N;
    do {
        for (int k = 4; k; k--) {
            int t = ((*acc - middle) >> PIPE_FINER) * b0;
            int y = (t + z1) >> 12;
            z1 = 2 * t - a1 * y + z2;
            z2 = t - a2 * y;
            *acc++ = y;
        }
        middle += step;
    } while (acc < end);
    z[0] = z1;
    z[1] = z2;
}

/* The church. Four echoes, 138 to 262 ms long and none a multiple of
 * another, at half the rate, which is as much as there is to hear in what
 * comes back; each fed with what is sung and with what the four of them
 * give, crossed, and a little less of that each time, and less yet of what
 * is high: three seconds to be gone, and one and a half. A quarter as loud
 * in there as it is outside, for them to add up. */
static const short LONG[ECHOES] = {1129, 1447, 1787, 2143};
static const u8 BACK[ECHOES] = {141, 128, 115, 103};          /* of 256, a time round */
#define DULL 61

HOT_NEAR_IN(PART_PLANETS) static int *stands(int *acc, Organ *o, short *const *at, int n)
{
    short *p0 = at[0], *p1 = at[1], *p2 = at[2], *p3 = at[3];
    int y0 = o->dull[0], y1 = o->dull[1], y2 = o->dull[2], y3 = o->dull[3], was = o->said;
    do {
        int in = (acc[0] + acc[1]) >> 3;
        y0 = (y0 * DULL + *p0 * BACK[0] + 128) >> 8;
        y1 = (y1 * DULL + *p1 * BACK[1] + 128) >> 8;
        y2 = (y2 * DULL + *p2 * BACK[2] + 128) >> 8;
        y3 = (y3 * DULL + *p3 * BACK[3] + 128) >> 8;
        int a = (y0 + y1) >> 1, b = (y0 - y1) >> 1, c = (y2 + y3) >> 1, d = (y2 - y3) >> 1;
        *p0++ = (short)(in + a + c);
        *p1++ = (short)(in + b + d);
        *p2++ = (short)(in + a - c);
        *p3++ = (short)(in + b - d);
        int is = (b + d) * 3;
        *acc++ += (was + is) >> 1;
        *acc++ += is;
        was = is;
    } while (--n);
    o->dull[0] = y0; o->dull[1] = y1; o->dull[2] = y2; o->dull[3] = y3;
    o->said = was;
    return acc;
}

/* 2^x, for x in octaves, Q20. */
HOT_NEAR_IN(PART_PLANETS) static u32 power(int x)
{
    const unsigned *t = EXP2 + (x >> 13 & 127);
    u32 v = t[0] + ((t[1] - t[0]) >> 9) * (u32)(x >> 4 & 511);
    int to = 30 - (x >> 20);
    return to > 0 ? v >> to : v << -to;
}

HOT_IN(PART_PLANETS) int organ_run(Organ *o, int *acc)
{
    if (!o->on) return 0;
    int loud = o->left > 0 ? o->loud : 0;
    if (o->left > 0) o->left--;
    o->level += (loud - o->level) * (loud > o->level ? COMES >> 5 : GOES >> 5) >> 10;
    if (!loud && o->level < NOTHING) o->level = 0;
    int middle = 0, step = 0, heard = 0;
    for (int i = 0; i < PIPES; i++) {
        o->open[i] += (o->wide[i] - o->open[i]) * (OPENS >> 5) >> 10;
        o->chasing[i] += (o->asked[i] - o->chasing[i]) * (GLIDE >> 7) >> 8;
        o->note[i] += (o->chasing[i] - o->note[i]) * (GLIDE >> 7) >> 8;
        int high = (PIPE_LOUD[i] * (o->open[i] >> 8) >> 12) * (o->level >> 8) >> 12;
        if (!high && !o->high[i]) { o->pace[i] = 0; continue; }
        u32 to = power(PIPE_BASE[i] + o->note[i]);
        u32 pace = o->pace[i] ? o->pace[i] : to;
        int louder = (high - o->high[i]) >> 5;
        o->at[i] = pipe(acc, SONG_BYTES + (i << WAVE_BITS), o->at[i], pace, (int)(to - pace) >> 5, o->high[i], louder);
        middle += o->high[i] * 128;
        step += louder * 128;
        o->high[i] = high;
        o->pace[i] = to;
        heard = 1;
    }
    for (int i = 0; i < GLASSES; i++) {
        if (o->glass_in[i]) { o->glass_in[i]--; heard = 1; continue; }
        if (!o->glass_high[i] && !o->glass_to[i]) continue;
        int high = o->glass_high[i], louder = (o->glass_to[i] - high) >> 5;
        o->glass_at[i] = pipe(acc, SONG_BYTES + (GLASS << WAVE_BITS), o->glass_at[i], o->glass_pace[i], 0, high, louder);
        middle += high * 128;
        step += louder * 128;
        o->glass_high[i] = high + louder * 32;
        /* A third of a second to a third of it; and struck, a little louder yet. */
        o->glass_to[i] = o->glass_to[i] > 200 ? o->glass_to[i] - (o->glass_to[i] >> (high ? 5 : 3)) : 0;
        if (!o->glass_to[i] && o->glass_high[i] < 64) o->glass_high[i] = 0;
        heard = 1;
    }
    o->lamp += (o->lamp_asked - o->lamp) * (LIGHTS >> 3) >> 12;
    if (heard) {
        int x = (o->lamp + ONE) >> 6, by[3];               /* sixteenths, Q10 */
        const short *l = LAMP[x >> 10 < 31 ? x >> 10 : 31];
        x -= (x >> 10 < 31 ? x >> 10 : 31) << 10;
        for (int k = 0; k < 3; k++) by[k] = l[k] + ((l[k + 3] - l[k]) * x >> 10);
        shine(acc, middle, step, by, o->z);
        o->quiet = 0;
    }
    if (o->room) {
        int *a = acc;
        for (int left = MIX_N / 2; left; ) {
            short *at[ECHOES], *room = o->room;
            int n = left;
            for (int i = 0; i < ECHOES; i++) {
                at[i] = room + o->echo[i];
                room += LONG[i];
                if (LONG[i] - o->echo[i] < n) n = LONG[i] - o->echo[i];
            }
            a = stands(a, o, at, n);
            for (int i = 0; i < ECHOES; i++) o->echo[i] = (short)(o->echo[i] + n == LONG[i] ? 0 : o->echo[i] + n);
            left -= n;
        }
    }
    if (o->going) {
        /* A fourth of it less in each lot, by eights. */
        int g = (--o->going) * 64;
        if (g) for (int k = 0; k < MIX_N; k += 8, g -= 4) for (int j = 0; j < 8; j++) acc[k + j] = acc[k + j] * g >> 8;
        else {
            for (int k = 0; k < MIX_N; k++) acc[k] = 0;
            for (int i = 0; i < GLASSES; i++) o->glass_in[i] = 0, o->glass_high[i] = o->glass_to[i] = 0;
            o->level = o->left = 0;
            o->room = 0;
            o->on = 0;
        }
        return o->on;
    }
    if (heard || loud) return 1;
    /* Nobody sings: what there is yet is the church, until it is less than
     * can be told from nothing; or all of it is to be gone. */
    if (o->room) {
        int most = 0;
        for (int k = 0; k < MIX_N; k += 5) {
            int a = acc[k] < 0 ? -acc[k] : acc[k];
            if (a > most) most = a;
        }
        if (most > 160) o->quiet = 0;
        if (++o->quiet < 40) return 1;
    }
    o->on = 0;
    return 0;
}
