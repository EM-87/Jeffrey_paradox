/* gba.ld — cartridge-boot layout for a GBA ROM.
 *
 * ROM is mapped at 0x08000000 and execution starts there, so .init (the
 * header + crt0) must come first. Code and read-only data stay in ROM;
 * writable data is copied to, and .bss lives in, the 32KB of fast internal
 * WRAM at 0x03000000. The 256KB of external WRAM at 0x02000000 is left for
 * anything large enough to be worth the slower bus.
 *
 * .iwram is the exception: code marked HOT (src/render.h) is copied into
 * that internal WRAM at startup and runs from there: the drawing's inner
 * loops, and libgcc's division; and after it the parts, each card's own. Internal WRAM is 32 bits wide with no wait
 * states while the cartridge bus is 16 bits with several. */

OUTPUT_FORMAT("elf32-littlearm")
OUTPUT_ARCH(arm)
ENTRY(_start)

MEMORY
{
    rom   (rx)  : ORIGIN = 0x08000000, LENGTH = 32M
    iwram (rwx) : ORIGIN = 0x03000000, LENGTH = 32K
    ewram (rwx) : ORIGIN = 0x02000000, LENGTH = 256K
}

SECTIONS
{
    .init : {
        KEEP(*(.init))
    } > rom

    .text : {
        *(EXCLUDE_FILE(*libgcc.a:_divsi3.o *libgcc.a:_udivsi3.o *libgcc.a:_arm_addsubdf3.o
                       *libgcc.a:_arm_muldivdf3.o *libgcc.a:_arm_cmpdf2.o *libgcc.a:_arm_fixdfsi.o
                       *libgcc.a:_muldi3.o) .text .text.*)
        *(.gnu.linkonce.t.*)
        . = ALIGN(4);
    } > rom

    .rodata : {
        *(.rodata .rodata.*)
        *(.gnu.linkonce.r.*)
        . = ALIGN(4);
    } > rom

    .iwram : {
        __iwram_start = .;
        *(.iwram .iwram.*)
        /* The division. The GBA has no divide instruction and libgcc's is
         * ARM code, which from the cartridge's 16-bit bus costs two reads
         * an instruction; the hands' strokes divide a dozen times each. */
        *libgcc.a:_divsi3.o(.text .text.*)
        *libgcc.a:_udivsi3.o(.text .text.*)
        /* And the doubles, ARM code as well: the sun, the stars and the
         * planets are some thousands of them each time they are drawn. */
        *libgcc.a:_arm_addsubdf3.o(.text .text.*)
        *libgcc.a:_arm_muldivdf3.o(.text .text.*)
        *libgcc.a:_arm_cmpdf2.o(.text .text.*)
        *libgcc.a:_arm_fixdfsi.o(.text .text.*)
        /* The long multiplication too: wound, the planets and what they sing
         * are a few hundred of them in every picture. */
        *libgcc.a:_muldi3.o(.text .text.*)
        . = ALIGN(4);
        __iwram_end = .;
    } > iwram AT> rom
    __iwram_lma = LOADADDR(.iwram);

    /* What only one card at a time has a use for (HOT_IN, src/render.h), one
     * part over another: together they would be more than the rest of it.
     * gba/parts.c copies each from the cartridge when it is wanted. */
    __parts_lma = __iwram_lma + SIZEOF(.iwram);
    OVERLAY : AT (__parts_lma)
    {
        .part_planets   { *(.part.PART_PLANETS)   . = ALIGN(4); }
        .part_digits  { *(.part.PART_DIGITS)  . = ALIGN(4); }
        .part_sundial { *(.part.PART_SUNDIAL) . = ALIGN(4); }
        .part_earth   { *(.part.PART_EARTH)   . = ALIGN(4); }
        .part_spin    { *(.part.PART_SPIN)    . = ALIGN(4); }
        .part_orb     { *(.part.PART_ORB)     . = ALIGN(4); }
        .part_deep    { *(.part.PART_DEEP)    . = ALIGN(4); }
        .part_aside   { *(.part.PART_ASIDE)   . = ALIGN(4); }
        .part_moon    { *(.part.PART_MOON)    . = ALIGN(4); }
        .part_sand    { *(.part.PART_SAND)    . = ALIGN(4); }
        .part_dawn    { *(.part.PART_DAWN)    . = ALIGN(4); }
        .part_map     { *(.part.PART_MAP)     . = ALIGN(4); }
    } > iwram
    __parts_end = .;                 /* of the longest */

    .data __parts_end : AT (__load_stop_part_map) {
        __data_start = .;
        *(.data .data.*)
        . = ALIGN(4);
        __data_end = .;
    } > iwram
    __data_lma = LOADADDR(.data);

    /* Uninitialised buffers too big for internal WRAM. Nothing is copied
     * here at startup; whatever lands in it is filled in by code. */
    .ewram (NOLOAD) : {
        *(.ewram .ewram.*)
        . = ALIGN(4);
    } > ewram

    .bss (NOLOAD) : {
        __bss_start = .;
        *(.bss .bss.*)
        *(COMMON)
        . = ALIGN(4);
        __bss_end = .;
    } > iwram

    /* Stacks grow down from the top of IWRAM. The IRQ stack is 320 bytes, of
     * which the sound's interrupt (gba/sound.c), the longest there is, was
     * seen to take 132, the six registers the BIOS pushes before calling it
     * among them; the rest is the system stack. It stops at $03007F00 deliberately:
     * the BIOS keeps its own variables in the 256 bytes above that,
     * including the interrupt vector the handler is installed through. */
    __sp_irq = ORIGIN(iwram) + LENGTH(iwram) - 0x100;
    __sp_usr = __sp_irq - 0x140;
    /* THE USER STACK GROWS DOWN FROM __sp_usr INTO WHATEVER IS LEFT ABOVE
     * .bss. Nothing would say so if that space ran out — the stack would
     * simply start writing over the last variables — so the link refuses a
     * layout that leaves it less than 4KB. */
    ASSERT(__sp_usr - __bss_end >= 0x1400,
           "IWRAM: less than 4KB left for the stack above .bss")

    /DISCARD/ : { *(.ARM.exidx*) *(.ARM.extab*) *(.comment) }
}
