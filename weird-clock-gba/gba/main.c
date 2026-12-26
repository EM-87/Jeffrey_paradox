/* gba/main.c — Weird Clock on the console. Phase 1 (PLAN.md): the time from
 * the cartridge's RTC on the clock card, and the screen that sets it.
 *
 * Drawing is the mockup's, measured there and on a GBA SP: mode 3, the
 * screen with no hands on it in `cache`, the frame composed in `back`, and
 * only the rectangles that changed copied to the screen at the vertical
 * blank.
 *
 * Time: with an RTC, the chip is read every frame, which is how the second
 * hand knows the instant the second changes; the fraction of a second is
 * the console's cycles since then. Without one (the EZ-Flash IV), the
 * console counts its own cycles from a time set by hand, and loses it when
 * switched off.
 *
 * Buttons, so far:
 *   START    set the time (PLAN.md: START is settings; for now that is all
 *            they hold)
 *   SELECT   the measurements on / off (for development; SELECT is the
 *            chronographs, later)
 * and, setting the time, the ones in src/setclock.h.
 */
#include "../src/screens.h"
#include "../src/setclock.h"
#include "../src/keys.h"
#include "rtc.h"

#define REG16(a) (*(volatile unsigned short *)(a))
#define REG32(a) (*(volatile unsigned int *)(a))
#define DISPCNT   REG16(0x04000000)
#define VCOUNT    REG16(0x04000006)
#define BLDCNT    REG16(0x04000050)
#define BLDY      REG16(0x04000054)
#define KEYINPUT  REG16(0x04000130)
#define DMA3SAD   REG32(0x040000D4)
#define DMA3DAD   REG32(0x040000D8)
#define DMA3CNT   REG32(0x040000DC)
#define TM2D      REG16(0x04000108)
#define TM2CNT    REG16(0x0400010A)
#define TM3D      REG16(0x0400010C)
#define TM3CNT    REG16(0x0400010E)
#define VRAM      ((u16 *)0x06000000)

#define CYCLES_PER_FRAME 280896
#define CYCLES_PER_SECOND 16777216u

static u16 cache[SCR_W * SCR_H] __attribute__((section(".ewram"), aligned(4)));
static u16 back[SCR_W * SCR_H] __attribute__((section(".ewram"), aligned(4)));

static Rect pending[24];
static int npending;

static u32 cycles(void)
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

/* ---- the time ----------------------------------------------------------- */

static int source;               /* SOURCE_* (screens.h) */
static u32 now_secs;             /* seconds since 2000, as last read */
static u32 edge;                 /* cycles() when that second began */
static int edge_seen;            /* an edge has been seen since start */
static u32 soft_last;            /* the soft clock's last look at cycles() */
static u32 soft_rem;             /* cycles into the soft clock's second */
static u32 rtc_cost;             /* cycles one RTC read takes */
/* Seconds added to what the RTC says, when writing it did not take (mGBA
 * ignores the write). Kept only while the console is on, until there is a
 * save to keep it in (phase 4). */
static int rtc_offset;

/* The build's own date and time: where a clock that knows nothing starts. */
static u32 build_time(void)
{
    static const char M[] = "JanFebMarAprMayJunJulAugSepOctNovDec";
    const char *d = __DATE__, *t = __TIME__;     /* "Dec 26 2026", "11:42:07" */
    DateTime b = {2026, 1, 1, 0, 0, 0, 0};
    for (int i = 0; i < 12; i++)
        if (d[0] == M[3 * i] && d[1] == M[3 * i + 1] && d[2] == M[3 * i + 2]) b.month = i + 1;
    b.day = (d[4] == ' ' ? 0 : d[4] - '0') * 10 + (d[5] - '0');
    b.year = (d[7] - '0') * 1000 + (d[8] - '0') * 100 + (d[9] - '0') * 10 + (d[10] - '0');
    b.hour = (t[0] - '0') * 10 + (t[1] - '0');
    b.min = (t[3] - '0') * 10 + (t[4] - '0');
    if (!civil_valid(&b)) { DateTime z = {2026, 12, 26, 12, 0, 0, 0}; b = z; }
    return civil_to_secs(&b);
}

/* Moves the time on to now; returns the fraction of the second, Q16. */
static int tick(void)
{
    u32 c = cycles();
    if (source == SOURCE_SOFT) {
        soft_rem += c - soft_last;
        soft_last = c;
        while (soft_rem >= CYCLES_PER_SECOND) { soft_rem -= CYCLES_PER_SECOND; now_secs++; }
        return (int)(soft_rem >> 8);
    }
    DateTime t;
    if (rtc_read(&t)) {
        rtc_cost = cycles() - c;
        u32 s = civil_to_secs(&t) + (u32)rtc_offset;
        if (s != now_secs) {
            if (now_secs) edge_seen = 1;
            now_secs = s;
            edge = c;
        }
    }
    if (!edge_seen) return 0;
    u32 f = (c - edge) >> 8;
    return f > 65535 ? 65535 : (int)f;
}

static void set_time(u32 secs)
{
    if (source == SOURCE_SOFT) {
        now_secs = secs;
        soft_rem = 0;
        soft_last = cycles();
    } else {
        DateTime t, back_;
        civil_from_secs(secs, &t);
        rtc_write(&t);
        /* Did it take? Within a second or two of what was written. */
        rtc_offset = 0;
        if (rtc_read(&back_)) {
            int diff = (int)(secs - civil_to_secs(&back_));
            if (diff > 2 || diff < -2) rtc_offset = diff;
        }
        source = SOURCE_RTC;
        now_secs = secs;
        edge = cycles();
        edge_seen = 1;
    }
}

/* ---- the screen ---------------------------------------------------------- */

static Screen scr;
static SetClock editor;
static int overlay;
static u32 draw_max, draw_max_shown, copy_max, copy_max_shown;
static DateTime shown;           /* what the panel and the dial show */

#define OVERLAY_Y 152

static void draw_overlay(void)
{
    Rect r = {0, OVERLAY_Y, SCR_W, OVERLAY_Y + 8};
    dma_rect(back, cache, r);
    if (overlay) {
        char buf[64], *p = buf;
        const char *a = "DIB ";
        while (*a) *p++ = *a++;
        p = put_uint(p, (draw_max_shown * 100 + CYCLES_PER_FRAME - 1) / CYCLES_PER_FRAME);
        a = "% COP ";
        while (*a) *p++ = *a++;
        p = put_uint(p, (copy_max_shown * 100 + CYCLES_PER_FRAME - 1) / CYCLES_PER_FRAME);
        a = "% RTC ";
        while (*a) *p++ = *a++;
        p = put_uint(p, rtc_cost);
        a = " CIC";
        while (*a) *p++ = *a++;
        if (rtc_offset) {
            a = " DESF ";
            while (*a) *p++ = *a++;
            if (rtc_offset < 0) *p++ = '-';
            p = put_uint(p, (unsigned)(rtc_offset < 0 ? -rtc_offset : rtc_offset));
        }
        *p = 0;
        draw_text(back, r, 2, OVERLAY_Y, buf, FONT_5X7, ACCENT);
    }
    mark(r);
}

static u32 shown_secs(void)
{
    return scr.mode == MODE_SET ? editor.secs : now_secs;
}

static void hands_now(u16 ang[3], int frac)
{
    int sod = (int)(shown_secs() % 86400u);
    dial_angles(&scr.dial, sod, frac, 0, ang);
}

/* Everything again: on entering a mode, or when the source changes. */
static void load_screen(int mode, int frac)
{
    screen_init(&scr, mode, source, &THEMES[0]);
    civil_from_secs(shown_secs(), &shown);
    screen_set_label(&scr, &shown);
    screen_prerender(cache, &scr);
    dma_copy16(back, cache, SCR_W * SCR_H);
    Rect all = {0, 0, SCR_W, SCR_H};
    Dial *d = &scr.dial;
    hands_now(d->ang, frac);
    for (int h = 0; h < 3; h++) d->box[h] = hand_box(d, h, d->ang[h]);
    dial_draw_hands(back, all, d, d->ang);
    screen_draw_panel(back, &scr, &shown, 0);
    draw_overlay();
    npending = 0;
    mark(all);
}

/* What changed since the last frame, drawn. */
static void update(int frac)
{
    Dial *d = &scr.dial;
    DateTime t;
    civil_from_secs(shown_secs(), &t);

    /* The date window, into the cache, under the hands. */
    if (screen_set_label(&scr, &t)) {
        dial_draw_label(cache, d);
        Rect r = dial_label_rect(d);
        dma_rect(back, cache, r);
        dial_draw_hands(back, r, d, d->ang);
        mark(r);
    }

    u16 now[3];
    hands_now(now, frac);
    int nh = d->no_seconds ? 2 : 3;
    for (int h = 0; h < nh; h++) {
        if (now[h] == d->ang[h]) continue;
        Rect b = hand_box(d, h, now[h]);
        Rect dirty = rect_union(d->box[h], b);
        d->box[h] = b;
        d->ang[h] = now[h];
        dma_rect(back, cache, dirty);
        dial_draw_hands(back, dirty, d, d->ang);
        mark(dirty);
    }

    if (t.sec != shown.sec || t.min != shown.min || t.hour != shown.hour ||
        t.day != shown.day || t.month != shown.month || t.year != shown.year) {
        int only = t.min == shown.min && t.hour == shown.hour && t.day == shown.day &&
                   t.month == shown.month && t.year == shown.year;
        screen_draw_panel(back, &scr, &t, only);
        mark(only ? screen_seconds_rect(&scr) : screen_panel_rect(&scr));
        shown = t;
    }
}

/* The screen comes up from black, as on the phone. */
static int fade = 16;

int main(void)
{
    TM2CNT = 0; TM3CNT = 0;
    TM2D = 0; TM3D = 0;
    TM3CNT = 0x84;                       /* cascade on timer 2, enabled */
    TM2CNT = 0x80;                       /* every cycle, enabled */
    DISPCNT = 0x0080;                    /* forced blank while the first screen is drawn */
    BLDCNT = 0x00C4;                     /* BG2 darkened by BLDY */
    BLDY = 16;

    int r = rtc_init();
    source = r == RTC_OK ? SOURCE_RTC : r == RTC_LOST ? SOURCE_RTC_LOST : SOURCE_SOFT;
    if (source == SOURCE_SOFT) {
        now_secs = build_time();
        soft_last = cycles();
    }
    int frac = tick();
    /* A clock that does not know the time opens on the screen that sets it. */
    if (source == SOURCE_RTC) load_screen(MODE_CLOCK, frac);
    else {
        setclock_open(&editor, source == SOURCE_SOFT ? now_secs : build_time());
        load_screen(MODE_SET, frac);
    }

    unsigned prev = 0, frames = 0;
    for (;;) {
        wait_vblank();
        DISPCNT = 0x0403;                /* mode 3, BG2 on */
        if (fade) BLDY = (unsigned short)--fade;

        u32 t0 = cycles();
        for (int i = 0; i < npending; i++) dma_rect(VRAM, back, pending[i]);
        npending = 0;
        u32 copied = cycles() - t0;
        if (copied > copy_max) copy_max = copied;

        unsigned held = ~KEYINPUT & 0x3FF, hit = held & ~prev;
        prev = held;
        frac = tick();

        if (hit & K_SELECT) { overlay = !overlay; draw_overlay(); }
        if (scr.mode == MODE_CLOCK) {
            if (hit & K_START) {
                setclock_open(&editor, now_secs);
                load_screen(MODE_SET, frac);
                continue;
            }
        } else {
            int res = setclock_step(&editor, held, hit);
            if (res == SC_SAVE) set_time(editor.secs);
            if (res != SC_EDITING) {
                frac = tick();
                load_screen(MODE_CLOCK, frac);
                continue;
            }
        }

        t0 = cycles();
        update(frac);
        u32 drawn = cycles() - t0;
        if (drawn > draw_max) draw_max = drawn;

        if (++frames % 60 == 0) {
            draw_max_shown = draw_max;
            copy_max_shown = copy_max;
            draw_max = copy_max = 0;
            if (overlay) draw_overlay();
        }
    }
}
