/* power.h — the console asleep: the processor, the picture and the sound
 * stopped, and their clock with them (the BIOS's Stop): a hundredth of what
 * it spends awake.
 *
 * Only three things end it: a button, the link port, and the cartridge, by
 * its line on pin 31. In a cartridge that does nothing with it the pin is
 * tied to ground, and the console takes it going up for the cartridge being
 * pulled out. In Nintendo's own with a clock (Boktai) that clock's alarm is
 * on it, inverted: the chip pulls its output down at the alarm, and the pin
 * goes up. That is all it takes for an alarm to ring with the console
 * asleep, and hardly any cartridge has it. Whether this one does is found
 * out by setting the alarm off for a moment and listening.
 *
 * Without the inverter the pin goes up when the alarm is let go, which is
 * no use; but the same chip can pull it down and let it go every minute, and
 * then the console wakes once a minute, for a frame, to see whether it is
 * time: a wire and a resistor are enough. */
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
