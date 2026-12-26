/* sram.h — the cartridge's battery-backed SRAM, 8 bits wide at 0x0E000000.
 * The ROM carries "SRAM_V113" so emulators and flash carts know it has one. */
#ifndef SRAM_H
#define SRAM_H

void sram_read(unsigned off, unsigned char *buf, int n);
/* Writes only the bytes that differ. */
void sram_write(unsigned off, const unsigned char *buf, int n);

#endif
