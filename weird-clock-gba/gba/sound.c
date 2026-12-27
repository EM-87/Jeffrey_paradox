/* sound.c — see sound.h. */
#include "sound.h"

#define REG16(a) (*(volatile unsigned short *)(a))
#define SOUND1CNT_L REG16(0x04000060)
#define SOUND1CNT_H REG16(0x04000062)
#define SOUND1CNT_X REG16(0x04000064)
#define SOUNDCNT_L  REG16(0x04000080)
#define SOUNDCNT_H  REG16(0x04000082)
#define SOUNDCNT_X  REG16(0x04000084)

#define BEEP_HZ 2048
static long long length;          /* how long it sounds, ms */

static long long started = -1;
static int beeps;                 /* how many have been started */

void sound_init(void)
{
    SOUNDCNT_X = 0x80;            /* sound on */
    SOUNDCNT_L = 0x1177;          /* channel 1, both sides, full volume */
    SOUNDCNT_H = 0x0002;          /* the square channels at 100 % */
}

void sound_off(void) { SOUNDCNT_X = 0; }
void sound_on(void) { sound_init(); }

static void beep(void)
{
    SOUND1CNT_L = 0x0008;                         /* no sweep */
    /* Full volume, no envelope, half duty; 70 ms: (64 - 46) / 256 s. */
    SOUND1CNT_H = (unsigned short)(0xF000 | (2 << 6) | 46);
    SOUND1CNT_X = (unsigned short)((2048 - 131072 / BEEP_HZ) | 0x4000 | 0x8000);
}

void alarm_start(long long now, long long ms)
{
    started = now;
    length = ms;
    beeps = 0;
}

void alarm_stop(void)
{
    started = -1;
    SOUND1CNT_H = 0;              /* volume nothing */
    SOUND1CNT_X = 0x8000;
}

int alarm_update(long long now)
{
    if (started < 0) return 0;
    long long t = now - started;
    if (t >= length) { alarm_stop(); return 0; }
    /* Four in the first half of every second: at 0, 125, 250 and 375 ms. */
    long long second = t / 1000, in = t % 1000;
    int due = (int)(second * 4 + (in < 500 ? in / 125 + 1 : 4));
    if (due > beeps) { beeps = due; beep(); }
    return 1;
}
