/* rtc.h — the cartridge's real-time clock, a Seiko S-3511 on the GPIO port.
 *
 * The chip Pokémon Ruby, Sapphire and Emerald and Boktai carry, and which
 * the cartridges sold as "with RTC" copy. It keeps local time (PLAN.md: the
 * RTC has no zones; UTC or local is an open question, and this is local,
 * as Pokémon does it), in packed BCD, years 2000..2099.
 */
#ifndef RTC_H
#define RTC_H

#include "../src/civil.h"

enum { RTC_NONE, RTC_OK, RTC_LOST };

/* Looks for the chip and puts it in 24-hour mode. RTC_NONE: no chip (or
 * one that does not answer as one should). RTC_LOST: there is one, but it
 * lost power, or holds no valid time: it has been reset and needs setting.
 * RTC_OK: it is running and has a time. */
int rtc_init(void);
/* The time now. Returns 0, and leaves *t alone, if what came back is not a
 * valid date and time. */
int rtc_read(DateTime *t);
/* Sets it. Read it back to know it took: mGBA, for one, ignores it, as
 * the Pokémon games never set the chip (they keep an offset in the save). */
void rtc_write(const DateTime *t);

/* Its alarm: at a minute of the day it pulls down a line of its own, and
 * holds it until it is told off. Where that line goes is the cartridge's
 * business (power.h). */
void rtc_alarm(int minute_of_day);
void rtc_alarm_off(void);
/* Or, every minute, down for the first half of it and up for the second. */
void rtc_minutes(void);

#endif
