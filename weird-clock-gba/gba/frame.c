/* frame.c — see frame.h. */
#include "frame.h"
#include "hw.h"
#include "sound.h"
#include "../src/render.h"

static volatile u32 vblanks;
static volatile u16 key_was, key_hit;
static volatile signed char veil = 16, veil_by;
static volatile signed char dim, dim_end;

/* The mix, by how dark it is as well: the page behind is darkened already
 * (stage.c). */
#define MIX(v) (u16)((v) * (16 - dim) / 16 | (16 - (v)) << 8)

HOT_NEAR static void on_vblank(void)
{
    vblanks++;
    u16 k = (u16)(~KEYINPUT & 0x3FF);
    key_hit |= (u16)(k & ~key_was);
    key_was = k;
    if (veil_by) {
        int v = veil + veil_by;
        if (v <= 0) { v = 0; veil_by = 0; }
        if (v >= 16) { v = 16; veil_by = 0; }
        veil = (signed char)v;
        BLDALPHA = MIX(v);
    }
    if (dim != dim_end && !(vblanks & 3)) dim = (signed char)(dim + (dim < dim_end ? 1 : -1));
}

/* From internal memory, as ARM code: the BIOS calls it with the processor's
 * state saved, on the interrupts' stack. The sound's comes with a hurry and
 * with some work, and the picture's goes between the two. */
HOT_NEAR static void on_interrupt(void)
{
    u16 f = (u16)(IE & IF);
    IF = f;
    BIOS_IF |= f;
    if (f & IRQ_TIMER1) sound_turned();
    if (f & IRQ_VBLANK) on_vblank();
    if (f & IRQ_TIMER1) sound_mix();
}

void frame_init(void)
{
    TM2CNT = 0; TM3CNT = 0;
    TM2D = 0; TM3D = 0;
    TM3CNT = 0x84;                       /* counts timer 2's turns */
    TM2CNT = 0x80;                       /* every cycle */
    BIOS_IRQ = (u32)on_interrupt;
    DISPSTAT = 0x0008;                   /* an interrupt each vertical blank */
    IE = IRQ_VBLANK;
    IME = 1;
}

void frame_wait(void)
{
    /* VBlankIntrWait. */
    __asm__ volatile("swi 5" ::: "r0", "r1", "r2", "r3", "cc", "memory");
}

u32 frame_count(void) { return vblanks; }

static u32 asked;

int frames_gone(void)
{
    u32 v = vblanks, n = v - asked;
    asked = v;
    return n < 1 ? 1 : n > 8 ? 8 : (int)n;
}

void frames_forget(void) { asked = vblanks; }
void frames_rested(void) { asked = vblanks - 1; }

u32 cycles(void)
{
    u32 hi, lo;
    do { hi = TM3D; lo = TM2D; } while (hi != TM3D);
    return hi << 16 | lo;
}

static unsigned was, swallowed;
static volatile unsigned read_as;    /* as they were when they were last read */

void keys_read(unsigned *held, unsigned *hit, unsigned *released)
{
    IME = 0;
    unsigned h = key_was, p = key_hit;
    key_hit = 0;
    read_as = h;
    IME = 1;
    swallowed &= h;
    h &= ~swallowed;
    p &= ~swallowed;
    *held = h;
    *hit = p | (h & ~was);
    *released = (was | p) & ~h;
    was = h;
}

int keys_new(void) { return key_hit || key_was != read_as; }

void keys_forget(void)
{
    unsigned a, b, c;
    keys_read(&a, &b, &c);
}

void keys_swallow(void)
{
    keys_forget();
    swallowed = (unsigned)(~KEYINPUT & 0x3FF);
}

/* ---- the veil ---------------------------------------------------------------- */

#define VEIL 0x2044                      /* the bitmap over the backdrop, mixed */

static void mixed(void)
{
    BLDALPHA = MIX(veil);
    BLDCNT = VEIL;
}

void veil_set(int level)
{
    veil_by = 0;
    veil = (signed char)level;
    mixed();
}

void veil_drop(void) { mixed(); veil_by = -3; }
void veil_lift(void) { mixed(); veil_by = 2; }
void veil_wait(void) { while (veil_by) frame_wait(); }
int veil_busy(void) { return veil_by || veil < 16; }

void dim_to(int level) { dim_end = (signed char)level; }
int dim_now(void) { return dim; }
int dim_moving(void) { return dim != dim_end; }
