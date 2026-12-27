/* hw.h — the console's registers, the ones this program uses (GBATEK). */
#ifndef HW_H
#define HW_H

#define REG16(a) (*(volatile unsigned short *)(a))
#define REG32(a) (*(volatile unsigned int *)(a))

#define DISPCNT   REG16(0x04000000)
#define DISPSTAT  REG16(0x04000004)
#define BG2CNT    REG16(0x0400000C)
#define BG2PA     REG16(0x04000020)
#define BG2PB     REG16(0x04000022)
#define BG2PC     REG16(0x04000024)
#define BG2PD     REG16(0x04000026)
#define BG2X      REG32(0x04000028)
#define BG2Y      REG32(0x0400002C)
#define BLDCNT    REG16(0x04000050)
#define BLDALPHA  REG16(0x04000052)
#define BLDY      REG16(0x04000054)
#define DMA3SAD   REG32(0x040000D4)
#define DMA3DAD   REG32(0x040000D8)
#define DMA3CNT   REG32(0x040000DC)
#define TM2D      REG16(0x04000108)
#define TM2CNT    REG16(0x0400010A)
#define TM3D      REG16(0x0400010C)
#define TM3CNT    REG16(0x0400010E)
#define KEYINPUT  REG16(0x04000130)
#define KEYCNT    REG16(0x04000132)
#define IE        REG16(0x04000200)
#define IF        REG16(0x04000202)
#define WAITCNT   REG16(0x04000204)
#define IME       REG16(0x04000208)
#define IRQ_VBLANK 0x0001
#define IRQ_TIMER1 0x0010
#define IRQ_KEYS   0x1000
#define IRQ_PAK    0x2000        /* the cartridge's line, pin 31 */
/* What the BIOS keeps at the top of its memory: which interrupts have been
 * seen, for its own waits, and where the handler is. */
#define BIOS_IF   REG16(0x03007FF8)
#define BIOS_IRQ  REG32(0x03007FFC)

#define BG_PALETTE  ((volatile unsigned short *)0x05000000)
#define OBJ_PALETTE ((volatile unsigned short *)0x05000200)
#define VRAM        ((unsigned short *)0x06000000)
#define OBJ_TILES   ((unsigned short *)0x06014000)   /* those of a bitmap mode */
#define OAM         ((volatile unsigned short *)0x07000000)

#define CYCLES_PER_FRAME 280896
#define CYCLES_PER_SECOND 16777216u

/* Copying with DMA 3, sixteen bits at a time; back: from the last one down,
 * for a move that overlaps itself. The processor waits for it, and with it
 * the sound, which cannot for long (sound.c): so many at a time at most,
 * some five thousand cycles. */
#define DMA_MOST 800

static inline void dma_copy16(void *dst, const void *src, int n)
{
    const unsigned short *from = (const unsigned short *)src;
    unsigned short *to = (unsigned short *)dst;
    for (; n > DMA_MOST; n -= DMA_MOST, from += DMA_MOST, to += DMA_MOST) {
        DMA3SAD = (unsigned int)from;
        DMA3DAD = (unsigned int)to;
        DMA3CNT = DMA_MOST | 0x80000000u;
    }
    DMA3SAD = (unsigned int)from;
    DMA3DAD = (unsigned int)to;
    DMA3CNT = (unsigned int)n | 0x80000000u;
}

/* A row at most. */
static inline void dma_copy16_back(void *dst, const void *src, int n)
{
    DMA3SAD = (unsigned int)((const unsigned short *)src + n - 1);
    DMA3DAD = (unsigned int)((unsigned short *)dst + n - 1);
    DMA3CNT = (unsigned int)n | 0x80A00000u;
}

static inline void dma_fill16(void *dst, unsigned short v, int n)
{
    volatile unsigned short from = v;
    unsigned short *to = (unsigned short *)dst;
    for (; n > 0; n -= DMA_MOST, to += DMA_MOST) {
        DMA3SAD = (unsigned int)&from;
        DMA3DAD = (unsigned int)to;
        DMA3CNT = (unsigned int)(n < DMA_MOST ? n : DMA_MOST) | 0x81000000u;
    }
}

#endif
