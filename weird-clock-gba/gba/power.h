/* power.h — the console asleep: the processor, the picture and the sound
 * stopped, and their clock with them (the BIOS's Stop): a hundredth of what
 * it spends awake.
 *
 * Only three things end it: a button, the link port, and the cartridge, by
 * a line of its own. Hardly any has something to say on it; if this one's
 * clock does, an alarm rings with the console asleep. Whether it does is
 * found out by setting the alarm off for a moment and listening.
 *
 * What is heard may be the alarm itself, or only a beat every minute; and
 * then the console wakes once a minute, for a frame, to see whether it is
 * time. */
#ifndef POWER_H
#define POWER_H

enum { WAKE_NO, WAKE_ALARM, WAKE_MINUTES };
/* Some hundredths of a second, and the clock's alarm is off after it. A
 * chip that is not one and takes the test badly is put right, and is a no. */
int power_wakes(void);

/* Asleep, now, until a button is pressed; or, if the cartridge is to call,
 * until it does: at that minute of the day (by its own clock), or before.
 * Every button has to be up, the sound off (sound_off) and the screen as it
 * is to be seen on waking: black. The buttons down as it woke, or 0: some
 * emulators and flash cartridges come back at once. */
unsigned power_stop(void);
unsigned power_stop_until(int how, int minute_of_day);

#endif
