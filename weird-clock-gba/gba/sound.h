/* sound.h — the countdown's alarm: the digital watch's beep, four short
 * ones a second, on the square-wave channel (PLAN.md: the beep with the
 * square and noise channels; the bells, sampled, come later). */
#ifndef SOUND_H
#define SOUND_H

void sound_init(void);
void sound_off(void);                /* the whole of it: before the console sleeps */
void sound_on(void);
/* Starts beeping at now (milliseconds), for ms at most: a minute for the
 * countdown, three for an alarm (AlarmService.RING_TIMEOUT_MS). */
void alarm_start(long long now, long long ms);
void alarm_stop(void);
/* Call every frame: starts the beeps that are due. Returns whether it is
 * still sounding. */
int alarm_update(long long now);

#endif
