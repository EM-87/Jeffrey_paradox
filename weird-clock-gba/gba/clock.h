/* clock.h — what time it is: from the cartridge's clock, or counted. */
#ifndef CLOCK_H
#define CLOCK_H

#include "../src/types.h"
#include "../src/chrono.h"

extern int source;               /* SOURCE_* (screens.h) */
extern u32 now_secs;             /* local, seconds since 2000 */
/* Seconds added to what the cartridge's says, when writing it did not take
 * (mGBA ignores the write). Kept in the save. */
extern int rtc_offset;
extern u32 rtc_cost;             /* cycles one reading takes */

/* Finds the clock. */
void clock_init(void);
/* Moves the time on to now; returns the fraction of the second, Q16. */
int clock_tick(void);
/* Whether that fraction is one yet: until the cartridge's second has been
 * seen to change, up to a second after the start, it is just 0. */
int clock_exact(void);
/* And cycles() when the second it is began. */
u32 clock_edge(void);
/* Whether the console can be stopped now and the clock be found again: its
 * second has been seen, and what the cartridge has to be told, told. */
int clock_settled(void);
/* The console has been stopped, and the count of cycles with it: asked
 * again, from nothing. */
void clock_woke(void);
/* Puts it right. */
void clock_set(u32 secs);
/* The same instant by another reckoning, so many seconds more: nothing of
 * the second it is in is lost. The cartridge's is written when its second
 * next changes, and rtc_offset makes up for it until then. */
void clock_shift(int by);
/* The build's own date and time: where one that knows nothing starts. */
u32 clock_build_time(void);
/* Milliseconds on a clock that only goes forward: the chronographs'. */
ms_t clock_ms(void);

#endif
