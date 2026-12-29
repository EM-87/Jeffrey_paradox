/* parts.c — the inner loops that one card alone has a use for, which take
 * turns in the fast memory (HOT_IN, src/render.h): each brought in from the
 * cartridge when it is wanted, in some three hundredths of a frame. */
#include "hw.h"
#include "sound.h"
#include "../src/render.h"

/* Where gba.ld has each in the cartridge; and they all go to one place. */
#define PART(name) extern const u32 __load_start_part_##name[], __load_stop_part_##name[];
PART(digits) PART(sundial) PART(earth) PART(moon) PART(sand) PART(dawn) PART(map) PART(planets) PART(spin) PART(orb) PART(deep) PART(aside)
extern u32 __iwram_end[];

void part_in(int part)
{
    static const struct { const u32 *from, *to; } AT[PARTS] = {
#define IS(which, name) [which] = {__load_start_part_##name, __load_stop_part_##name}
        IS(PART_DIGITS, digits), IS(PART_SUNDIAL, sundial), IS(PART_EARTH, earth), IS(PART_MOON, moon),
        IS(PART_SAND, sand), IS(PART_DAWN, dawn), IS(PART_MAP, map), IS(PART_PLANETS, planets),
        IS(PART_SPIN, spin), IS(PART_ORB, orb), IS(PART_DEEP, deep), IS(PART_ASIDE, aside),
    };
    static u8 in;                    /* the one that is */
    if (part == in) return;
    /* The organ's is the interrupt's (sound.c): it leaves off before it
     * goes, which is a couple of frames, if it is not just then silent. */
    if (in == PART_PLANETS) {
        sound_unsung();
        while (sound_singing()) {}
    }
    in = (u8)part;
    dma_copy16(__iwram_end, AT[part].from, (int)(AT[part].to - AT[part].from) * 2);
}
