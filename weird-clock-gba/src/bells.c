/* bells.c — see bells.h. */
#include "bells.h"
#include "alarm.h"
#include "mix.h"
#include "save.h"

static int part(Ring *r, int what, int times, int at, int every)
{
    if (times < 1) return 0;
    r->what = (u8)what;
    r->times = (u8)times;
    r->at = (u16)at;
    r->every = (u16)every;
    return 1;
}

/* A horn's count: the last is held for longer, which is how it is known to
 * be the last. */
static int blown(Ring *r, int what, int n, int every)
{
    int k = part(r, what, n - 1, 0, every);
    return k + part(r + k, what + 1, 1, (n - 1) * every, 0);
}

int bells_peal(int bell, int chimes, int hour, int minute, Ring out[RINGS])
{
    if (!chimes) return 0;
    if (bell == BELL_SHIP) {
        /* A ship's keeps its own: the watch is of four hours, and a stroke
         * more every half, in pairs. Quarters mean nothing at sea. */
        if (minute != 0 && minute != 30) return 0;
        int n = hour % 4 * 2 + (minute != 0);
        if (!n) n = 8;
        int k = part(out, SND_SHIP, (n + 1) / 2, 0, 1500);
        return k + part(out + k, SND_SHIP, n / 2, 400, 1500);
    }
    if (minute == 0) {
        int n = hour % 12 ? hour % 12 : 12;
        switch (bell) {
        case BELL_GONG: return part(out, SND_GONG, 1, 0, 0);
        case BELL_HORN: return blown(out, SND_HORN, n, 950);
        case BELL_BEEP: return part(out, SND_PIP, n, 0, 200);
        default: return part(out, SND_COUNT, n, 0, 1300);
        }
    }
    if (chimes == CHIME_HALVES && minute == 30) {
        switch (bell) {
        case BELL_HORN: return part(out, SND_HORN_HALF, 1, 0, 0);
        case BELL_BEEP: return part(out, SND_PIP, 2, 0, 120);
        default: return part(out, SND_HALF, 1, 0, 0);
        }
    }
    if (chimes == CHIME_QUARTERS && minute % 15 == 0) {
        /* One round for the first quarter, two for the second... */
        int n = minute / 15;
        switch (bell) {
        case BELL_HORN: return blown(out, SND_HORN_UP, n, 460);
        case BELL_BEEP: return part(out, SND_PIP, n, 0, 200);
        default: return part(out, SND_QUARTER_1, n, 0, 620) + part(out + 1, SND_QUARTER_2, n, 170, 620);
        }
    }
    return 0;
}

int bells_alarm(int sound, Ring out[RINGS], int *again)
{
    switch (sound) {
    case SOUND_DIGITAL: *again = 1300; return part(out, SND_PULSE, 4, 0, 160);
    case SOUND_RING: *again = 5200; return part(out, SND_RING, 3, 0, 420);
    case SOUND_ROOSTER: *again = 3200; return part(out, SND_ROOSTER, 1, 0, 0);
    case SOUND_RATTLE: *again = 3000; return part(out, SND_RATTLE, 1, 0, 0);
    case SOUND_WOLF: *again = 7200; return part(out, SND_WOLVES, 1, 0, 0);
    case SOUND_DOG: *again = 2200; return part(out, SND_DOG, 1, 0, 0);
    case SOUND_BABY: *again = 5500; return part(out, SND_BABY, 1, 0, 0);
    default: *again = 5000; return part(out, SND_BELLS, 3, 0, 500);
    }
}

int bells_ms(const Ring *r, int n)
{
    int most = 0;
    for (int i = 0; i < n; i++) {
        int ms = r[i].at + (r[i].times - 1) * r[i].every + mix_ms(r[i].what);
        if (ms > most) most = ms;
    }
    return most;
}
