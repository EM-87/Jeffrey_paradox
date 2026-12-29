/* stage.c — see stage.h. */
#include "stage.h"
#include "frame.h"
#include "hw.h"

u16 cache[SCR_W * SCR_H] EWRAM_BSS;
u16 back[SCR_W * SCR_H] EWRAM_BSS;
u16 plain[SCR_W * SCR_H] EWRAM_BSS;

static const Rect ALL = {0, 0, SCR_W, SCR_H};

Mask to_screen;
int stage_by;
static Rect pending[40];
static int npending;
static int lit;                  /* the bitmap is on: something has been put on it */

void stage_init(u16 page)
{
    mask_clear(&to_screen);
    stage_page(page);
    picture_still();
    BG2CNT = 0;
    BLDCNT = 0;
    DISPCNT = 0x0003;            /* mode 3, and only what is behind it */
}

/* What is behind the bitmap is seen while it dissolves and where it is not:
 * as dark as the rest. */
static u16 behind;
static int behind_dim;

void stage_page(u16 page)
{
    behind = page;
    behind_dim = dim_now();
    BG_PALETTE[0] = blend(page, 0, behind_dim * 16);
}

void mark(Rect r)
{
    r.x0 += stage_by;
    r.x1 += stage_by;
    mark_beside(rect_clip(r, ALL));
}

void mark_beside(Rect r)
{
    if (rect_empty(r)) return;
    if (npending == (int)(sizeof pending / sizeof *pending)) { mark_all(); return; }
    pending[npending++] = r;
}

void mark_all(void)
{
    mask_clear(&to_screen);
    pending[0] = ALL;
    npending = 1;
}

void stage_copy(u16 *dst, const u16 *src, Rect r)
{
    if (r.x0 == 0 && r.x1 == SCR_W) {
        dma_copy16(dst + r.y0 * SCR_W, src + r.y0 * SCR_W, (r.y1 - r.y0) * SCR_W);
        return;
    }
    for (int y = r.y0; y < r.y1; y++)
        dma_copy16(dst + y * SCR_W + r.x0, src + y * SCR_W + r.x0, r.x1 - r.x0);
}

void stage_shift(u16 *dst, const u16 *src, int dx, int dy, u16 page)
{
    Rect to = rect_clip((Rect){dx, dy, dx + SCR_W, dy + SCR_H}, ALL);
    dma_fill16(dst, page, SCR_W * SCR_H);
    for (int y = to.y0; y < to.y1; y++)
        dma_copy16(dst + y * SCR_W + to.x0, src + (y - dy) * SCR_W + to.x0 - dx, to.x1 - to.x0);
}

void stage_put(const u16 *picture, u16 page)
{
    if (stage_by) stage_shift(back, picture, stage_by, 0, page);
    else stage_copy(back, picture, ALL);
}

/* What a face that has moved had of each row; from where to where it is; and
 * whether the screen has yet to be told. */
static struct { u8 x0, x1; } had[SCR_H] EWRAM_BSS;
static int moved_by, moving;
static u16 moved_on;

static void rows_move(u16 *fb)
{
    for (int y = 0; y < SCR_H; y++, fb += SCR_W) {
        int x0 = had[y].x0, x1 = had[y].x1, to0 = x0 + moved_by, to1 = x1 + moved_by;
        if (to0 < 0) { x0 -= to0; to0 = 0; }
        if (to1 > SCR_W) { x1 -= to1 - SCR_W; to1 = SCR_W; }
        if (to1 <= to0) to0 = to1 = 0;
        else if (moved_by < 0) dma_copy16(fb + to0, fb + x0, to1 - to0);
        else if (moved_by > 0) dma_copy16_back(fb + to0, fb + x0, to1 - to0);
        dma_fill16(fb, moved_on, to0);
        dma_fill16(fb + to1, moved_on, SCR_W - to1);
    }
}

void stage_stand(int by, Rect (*row)(int y), u16 page)
{
    for (int y = 0; y < SCR_H; y++) {
        Rect r = row(y);
        had[y].x0 = (u8)r.x0;
        had[y].x1 = (u8)r.x1;
    }
    moved_by = by - stage_by;
    moved_on = page;
    stage_by = by;
    rows_move(back);
    moving = 1;
}

static void (*then)(void);
void stage_then(void (*put)(void)) { then = put; }

void present(void)
{
    if (dim_now() != behind_dim) stage_page(behind);
    if (moving) { moving = 0; rows_move(VRAM); }
    for (int i = 0; i < npending; i++) stage_copy(VRAM, back, pending[i]);
    npending = 0;
    if (to_screen.y0 < to_screen.y1) {
        for (int y = to_screen.y0; y < to_screen.y1; y++) {
            int lo = to_screen.lo[y] + stage_by, n = to_screen.hi[y] + stage_by - lo + 1;
            if (n > 0) dma_copy16(VRAM + y * SCR_W + lo, back + y * SCR_W + lo, n);
        }
        mask_clear(&to_screen);
    }
    if (then) {
        void (*put)(void) = then;
        then = 0;
        put();
    }
    if (!lit) {
        lit = 1;
        DISPCNT = 0x1443;        /* the bitmap, and the sprites (sprites.c) */
    }
}

int stage_waiting(void) { return moving || npending || then || to_screen.y0 < to_screen.y1; }

void stage_dark(int dark)
{
    DISPCNT = dark ? 0x0000 : 0x1443;
}

void push(Rect r, int from)
{
    static const u8 LEFT[] = {205, 160, 122, 90, 63, 41, 24, 12, 4, 0};
    int w = r.x1 - r.x0, h = r.y1 - r.y0, side = from == FROM_RIGHT || from == FROM_LEFT;
    int was = side ? w : h;
    for (unsigned k = 0; k < sizeof LEFT; k++) {
        /* How far it still has to come, and how much of that now. */
        int left = (side ? w : h) * LEFT[k] / 256, by = was - left;
        was = left;
        frame_wait();
        if (!by) continue;
        u16 *to = VRAM + r.y0 * SCR_W + r.x0;
        const u16 *in = back + r.y0 * SCR_W + r.x0;
        switch (from) {
        case FROM_RIGHT:
            for (int y = 0; y < h; y++, to += SCR_W, in += SCR_W) {
                dma_copy16(to, to + by, w - by);
                dma_copy16(to + w - by, in + w - by - left, by);
            }
            break;
        case FROM_LEFT:
            for (int y = 0; y < h; y++, to += SCR_W, in += SCR_W) {
                dma_copy16_back(to + by, to, w - by);
                dma_copy16(to, in + left, by);
            }
            break;
        case FROM_BELOW:
            for (int y = 0; y < h - by; y++) dma_copy16(to + y * SCR_W, to + (y + by) * SCR_W, w);
            for (int y = h - by; y < h; y++) dma_copy16(to + y * SCR_W, in + (y - left) * SCR_W, w);
            break;
        case FROM_ABOVE:
            /* From the bottom up, against the beam: all of it is done
             * before the beam starts, and then the new rows. */
            for (int y = h - 1; y >= by; y--) dma_copy16(to + y * SCR_W, to + (y - by) * SCR_W, w);
            for (int y = 0; y < by; y++) dma_copy16(to + y * SCR_W, in + (y + left) * SCR_W, w);
            break;
        }
    }
    frames_forget();
}

/* ---- the hardware's ------------------------------------------------------------ */

void picture_still(void) { picture_moved(0, 0); }

void picture_moved(int dx, int dy)
{
    BG2PA = 256; BG2PB = 0; BG2PC = 0; BG2PD = 256;
    BG2X = (u32)(-dx * 256);
    BG2Y = (u32)(-dy * 256);
}

void picture_turned(u16 angle, int cx2, int cy2)
{
    /* For each pixel of the screen, the one of the picture that is there:
     * turned back about the middle, from the pixel's own middle. */
    int c = icos(angle) >> 6, s = isin(angle) >> 6;         /* Q8 */
    int cx = cx2 * 128, cy = cy2 * 128;                     /* Q8 */
    BG2PA = (u16)c; BG2PB = (u16)s; BG2PC = (u16)-s; BG2PD = (u16)c;
    int x = 128 - cx, y = 128 - cy;
    BG2X = (u32)(cx + ((c * x + s * y) >> 8));
    BG2Y = (u32)(cy + ((-s * x + c * y) >> 8));
}
