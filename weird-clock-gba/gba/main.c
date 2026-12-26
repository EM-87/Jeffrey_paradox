/* gba/main.c — Weird Clock on the console (PLAN.md).
 *
 * Phase 1: the time from the cartridge's RTC on the clock card, and the
 * screen that sets it. Phase 2: winding the hands, and the spring. Phase 3:
 * the chronographs' row: the stopwatch, the countdown and the hourglass.
 *
 * Drawing is the mockup's, measured there and on a GBA SP: mode 3, the
 * screen with no hands on it in `cache`, the frame composed in `back`, and
 * only what changed copied to the screen at the vertical blank. The
 * stopwatch's dial is composed: `plain` keeps it bare, and `cache` is that
 * with the laps' ghosts and the CHEATER stamp, put together again only when
 * they change.
 *
 * Time: with an RTC, the chip is read every frame, which is how the second
 * hand knows the instant the second changes; the fraction of a second is
 * the console's cycles since then. Without one, the console counts its own
 * cycles from a time set by hand. The chronographs run on the cycles
 * alone, in milliseconds: a clock that only goes forward.
 *
 * Buttons:
 *   SELECT          the clock, or the chronographs' row
 *   left/right      the next card in the row (stopwatch, countdown, glass)
 *   START           set the time (on the clock card)
 *   START+SELECT    the measurements on / off (for development)
 * on the clock card, up/down wind the second hand, with A the minute hand,
 * with B the hour hand (src/wind.h); on the chronographs, the pushers:
 *   R               start / stop
 *   L               lap, and reset when stopped (the stopwatch); reset (the
 *                   countdown and the glass)
 *   B               the crown (pressed and let go alone): the last race or
 *                   length back from zero, and the faked laps and the stamp
 *                   gone
 *   up/down         the stopwatch: winding, as on the clock. The countdown,
 *                   stopped: set it, to the magnets (src/chrono.h): alone
 *                   the second hand's, with A the minute hand's, with B the
 *                   hour's. The glass, running: turned over.
 * and setting the time, the ones in src/setclock.h.
 */
#include "../src/screens.h"
#include "../src/setclock.h"
#include "../src/keys.h"
#include "../src/wind.h"
#include "../src/chrono.h"
#include "../src/alarmui.h"
#include "../src/remindui.h"
#include "../src/calendar.h"
#include "../src/digital.h"
#include "../src/sundial.h"
#include "../src/hemisphere.h"
#include "../src/orrery.h"
#include "../src/settings.h"
#include "../src/save.h"
#include "rtc.h"
#include "sound.h"
#include "sram.h"

#define REG16(a) (*(volatile unsigned short *)(a))
#define REG32(a) (*(volatile unsigned int *)(a))
#define DISPCNT   REG16(0x04000000)
#define VCOUNT    REG16(0x04000006)
#define BLDCNT    REG16(0x04000050)
#define BLDY      REG16(0x04000054)
#define KEYINPUT  REG16(0x04000130)
#define WAITCNT   REG16(0x04000204)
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
 * ignores the write). Kept in the save. */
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

/* ---- the chronographs' clock: milliseconds from the cycles -------------- */

/* The cycles are 2^24 a second, so a millisecond is a thousandth of that:
 * kept as a remainder in cycles times a thousand, shifted rather than
 * divided. Called every frame, well inside the 256 s the counter takes to
 * come round. */
static ms_t ms_now;
static u32 ms_cyc;
static unsigned long long ms_rem;

static ms_t clock_ms(void)
{
    u32 c = cycles();
    ms_rem += (unsigned long long)(c - ms_cyc) * 1000;
    ms_cyc = c;
    ms_now += (ms_t)(ms_rem >> 24);
    ms_rem &= 0xFFFFFF;
    return ms_now;
}

/* ---- the screen ---------------------------------------------------------- */

static u16 plain[SCR_W * SCR_H] EWRAM_BSS;

static Screen scr;
static SetClock editor;
static Stopwatch sw;
static Countdown cd;
static int chrono_card = MODE_STOPWATCH;   /* the chronograph last shown */
static int main_card = MODE_CLOCK;         /* the card last shown above them */

/* ---- the save, and the alarms in it ------------------------------------ */

static SaveData sd;
static u8 save_buf[SAVE_BYTES];
#define alarms (sd.alarms)
#define reminders (sd.reminders)

static void save_now(void)
{
    sd.rtc_offset = rtc_offset;
    sd.countdown_ms = cd.chosen;
    int n = save_pack(&sd, save_buf);
    sram_write(0, save_buf, n);
}

static void load_save(void)
{
    sram_read(0, save_buf, SAVE_BYTES);
    save_unpack(&sd, save_buf);           /* the defaults, if it is not ours */
    rtc_offset = sd.rtc_offset;
}

static AlarmList list;
static AlarmEdit ed;
static int new_slot;             /* where a new alarm goes */
static int panel_dirty;

/* What rings next, and what was put off. */
static u32 next_at = NEVER;
static int next_idx = -1;
static u32 snooze_at = NEVER;
static int snooze_idx = -1, snooze_count;
static u32 rem_at = NEVER;
static int rem_idx = -1;

static void recompute_next(void)
{
    int changed = 0;
    for (int i = 0; i < MAX_ALARMS; i++)
        if (alarms.a[i].used) changed |= alarm_since_when(&alarms.a[i], now_secs);
    changed |= rems_purge(&reminders, now_secs);
    if (changed) save_now();
    next_idx = alarms_next(&alarms, now_secs, &next_at);
    rem_idx = rems_next_ring(&reminders, now_secs, &rem_at);
}

/* The clock card's face: the hands, digits, or the sundial. */
static int face_mode(void)
{
    static const u8 MODE[FACES] = {MODE_CLOCK, MODE_DIGITAL, MODE_SUNDIAL, MODE_HEMI, MODE_ORRERY};
    return MODE[sd.face % FACES];
}

static Digital dg;
static char dg_note[24];
static int dg_day;

/* "ALARMA JUE 07:30", or the one put off. */
static void clock_note(char *out)
{
    char *p = out;
    const char *q = snooze_at != NEVER ? "POSPUESTA " : "ALARMA ";
    while (*q) *p++ = *q++;
    if (snooze_at != NEVER) {
        DateTime t;
        civil_from_secs(snooze_at, &t);
        fmt_hhmm(p, t.hour, t.min);
    } else alarm_note(p, &alarms, now_secs);
}

static void hhmmss(char *out, u32 secs)
{
    u32 s = secs % 86400u;
    int v[3] = {(int)(s / 3600), (int)(s / 60 % 60), (int)(s % 60)};
    for (int i = 0; i < 3; i++) { out[2 * i] = (char)('0' + v[i] / 10); out[2 * i + 1] = (char)('0' + v[i] % 10); }
}

/* The calendar: the month shown, and the day the cursor is on. */
static int cal_y, cal_m, cal_d, cal_shown_d;
static int cal_cursor;           /* the cross on the days (A), or on the months */
static unsigned cal_dir;
#define WAIT_RELEASE 0x8000u
static int cal_held;
static DayList dl;
static RemEdit re;
static int rem_new_slot;

static void cal_today(void)
{
    DateTime t;
    civil_from_secs(now_secs, &t);
    cal_y = t.year; cal_m = t.month; cal_d = t.day;
}

/* Ringing. */
static int ring_idx = -1, ring_minute, ring_snoozes, ring_prev = MODE_CLOCK;
static int ring_rem;             /* what rings is a reminder, not an alarm */
static ms_t ring_started;
static int shoulder_wait;        /* frames left to see if the other shoulder comes */
#define RING_MS (3 * 60000)

/* The clock card's marks: what rings while the hour hand goes round once. */
/* Where a time of day sits on the dial: twelve hours a turn, or 24. */
static u16 mark_angle(u32 secs)
{
    u32 turn = (u32)scr.dial.hours * 3600u;
    return (u16)((unsigned long long)(secs % turn) * 65536u / turn);
}

static int clock_marks(u16 *out, u32 *key, int *rem_from)
{
    u32 r[MAX_MARKS];
    int n = alarms_rings_between(&alarms, now_secs, 43200 - 60, now_secs, r, MAX_MARKS);
    u32 k = (u32)n;
    for (int i = 0; i < n; i++) {
        if (out) out[i] = mark_angle(r[i]);
        k = k * 31 + r[i];
    }
    if (snooze_at != NEVER && n < MAX_MARKS) {
        if (out) out[n] = mark_angle(snooze_at);
        n++;
        k = k * 31 + snooze_at;
    }
    /* And the reminders that ring, in their own colour (rem_from). */
    if (rem_from) *rem_from = n;
    int m = rems_rings_between(&reminders, now_secs, 43200 - 60, r, MAX_MARKS - n);
    for (int i = 0; i < m; i++) {
        if (out) out[n + i] = mark_angle(r[i]);
        k = k * 37 + r[i];
    }
    n += m;
    if (key) *key = k;
    return n;
}
static u32 marks_key;
static int overlay;
static u32 draw_max, draw_max_shown, copy_max, copy_max_shown;
static DateTime shown;           /* what the clock card's panel shows */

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

/* Frames since the last call: one, unless drawing ran over. */
static u32 frame_mark, frame_acc;
static int frames_gone(void)
{
    u32 c = cycles();
    frame_acc += c - frame_mark;
    frame_mark = c;
    int n = 0;
    while (frame_acc >= CYCLES_PER_FRAME - CYCLES_PER_FRAME / 4 && n < 8) {
        frame_acc = frame_acc >= CYCLES_PER_FRAME ? frame_acc - CYCLES_PER_FRAME : 0;
        n++;
    }
    if (n == 8) frame_acc = 0;
    return n ? n : 1;
}

/* ---- what is shown ---------------------------------------------------------
 * On the clock card the time, plus whatever the hands were wound by; on
 * the stopwatch its reading, plus the same; on the countdown and the glass
 * what is left. */

static Wind wind;
static long long live_prev;      /* the real time (or the reading) at the last frame, s Q8 */
static u32 disp_secs;            /* the clock card's time shown, whole seconds */
static int disp_frac;            /* and the fraction, Q16 */
static ms_t disp_ms;             /* a chronograph's reading shown */

static long long live_q8(int frac) { return (long long)now_secs * 256 + (frac >> 8); }

/* A chronograph's reading as the real thing has it, unwound. */
static ms_t chrono_truth(ms_t now)
{
    return scr.mode == MODE_STOPWATCH ? stopwatch_elapsed(&sw, now) : countdown_remaining(&cd, now);
}

static int list_minute(void)
{
    int i = list_selected(&list, &alarms);
    if (i < 0) return (int)(now_secs % 86400u / 60);
    u16 t[MAX_TIMES];
    alarm_all_times(&alarms.a[i], t);
    return t[0];
}

static void compute_display(int frac, ms_t now)
{
    if (scr.mode == MODE_SET) {
        disp_secs = editor.secs;
        disp_frac = 0;
        return;
    }
    if (scr.mode == MODE_ALARMS || scr.mode == MODE_ALARM_EDIT) {
        disp_secs = (u32)(scr.mode == MODE_ALARMS ? list_minute() : edit_minute(&ed)) * 60;
        disp_frac = 0;
        return;
    }
    if (scr.mode == MODE_DAY || scr.mode == MODE_REM_EDIT) {
        int i = day_selected(&dl, &reminders);
        int m = scr.mode == MODE_REM_EDIT ? re.w.minute
              : i >= 0 ? reminders.r[i].minute : (int)(now_secs % 86400u / 60);
        disp_secs = (u32)m * 60;
        disp_frac = 0;
        return;
    }
    if (IS_CHRONO(scr.mode)) {
        /* The wind is seconds Q8; the reading milliseconds. */
        disp_ms = chrono_truth(now) + (ms_t)(wind.x * 1000 / 256);
        return;
    }
    long long t = live_q8(frac) + wind.x;
    if (t < 0) t = 0;
    disp_secs = (u32)(t >> 8);
    disp_frac = (int)(t & 255) << 8;
}

/* The hands. On the clock the second hand ticks, but glides while it is
 * being wound or sprung; on a chronograph it glides, with tenths. */
static void hands_now(u16 ang[HANDS])
{
    if (IS_CHRONO(scr.mode)) { chrono_angles(&scr.dial, disp_ms, ang); return; }
    int sod = (int)(disp_secs % 86400u);
    dial_angles(&scr.dial, sod, disp_frac, wind_busy(&wind), ang);
    ang[HAND_FAST] = 0;
}

static Mask hands;               /* this frame's: where the hands were and are */
static Mask to_screen;           /* rows waiting for the copy to the screen */

/* The dial's rectangle: what a recomposed cache brings back to the screen. */
static Rect dial_rect(void)
{
    const Dial *d = &scr.dial;
    int r = (d->r >> 8) + 2;
    Rect b = {d->cx - r, d->cy - r, d->cx + r + 1, d->cy + r + 1};
    return b;
}

/* The stopwatch's dial, put together again: bare, then the ghosts and the
 * stamp; and on the screen, with the hands. Measured in mGBA, in thousands
 * of cycles: the two copies of the dial 138 each (EWRAM to EWRAM), a
 * ghost's three strokes about 145 (into EWRAM), the stamp about 470, the
 * hands 150. With seven ghosts and the stamp, some 1,900: seven frames,
 * once, when a lap is taken; the hands stop for them and catch up, the
 * time being the cycles' and not the frames'. */
static int stamp_shown;
static int laps_dirty;           /* a lap, a reset or the crown: ladder and ghosts again */
static ms_t readout_shown;
static void compose_stopwatch(ms_t now)
{
    Rect r = dial_rect();
    dma_rect(cache, plain, r);
    screen_draw_ghosts(cache, &scr, &sw, now);
    stamp_shown = stopwatch_stamp(&sw, now);
    dma_rect(back, cache, r);
    dial_draw_hands(back, r, &scr.dial, scr.dial.ang);
    mark(r);
}

static int running_shown;        /* what the pushers' help says */
static ms_t under_shown;         /* what the countdown's second line says */
static ms_t sand_left_shown;     /* where the glass's sand was drawn */
static int sand_phase_shown;

static int card_running(void)
{
    return scr.mode == MODE_STOPWATCH ? sw.running : cd.running;
}

static void draw_under(ms_t now)
{
    char buf[16];
    ms_t run = cd.running ? cd.total - countdown_remaining(&cd, now) : 0;
    if (run) fmt_duration(buf, run);
    else buf[0] = 0;
    screen_draw_under(back, &scr, buf);
    Rect r = {0, 68, 86, 78};
    mark(r);
    under_shown = run;
}

/* The glass's sand: redrawn when its level moves a pixel's worth, or the
 * stream flickers (every quarter of a second, as HourglassView). */
static int sand_phase(ms_t now)
{
    if (!cd.running || countdown_remaining(&cd, now) == 0) return 0;
    return (int)(now / 250 % 2) + 1;
}

static void draw_sand(ms_t now)
{
    ms_t left = countdown_remaining(&cd, now);
    int phase = sand_phase(now);
    Rect r = screen_draw_sand(back, &scr, cd.total, left, phase);
    mark(r);
    sand_left_shown = left;
    sand_phase_shown = phase;
}

static int sand_moved(ms_t now)
{
    ms_t left = countdown_remaining(&cd, now);
    if (sand_phase(now) != sand_phase_shown) return 1;
    int bulb = 62;
    int a = hourglass_level(cd.total, left, bulb), b = hourglass_level(cd.total, sand_left_shown, bulb);
    return (a >> 6) != (b >> 6);               /* a quarter of a pixel */
}

/* The sundial: the sun's declination and equation of time, worked out
 * once a minute (sun.h), and what the panel shows. */
static SunDay sun_day;
static u32 sun_minute = 0xFFFFFFFF;
static SunPanel sun_shown;
static u32 sun_still = 0xFFFFFFFF;    /* what plain holds */

/* The plate and all the panel, into the cache and the frame. */
static void sundial_full(void)
{
    const Place *p = &PLACES[sd.place];
    sun_minute = disp_secs / 60;
    sun_day = sun_at(place_to_utc(p, sun_minute * 60));
    SunSky k;
    sundial_sky(p, disp_secs, sun_day, sd.sun_civil, &k, &sun_shown);
    /* What stands still (the plate, or the nocturnal's sky and ring) in
     * plain, again only for another place, day or regime; the twilight's
     * whole nocturnal in the frame, which is the cache's again after. */
    u32 key = (u32)sd.place << 16 | (u32)k.doy << 2 | (u32)sundial_regime(&k);
    if (key != sun_still) {
        sundial_draw_still(plain, &k);
        sun_still = key;
    }
    sundial_draw_plate(cache, plain, back, &k);
    sundial_draw_panel(cache, &sun_shown, SP_ALL);
    dma_copy16(back, cache, SCR_W * SCR_H);
}

/* The hemisphere: the world once a minute, with the sun's day; the
 * clock's seconds in the panel. */
static u32 hemi_minute = 0xFFFFFFFF;
static EarthPanel hemi_shown;
static u32 hemi_still = 0xFFFFFFFF;  /* the view plain holds */

static void hemi_full(int all)
{
    const Place *p = &PLACES[sd.place];
    hemi_minute = disp_secs / 60;
    SunDay sun = sun_at(place_to_utc(p, hemi_minute * 60));
    Earth e;
    hemi_sky(p, disp_secs, sun, sd.hemi_view, &e, &hemi_shown);
    /* Space, the sun and the ring in plain, again only for another view
     * or after another face has used it. */
    if (sd.hemi_view != hemi_still) {
        hemi_draw_still(plain, sd.hemi_view);
        hemi_still = sd.hemi_view;
    }
    hemi_draw(cache, plain, &e);
    hemi_draw_panel(cache, &hemi_shown, all ? SP_ALL : HP_MINUTE);
    if (all) {
        dma_copy16(back, cache, SCR_W * SCR_H);
    } else {
        dma_rect(back, cache, hemi_rect());
        dma_rect(back, cache, hemi_panel_rect(HP_MINUTE));
    }
}

/* The orrery: the planets at today plus orr_days, drawn again when the
 * minute or the days change; ↑ ↓ wind them, faster the longer held. */
static long orr_days;                /* days from today; not saved */
static u32 orr_minute = 0xFFFFFFFF;
static long orr_drawn_days;
static int orr_still;                /* plain holds the rings */
static SettingsUI setui;
static int set_from_settings;        /* the clock being set came from the settings */

static void apply_look(void)
{
    screen_look(settings_sides(&sd), settings_hours(&sd), settings_numerals(&sd));
}

static u32 zone_minute = 0xFFFFFFFF;  /* the minute the summer time was last looked at */
static int orr_held;                 /* passes ↑ or ↓ has been held */
static int orr_home;                 /* passes since A, on the way back to today; 0 if not */
static OrreryPanel orr_shown;
/* Today's day, from 2000; the Gregorian calendar carried back, and kept
 * within years 1 to 2999, Standish's table's. */
#define ORR_FIRST (-730119L)         /* 0001-01-01 */
#define ORR_LAST (365242L)           /* 2999-12-31 */

static void orr_full(int all)
{
    orr_minute = disp_secs / 60;
    orr_drawn_days = orr_days;
    long today = (long)(disp_secs / 86400);
    long day = today + orr_days;
    long long utc = place_to_utc(&PLACES[sd.place], disp_secs) + (long long)orr_days * 86400;
    OrrerySky sky;
    orrery_sky(utc, &sky);
    if (!orr_still) {
        orrery_draw_still(plain);
        orr_still = 1;
    }
    copy_rect(cache, plain, orrery_rect());
    orrery_draw(cache, &sky);
    OrreryPanel pn;
    civil_from_days((int)day, &pn.year, &pn.month, &pn.day);
    pn.wday = civil_weekday((int)day);
    pn.offset = orr_days;
    pn.aligned = 0;
    for (int b = 0; b < 8; b++) pn.aligned += (sky.aligned >> b) & 1;
    int level = all ? SP_ALL : pn.year != orr_shown.year ? SP_TIME : SP_SECONDS;
    orr_shown = pn;
    orrery_draw_panel(cache, &pn, level);
    if (all) {
        dma_copy16(back, cache, SCR_W * SCR_H);
    } else {
        dma_rect(back, cache, orrery_rect());
        dma_rect(back, cache, orrery_panel_rect(level));
    }
}

/* Everything again: on entering a card. */
static void load_screen(int mode, int frac, ms_t now)
{
    screen_init(&scr, mode, source, &THEMES[sd.theme % THEME_COUNT]);
    wind_reset(&wind);
    live_prev = IS_CHRONO(mode) ? chrono_truth(now) * 256 / 1000 : live_q8(frac);
    frames_gone();
    frame_acc = 0;
    compute_display(frac, now);
    Rect all = {0, 0, SCR_W, SCR_H};
    if (mode == MODE_DIGITAL) {
        /* No dial: the digits, into the cache as they are to be and into
         * the frame (digital.h). */
        main_card = mode;
        DateTime t;
        civil_from_secs(now_secs, &t);
        char hms[DCELLS], date[16];
        hhmmss(hms, now_secs);
        fmt_day(date, t.year, t.month, t.day, 1);
        clock_note(dg_note);
        dg_day = t.day;
        digital_open(&dg, sd.digital_style, hms, date, dg_note, cache, back);
        draw_overlay();
        npending = 0;
        mark(all);
        return;
    }
    if (mode == MODE_ORRERY) {
        main_card = mode;
        orr_still = 0;                 /* the other faces use plain too */
        orr_full(1);
        draw_overlay();
        npending = 0;
        mark(all);
        return;
    }
    if (mode == MODE_HEMI) {
        main_card = mode;
        hemi_still = 0xFFFFFFFF;       /* the other faces use plain too */
        hemi_full(1);
        draw_overlay();
        npending = 0;
        mark(all);
        return;
    }
    if (mode == MODE_SUNDIAL) {
        main_card = mode;
        sun_still = 0xFFFFFFFF;        /* the other faces use plain too */
        sundial_full();
        draw_overlay();
        npending = 0;
        mark(all);
        return;
    }
    if (mode == MODE_CALENDAR) {
        /* The whole screen, no dial: the month into the cache, the cursor
         * over it in the frame. */
        main_card = mode;
        DateTime t;
        civil_from_secs(now_secs, &t);
        u32 mor, eve;
        rems_month(&reminders, cal_y, cal_m, &mor, &eve);
        cal_draw(cache, cal_y, cal_m, t.year == cal_y && t.month == cal_m ? t.day : 0, mor, eve, cal_cursor);
        dma_copy16(back, cache, SCR_W * SCR_H);
        if (cal_cursor) cal_draw_cursor(back, cal_y, cal_m, cal_d);
        cal_shown_d = cal_d;
        draw_overlay();
        npending = 0;
        mark(all);
        return;
    }
    if (IS_CHRONO(mode)) {
        chrono_card = mode;
        screen_prerender(plain, &scr);
        dma_copy16(cache, plain, SCR_W * SCR_H);
        if (mode == MODE_STOPWATCH) {
            screen_draw_ghosts(cache, &scr, &sw, now);
            stamp_shown = stopwatch_stamp(&sw, now);
            laps_dirty = 0;
        }
    } else {
        civil_from_secs(disp_secs, &shown);
        if (mode == MODE_CLOCK) {
            main_card = mode;
            alarm_note(scr.note, &alarms, now_secs);
            if (snooze_at != NEVER) {
                DateTime t;
                civil_from_secs(snooze_at, &t);
                char *p = scr.note, *q = "POSP. ";
                while (*q) *p++ = *q++;
                fmt_hhmm(p, t.hour, t.min);
            }
            scr.nmarks = clock_marks(scr.marks, &marks_key, &scr.rem_from);
        }
        if (mode == MODE_ALARMS) {
            main_card = mode;
            int i = list_selected(&list, &alarms);
            if (i >= 0) alarm_label(scr.label, &alarms.a[i], now_secs);
        } else if (mode == MODE_DAY) {
            /* The day's reminders round the dial, the date in its window. */
            fmt_day(scr.label, dl.y, dl.m, dl.d, 0);
            int idx[MAX_MARKS], n = rems_on_day(&reminders, dl.y, dl.m, dl.d, idx, MAX_MARKS);
            for (int i = 0; i < n; i++)
                scr.marks[i] = mark_angle((u32)reminders.r[idx[i]].minute * 60);
            scr.nmarks = n;
            scr.rem_from = 0;
        } else if (mode == MODE_REM_EDIT) fmt_day(scr.label, re.w.year, re.w.month, re.w.day, 0);
        else if (mode != MODE_ALARM_EDIT) screen_set_label(&scr, &shown);
        screen_prerender(cache, &scr);
    }
    dma_copy16(back, cache, SCR_W * SCR_H);
    Dial *d = &scr.dial;
    hands_now(d->ang);
    for (int h = 0; h < HANDS; h++) d->box[h] = hand_box(d, h, d->ang[h]);
    if (IS_CHRONO(mode)) {
        if (mode == MODE_HOURGLASS) draw_sand(now);
        else dial_draw_hands(back, all, d, d->ang);
        screen_draw_readout(back, &scr, disp_ms, PANEL_TIME);
        readout_shown = disp_ms;
        if (mode == MODE_STOPWATCH) screen_draw_laps(back, &scr, &sw);
        else draw_under(now);
        running_shown = card_running();
        screen_draw_help(back, &scr, running_shown);
    } else {
        dial_draw_hands(back, all, d, d->ang);
        if (mode == MODE_CLOCK || mode == MODE_SET) screen_draw_panel(back, &scr, &shown, PANEL_ALL);
        panel_dirty = 1;
    }
    draw_overlay();
    npending = 0;
    mark(all);
}

/* The hands that moved: restored and drawn again where they were and are. */
static void update_hands(void)
{
    Dial *d = &scr.dial;
    /* Each hand that moved leaves the pixels where it was and where it is
     * now (render.h, Mask): the face is restored there from the cache, all
     * the hands are drawn again there and nowhere else, and only those
     * rows go to the screen. Winding, all three hands move every frame and
     * the minute and second hands sweep most of the dial between two
     * frames: their rectangles were the whole dial, three times. */
    u16 now[HANDS];
    hands_now(now);
    mask_clear(&hands);
    for (int h = 0; h < HANDS; h++) {
        if (!dial_has_hand(d, h) || now[h] == d->ang[h]) continue;
        /* A small move (the tick of the second hand) is cheaper as its
         * rectangle than worked out row by row: a hand's rows cost about
         * 8,000 cycles to find, and a pixel restored and copied about 10. */
        Rect b = hand_box(d, h, now[h]);
        Rect u = rect_union(d->box[h], b);
        if ((u.x1 - u.x0) * (u.y1 - u.y0) <= 1600) mask_add_rect(&hands, u);
        else {
            hand_mask(d, h, d->ang[h], &hands);
            hand_mask(d, h, now[h], &hands);
        }
        d->box[h] = b;
        d->ang[h] = now[h];
    }
    if (hands.y0 < hands.y1) {
        for (int y = hands.y0; y < hands.y1; y++) {
            int lo = hands.lo[y], hi = hands.hi[y];
            if (lo > hi) continue;
            dma_copy16(back + y * SCR_W + lo, cache + y * SCR_W + lo, hi - lo + 1);
            if (lo < to_screen.lo[y]) to_screen.lo[y] = (short)lo;
            if (hi > to_screen.hi[y]) to_screen.hi[y] = (short)hi;
        }
        if (hands.y0 < to_screen.y0) to_screen.y0 = hands.y0;
        if (hands.y1 > to_screen.y1) to_screen.y1 = hands.y1;
        dial_draw_hands_masked(back, &hands, d, d->ang);
    }
}

/* The date window again, into the cache, under the hands. */
static void redraw_label(void)
{
    Dial *d = &scr.dial;
    dial_draw_label(cache, d);
    Rect r = dial_label_rect(d);
    dma_rect(back, cache, r);
    dial_draw_hands(back, r, d, d->ang);
    mark(r);
}

/* What changed since the last frame, drawn. */
static void update(ms_t now)
{
    if (IS_CHRONO(scr.mode)) {
        if (scr.mode == MODE_STOPWATCH) {
            if (laps_dirty) {
                screen_draw_laps(back, &scr, &sw);
                mark(screen_laps_rect());
            }
            if (laps_dirty || stopwatch_stamp(&sw, now) != stamp_shown) compose_stopwatch(now);
            laps_dirty = 0;
        }
        if (scr.mode == MODE_HOURGLASS) {
            if (sand_moved(now)) draw_sand(now);
        } else update_hands();
        int level = screen_readout_level(readout_shown, disp_ms);
        if (level >= 0) {
            screen_draw_readout(back, &scr, disp_ms, level);
            mark(screen_panel_rect(&scr, level));
            readout_shown = disp_ms;
        }
        if (scr.mode != MODE_STOPWATCH) {
            ms_t run = cd.running ? cd.total - countdown_remaining(&cd, now) : 0;
            if (run / 10 != under_shown / 10) draw_under(now);
        }
        if (card_running() != running_shown) {
            running_shown = card_running();
            screen_draw_help(back, &scr, running_shown);
            mark(screen_help_rect());
        }
        return;
    }

    DateTime t;
    civil_from_secs(disp_secs, &t);
    if (scr.mode == MODE_DIGITAL) {
        char hms[DCELLS];
        hhmmss(hms, disp_secs);
        int sec_ms = (int)(disp_secs % 60) * 1000 + (disp_frac * 1000 >> 16);
        int star_ms = (int)(disp_secs / 60 % 8) * 60000 + sec_ms;
        Rect dirty[DCELLS + 1];
        int n = digital_step(&dg, hms, (int)now, star_ms, cache, plain, back, dirty);
        for (int i = 0; i < n; i++) mark(dirty[i]);
        if (disp_secs % 60 == 0 || n) {
            char note[24];
            clock_note(note);
            int k = 0;
            while (note[k] && note[k] == dg_note[k]) k++;
            if (note[k] != dg_note[k]) {
                for (k = 0; (dg_note[k] = note[k]) != 0; k++) {}
                digital_draw_note(cache, back, dg_note);
                mark(digital_note_rect());
            }
        }
        return;
    }
    if (scr.mode == MODE_ORRERY) {
        if (disp_secs / 60 != orr_minute || orr_days != orr_drawn_days) {
            orr_full(0);
            draw_overlay();
            mark(orrery_rect());
            mark(orrery_panel_rect(SP_TIME));
        }
        return;
    }
    if (scr.mode == MODE_HEMI) {
        /* The world turns a quarter of a degree a minute: drawn again then. */
        if (disp_secs / 60 != hemi_minute) {
            hemi_full(0);
            draw_overlay();
            mark(hemi_rect());
            mark(hemi_panel_rect(HP_MINUTE));
            return;
        }
        int clock = (int)(disp_secs % 86400);
        if (clock != hemi_shown.clock) {
            hemi_shown.clock = clock;
            hemi_draw_panel(cache, &hemi_shown, SP_SECONDS);
            Rect r = hemi_panel_rect(SP_SECONDS);
            dma_rect(back, cache, r);
            mark(r);
        }
        return;
    }
    if (scr.mode == MODE_SUNDIAL) {
        /* The plate once a minute: the shadow moves a quarter of a degree
         * in that time. The sun's time every second. */
        if (disp_secs / 60 != sun_minute) {
            sundial_full();
            draw_overlay();
            mark((Rect){0, 0, SCR_W, SCR_H});
            return;
        }
        SunSky k;
        SunPanel pn;
        sundial_sky(&PLACES[sd.place], disp_secs, sun_day, sd.sun_civil, &k, &pn);
        if (pn.solar != sun_shown.solar) {
            int level = pn.solar >= 0 && sun_shown.solar >= 0 &&
                        pn.solar / 60 == sun_shown.solar / 60 ? SP_SECONDS : SP_TIME;
            sundial_draw_panel(cache, &pn, level);
            Rect r = sundial_panel_rect(level);
            dma_rect(back, cache, r);
            mark(r);
            sun_shown.solar = pn.solar;
        }
        return;
    }
    if (scr.mode == MODE_CALENDAR) {
        if (cal_cursor && cal_d != cal_shown_d) {
            Rect a = cal_cell(cal_y, cal_m, cal_shown_d), b = cal_cell(cal_y, cal_m, cal_d);
            dma_rect(back, cache, a);
            cal_draw_cursor(back, cal_y, cal_m, cal_d);
            mark(a);
            mark(b);
            cal_shown_d = cal_d;
        }
        return;
    }
    if (scr.mode == MODE_ALARMS || scr.mode == MODE_ALARM_EDIT || scr.mode == MODE_RING ||
        scr.mode == MODE_DAY || scr.mode == MODE_REM_EDIT || scr.mode == MODE_SETTINGS) {
        /* The window: when the selected alarm rings; the date, ringing,
         * and the reminder's. */
        int changed = 0;
        if (scr.mode == MODE_ALARMS || scr.mode == MODE_REM_EDIT) {
            char buf[12];
            int i = list_selected(&list, &alarms);
            buf[0] = 0;
            if (scr.mode == MODE_REM_EDIT) fmt_day(buf, re.w.year, re.w.month, re.w.day, 0);
            else if (i >= 0) alarm_label(buf, &alarms.a[i], now_secs);
            int k = 0;
            while (buf[k] && buf[k] == scr.label[k]) k++;
            if (buf[k] != scr.label[k]) {
                for (k = 0; (scr.label[k] = buf[k]) != 0; k++) {}
                changed = 1;
            }
        } else if (scr.mode == MODE_RING || scr.mode == MODE_SETTINGS) {
            civil_from_secs(now_secs, &t);
            changed = screen_set_label(&scr, &t);
        }
        if (changed) redraw_label();
        update_hands();
        if (panel_dirty) {
            panel_dirty = 0;
            if (scr.mode == MODE_SETTINGS) {
                settings_draw(back, &setui, &sd);
                mark(settings_panel());
                return;
            }
            if (scr.mode == MODE_ALARMS) alarmui_draw_list(back, &alarms, &list, now_secs);
            else if (scr.mode == MODE_ALARM_EDIT) alarmui_draw_edit(back, &ed);
            else if (scr.mode == MODE_DAY) day_draw(back, &dl, &reminders);
            else if (scr.mode == MODE_REM_EDIT) rem_edit_draw(back, &re);
            else if (ring_rem)
                alarmui_draw_ring(back, "RECORDATORIO", reminders.r[ring_idx].label, ring_minute, 0, 0, 0);
            else {
                const Alarm *a = &alarms.a[ring_idx];
                int can = a->snooze && (!a->snooze_limit || ring_snoozes < a->snooze_limit);
                alarmui_draw_ring(back, "ALARMA", a->label, ring_minute, ring_snoozes, a->snooze, can);
            }
            mark(alarmui_panel());
        }
        return;
    }
    /* The date window, into the cache, under the hands. */
    if (screen_set_label(&scr, &t)) redraw_label();
    update_hands();
    int level = -1;
    if (t.day != shown.day || t.month != shown.month || t.year != shown.year) level = PANEL_ALL;
    else if (t.min != shown.min || t.hour != shown.hour) level = PANEL_TIME;
    else if (t.sec != shown.sec) level = PANEL_SECONDS;
    if (level >= 0) {
        screen_draw_panel(back, &scr, &t, level);
        mark(screen_panel_rect(&scr, level));
        shown = t;
    }
}

/* ---- the buttons on the chronographs -------------------------------------- */

static int crown_armed;          /* B down, and nothing else yet */
static unsigned set_dir;         /* the countdown's setting: the direction held */
static int set_held;

/* The countdown, stopped: stepped to the magnets, held to repeat. */
static void set_countdown(unsigned held)
{
    unsigned dir = held & (K_UP | K_DOWN);
    if (!dir || (dir == (K_UP | K_DOWN))) { set_dir = 0; set_held = 0; return; }
    unsigned key = dir | (held & (K_A | K_B));
    if (key != set_dir) { set_dir = key; set_held = 0; }
    else set_held++;
    if (!key_repeat(set_held)) return;
    int hand = (held & K_B) ? HAND_HOUR : (held & K_A) ? HAND_MINUTE : HAND_SECOND;
    countdown_set(&cd, countdown_step(cd.remaining, hand, dir == K_UP ? 1 : -1));
}

static void chrono_buttons(unsigned held, unsigned hit, unsigned released, ms_t now)
{
    int mode = scr.mode;
    if (hit & K_B) crown_armed = 1;
    if (held & (K_UP | K_DOWN | K_A | K_L | K_R)) crown_armed = 0;
    if ((released & K_B) && crown_armed) {
        crown_armed = 0;
        if (mode == MODE_STOPWATCH) laps_dirty |= stopwatch_crown(&sw, now);
        else countdown_crown(&cd);
    }

    if (hit & K_R) {
        if (mode == MODE_STOPWATCH) {
            wind_reset(&wind);
            stopwatch_start_stop(&sw, now);
        } else {
            countdown_start_stop(&cd, now);
            if (cd.chosen != (ms_t)sd.countdown_ms) save_now();
        }
    }
    if (hit & K_L) {
        if (mode == MODE_STOPWATCH) {
            u16 a[HANDS];
            chrono_angles(&scr.dial, disp_ms, a);
            stopwatch_lap_or_reset(&sw, now, disp_ms, a);
            laps_dirty = 1;
            if (!sw.running) wind_reset(&wind);
        } else {
            countdown_reset(&cd);
            alarm_stop();
        }
    }

    if (mode == MODE_STOPWATCH) {
        /* Winding, with the spring, as on the clock; and a full turn
         * forward on a running watch is cheating. */
        long long live = stopwatch_elapsed(&sw, now) * 256 / 1000;
        int n = frames_gone();
        for (int i = 0; i < n; i++)
            wind_step(&wind, held, i ? 0 : (int)(live - live_prev), scr.dial.hours);
        live_prev = live;
        if (wind.grabbed) { wind.grabbed = 0; stopwatch_grab(&sw); }
        if (wind.winding) stopwatch_wound(&sw, now, wind.turns);
    } else if (mode == MODE_COUNTDOWN) {
        if (!cd.running) set_countdown(held);
    } else if (mode == MODE_HOURGLASS) {
        if (hit & (K_UP | K_DOWN)) countdown_turn(&cd, now);
    }
}

/* The screen comes up from black, as on the phone. */
static int fade = 16;

/* ---- the cards, as a grid -----------------------------------------------
 *
 * Android's: the calendar, the clock and the alarms in a row, and under
 * them, the chronographs (the hourglass under the calendar, the stopwatch
 * under the clock, the countdown under the alarms). ← → go along a row,
 * where the card does not want the cross for itself; SELECT goes to the
 * other row, in the same column. The new card slides in from where it
 * is, and a map in the corner says where that is. */

/* Where a card is: its column and row, or 0 if it is not one of the six
 * (an editor, the ringing, the clock being set). */
static int card_at(int mode, int *col, int *row)
{
    switch (mode) {
    case MODE_CALENDAR: *col = 0; *row = 0; return 1;
    case MODE_CLOCK: case MODE_DIGITAL: case MODE_SUNDIAL: case MODE_HEMI: case MODE_ORRERY:
        *col = 1; *row = 0; return 1;
    case MODE_ALARMS: *col = 2; *row = 0; return 1;
    case MODE_HOURGLASS: *col = 0; *row = 1; return 1;
    case MODE_STOPWATCH: *col = 1; *row = 1; return 1;
    case MODE_COUNTDOWN: *col = 2; *row = 1; return 1;
    }
    return 0;
}

#define MAP_X (SCR_W - 15)
#define MAP_Y (SCR_H - 11)

/* Into the frame, every time before it goes to the screen: whatever a card
 * redraws under it, the map is put back over. */
static void put_map(void)
{
    int col, row;
    if (!card_at(scr.mode, &col, &row)) return;
    for (int r = 0; r < 2; r++)
        for (int c = 0; c < 3; c++) {
            Rect q = {MAP_X + c * 4, MAP_Y + r * 4, MAP_X + c * 4 + 3, MAP_Y + r * 4 + 3};
            fill_rect(back, q, c == col && r == row ? TEXT_1 : HEX(0x3A4050));
        }
}

/* The new card, in the frame, slid over the old one on the screen: from
 * the right (dir 1), the left (-1), below (2) or above (-2), slowing as
 * it comes in. A third of a second. */
static void slide(int dir)
{
    static const u8 LEFT_[] = {205, 160, 122, 90, 63, 41, 24, 12, 4, 0};
    put_map();
    for (unsigned k = 0; k < sizeof LEFT_; k++) {
        wait_vblank();
        int w = dir == 1 || dir == -1, full = w ? SCR_W : SCR_H;
        int off = full * LEFT_[k] / 256;
        if (dir == 1)
            for (int y = 0; y < SCR_H; y++) dma_copy16(VRAM + y * SCR_W + off, back + y * SCR_W, SCR_W - off);
        else if (dir == -1)
            for (int y = 0; y < SCR_H; y++) dma_copy16(VRAM + y * SCR_W, back + y * SCR_W + off, SCR_W - off);
        else if (dir == 2)
            dma_copy16(VRAM + off * SCR_W, back, (SCR_H - off) * SCR_W);
        else
            dma_copy16(VRAM, back + off * SCR_W, (SCR_H - off) * SCR_W);
    }
    frames_gone();                       /* the hands, as if no time had passed drawing */
}

/* To the card at col, row, sliding in from dir. */
static void go_card(int col, int row, int dir, int frac, ms_t now)
{
    static const u8 CHRONO[3] = {MODE_HOURGLASS, MODE_STOPWATCH, MODE_COUNTDOWN};
    int mode;
    if (row) mode = CHRONO[col];
    else if (col == 1) mode = face_mode();
    else if (col == 2) mode = MODE_ALARMS;
    else {
        cal_today();
        cal_cursor = 0;
        cal_dir = WAIT_RELEASE;          /* the arrow that came here is not the calendar's */
        mode = MODE_CALENDAR;
    }
    load_screen(mode, frac, now);
    slide(dir);
}

int main(void)
{
    /* The cartridge's wait states as the commercial games set them: SRAM
     * 8 cycles, ROM 3 the first and 1 each next, with the prefetch. Left
     * at the reset's 4 and 2 with no prefetch, everything that runs or is
     * read from the cartridge (Thumb code, the earth's maps) is slower. */
    WAITCNT = 0x4317;
    mask_clear(&to_screen);
    TM2CNT = 0; TM3CNT = 0;
    TM2D = 0; TM3D = 0;
    TM3CNT = 0x84;                       /* cascade on timer 2, enabled */
    TM2CNT = 0x80;                       /* every cycle, enabled */
    DISPCNT = 0x0080;                    /* forced blank while the first screen is drawn */
    BLDCNT = 0x00C4;                     /* BG2 darkened by BLDY */
    BLDY = 16;
    sound_init();
    digital_init();
    load_save();
    stopwatch_init(&sw);
    /* A new countdown starts with five minutes on it, as on the phone, or
     * with the last length chosen. */
    countdown_init(&cd, sd.countdown_ms);

    int r = rtc_init();
    source = r == RTC_OK ? SOURCE_RTC : r == RTC_LOST ? SOURCE_RTC_LOST : SOURCE_SOFT;
    if (source == SOURCE_SOFT) {
        now_secs = build_time();
        soft_last = cycles();
    }
    ms_cyc = cycles();
    ms_t now = clock_ms();
    apply_look();
    int frac = tick();
    /* A save from before the summer time was kept: the clock is taken to be
     * right, in whatever offset its place is in now. */
    if (sd.rtc_zone == ZONE_UNKNOWN && source == SOURCE_RTC) {
        sd.rtc_zone = (short)place_zone_of(&PLACES[sd.place], now_secs);
        save_now();
    }
    recompute_next();
    /* A clock that does not know the time opens on the screen that sets it. */
    if (source == SOURCE_RTC) load_screen(face_mode(), frac, now);
    else {
        setclock_open(&editor, source == SOURCE_SOFT ? now_secs : build_time());
        load_screen(MODE_SET, frac, now);
    }

    unsigned prev = 0, frames = 0;
    int select_alone = 0, alarming = 0;
    ms_t alarm_at = 0;
    for (;;) {
        wait_vblank();
        DISPCNT = 0x0403;                /* mode 3, BG2 on */
        if (fade) BLDY = (unsigned short)--fade;

        put_map();
        u32 t0 = cycles();
        for (int i = 0; i < npending; i++) dma_rect(VRAM, back, pending[i]);
        npending = 0;
        for (int y = to_screen.y0; y < to_screen.y1; y++)
            if (to_screen.lo[y] <= to_screen.hi[y])
                dma_copy16(VRAM + y * SCR_W + to_screen.lo[y], back + y * SCR_W + to_screen.lo[y],
                           to_screen.hi[y] - to_screen.lo[y] + 1);
        mask_clear(&to_screen);
        u32 copied = cycles() - t0;
        if (copied > copy_max) copy_max = copied;

        unsigned held = ~KEYINPUT & 0x3FF, hit = held & ~prev, released = prev & ~held;
        prev = held;
        frac = tick();
        now = clock_ms();

        /* Summer time, once a minute: the clock moved by an hour the minute
         * its place changes, as a phone's would (place.h). Not while it is
         * being set, nor before it knows what time it is. */
        if (now_secs / 60 != zone_minute && scr.mode != MODE_SET && sd.rtc_zone != ZONE_UNKNOWN) {
            zone_minute = now_secs / 60;
            int want, by = place_zone_fix(&PLACES[sd.place], now_secs, sd.rtc_zone, &want);
            if (by) {
                set_time(now_secs + by * 60);
                sd.rtc_zone = (short)want;
                save_now();
                recompute_next();
                frac = tick();
                zone_minute = now_secs / 60;
                int col, row;
                if (card_at(scr.mode, &col, &row)) { load_screen(scr.mode, frac, now); continue; }
            }
        }

        /* The countdown ran out: beep, wherever we are, and show it. Any
         * button stops it, and does nothing else. */
        if (countdown_done(&cd, now) && !alarming) {
            alarming = 1;
            alarm_at = now;
            alarm_start(now, 60000);
            if (scr.mode != MODE_COUNTDOWN && scr.mode != MODE_HOURGLASS && scr.mode != MODE_SET) {
                load_screen(MODE_COUNTDOWN, frac, now);
                continue;
            }
        }
        if (alarming) {
            int sounding = alarm_update(now);
            /* And it flashes with the beeps: the whole screen lightened by
             * the blending unit, half of each quarter second. Nothing redrawn. */
            if (!fade) {
                BLDCNT = 0x0084;                 /* BG2 lightened by BLDY */
                BLDY = (unsigned short)((now - alarm_at) % 1000 < 500 && (now - alarm_at) % 250 < 125 ? 7 : 0);
            }
            if (hit || !sounding) {
                alarm_stop();
                BLDY = 0;
                alarming = 0;
                countdown_start_stop(&cd, now);       /* stopped, at nothing */
                hit = 0;
                prev = held;
            }
        }

        /* An alarm due, or one put off: it rings, wherever we are. Checked
         * when the second changes. An alarm more than a minute late (the
         * time was set past it) does not ring: the next one is found. */
        static u32 last_sec;
        if (now_secs != last_sec) {
            last_sec = now_secs;
            int idx = -1, minute = 0, snz = 0, rem = 0;
            if (scr.mode != MODE_RING) {
                if (snooze_at != NEVER && now_secs >= snooze_at) {
                    if (now_secs - snooze_at < 60 && alarms.a[snooze_idx].used) {
                        idx = snooze_idx;
                        minute = ring_minute;
                        snz = snooze_count;
                    }
                    snooze_at = NEVER;
                } else if (next_idx >= 0 && now_secs >= next_at) {
                    if (now_secs - next_at < 60) {
                        idx = next_idx;
                        minute = (int)(next_at % 86400u / 60);
                        alarm_rang(&alarms.a[idx], now_secs);
                        save_now();
                    }
                    recompute_next();
                } else if (rem_idx >= 0 && now_secs >= rem_at) {
                    /* A reminder: as late as an alarm's ringing out, so
                     * one at the same minute as an alarm still rings. */
                    if (now_secs - rem_at < 60 + RING_MS / 1000) {
                        idx = rem_idx;
                        rem = 1;
                        minute = reminders.r[idx].minute;
                    }
                    recompute_next();
                }
            }
            if (idx >= 0) {
                ring_prev = scr.mode;
                ring_rem = rem;
                ring_idx = idx;
                ring_minute = minute;
                ring_snoozes = snz;
                ring_started = now;
                shoulder_wait = 0;
                alarm_start(now, RING_MS);
                load_screen(MODE_RING, frac, now);
                continue;
            }
            /* The clock's marks, when what rings in the next twelve hours
             * changes (an alarm comes into them). Not while winding. */
            if (scr.mode == MODE_CLOCK && now_secs % 60 == 0 && !wind_busy(&wind)) {
                u32 key;
                clock_marks(0, &key, 0);
                if (key != marks_key) { load_screen(face_mode(), frac, now); continue; }
            }
        }

        if (scr.mode == MODE_RING) {
            /* Ringing: L or R puts it off, L and R together stop it. A
             * shoulder alone waits nine frames (150 ms) for the other, or
             * someone half asleep pressing both a moment apart would put it
             * off instead of stopping it. */
            int sounding = alarm_update(now);
            if (!fade) {
                BLDCNT = 0x0084;
                BLDY = (unsigned short)((now - ring_started) % 1000 < 500 && (now - ring_started) % 250 < 125 ? 7 : 0);
            }
            const Alarm *a = &alarms.a[ring_rem ? 0 : ring_idx];
            int can = !ring_rem && a->snooze && (!a->snooze_limit || ring_snoozes < a->snooze_limit);
            int act = 0;                     /* 1 put off, 2 stopped */
            if ((held & (K_L | K_R)) == (K_L | K_R)) act = 2;
            else if (!can && (hit & (K_L | K_R))) act = 2;   /* nothing to put off */
            else if (hit & (K_L | K_R)) shoulder_wait = 9;
            else if (shoulder_wait && --shoulder_wait == 0 && can) act = 1;
            if (!sounding) act = 2;          /* rang itself out */
            if (act) {
                alarm_stop();
                BLDY = 0;
                if (act == 1) {
                    snooze_at = now_secs + (u32)a->snooze * 60;
                    snooze_idx = ring_idx;
                    snooze_count = ring_snoozes + 1;
                } else if (!ring_rem && snooze_idx == ring_idx) snooze_at = NEVER;
                load_screen(ring_prev, frac, now);
                continue;
            }
            hit = released = 0;
        }

        /* SELECT alone, on its release: START pressed with it makes it the
         * measurements instead. */
        if (hit & K_SELECT) select_alone = 1;
        if ((held & K_SELECT) && (hit & K_START)) {
            select_alone = 0;
            overlay = !overlay;
            draw_overlay();
            hit &= ~K_START;
        }
        if ((released & K_SELECT) && select_alone &&
            (scr.mode == MODE_CLOCK || scr.mode == MODE_DIGITAL || scr.mode == MODE_SUNDIAL ||
             scr.mode == MODE_HEMI || scr.mode == MODE_ORRERY ||
             scr.mode == MODE_ALARMS ||
             scr.mode == MODE_CALENDAR ||
             IS_CHRONO(scr.mode))) {
            select_alone = 0;
            int col, row;
            card_at(scr.mode, &col, &row);
            go_card(col, !row, row ? -2 : 2, frac, now);
            continue;
        }
        if (held & K_SELECT) hit &= ~K_START;

        if (scr.mode == MODE_RING) {
            /* nothing else while it rings */
        } else if (scr.mode == MODE_CLOCK || scr.mode == MODE_DIGITAL || scr.mode == MODE_SUNDIAL ||
                   scr.mode == MODE_HEMI || scr.mode == MODE_ORRERY) {
            /* L and R the face: the hands, digits, the sundial. */
            if (hit & (K_L | K_R)) {
                sd.face = (u8)((sd.face + ((hit & K_R) ? 1 : FACES - 1)) % FACES);
                save_now();
                load_screen(face_mode(), frac, now);
                continue;
            }
            if (scr.mode == MODE_DIGITAL) {
                /* Up and down its mechanism; a new day, its date. */
                if (hit & (K_UP | K_DOWN)) {
                    sd.digital_style = (u8)((sd.digital_style + ((hit & K_UP) ? DSTYLES - 1 : 1)) % DSTYLES);
                    save_now();
                    load_screen(MODE_DIGITAL, frac, now);
                    continue;
                }
                DateTime t;
                civil_from_secs(now_secs, &t);
                int still = 1;
                for (int i = 0; i < DCELLS; i++) if (dg.t0[i] >= 0) still = 0;
                if (t.day != dg_day && still) {
                    load_screen(MODE_DIGITAL, frac, now);
                    continue;
                }
            }
            if (scr.mode == MODE_SUNDIAL) {
                /* Up and down the place; A the official hour's shadow. */
                if (hit & (K_UP | K_DOWN)) {
                    sd.place = (u8)((sd.place + ((hit & K_UP) ? PLACE_COUNT - 1 : 1)) % PLACE_COUNT);
                    /* The clock is taken to show the new place's time. */
                    sd.rtc_zone = (short)place_zone_of(&PLACES[sd.place], now_secs);
                    save_now();
                    load_screen(MODE_SUNDIAL, frac, now);
                    continue;
                }
                if (hit & K_A) {
                    sd.sun_civil = !sd.sun_civil;
                    save_now();
                    load_screen(MODE_SUNDIAL, frac, now);
                    continue;
                }
            }
            if (scr.mode == MODE_HEMI) {
                /* Up and down the place, the sundial's; A the view. */
                if (hit & (K_UP | K_DOWN)) {
                    sd.place = (u8)((sd.place + ((hit & K_UP) ? PLACE_COUNT - 1 : 1)) % PLACE_COUNT);
                    /* The clock is taken to show the new place's time. */
                    sd.rtc_zone = (short)place_zone_of(&PLACES[sd.place], now_secs);
                    save_now();
                    load_screen(MODE_HEMI, frac, now);
                    continue;
                }
                if (hit & K_A) {
                    sd.hemi_view = (u8)((sd.hemi_view + 1) % HEMI_VIEWS);
                    save_now();
                    load_screen(MODE_HEMI, frac, now);
                    continue;
                }
            }
            if (scr.mode == MODE_ORRERY) {
                /* Up and down wind the years: a day a press, and held,
                 * a day a pass doubling every eight passes (a pass is
                 * some three frames), to some twenty years a pass: a
                 * month in three seconds, a century in six. A today,
                 * wound back the same way: from a day a pass, doubling
                 * every three, and slowing to a quarter of what is left,
                 * so that it gathers speed and comes in to land. */
                unsigned dir = held & (K_UP | K_DOWN);
                if (dir == K_UP || dir == K_DOWN) {
                    orr_home = 0;
                    long step = 0;
                    if (orr_held == 0) step = 1;
                    else if (orr_held >= 10) {
                        int k = (orr_held - 10) / 8;
                        step = 1L << (k > 13 ? 13 : k);
                    }
                    orr_held++;
                    orr_days += dir == K_UP ? step : -step;
                    long today = (long)(disp_secs / 86400);
                    if (today + orr_days > ORR_LAST) orr_days = ORR_LAST - today;
                    if (today + orr_days < ORR_FIRST) orr_days = ORR_FIRST - today;
                } else {
                    orr_held = 0;
                }
                if ((hit & K_A) && orr_days) orr_home = 1;
                if (orr_home && !dir) {
                    long left = orr_days < 0 ? -orr_days : orr_days;
                    long speed = 1L << (orr_home / 3 > 13 ? 13 : orr_home / 3);
                    long landing = (left + 3) / 4;
                    long step = speed < landing ? speed : landing;
                    orr_days += orr_days > 0 ? -step : step;
                    orr_home++;
                    if (!orr_days) orr_home = 0;
                }
            }
            /* The calendar to the left, the alarms to the right. */
            if (hit & (K_LEFT | K_RIGHT)) {
                go_card((hit & K_RIGHT) ? 2 : 0, 0, (hit & K_RIGHT) ? 1 : -1, frac, now);
                continue;
            }
            if (hit & K_START) {
                /* The settings: behind a door, under the clock. */
                settings_open(&setui);
                load_screen(MODE_SETTINGS, frac, now);
                slide(2);
                continue;
            }
            if (scr.mode == MODE_DIGITAL || scr.mode == MODE_SUNDIAL || scr.mode == MODE_HEMI ||
                scr.mode == MODE_ORRERY) goto drawn;
            /* Once for every frame that went by: when drawing takes longer
             * than a frame (the hour hand wound fast), the hands still
             * turn, and the spring still swings, at their own speed. */
            long long live = live_q8(frac);
            int n = frames_gone();
            for (int i = 0; i < n; i++)
                wind_step(&wind, held, i ? 0 : (int)(live - live_prev), scr.dial.hours);
            live_prev = live;
        } else if (scr.mode == MODE_SET) {
            int res = setclock_step(&editor, held, hit);
            if (res == SC_SAVE) {
                set_time(editor.secs);
                sd.rtc_zone = (short)place_zone_of(&PLACES[sd.place], editor.secs);
                snooze_at = NEVER;
                recompute_next();
                save_now();
            }
            if (res != SC_EDITING) {
                frac = tick();
                load_screen(set_from_settings ? MODE_SETTINGS : face_mode(), frac, now);
                set_from_settings = 0;
                continue;
            }
        } else if (scr.mode == MODE_SETTINGS) {
            int res = settings_step(&setui, held, hit, &sd);
            if (res == SET_BACK) {
                load_screen(face_mode(), frac, now);
                slide(-2);
                continue;
            }
            if (res == SET_CLOCK) {
                set_from_settings = 1;
                setclock_open(&editor, now_secs);
                load_screen(MODE_SET, frac, now);
                continue;
            }
            if (res == SET_PLACE) {
                /* The clock is taken to show the new place's time. */
                sd.rtc_zone = (short)place_zone_of(&PLACES[sd.place], now_secs);
                save_now();
            }
            if (res == SET_LOOK) {
                save_now();
                apply_look();
                load_screen(MODE_SETTINGS, frac, now);
                continue;
            }
            if (res != SET_NONE) panel_dirty = 1;
        } else if (scr.mode == MODE_ALARMS) {
            if (hit & K_LEFT) {
                go_card(1, 0, -1, frac, now);
                continue;
            }
            int slot = -1;
            int res = list_step(&list, &alarms, held, hit, now_secs, &slot);
            if (res == LIST_CHANGED) { save_now(); recompute_next(); }
            if (res == LIST_EDIT) {
                edit_open(&ed, &alarms, slot, 0, 0);
                load_screen(MODE_ALARM_EDIT, frac, now);
                continue;
            }
            if (res == LIST_NEW) {
                /* A new one, at the next whole hour. */
                new_slot = slot;
                edit_open(&ed, &alarms, -1, alarms_next_id(&alarms),
                          (int)((now_secs % 86400u / 3600 + 1) % 24) * 60);
                load_screen(MODE_ALARM_EDIT, frac, now);
                continue;
            }
            if (res != LIST_NONE || hit) panel_dirty = 1;
        } else if (scr.mode == MODE_CALENDAR) {
            /* Two ways of holding it. Over the months, as it opens: ↑ ↓ a
             * month, → back to the clock (B too), A down onto the days.
             * On the days: the cross a day or a week, A opens the day, B
             * back up to the months. L R a month and START today, both. */
            if (hit & K_B) {
                if (cal_cursor) { cal_cursor = 0; load_screen(MODE_CALENDAR, frac, now); }
                else go_card(1, 0, 1, frac, now);
                continue;
            }
            if (hit & K_A) {
                if (cal_cursor) {
                    day_open(&dl, cal_y, cal_m, cal_d);
                    load_screen(MODE_DAY, frac, now);
                } else {
                    cal_cursor = 1;
                    cal_dir = WAIT_RELEASE;
                    load_screen(MODE_CALENDAR, frac, now);
                }
                continue;
            }
            if (!cal_cursor && (hit & K_RIGHT)) {
                go_card(1, 0, 1, frac, now);
                continue;
            }
            int y = cal_y, m = cal_m, d = cal_d;
            unsigned dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
            if (!cal_cursor) dir &= K_UP | K_DOWN;
            if (cal_dir == WAIT_RELEASE) { if (!dir) cal_dir = 0; dir = 0; }
            else if (dir != cal_dir) { cal_dir = dir; cal_held = 0; }
            else if (dir) cal_held++;
            if (dir && key_repeat(cal_held)) {
                if (cal_cursor) {
                    int step = dir == K_LEFT ? -1 : dir == K_RIGHT ? 1 : dir == K_UP ? -7 : dir == K_DOWN ? 7 : 0;
                    civil_from_days(civil_days(y, m, d) + step, &y, &m, &d);
                } else {
                    m += dir == K_DOWN ? 1 : -1;
                    if (m < 1) { m = 12; y--; }
                    if (m > 12) { m = 1; y++; }
                    DateTime t;
                    civil_from_secs(now_secs, &t);
                    /* Over the months the day is today's in this one, or the 1st. */
                    d = t.year == y && t.month == m ? t.day : 1;
                }
            }
            if (hit & (K_L | K_R)) {
                m += (hit & K_R) ? 1 : -1;
                if (m < 1) { m = 12; y--; }
                if (m > 12) { m = 1; y++; }
                if (d > civil_days_in_month(y, m)) d = civil_days_in_month(y, m);
            }
            if (hit & K_START) {
                DateTime t;
                civil_from_secs(now_secs, &t);
                y = t.year; m = t.month; d = t.day;
            }
            if (y >= CIVIL_MIN_YEAR && y <= CIVIL_MAX_YEAR) {
                int other = y != cal_y || m != cal_m;
                cal_y = y; cal_m = m; cal_d = d;
                if (other) { load_screen(MODE_CALENDAR, frac, now); continue; }
            }
        } else if (scr.mode == MODE_DAY) {
            int slot = -1;
            int res = day_step(&dl, &reminders, held, hit, &slot);
            if (res == DAY_BACK) {
                cal_y = dl.y; cal_m = dl.m; cal_d = dl.d;
                load_screen(MODE_CALENDAR, frac, now);
                continue;
            }
            if (res == DAY_EDIT || res == DAY_NEW) {
                rem_new_slot = slot;
                /* A new one at the next whole hour. */
                rem_edit_open(&re, &reminders, res == DAY_EDIT ? slot : -1, rems_next_id(&reminders),
                              dl.y, dl.m, dl.d, (int)((now_secs % 86400u / 3600 + 1) % 24) * 60);
                load_screen(MODE_REM_EDIT, frac, now);
                continue;
            }
            if (res != DAY_NONE || hit) panel_dirty = 1;
        } else if (scr.mode == MODE_REM_EDIT) {
            int res = rem_edit_step(&re, held, hit, released);
            if (res != AE_EDITING) {
                int at = re.slot >= 0 ? re.slot : rem_new_slot;
                if (res == AE_SAVE) {
                    Reminder w = re.w;
                    w.used = 1;
                    reminders.r[at] = w;
                    /* Back to its day, on it. */
                    day_open(&dl, w.year, w.month, w.day);
                    int idx[DAY_MAX], n = rems_on_day(&reminders, w.year, w.month, w.day, idx, DAY_MAX);
                    for (int k = 0; k < n; k++) if (idx[k] == at) dl.sel = k;
                    if (dl.sel >= 5) dl.top = dl.sel - 4;
                } else if (res == AE_DELETE) reminders.r[at].used = 0;
                if (res != AE_CANCEL) { save_now(); recompute_next(); }
                load_screen(MODE_DAY, frac, now);
                continue;
            }
            if (hit || released || (held & (K_UP | K_DOWN | K_LEFT | K_RIGHT))) panel_dirty = 1;
        } else if (scr.mode == MODE_ALARM_EDIT) {
            int res = edit_step(&ed, held, hit, released);
            if (res != AE_EDITING) {
                int at = ed.slot >= 0 ? ed.slot : new_slot;
                if (res == AE_SAVE) {
                    /* Kept, and on: whoever edits an alarm means it to ring. */
                    Alarm w = ed.w;
                    w.used = 1;
                    alarm_switch(&w, 1, now_secs);
                    alarms.a[at] = w;
                    if (snooze_idx == at) snooze_at = NEVER;
                    int order[MAX_ALARMS], n = alarms_sorted(&alarms, order);
                    for (int k = 0; k < n; k++) if (order[k] == at) list.sel = k;
                } else if (res == AE_DELETE) {
                    alarms.a[at].used = 0;
                    if (snooze_idx == at) snooze_at = NEVER;
                }
                if (res != AE_CANCEL) { save_now(); recompute_next(); }
                load_screen(MODE_ALARMS, frac, now);
                continue;
            }
            if (hit || released || (held & (K_UP | K_DOWN | K_LEFT | K_RIGHT))) panel_dirty = 1;
        } else {
            if (hit & (K_LEFT | K_RIGHT)) {
                int col, row;
                card_at(scr.mode, &col, &row);
                int to = col + ((hit & K_RIGHT) ? 1 : -1);
                if (to >= 0 && to <= 2) {
                    go_card(to, 1, (hit & K_RIGHT) ? 1 : -1, frac, now);
                    continue;
                }
            }
            chrono_buttons(held, hit, released, now);
        }

    drawn:
        compute_display(frac, now);
        t0 = cycles();
        update(now);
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
