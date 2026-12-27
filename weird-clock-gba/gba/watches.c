/* watches.c — the lower row: the stopwatch, the countdown and the hourglass
 * (app.h). They go on whatever card is on the screen.
 *
 * Buttons, the pushers of a real one:
 *   R          start / stop
 *   L          a lap, and with it stopped, back to nothing (the stopwatch);
 *              back to its length (the other two)
 *   B          the crown (pressed and let go alone): the last race or length
 *              back from zero, and the faked laps and the stamp gone
 *   up / down  the stopwatch: winding, as on the clock. The countdown,
 *              stopped: its length, to the magnets (src/chrono.h): alone the
 *              second hand's, with A the minute hand's, with B the hour's.
 *              The glass, running: turned over.
 *   A          the glass, stopped: the next of its lengths */
#include "app.h"
#include "frame.h"
#include "sound.h"
#include "sprites.h"
#include "../src/sand.h"
#include "../src/setclock.h"

static const Rect ALL = {0, 0, SCR_W, SCR_H};

static Stopwatch sw;
static Countdown cd;
static Sand sand EWRAM_BSS;           /* a bit a grain: slow memory will do */

static char reading[READING_LEN];    /* what is on the screen */
static int stamp_shown, laps_stale;
static ms_t under_shown;             /* the countdown's second line, hundredths */
static int lengths_shown;            /* the glass's, and whether they were */

u32 countdown_length(void) { return (u32)cd.chosen; }

void watches_init(void)
{
    stopwatch_init(&sw);
    /* A new countdown starts with five minutes on it, as on the phone, or
     * with the last length chosen. */
    countdown_init(&cd, sd.countdown_ms);
}

int watch_running(void) { return scr.mode == MODE_STOPWATCH ? sw.running : cd.running; }
int watch_at_zero(void) { return scr.mode == MODE_STOPWATCH && !sw.running && !stopwatch_elapsed(&sw, in.now); }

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

static void put_under(void)
{
    char buf[READING_LEN];
    ms_t run = cd.running ? cd.total - countdown_remaining(&cd, in.now) : 0;
    if (run / 10 == under_shown) return;
    under_shown = run / 10;
    if (run) fmt_duration(buf, run);
    else buf[0] = 0;
    screen_draw_under(back, buf);
    mark(screen_under_rect());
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
    else { under_shown = -1; put_under(); }
}

static void watch_draw(void)
{
    screen_prerender(plain, &scr);
    watch_settle();
}

static void watch_update(void)
{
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
    } else put_under();
    if (watch_running() != pusher_lit) {
        put_pusher();
        hands_over(dial_pusher_rect(&scr.dial));
    }
    hands_move(at);
    put_reading();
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
        sand_turn(&sand);
        glass_put();
        mark_all();
        return;
    }
    if (sand_fall(&sand, truth(), in.frames)) sand_draw(back, cache, &sand, &to_screen);
    put_reading();
    int show = !cd.running;
    if ((show ? (int)(cd.total / 1000) : -1) != lengths_shown) put_lengths(show);
}

/* ---- the buttons ------------------------------------------------------------------------ */

static int crown_armed;              /* B down, and nothing else yet */
static unsigned set_dir;             /* the countdown's setting: the direction held */
static int set_held;

/* The countdown, stopped: stepped to the magnets, held to repeat. */
static void set_countdown(void)
{
    unsigned dir = in.held & (K_UP | K_DOWN);
    if (!dir || dir == (K_UP | K_DOWN)) { set_dir = 0; set_held = 0; return; }
    unsigned key = dir | (in.held & (K_A | K_B));
    if (key != set_dir) { set_dir = key; set_held = 0; }
    else set_held++;
    if (!key_repeat(set_held)) return;
    int hand = (in.held & K_B) ? HAND_HOUR : (in.held & K_A) ? HAND_MINUTE : HAND_SECOND;
    countdown_set(&cd, countdown_step(cd.remaining, hand, dir == K_UP ? 1 : -1));
}

static void pushers(void)
{
    int watch = scr.mode == MODE_STOPWATCH;
    if (in.hit & K_B) crown_armed = 1;
    if (in.held & (K_UP | K_DOWN | K_A | K_L | K_R)) crown_armed = 0;
    if ((in.released & K_B) && crown_armed) {
        crown_armed = 0;
        if (watch) laps_stale |= stopwatch_crown(&sw, in.now);
        else if (countdown_crown(&cd) && scr.mode == MODE_HOURGLASS) go(MODE_HOURGLASS, CUT);
    }
    if (in.hit & K_R) {
        if (watch) {
            wind_reset(&wind);
            stopwatch_start_stop(&sw, in.now);
        } else {
            countdown_start_stop(&cd, in.now);
            if (cd.chosen != (ms_t)sd.countdown_ms) save_now();
        }
    }
    if (in.hit & K_L) {
        if (watch) {
            u16 a[HANDS];
            ms_t v = shown();
            chrono_angles(&scr.dial, v, a);
            stopwatch_lap_or_reset(&sw, in.now, v, a);
            laps_stale = 1;
            if (!sw.running) wind_reset(&wind);
        } else {
            countdown_reset(&cd);
            if (scr.mode == MODE_HOURGLASS) go(MODE_HOURGLASS, CUT);
        }
    }
}

static int beside(void)
{
    if (!(in.hit & (K_LEFT | K_RIGHT))) return 0;
    int col = scr.mode == MODE_HOURGLASS ? 0 : scr.mode == MODE_STOPWATCH ? 1 : 2;
    int to = col + ((in.hit & K_RIGHT) ? 1 : -1);
    if (to < 0 || to > 2) return 0;
    /* Between the two with hands it is the hands that go. */
    go_card(to, 1, col && to ? HAND_OVER : (in.hit & K_RIGHT) ? FROM_RIGHT : FROM_LEFT);
    return 1;
}

static void stopwatch_keys(void)
{
    if (beside()) return;
    pushers();
    if (in.hit & (K_UP | K_DOWN)) help_winding();
    /* Winding, with the spring, as on the clock; and a full turn forward on
     * a running watch is cheating. */
    ms_t live = truth() * 256 / 1000;
    static ms_t was;
    for (int i = 0; i < in.frames; i++)
        wind_step(&wind, in.held, i ? 0 : (int)(live - was), scr.dial.hours);
    was = live;
    if (wind.grabbed) { wind.grabbed = 0; stopwatch_grab(&sw); }
    if (wind.winding) stopwatch_wound(&sw, in.now, wind.turns);
}

static void countdown_keys(void)
{
    if (beside()) return;
    pushers();
    if (!cd.running) set_countdown();
}

static void hourglass_keys(void)
{
    if (beside()) return;
    if (turning) return;
    pushers();
    if (scr.mode != MODE_HOURGLASS) return;
    if (in.hit & (K_UP | K_DOWN)) {
        if (countdown_turn(&cd, in.now)) glass_turn((in.hit & K_UP) ? -1 : 1);
        else help_wanted();
    } else if ((in.hit & K_A) && !cd.running) {
        int i = glass_length(cd.total);
        countdown_set(&cd, (ms_t)GLASS_MINUTES[(i + 1) % LENGTHS] * 60000);
        go(MODE_HOURGLASS, CUT);
    }
}

const Card STOPWATCH_CARD = {watch_draw, watch_update, stopwatch_keys, watch_settle, PAGE_BG};
const Card COUNTDOWN_CARD = {watch_draw, watch_update, countdown_keys, watch_settle, PAGE_BG};
const Card HOURGLASS_CARD = {glass_draw, glass_update, hourglass_keys, 0, PAGE_BG};

/* ---- every frame, on whatever card --------------------------------------------------- */

/* The countdown runs out: it beeps, and shows itself. Any button stops it,
 * and does nothing else. */
void watches_tick(void)
{
    static int sounding;
    if (!sounding && countdown_done(&cd, in.now) && scr.mode != MODE_RING) {
        sounding = 1;
        alarm_start(in.now, 60000);
        if (scr.mode != MODE_COUNTDOWN && scr.mode != MODE_HOURGLASS && scr.mode != MODE_SET)
            go(MODE_COUNTDOWN, DISSOLVE);
        glow_begin();
    }
    if (!sounding) return;
    int still = alarm_update(in.now);
    if (in.hit || !still) {
        alarm_stop();
        glow_end();
        sounding = 0;
        countdown_start_stop(&cd, in.now);       /* stopped, at nothing */
        in.hit = in.released = 0;
    }
}
