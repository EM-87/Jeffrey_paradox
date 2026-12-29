/* keys.c — see keys.h. */
#include "keys.h"

/* At 60 frames a second. */
int key_repeat(int held)
{
    if (held == 0) return 1;
    if (held < 24) return 0;
    if (held < 60) return (held - 24) % 6 == 0;
    if (held < 120) return held % 3 == 0;
    return 1;
}

int fields_step(Fields *f, int n, unsigned held)
{
    unsigned dir = held & K_CROSS;
    if (dir != f->dir) { f->dir = dir; f->held = 0; }
    else if (dir && f->held < 30000) f->held++;
    if (!dir || !key_repeat(f->held)) return 0;
    if (dir == K_LEFT) return -1;
    if (dir == K_RIGHT) return 1;
    if (dir != K_UP && dir != K_DOWN) return 0;
    int to = f->at + (dir == K_DOWN ? 1 : -1);
    if (to < 0 || to >= n) {
        if (f->held) return 0;
        to = to < 0 ? n - 1 : 0;
    }
    f->at = (short)to;
    return 0;
}
