/* sram.c — see sram.h. The signature, as the Tetris port learnt: kept,
 * word-aligned and padded to sixteen bytes with zeros, or a flash cart's
 * patcher does not find it and the game "does not save". */
#include "sram.h"

__attribute__((used, section(".rodata"), aligned(4)))
static const char signature[16] = "SRAM_V113";

#define SRAM ((volatile unsigned char *)0x0E000000)

void sram_read(unsigned off, unsigned char *buf, int n)
{
    (void)signature;
    for (int i = 0; i < n; i++) buf[i] = SRAM[off + (unsigned)i];
}

void sram_write(unsigned off, const unsigned char *buf, int n)
{
    for (int i = 0; i < n; i++)
        if (SRAM[off + (unsigned)i] != buf[i]) SRAM[off + (unsigned)i] = buf[i];
}
