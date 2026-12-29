/* watches.c — what is behind SELECT on every face: the stopwatch and the
 * countdown, side by side; or, on the sundial, the hourglass (app.h). They go
 * on whatever card is on the screen. By a face with hands they are dials with
 * theirs; by the others, charts (src/charts.h).
 *
 * Buttons:
 *   A          start / stop
 *   B          the stopwatch: a lap; stopped, back to nothing; and from
 *              nothing, as the crown did on the phone, its last race again,
 *              and the stamp of the cheater gone. The other two: back to
 *              their length (countdown_again, src/chrono.h)
 *   up / down  the stopwatch: winding, as on the clock. The countdown,
 *              stopped: its length, to the magnets, by minutes, hours or
 *              seconds, which START chooses. The glass, stopped: another of
 *              its lengths; and running, turned over, as with left and right
 *   left / right   from the stopwatch to the countdown, and back
 *   R, L       the pushers of a real one, start and stop and the other:
 *              as A and B */
#include "app.h"
#include "frame.h"
#include "sound.h"
#include "sprites.h"
#include "../src/charts.h"
#include "../src/sand.h"
#include "../src/setclock.h"
#include "../src/text.h"

static const Rect ALL = {0, 0, SCR_W, SCR_H};

static Stopwatch sw EWRAM_BSS;
static Countdown cd;
static Sand sand EWRAM_BSS;           /* a bit a grain: slow memory will do */

static char reading[READING_LEN];    /* what is on the screen */
static int stamp_shown, laps_stale;
static ms_t under_shown;             /* the countdown's second line: hundredths, or below 0, what it is set by */
static Chart chart EWRAM_BSS;
static int unit = HAND_MINUTE;       /* and that is, by this hand */
static int lengths_shown;            /* the glass's, and whether they were */

/* ---- with the console off ------------------------------------------------------------- */

static ms_t ran_out;                 /* when the countdown did, by utc(), if it is what it shows */
static ms_t sw_from, cd_to;          /* where they were put at the start, until it is known exactly */
static ms_t ahead;                   /* and how far utc() was from in.now then */
static int exact;                    /* it is known */
static int missed;                   /* the countdown ran out with nobody to hear it, and has not been seen */
static int sounding;                 /* the countdown has run out, and beeps */
static int over;                     /* and the dark was there when it did */
#define ALARM_MS 60000               /* how long it rings */

/* This instant, by a clock that does not stop with the console. */
static ms_t utc(void)
{
    return (ms_t)utc_now() * 1000 + (in.frac * 1000 >> 16);
}

void watches_init(void)
{
    stopwatch_init(&sw);
    /* A new countdown starts with five minutes on it, as on the phone, or
     * with the last length chosen. */
    countdown_init(&cd, sd.countdown_ms);
    ms_t ago = watches_back(&sd.watches, &sw, &cd, in.now, utc(), source == SOURCE_RTC, ALARM_MS);
    if (ago) {
        ran_out = utc() - ago;
        missed = 1;
        save_now();
    }
    sw_from = sw.started_at;
    cd_to = cd.ends_at;
    ahead = utc() - in.now;
    exact = 0;
}

/* The cartridge says the second and not how far into it: the watches are up
 * to one slow until it is seen to change. */
static void watches_exact(void)
{
    if (exact || !clock_exact()) return;
    exact = 1;
    ms_t by = utc() - in.now - ahead;
    if (by < 0 || by >= 1000) return;            /* the time was set meanwhile */
    if (sw.running && sw.started_at == sw_from) sw.started_at -= by;
    if (cd.running && cd.ends_at == cd_to) cd.ends_at -= by;
}

void watches_save(void)
{
    sd.countdown_ms = (u32)cd.chosen;
    watches_keep(&sd.watches, &sw, &cd, in.now, utc());
}

static int card_of(int mode)
{
    return mode == MODE_STOPWATCH ? 1 : mode == MODE_COUNTDOWN ? 2 : mode == MODE_HOURGLASS ? 3 : 0;
}

int watch_charted(void) { return face_mode() != MODE_CLOCK && face_mode() != MODE_SUNDIAL; }

/* The countdown is a glass by the sundial. */
static int countdown_mode(void) { return face_mode() == MODE_SUNDIAL ? MODE_HOURGLASS : MODE_COUNTDOWN; }

/* The one that runs, if it is alone; or the last there was. */
static u8 last = MODE_STOPWATCH;
int watch_mode(void)
{
    if (countdown_mode() == MODE_HOURGLASS) return MODE_HOURGLASS;
    return sw.running == cd.running ? last : cd.running ? MODE_COUNTDOWN : MODE_STOPWATCH;
}

void watches_card(int mode)
{
    if (mode == MODE_STOPWATCH || mode == MODE_COUNTDOWN) last = (u8)mode;
    else for (int h = 0; h < 3; h++) chart.is.at[h] = 0;
    if (card_of(mode) >= 2) missed = 0;
    if (card_of(mode) == sd.on_watch) return;
    sd.on_watch = (u8)card_of(mode);
    if (sw.running || cd.running) save_now();
}

u32 watches_due(void)
{
    return cd.running ? now_secs + (u32)((countdown_remaining(&cd, in.now) + 999) / 1000) : NEVER;
}

int watches_sounding(void) { return sounding; }
int watches_ending(void) { return cd.running && countdown_remaining(&cd, in.now) < 1200; }
int watches_missed(void) { return missed ? countdown_mode() : 0; }

int watches_left(void)
{
    if (missed) return watches_missed();
    if (sd.on_watch == 1) return sw.running ? MODE_STOPWATCH : 0;
    return !sd.on_watch || !cd.running ? 0 : countdown_mode();
}

int watch_running(void) { return scr.mode == MODE_STOPWATCH ? sw.running : cd.running; }
int watch_at_zero(void) { return scr.mode == MODE_STOPWATCH && !sw.running && !stopwatch_elapsed(&sw, in.now); }

int watch_new(void)
{
    return watch_at_zero() && !sw.last_run && !sw.nlaps && !stopwatch_stamp(&sw, in.now);
}

/* The reading as the real thing has it, unwound; and as it is shown. */
static ms_t truth(void)
{
    return scr.mode == MODE_STOPWATCH ? stopwatch_elapsed(&sw, in.now) : countdown_remaining(&cd, in.now);
}

static ms_t shown(void) { return truth() + (ms_t)(wind.x * 1000 / 256); }

static void put_reading(void)
{
    char now[READING_LEN];
    int glass = scr.mode == MODE_HOURGLASS;
    if (glass) fmt_glass(now, truth());
    else fmt_duration(now, shown());
    mark(screen_draw_reading(back, reading, now, glass));
}

/* ---- the stopwatch and the countdown: a dial -------------------------------------- */

/* The laps' ghosts and the CHEATER stamp, on the bare dial. Some hundred
 * and forty thousand cycles a ghost: seven frames, once, when a lap is
 * taken; the hands stop for them and catch up. */
static void put_ghosts(void)
{
    stamp_shown = stopwatch_stamp(&sw, in.now);
    if (scr.mode == MODE_STOPWATCH) screen_draw_ghosts(cache, &scr, &sw, in.now);
}

static int beside_what(void) { return scr.mode == MODE_HOURGLASS ? BY_GLASS : watch_charted() ? BY_RINGS : BY_DIAL; }

/* Under the reading: how long it has run, which a chart has among its rings;
 * or what it is set by. */
enum { NOTHING_UNDER = -100, EMPTY_UNDER };
static void put_under(void)
{
    int by = beside_what();
    ms_t run = !cd.running ? -1 - unit : by == BY_RINGS ? EMPTY_UNDER : (cd.total - countdown_remaining(&cd, in.now)) / 10;
    if (run == under_shown) return;
    under_shown = run;
    if (run < 0) screen_draw_unit(back, run == EMPTY_UNDER ? -1 : unit, by);
    else {
        char buf[READING_LEN];
        fmt_duration(buf, run * 10);
        screen_draw_under(back, buf);
    }
    mark(screen_under_rect(by));
}

/* When it ran out, until it is used again. */
static ms_t ended_shown;

static void put_ended(void)
{
    if (ran_out == ended_shown) return;
    ended_shown = ran_out;
    under_shown = NOTHING_UNDER;
    char day[16], at[16], *p = day;
    int by = beside_what(), zone = sd.rtc_zone == ZONE_UNKNOWN ? 0 : sd.rtc_zone;
    if (ran_out) {
        u32 local = (u32)(ran_out / 1000 + zone * 60), days = now_secs / 86400 - local / 86400;
        DateTime t;
        civil_from_secs(local, &t);
        if (days == 1) p = w_str(p, T("ayer", "yesterday"));
        else if (days) { p = w_str(p, T("el ", "on ")); p = w_num(p, t.day); *p++ = ' '; p = w_str(p, MONTH_3[lang][t.month - 1]); }
        *w_hour(w_str(at, T("a las ", "at ")), t.hour * 60 + t.min) = 0;
    }
    *p = 0;
    screen_draw_ended(back, by, day, ran_out ? at : 0);
    mark(screen_ended_rect(by));
}

/* Under the countdown's reading there is one of the two. */
static void put_rows(void)
{
    put_ended();
    if (!ran_out) put_under();
}

static int pusher_lit;

static void put_pusher(void)
{
    pusher_lit = watch_running();
    dial_draw_pusher(cache, &scr.dial, pusher_lit);
}

static void watch_settle(void)
{
    u16 at[HANDS];
    stage_copy(cache, plain, ALL);
    put_ghosts();
    put_pusher();
    stage_copy(back, cache, ALL);
    chrono_angles(&scr.dial, shown(), at);
    hands_draw(at);
    reading[0] = 0;
    put_reading();
    laps_stale = 0;
    if (scr.mode == MODE_STOPWATCH) screen_draw_laps(back, &scr, &sw);
    else { under_shown = NOTHING_UNDER; ended_shown = 0; put_rows(); }
}

/* ---- the two of them as charts ------------------------------------------------------
 * Their rings go from what they showed, which from any other card is
 * nothing, to what they have to: with the card there, for it to be seen. */
static struct { int on; ms_t t0; u16 from[3]; } sweep;
#define SWEEP_MS 600

static void chart_as(ChartLook *l)
{
    int watch = scr.mode == MODE_STOPWATCH, run = watch_running();
    u16 at[HANDS];
    *l = (ChartLook){.ms = shown(), .ran = -1, .bead = -1, .start = run ? ICON_PAUSE : ICON_PLAY};
    if (watch) {
        l->laps = sw.laps;
        l->nlaps = sw.nlaps;
        l->stamp = stopwatch_stamp(&sw, in.now);
        l->back = run ? ICON_FLAG : l->ms ? ICON_RESET : watch_new() ? 0 : ICON_RESTORE;
    } else {
        l->total = cd.total;
        if (run) l->ran = cd.total - l->ms;
        else if (!ran_out) l->bead = unit;
        l->back = run || l->ms ? ICON_RESET : ICON_RESTORE;
    }
    chrono_angles(&scr.dial, l->ms, at);
    int f = 16384, ms = starting() ? SETTING_MS : SWEEP_MS;
    if (sweep.on) {
        if (!sweep.t0 || starting()) sweep.t0 = in.now;
        if (in.now - sweep.t0 >= ms) sweep.on = 0;
        else f = (16384 - icos((u16)((int)(in.now - sweep.t0) * 32768 / ms))) / 2;
    }
    for (int h = 0; h < 3; h++) l->at[h] = (u16)(sweep.on ? sweep.from[h] + ((at[h] - sweep.from[h]) * f >> 14) : at[h]);
}

static void chart_rows(void)
{
    if (scr.mode != MODE_STOPWATCH) { put_rows(); return; }
    if (!laps_stale) return;
    laps_stale = 0;
    chart_draw_laps(back, sw.laps, sw.nlaps, scr.dial.theme);
    mark(chart_laps_rect());
    chart.is.nlaps = -1;             /* there may be as many as there were */
}

static void chart_new(void)
{
    ChartLook l;
    for (int h = 0; h < 3; h++) sweep.from[h] = chart.is.at[h];
    sweep.on = 1;
    sweep.t0 = 0;
    chart_as(&l);
    sweep.t0 = 0;
    chart_draw(back, &chart, &l, scr.dial.theme);
    laps_stale = 1;
    under_shown = NOTHING_UNDER;
    ended_shown = 0;
    chart_rows();
}

static void chart_update(void)
{
    ChartLook l;
    chart_rows();
    chart_as(&l);
    chart_move(back, &chart, &l, scr.dial.theme, &to_screen);
    if (!watch_running() && !wind_busy(&wind) && !sweep.on) in.rest = AT_REST;
}

static void watch_draw(void)
{
    if (watch_charted()) { chart_new(); return; }
    screen_prerender(plain, &scr);
    watch_settle();
}

static void watch_update(void)
{
    if (watch_charted()) { chart_update(); return; }
    u16 at[HANDS];
    chrono_angles(&scr.dial, shown(), at);
    if (gliding()) { hands_move(at); return; }
    if (scr.mode == MODE_STOPWATCH) {
        if (laps_stale || stopwatch_stamp(&sw, in.now) != stamp_shown) {
            stage_copy(cache, plain, ALL);
            put_ghosts();
            put_pusher();
            stage_copy(back, cache, ALL);
            hands_draw(at);
            reading[0] = 0;
            screen_draw_laps(back, &scr, &sw);
            laps_stale = 0;
            mark_all();
        }
    } else put_rows();
    if (watch_running() != pusher_lit) {
        put_pusher();
        hands_over(dial_pusher_rect(&scr.dial));
    }
    hands_move(at);
    put_reading();
    if (!watch_running() && !wind_busy(&wind)) in.rest = AT_REST;
}

/* ---- the hourglass ------------------------------------------------------------------- */

static ms_t turned_at;               /* when it began to be turned over */
static int turning;                  /* and which way: 1 clockwise, -1 */
static int turned_shown;
#define TURN_MS 450

static void put_lengths(int show)
{
    lengths_shown = show ? (int)(cd.total / 1000) : -1;
    screen_draw_lengths(back, cd.total, show);
    mark(screen_lengths_rect());
}

static void glass_put(void)
{
    stage_copy(back, cache, ALL);
    sand_undrawn(&sand);
    sand_draw(back, cache, &sand, &to_screen);
    reading[0] = 0;
    put_reading();
    put_lengths(!cd.running);
    ended_shown = 0;
    put_ended();
}

static void glass_draw(void)
{
    turning = 0;
    screen_prerender(cache, &scr);
    sand_fill(&sand, cd.total, truth());
    glass_put();
}

/* The whole picture goes round, with the glass in the middle of it, the
 * rest of the card put away meanwhile. */
static void glass_turn(int way)
{
    turning = way;
    turned_at = in.now;
    turned_shown = 0;
    stage_copy(back, cache, ALL);
    sand_undrawn(&sand);
    sand_draw(back, cache, &sand, &to_screen);
    mark_all();
}

/* How far round it is at the next picture, for main.c. */
int glass_angle(u16 *angle)
{
    if (!turning) return 0;
    ms_t t = in.now - turned_at;
    int way = t >= TURN_MS ? 16384 : (16384 - icos((u16)(t * 32768 / TURN_MS))) / 2;
    *angle = (u16)(turning * way * 2);
    return 1;
}

static void glass_update(void)
{
    if (turning) {
        if (in.now - turned_at < TURN_MS) return;
        /* The other way up: the same grains, and time to fall again. */
        turning = 0;
        click(1);
        sand_turn(&sand);
        glass_put();
        mark_all();
        return;
    }
    if (sand_fall(&sand, truth(), in.frames)) sand_draw(back, cache, &sand, &to_screen);
    else if (!cd.running) in.rest = AT_REST;
    put_reading();
    int show = !cd.running;
    if ((show ? (int)(cd.total / 1000) : -1) != lengths_shown) put_lengths(show);
    put_ended();
}

/* ---- the buttons ------------------------------------------------------------------------ */

static unsigned set_dir;             /* the countdown's setting: the direction held */
static int set_held;

/* The countdown, stopped: stepped to the magnets, held to repeat. */
static void set_countdown(void)
{
    if (in.hit & K_START) {
        unit = unit == HAND_MINUTE ? HAND_HOUR : unit == HAND_HOUR ? HAND_SECOND : HAND_MINUTE;
        ran_out = 0;
        click(1);
    }
    unsigned dir = in.held & (K_UP | K_DOWN);
    if (!dir || dir == (K_UP | K_DOWN)) { set_dir = 0; set_held = 0; return; }
    if (dir != set_dir) { set_dir = dir; set_held = 0; }
    else set_held++;
    if (!key_repeat(set_held)) return;
    ran_out = 0;
    click(1);
    countdown_set(&cd, countdown_step(cd.remaining, unit, dir == K_UP ? 1 : -1));
}

static void start_stop(void)
{
    if (scr.mode == MODE_STOPWATCH) {
        wind_reset(&wind);
        stopwatch_start_stop(&sw, in.now);
    } else {
        countdown_start_stop(&cd, in.now);
        if (cd.running) ran_out = 0;
    }
    click(watch_running() ? 1 : 2);
}

static void lap_or_back(void)
{
    if (scr.mode != MODE_STOPWATCH) {
        click(countdown_again(&cd, scr.mode == MODE_HOURGLASS) ? 3 : 1);
        ran_out = 0;
        if (scr.mode == MODE_HOURGLASS) go(MODE_HOURGLASS, CUT);
        return;
    }
    if (watch_at_zero() && !wind_busy(&wind)) {
        if (stopwatch_crown(&sw, in.now)) { cuckoo(); laps_stale = 1; }
        else click(1);
        return;
    }
    u16 a[HANDS];
    ms_t v = shown();
    chrono_angles(&scr.dial, v, a);
    click(sw.running ? 1 : 3);
    stopwatch_lap_or_reset(&sw, in.now, v, a);
    laps_stale = 1;
    if (!sw.running) wind_reset(&wind);
}

static void pushers(void)
{
    if (in.hit & (K_A | K_R)) start_stop();
    else if (in.hit & (K_B | K_L)) lap_or_back();
    else return;
    help_changed();
    save_now();
}

static int beside(void)
{
    if (!(in.hit & (scr.mode == MODE_STOPWATCH ? K_RIGHT : K_LEFT))) return 0;
    go_card(scr.mode == MODE_STOPWATCH ? MODE_COUNTDOWN : MODE_STOPWATCH, CUT);
    return 1;
}

static void stopwatch_keys(void)
{
    if (beside()) return;
    pushers();
    if (in.hit & K_START) help_wanted();
    /* Winding, with the spring, as on the clock; and a full turn forward on
     * a running watch is cheating. */
    ms_t live = truth() * 256 / 1000;
    static ms_t was;
    long long shown_was = was + wind.x;
    for (int i = 0; i < in.frames; i++)
        wind_step(&wind, in.held & (K_UP | K_DOWN), i ? 0 : (int)(live - was), scr.dial.hours);
    was = live;
    if (wind_busy(&wind)) hands_wound(shown_was, live + wind.x, wind.hand);
    if (wind.grabbed) { wind.grabbed = 0; stopwatch_grab(&sw); }
    int honest = !sw.cheater_flagged;
    if (wind.winding) stopwatch_wound(&sw, in.now, wind.turns);
    if (honest && sw.cheater_flagged) cheated();
}

static void countdown_keys(void)
{
    if (beside()) return;
    pushers();
    if (!cd.running) set_countdown();
    else if (in.hit & (K_UP | K_DOWN | K_START)) help_wanted();
}

/* Another of its lengths, by how they stand beside it. */
static void glass_step(int by)
{
    int i = glass_length(cd.total) + by;
    if (i < 0 || i >= LENGTHS) return;
    click(1);
    countdown_set(&cd, (ms_t)GLASS_MINUTES[i] * 60000);
    ran_out = 0;
    go(MODE_HOURGLASS, CUT);
}

static void hourglass_keys(void)
{
    if (turning) return;
    pushers();
    if (!(in.hit & K_CROSS)) { if (in.hit & K_START) help_wanted(); return; }
    if (cd.running) {
        if (countdown_turn(&cd, in.now)) { glass_turn(in.hit & (K_UP | K_LEFT) ? -1 : 1); save_now(); }
    } else if (in.hit & (K_UP | K_DOWN)) glass_step(in.hit & K_UP ? -1 : 1);
    else help_wanted();
}

const Card STOPWATCH_CARD = {watch_draw, watch_update, stopwatch_keys, watch_settle, ON_PAPER};
const Card COUNTDOWN_CARD = {watch_draw, watch_update, countdown_keys, watch_settle, ON_PAPER};
const Card HOURGLASS_CARD = {glass_draw, glass_update, hourglass_keys, 0, ON_PAPER};

/* ---- every frame, on whatever card --------------------------------------------------- */

/* It has said so: stopped, at nothing. */
static void told(void)
{
    alarm_stop();
    glow_end();
    sounding = 0;
    countdown_start_stop(&cd, in.now);
    save_now();
}

/* Told over the dark and to nobody, it is to be said when there is. */
int watches_hush(void)
{
    if (!sounding) return 0;
    told();
    if (over) missed = 1;
    return over;
}

/* The countdown runs out: it beeps, and shows itself. Any button stops it,
 * and does nothing else. */
void watches_tick(void)
{
    watches_exact();
    if (!sounding && countdown_done(&cd, in.now) && !ringing()) {
        sounding = 1;
        over = scr.mode == MODE_ASLEEP;
        ran_out = utc() - (in.now - cd.ends_at);
        alarm_start(SOUND_RING, in.now, ALARM_MS, 0);
        if (scr.mode != MODE_COUNTDOWN && scr.mode != MODE_HOURGLASS && scr.mode != MODE_SET)
            go(countdown_mode(), DISSOLVE);
        glow_begin();
    }
    if (!sounding) return;
    int still = alarm_update(in.now);
    if (in.hit || !still) {
        told();
        if (over && !in.hit) missed = 1;
        if (over) sleep_heard(in.hit != 0);
        in.hit = in.released = 0;
    }
}
