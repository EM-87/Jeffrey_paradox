/* gba/main.c — the mockup on the console.
 *
 * Mode 3: the screen is a 240x160 RGB555 bitmap, so every blend the
 * drawing core does lands as it was computed. Two more copies of the
 * screen live in external WRAM: `cache`, the scene with no hands on it,
 * drawn once when the scene or its theme changes; and `back`, where each
 * frame is composed. A frame touches only rectangles: for each hand that
 * moved, the union of where it was and where it is, restored from the
 * cache and drawn again; and the panel once a second. Those rectangles
 * are copied to the screen at the next vertical blank.
 *
 * The time is not the cartridge's: it starts at Friday 18 December 2026,
 * 10:09:30 and counts the console's own cycles. Reading the real clock is
 * the next spike, not this one (PLAN.md).
 *
 * Controls (mockup only, not the app's):
 *   LEFT / RIGHT  previous / next scene
 *   UP / DOWN     theme of the main dial
 *   A             second hand ticking / sweeping
 *   SELECT        time at x1 / x60, to watch the hands move
 *   START         the measurements on / off
 *   B             a bench: what one stroke costs, set up and per pixel
 *   L             colour correction: off, gamma 1.3, 1.6, 2.0
 *   R             a colour chart / back to the clock
 *
 * The correction is applied on the way to the screen, after the blending:
 * the frame in WRAM keeps the theme's colours, and each pixel copied to
 * VRAM goes through a 32-entry table per channel. It deepens the darks,
 * which the console's LCD lifts. The chart shows grey and channel ramps,
 * pure colours and each theme's colours, through the same correction, so
 * a photo of it says what the camera does and what the screen does.
 */
#include "../src/scenes.h"

#define REG16(a) (*(volatile unsigned short *)(a))
#define REG32(a) (*(volatile unsigned int *)(a))
#define DISPCNT   REG16(0x04000000)
#define VCOUNT    REG16(0x04000006)
#define KEYINPUT  REG16(0x04000130)
#define DMA3SAD   REG32(0x040000D4)
#define DMA3DAD   REG32(0x040000D8)
#define DMA3CNT   REG32(0x040000DC)
#define TM2D      REG16(0x04000108)
#define TM2CNT    REG16(0x0400010A)
#define TM3D      REG16(0x0400010C)
#define TM3CNT    REG16(0x0400010E)
#define VRAM      ((u16 *)0x06000000)

enum { K_A = 1, K_B = 2, K_SELECT = 4, K_START = 8, K_RIGHT = 16, K_LEFT = 32,
       K_UP = 64, K_DOWN = 128, K_R = 256, K_L = 512 };

#define CYCLES_PER_FRAME 280896
#define CYCLES_PER_SECOND 16777216

static u16 cache[SCR_W * SCR_H] __attribute__((section(".ewram"), aligned(4)));
static u16 back[SCR_W * SCR_H] __attribute__((section(".ewram"), aligned(4)));

/* 31 * (i / 31) ^ gamma, for gamma 1.0, 1.3, 1.6, 2.0. */
static const unsigned char GAMMA[4][32] = {
    {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31},
    {0, 0, 1, 1, 2, 3, 4, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 18, 19, 20, 21, 22, 23, 25, 26, 27, 28, 30, 31},
    {0, 0, 0, 1, 1, 2, 2, 3, 4, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 17, 18, 19, 21, 22, 23, 25, 26, 28, 29, 31},
    {0, 0, 0, 0, 1, 1, 1, 2, 2, 3, 3, 4, 5, 5, 6, 7, 8, 9, 10, 12, 13, 14, 16, 17, 19, 20, 22, 24, 25, 27, 29, 31},
};
static const char *const GAMMA_NAME[4] = {"SIN CORR", "GAMMA 1.3", "GAMMA 1.6", "GAMMA 2.0"};
static int correction;

static Rect pending[24];
static int npending;

static unsigned int cycles(void)
{
    unsigned int hi, lo;
    do { hi = TM3D; lo = TM2D; } while (hi != TM3D);
    return hi << 16 | lo;
}

static void dma_copy16(void *dst, const void *src, int n)
{
    DMA3SAD = (unsigned int)src;
    DMA3DAD = (unsigned int)dst;
    DMA3CNT = (unsigned int)n | 0x80000000u;
}

static void dma_rect(u16 *dst, const u16 *src, Rect r)
{
    for (int y = r.y0; y < r.y1; y++)
        dma_copy16(dst + y * SCR_W + r.x0, src + y * SCR_W + r.x0, r.x1 - r.x0);
}

/* A rectangle to the screen through the correction table. ARM code in
 * IWRAM: it touches every pixel of every rectangle each frame. */
HOT static void lut_rect(u16 *dst, const u16 *src, Rect r, const unsigned char *t)
{
    for (int y = r.y0; y < r.y1; y++) {
        const u16 *s = src + y * SCR_W;
        u16 *d = dst + y * SCR_W;
        for (int x = r.x0; x < r.x1; x++) {
            u32 c = s[x];
            d[x] = (u16)(t[c & 31] | t[(c >> 5) & 31] << 5 | t[(c >> 10) & 31] << 10);
        }
    }
}

static void to_screen(Rect r)
{
    if (correction) lut_rect(VRAM, back, r, GAMMA[correction]);
    else dma_rect(VRAM, back, r);
}

static void mark(Rect r)
{
    if (rect_empty(r)) return;
    if (npending == (int)(sizeof pending / sizeof *pending)) {
        Rect all = {0, 0, SCR_W, SCR_H};
        pending[0] = all;
        npending = 1;
        return;
    }
    pending[npending++] = r;
}

static void wait_vblank(void)
{
    while (VCOUNT >= 160) {}
    while (VCOUNT < 160) {}
}

static char *put_uint(char *p, unsigned int v)
{
    char tmp[12];
    int n = 0;
    do { tmp[n++] = (char)('0' + v % 10); v /= 10; } while (v);
    while (n) *p++ = tmp[--n];
    return p;
}

static Scene *scene;
static int scene_index, sweep, fast, overlay = 1, chart;
static Clock clk;
static unsigned int acc, prerender_cycles, draw_max, draw_max_shown, copy_max, copy_max_shown,
    panel_max, panel_max_shown;

static Rect overlay_rect(void)
{
    Rect r = {0, scene->overlay_y, SCR_W, scene->overlay_y + 8};
    return r;
}

static void draw_overlay(void)
{
    Rect r = overlay_rect();
    dma_rect(back, cache, r);
    if (overlay) {
        char buf[40], *p = buf;
        const char *a = "MAN ";
        while (*a) *p++ = *a++;
        p = put_uint(p, (draw_max_shown * 100 + CYCLES_PER_FRAME - 1) / CYCLES_PER_FRAME);
        a = "% PAN ";
        while (*a) *p++ = *a++;
        p = put_uint(p, (panel_max_shown * 100 + CYCLES_PER_FRAME - 1) / CYCLES_PER_FRAME);
        a = "% C ";
        while (*a) *p++ = *a++;
        p = put_uint(p, (copy_max_shown * 100 + CYCLES_PER_FRAME - 1) / CYCLES_PER_FRAME);
        a = "% E ";
        while (*a) *p++ = *a++;
        p = put_uint(p, prerender_cycles / (CYCLES_PER_SECOND / 1000));
        *p++ = 'M'; *p++ = 'S';
        if (correction) { *p++ = ' '; *p++ = 'G'; *p++ = (char)('0' + correction); }
        *p = 0;
        draw_text(back, r, 2, scene->overlay_y, buf, FONT_5X7, ACCENT);
    }
    mark(r);
}

/* B: 64 strokes of each kind, timed, the result printed over the
 * measurements line until the next second. A dot is a stroke that covers
 * almost nothing, so it is the cost of setting one up; a long horizontal
 * bar is 100 x 4 pixels of span, so it is the cost of a pixel. */
static void bench(void)
{
    Rect all = {0, 0, SCR_W, SCR_H};
    unsigned int t0 = cycles();
    for (int i = 0; i < 64; i++)
        draw_stroke(back, all, 120 * 256, 80 * 256, 120 * 256, 80 * 256, 64, 1, ACCENT);
    unsigned int dot = (cycles() - t0) / 64;
    t0 = cycles();
    for (int i = 0; i < 64; i++)
        draw_stroke(back, all, 70 * 256, 80 * 256 + 128, 170 * 256, 80 * 256 + 128, 128, 0, ACCENT);
    unsigned int bar = (cycles() - t0) / 64;
    dma_copy16(back, cache, SCR_W * SCR_H);
    Rect r = {0, scene->overlay_y, SCR_W, scene->overlay_y + 8};
    char buf[40], *p = buf;
    const char *a = "PUNTO ";
    while (*a) *p++ = *a++;
    p = put_uint(p, dot);
    a = " BARRA100 ";
    while (*a) *p++ = *a++;
    p = put_uint(p, bar);
    a = " CIC";
    while (*a) *p++ = *a++;
    *p = 0;
    for (int i = 0; i < scene->ndials; i++)
        dial_draw_hands(back, all, &scene->dials[i], scene->dials[i].ang);
    scene_draw_panel(back, scene, &clk, 0);
    fill_rect(back, r, PAGE_BG);
    draw_text(back, r, 2, scene->overlay_y, buf, FONT_5X7, TEXT_1);
    mark(all);
}

/* R: the colour chart, drawn straight into the frame. */
static void swatch(int x, int y, int w, int h, u16 c)
{
    Rect r = {x, y, x + w, y + h};
    fill_rect(back, r, c);
}

static void draw_chart(void)
{
    Rect all = {0, 0, SCR_W, SCR_H};
    fill_rect(back, all, 0);
    draw_text(back, all, 2, 1, "CARTA DE COLOR", FONT_5X7, 0x7FFF);
    draw_text(back, all, SCR_W - 2 - text_width(GAMMA_NAME[correction], FONT_5X7), 1,
              GAMMA_NAME[correction], FONT_5X7, 0x7FFF);
    /* Grey, red, green and blue: all 32 levels, 7 pixels each. */
    static const char *const RAMP[4] = {"K", "R", "G", "B"};
    for (int k = 0; k < 4; k++) {
        int y = 11 + k * 13;
        draw_text(back, all, 1, y + 2, RAMP[k], FONT_5X7, 0x7FFF);
        for (int i = 0; i < 32; i++) {
            u16 c = k == 0 ? (u16)(i | i << 5 | i << 10) : (u16)(i << (5 * (k - 1)));
            swatch(8 + i * 7, y, 7, 11, c);
        }
    }
    /* Pure colours and the app's own page and text colours. */
    static const u16 PURE[8] = {0x7FFF, 0x001F, 0x03E0, 0x7C00, 0x7FE0, 0x7C1F, 0x03FF, 0};
    for (int i = 0; i < 8; i++) swatch(8 + i * 18, 64, 16, 10, PURE[i]);
    static const u16 APP[4] = {PAGE_BG, TEXT_1, TEXT_2, ACCENT};
    for (int i = 0; i < 4; i++) swatch(160 + i * 18, 64, 16, 10, APP[i]);
    /* Each theme: face, rim, ticks, numerals, the three hands, the mark. */
    for (int t = 0; t < THEME_COUNT && t < 6; t++) {
        const Theme *th = &THEMES[t];
        int y = 78 + t * 14;
        draw_text(back, all, 1, y + 2, th->name, FONT_5X7, 0x7FFF);
        u16 c[8] = {th->face, th->rim, th->tick, th->numeral,
                    th->hour, th->minute, th->second, th->mark};
        for (int i = 0; i < 8; i++) swatch(56 + i * 23, y, 21, 12, c[i]);
    }
    npending = 0;
    mark(all);
}

static void load_scene(void)
{
    scene = &SCENES[scene_index];
    unsigned int t0 = cycles();
    scene_prerender(cache, scene, &clk);
    prerender_cycles = cycles() - t0;
    dma_copy16(back, cache, SCR_W * SCR_H);
    Rect all = {0, 0, SCR_W, SCR_H};
    for (int i = 0; i < scene->ndials; i++) {
        Dial *d = &scene->dials[i];
        dial_angles(d, clk.sec, acc >> 8, sweep, d->ang);
        for (int h = 0; h < 3; h++) d->box[h] = hand_box(d, h, d->ang[h]);
        dial_draw_hands(back, all, d, d->ang);
    }
    scene_draw_panel(back, scene, &clk, 0);
    draw_overlay();
    npending = 0;
    mark(all);
}

int main(void)
{
    TM2CNT = 0; TM3CNT = 0;
    TM2D = 0; TM3D = 0;
    TM3CNT = 0x84;                       /* cascade on timer 2, enabled */
    TM2CNT = 0x80;                       /* every cycle, enabled */
    DISPCNT = 0x0080;                    /* forced blank while the first scene is drawn */

    clock_init(&clk);
    load_scene();
    unsigned int prev_keys = 0, frames = 0;
    for (;;) {
        wait_vblank();
        DISPCNT = 0x0403;                /* mode 3, BG2 on */

        unsigned int t0 = cycles();
        for (int i = 0; i < npending; i++) to_screen(pending[i]);
        npending = 0;
        unsigned int copied = cycles() - t0;
        if (copied > copy_max) copy_max = copied;

        unsigned int keys = ~KEYINPUT & 0x3FF, hit = keys & ~prev_keys;
        prev_keys = keys;
        if (hit & K_L) {
            correction = (correction + 1) % 4;
            Rect all = {0, 0, SCR_W, SCR_H};
            if (chart) draw_chart();
            else { draw_overlay(); mark(all); }
            continue;
        }
        if (hit & K_R) {
            chart = !chart;
            if (chart) draw_chart();
            else load_scene();
            continue;
        }
        if (chart) continue;
        if (hit & (K_LEFT | K_RIGHT)) {
            scene_index = (scene_index + (hit & K_RIGHT ? 1 : SCENE_COUNT - 1)) % SCENE_COUNT;
            load_scene();
            continue;
        }
        if (hit & (K_UP | K_DOWN)) {
            Dial *d = &scene->dials[0];
            int t = (int)(d->theme - THEMES);
            t = (t + (hit & K_UP ? 1 : THEME_COUNT - 1)) % THEME_COUNT;
            d->theme = &THEMES[t];
            load_scene();
            continue;
        }
        if (hit & K_B) { bench(); frames = 1; continue; }
        if (hit & K_A) sweep = !sweep;
        if (hit & K_SELECT) fast = !fast;
        if (hit & K_START) { overlay = !overlay; draw_overlay(); }

        int old_sec = clk.sec;
        acc += CYCLES_PER_FRAME * (fast ? 60 : 1);
        while (acc >= CYCLES_PER_SECOND) { acc -= CYCLES_PER_SECOND; clock_add_seconds(&clk, 1); }

        t0 = cycles();
        for (int i = 0; i < scene->ndials; i++) {
            Dial *d = &scene->dials[i];
            u16 now[3];
            dial_angles(d, clk.sec, acc >> 8, sweep, now);
            Rect dirty[3];
            int n = 0;
            for (int h = 0; h < 3; h++) {
                if (now[h] == d->ang[h]) continue;
                Rect b = hand_box(d, h, now[h]);
                dirty[n++] = rect_union(d->box[h], b);
                d->box[h] = b;
                d->ang[h] = now[h];
            }
            for (int k = 0; k < n; k++) {
                dma_rect(back, cache, dirty[k]);
                dial_draw_hands(back, dirty[k], d, d->ang);
                mark(dirty[k]);
            }
        }
        unsigned int drawn = cycles() - t0;
        if (drawn > draw_max) draw_max = drawn;
        if (clk.sec != old_sec) {
            t0 = cycles();
            int only = clk.sec / 60 == old_sec / 60;
            scene_draw_panel(back, scene, &clk, only);
            mark(only ? scene_seconds_rect(scene) : scene->panel);
            unsigned int took = cycles() - t0;
            if (took > panel_max) panel_max = took;
        }

        if (++frames % 60 == 0) {
            draw_max_shown = draw_max;
            copy_max_shown = copy_max;
            panel_max_shown = panel_max;
            panel_max = 0;
            draw_max = 0;
            copy_max = 0;
            draw_overlay();
        }
    }
}
