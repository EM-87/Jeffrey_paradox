/* sound.c — see sound.h.
 *
 * Timer 0 turns 32,768 times a second, which is what the converter does, and
 * each time a sample goes out of a queue of 32 in the hardware; DMA 1 puts
 * sixteen more in it whenever it is half empty. They come from a ring of two
 * lots. Timer 1 counts the samples and interrupts at the end of each lot,
 * after its last sixteen have been taken, so that it can be mixed again
 * while the other one sounds; and at the end of the ring DMA 1, which would
 * go on past it, is sent back to its beginning, for which there is until it
 * is asked for the next sixteen: a third of a millisecond.
 *
 * Copying the picture stops the processor, and so it is done in pieces
 * shorter than that (hw.h). Should it be late all the same, what the queue
 * has been taking meanwhile is right: the ring's beginning is kept again
 * after its end. */
#include "sound.h"
#include "frame.h"
#include "hw.h"
#include "../src/newyear.h"
#include "../src/organ.h"
#include "../src/render.h"

#define SOUND1CNT_L REG16(0x04000060)
#define SOUND1CNT_H REG16(0x04000062)
#define SOUND1CNT_X REG16(0x04000064)
#define SOUNDCNT_L  REG16(0x04000080)
#define SOUNDCNT_H  REG16(0x04000082)
#define SOUNDCNT_X  REG16(0x04000084)
#define DMA1SAD     REG32(0x040000BC)
#define DMA1DAD     REG32(0x040000C0)
#define DMA1CNT_L   REG16(0x040000C4)
#define DMA1CNT_H   REG16(0x040000C6)
#define TM0D        REG16(0x04000100)
#define TM0CNT      REG16(0x04000102)
#define TM1D        REG16(0x04000104)
#define TM1CNT      REG16(0x04000106)
#define FIFO_A      0x040000A0u

#define SPARE 48
static Mixer mixer;
static Organ organ;
static s8 ring[2 * MIX_OUT + SPARE] __attribute__((aligned(4)));
static u8 lot;                       /* the one the interrupt finds free */
static volatile u8 running;
static volatile u32 stopped;         /* cycles() when it did */
static u8 off;                       /* the hardware is */

/* The queue starts empty: sixteen are taken at the first sample and sixteen
 * at the second or the third, and then each sixteen samples: the last of a
 * lot at its 226th or 227th, and the next at the 242nd or 243rd. The
 * interrupts come at a third of the way, well clear of both. */
#define FIRST 232
#define NEXT (243 - FIRST)
/* What there is from a sample's place in the count to its being heard: the
 * lot that is sounding when its own is mixed, and what is left in the queue
 * then of the one before. */
#define AHEAD (MIX_N + (MIX_OUT - FIRST + 2) / 2)

void sound_init(void)
{
    off = 0;
    SOUNDCNT_X = 0x80;               /* the sound is on */
    SOUNDCNT_L = 0x1177;             /* the square wave on both sides, as loud as it goes */
    SOUNDCNT_H = 0x0002;
}

static void start(void)
{
    u32 *r = (u32 *)ring;
    if (off) sound_init();
    for (unsigned i = 0; i < sizeof ring / 4; i++) r[i] = 0;
    lot = 0;
    mixer.quiet = 0;
    running = 1;
    SOUNDCNT_H = 0x0B06;             /* A whole, on both sides, by timer 0, its queue emptied */
    DMA1SAD = (u32)ring;
    DMA1DAD = FIFO_A;
    DMA1CNT_L = 4;
    DMA1CNT_H = 0xB640;
    TM1D = (u16)-FIRST;
    TM1CNT = 0x00C4;                 /* timer 0's turns, and an interrupt */
    TM1D = (u16)-MIX_OUT;            /* from the first on */
    IE |= IRQ_TIMER1;
    TM0D = (u16)-512;
    TM0CNT = 0x0080;
}

/* Nothing sounds, or it is not to: the last samples were zeros. */
HOT_NEAR static void halt(void)
{
    TM0CNT = 0;
    TM1CNT = 0;
    DMA1CNT_H = 0;
    IE &= (u16)~IRQ_TIMER1;
    IF = IRQ_TIMER1;
    SOUNDCNT_H = 0x0802;
    running = 0;
    stopped = cycles();
}

void sound_off(void)
{
    IME = 0;
    if (running) halt();
    for (int i = 0; i < CUES; i++) mixer.cue[i].times = 0;
    for (int i = 0; i < VOICES; i++) mixer.voice[i].at = 0;
    mixer.organ = 0;
    organ.on = 0;
    IME = 1;
    SOUNDCNT_X = 0;
}

void sound_on(void) { sound_init(); }

/* The square wave goes on for a while after the rest has stopped. */
void sound_idle(void)
{
    if (off || running || cycles() - stopped < CYCLES_PER_SECOND) return;
    off = 1;
    SOUNDCNT_X = 0;
}

/* ---- the interrupt ------------------------------------------------------------- */

HOT void sound_turned(void)
{
    if (!lot) return;
    /* How many samples ago it should have been, nearly always none: not
     * just as the queue is being filled, and from where that got to. */
    u32 late;
    do late = (u16)(TM1D + MIX_OUT); while (((late + 16 - NEXT + 2) & 15) < 4);
    DMA1CNT_H = 0;
    DMA1SAD = (u32)ring + ((late + 16 - NEXT) & ~15u);
    DMA1CNT_H = 0xB640;
}

/* A digital watch's pip and an alarm clock's, on the square wave: their
 * pitch, and how long it lasts by itself. */
HOT_NEAR static void square(int which, int vol)
{
    static const struct { u16 hz, length; } NOTE[] = {{2048 - 31, 64 - 14}, {2048 - 70, 64 - 23}};
    int v = vol * 15 >> 8;
    SOUND1CNT_L = 0x0008;            /* it stays where it is */
    SOUND1CNT_H = (u16)((v < 1 ? 1 : v) << 12 | 2 << 6 | NOTE[which].length);
    SOUND1CNT_X = (u16)(0xC000 | NOTE[which].hz);
}

HOT void sound_mix(void)
{
    s8 *to = ring + (lot ? MIX_OUT : 0);
    int more = mix_run(&mixer, to);
    if (mixer.pip) square(mixer.pip - 1, mixer.pip_vol);
    if (!lot) for (int i = 0; i < SPARE / 4; i++) ((u32 *)(ring + 2 * MIX_OUT))[i] = ((u32 *)ring)[i];
    lot ^= 1;
    if (!more) halt();
}

/* ---- asking for them ------------------------------------------------------------ */

/* The sample that will be heard at that moment. With the interrupts off. */
static u32 sample_at(u32 at)
{
    u32 gone = TM1D;
    u32 now = mixer.now;
    if (IF & IRQ_TIMER1) { gone = TM1D; now += MIX_N; }      /* one is waiting for this */
    gone = (gone + MIX_OUT) & 0xFFFF;
    return now - MIX_N + gone / 2 - AHEAD + (u32)((int)(at - cycles()) >> 10);
}

void sound_at(int what, int vol, u32 at, int times, int every)
{
    if (vol <= 0 || times <= 0) return;
    IME = 0;
    if (!running) start();
    mix_cue(&mixer, what, vol, sample_at(at), times, MIX_MS(every));
    IME = 1;
}

void sound_now(int what, int vol) { sound_at(what, vol, cycles() + SOUND_LAG, 1, 0); }

u32 sound_ring(const Ring *r, int n, int vol, u32 at)
{
    for (int i = 0; i < n; i++)
        sound_at(r[i].what, vol, at + r[i].at * (CYCLES_PER_SECOND / 1000), r[i].times, r[i].every);
    return at + (u32)bells_ms(r, n) * (CYCLES_PER_SECOND / 1000);
}

void sound_roll(u32 at, int turn)
{
    enum { TURN = BALL_TURN_BLOCKS * SOUND_BLOCK };
    int first = turn > ROLL_FIRST ? turn : ROLL_FIRST;
    IME = 0;
    if (!running) start();
    u32 from = sample_at(at);
    if (turn == 0) mix_cue(&mixer, SND_BALL_COMES, LOUD, from, 1, 0);
    if (first < ROLL_TURNS) mix_cue(&mixer, SND_BALL, LOUD, from + (u32)(first * TURN), ROLL_TURNS - first, TURN);
    if (turn <= ROLL_TURNS) mix_cue(&mixer, SND_BALL_DOWN, LOUD, from + ROLL_TURNS * TURN, 1, 0);
    IME = 1;
}

/* ---- the planets ------------------------------------------------------------------ */

void sound_sing(const Part *p)
{
    NEEDS(PART_PLANETS);
    IME = 0;
    if (!running) start();
    organ_sing(&organ, p);
    mixer.organ = &organ;
    IME = 1;
}

void sound_glasses(int n, int minor, int ms, int loud)
{
    NEEDS(PART_PLANETS);
    IME = 0;
    if (!running) start();
    organ_glasses(&organ, n, minor, ms, loud);
    mixer.organ = &organ;
    IME = 1;
}

void sound_church(short *room)
{
    dma_fill16((u16 *)(void *)room, 0, ECHO_ROOM);
    IME = 0;
    organ.room = room;
    IME = 1;
}

void sound_sung(int ms)
{
    IME = 0;
    if (mixer.organ) organ_rest(&organ, ms);
    IME = 1;
}

void sound_unsung(void)
{
    IME = 0;
    if (mixer.organ) organ_hush(&organ);
    IME = 1;
}

int sound_singing(void) { return *(Organ *volatile *)&mixer.organ != 0; }

static void square_off(void)
{
    SOUND1CNT_H = 0;                 /* no louder than nothing */
    SOUND1CNT_X = 0x8000;
}

void sound_hush(void)
{
    IME = 0;
    mix_hush(&mixer);
    if (mixer.organ) organ_hush(&organ);
    IME = 1;
    square_off();
}

int sound_busy(void) { return running; }

/* ---- what rings ------------------------------------------------------------------- */

static struct { int on, sound, rising; ms_t until; u32 first, next; } alarm;

/* A step every two seconds (AlarmService.rampLoop). */
static int loud_at(u32 at)
{
    u32 step = (at - alarm.first) / (2 * CYCLES_PER_SECOND);
    return !alarm.rising || step >= 30 ? LOUD : LOUD * 15 / 100 + LOUD * 85 / 100 * (int)step / 30;
}

void alarm_start(int sound, ms_t now, ms_t ms, int rising)
{
    sound_hush();
    alarm.on = 1;
    alarm.sound = sound;
    alarm.until = now + ms;
    alarm.rising = rising;
    alarm.first = alarm.next = cycles() + SOUND_LAG;
    alarm_update(now);
}

void alarm_stop(void)
{
    if (!alarm.on) return;
    alarm.on = 0;
    sound_hush();
}

int alarm_update(ms_t now)
{
    if (!alarm.on) return 0;
    if (now >= alarm.until) { alarm_stop(); return 0; }
    /* Its next go half a second before: a card takes less to draw. */
    if ((int)(alarm.next - cycles()) < (int)(CYCLES_PER_SECOND / 2)) {
        Ring r[RINGS];
        int again, n = bells_alarm(alarm.sound, r, &again);
        for (int i = 0; i < n; i++) sound_ring(r + i, 1, loud_at(alarm.next + r[i].at * (CYCLES_PER_SECOND / 1000)), alarm.next);
        alarm.next += (u32)again * (CYCLES_PER_SECOND / 1000);
    }
    return 1;
}
