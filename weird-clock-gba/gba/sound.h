/* sound.h — the countdown's alarm: the digital watch's beep, four short
 * ones a second, on the square-wave channel (PLAN.md: the beep with the
 * square and noise channels; the bells, sampled, come later). */
#ifndef SOUND_H
#define SOUND_H

void sound_init(void);
/* Starts beeping at now (milliseconds), for a minute at most. */
void alarm_start(long long now);
void alarm_stop(void);
/* Call every frame: starts the beeps that are due. Returns whether it is
 * still sounding. */
int alarm_update(long long now);

#endif
