/* mix.h — what sounds, mixed: up to eight sounds at a time, each as loud as
 * it is asked for, and the next ones waiting for their time.
 *
 * The sounds (tools/gen_sounds.py) are kept at 16,384 samples a second, or
 * at half that, in blocks of 64 with how loud each block is, so that what
 * dies away does it in as many steps as what begins. They are added at
 * 16,384 and given out at 32,768 a second, which is what the console's own
 * converter turns at: twice as many, each new one from the four about it,
 * and what does not fit in eight bits carried into the next, so that the
 * grain of a quiet sound goes up to where the ear and the speaker hear
 * least. No platform: gba/sound.c hands it to the hardware, tests/ and
 * host/ to a file.
 *
 * Two sounds are no samples but the console's own square wave: a digital
 * watch's pip and an alarm clock's. mix_run says when one of them begins.
 * And the planets' is worked out as it sounds (organ.h). */
#ifndef MIX_H
#define MIX_H

#include "types.h"
#include "soundtab.h"

#define MIX_RATE 16384
#define MIX_N 128                    /* samples mixed at a time: 7.8 ms */
#define MIX_OUT (2 * MIX_N)          /* and what comes of them */
#define VOICES 8
#define CUES 16
#define SOUND_BLOCK 64
/* The square wave's, after the samples (soundtab.h). */
enum { SND_PIP = SOUNDS, SND_PULSE };

typedef struct {
    const s8 *at;                    /* its next sample, or 0: nobody's */
    int gain;                        /* what this block's are multiplied by */
    int last;                        /* half the rate: the one before, multiplied */
    int wait;                        /* samples until it begins */
    short vol;                       /* of 256 */
    u16 blocks;                      /* after this one */
    u8 left;                         /* samples of this one */
    u8 half, going;                  /* at half the rate; on its way out */
} Voice;

/* Something to sound at a sample yet to come, and then again every so many. */
typedef struct { u32 at; u16 every; short vol; u8 what, times; } Cue;
/* Milliseconds in samples, up to four seconds of them. */
#define MIX_MS(ms) ((int)(ms) * 2048 / 125)

struct Organ;                        /* organ.h */
typedef struct {
    int acc[MIX_N + 3];              /* three of the last lot, and this one's */
    int carry;
    u32 now;                         /* the next lot's first sample, of all there have been */
    Voice voice[VOICES];
    Cue cue[CUES];
    u8 quiet;                        /* lots since there was anything */
    u8 pip;                          /* the square wave's that begins, + 1 */
    short pip_vol;
    struct Organ *organ;             /* what the planets sing on, while they do: or 0 */
} Mixer;

/* `what` at the sample `at` of the count m->now goes by, or with the next
 * lot if that has gone, vol of 256 of its own loudness; and again every so
 * many samples, so many times in all. The square wave's begin with a lot,
 * and so their beat is of whole ones. */
void mix_cue(Mixer *m, int what, int vol, u32 at, int times, int every);
/* All of it dies away, in some forty milliseconds, and nothing is waited
 * for. */
void mix_hush(Mixer *m);
/* The next lot, into out: MIX_OUT samples. Whether there is any more to
 * come. m->pip: the square wave's that begins in it, less SOUNDS and plus
 * one, or 0. */
int mix_run(Mixer *m, s8 *out);
/* How long a sound lasts, ms. */
int mix_ms(int what);

#endif
