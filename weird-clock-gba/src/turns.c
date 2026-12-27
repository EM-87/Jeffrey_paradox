/* turns.c — see turns.h. */
#include "turns.h"
#include "sintab.h"

int sinq(u32 a)
{
    u32 i = a >> 22;
    int f = (int)((a >> 6) & 0xFFFF);
    int s0 = SINTAB[i], s1 = SINTAB[(i + 1) & 1023];
    return s0 * 65536 + (s1 - s0) * f;
}

int cosq(u32 a) { return sinq(a + 0x40000000u); }

int mulq30(int a, int b) { return (int)(((s64)a * b) >> 30); }

/* atan(2^-i), in turns. */
static const u32 ATAN[28] = {
    0x20000000, 0x12E4051E, 0x09FB385B, 0x051111D4, 0x028B0D43, 0x0145D7E1, 0x00A2F61E,
    0x00517C55, 0x0028BE53, 0x00145F2F, 0x000A2F98, 0x000517CC, 0x00028BE6, 0x000145F3,
    0x0000A2FA, 0x0000517D, 0x000028BE, 0x0000145F, 0x00000A30, 0x00000518, 0x0000028C,
    0x00000146, 0x000000A3, 0x00000051, 0x00000029, 0x00000014, 0x0000000A, 0x00000005,
};

u32 atan2q(int y, int x)
{
    u32 a = 0;
    if (x < 0) { x = -x; y = -y; a = 0x80000000u; }
    for (int i = 0; i < 28; i++) {
        int dx = y >> i, dy = x >> i;
        if (y > 0) { x += dx; y -= dy; a += ATAN[i]; }
        else       { x -= dx; y += dy; a -= ATAN[i]; }
    }
    return a;
}

u32 mean_at(u32 at_epoch, s64 rate40, s64 d)
{
    s64 whole = d >> 16, frac = d & 0xFFFF;
    s64 acc = rate40 * whole + ((rate40 * frac) >> 16);
    return at_epoch + (u32)(acc >> 8);
}

u32 turn_of(float deg) { return (u32)(int)(deg * (4294967296.0f / 360.0f)); }
