/* power.c — see power.h. */
#include "power.h"
#include "frame.h"
#include "hw.h"
#include "rtc.h"
#include "sound.h"

#define MS (CYCLES_PER_SECOND / 1000)

/* Whether the line goes up within a hundredth of a second; it is listened to
 * afresh after. The flag is raised whether or not the interrupt is on. */
static int called(void)
{
    int up = 0;
    u32 from = cycles();
    while (cycles() - from < 10 * MS && !up) up = (IF & IRQ_PAK) != 0;
    IF = IRQ_PAK;
    return up;
}

int power_wakes(void)
{
#ifdef WAKES                                 /* for a bench that has no such cartridge */
    return WAKES;
#endif
    DateTime was, is;
    for (int i = 0; i < 2; i++) {
        if (!rtc_read(&was)) return WAKE_NO;
        rtc_alarm_off();
        called();
        called();                        /* what was left of anything before */
        /* An alarm for the minute it is goes off there and then. */
        rtc_alarm(was.hour * 60 + was.min);
        int off = called();
        rtc_alarm_off();
        int let_go = called();
        if (!rtc_read(&is)) return WAKE_NO;
        int gone = (int)(civil_to_secs(&is) - civil_to_secs(&was));
        if (gone < 0 || gone > 2) {
            /* It has taken the alarm for something else. */
            rtc_write(&was);
            return WAKE_NO;
        }
        if (off) return WAKE_ALARM;
        if (let_go) return WAKE_MINUTES;
        if (is.min == was.min) return WAKE_NO;       /* or the minute went by meanwhile */
    }
    return WAKE_NO;
}

static unsigned stop(int cartridge)
{
    u16 shown = DISPCNT, enabled = IE;
    sound_off();
    frame_wait();                        /* between two pictures: the blank is not seen */
    DISPCNT = 0x0080;                    /* a stopped picture would go on spending */
    KEYCNT = 0x43FF;                     /* any of the ten */
    IE = (u16)(IRQ_KEYS | (cartridge ? IRQ_PAK : 0));
    IF = 0xFFFF;
    __asm__ volatile("swi 3" ::: "r0", "r1", "r2", "r3", "cc", "memory");
    unsigned keys = ~KEYINPUT & 0x3FFu;
    KEYCNT = 0;
    IF = 0xFFFF;
    IE = enabled;
    sound_on();
    frame_wait();
    DISPCNT = shown;
    return keys;
}

unsigned power_stop(void) { return stop(0); }

unsigned power_stop_until(int how, int minute_of_day)
{
    if (how == WAKE_NO) return stop(0);
    if (how == WAKE_ALARM) rtc_alarm(minute_of_day);
    else rtc_minutes();
    unsigned keys = stop(1);
    rtc_alarm_off();
    return keys;
}
