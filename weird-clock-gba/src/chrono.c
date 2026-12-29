/* chrono.c — see chrono.h. */
#include "chrono.h"
#include "render.h"            /* HAND_* */

static ms_t absl(ms_t v) { return v < 0 ? -v : v; }

/* ---- the stopwatch ------------------------------------------------------ */

void stopwatch_init(Stopwatch *s)
{
    s->accum = s->started_at = 0;
    s->running = 0;
    s->nlaps = 0;
    s->cheater_flagged = 0;
    s->cheater_until = 0;
    s->cheater_fade = 0;
    s->last_run = 0;
}

ms_t stopwatch_elapsed(const Stopwatch *s, ms_t now)
{
    return s->accum + (s->running ? now - s->started_at : 0);
}

int stopwatch_start_stop(Stopwatch *s, ms_t now)
{
    if (s->running) {
        s->accum = stopwatch_elapsed(s, now);
        s->running = 0;
    } else {
        s->started_at = now;
        s->running = 1;
    }
    return s->running;
}

static void catch_cheat(Stopwatch *s, ms_t now)
{
    s->cheater_flagged = 1;
    s->cheater_until = now + CHEATER_MS;
}

int stopwatch_lap_or_reset(Stopwatch *s, ms_t now, ms_t shown, const u16 ang[3])
{
    if (!s->running) {
        /* Remembered only when there is something to remember, so that
         * resetting twice does not replace the last race with nothing. */
        ms_t was = stopwatch_elapsed(s, now);
        if (was > 0) s->last_run = was;
        s->accum = s->started_at = 0;
        s->nlaps = 0;
        return 0;
    }
    /* The honest test: does the lap the dial shows match the time? */
    int fake = absl(shown - stopwatch_elapsed(s, now)) > FAKE_LAP_TOLERANCE_MS;
    if (fake) {
        catch_cheat(s, now);
        if (s->cheater_fade >= 10) s->cheater_fade = 0;
    }
    if (s->nlaps == MAX_LAPS) {
        for (int i = 1; i < MAX_LAPS; i++) s->laps[i - 1] = s->laps[i];
        s->nlaps--;
    }
    Lap *l = &s->laps[s->nlaps++];
    l->ms = shown;
    l->fake = fake;
    for (int h = 0; h < 3; h++) l->ang[h] = ang[h];
    /* Each new lap washes the stamp a little; ten honest ones, all of it. */
    if (s->cheater_until > 0 && s->cheater_fade < 10) s->cheater_fade++;
    return 1;
}

void stopwatch_grab(Stopwatch *s) { s->cheater_flagged = 0; }

int stopwatch_wound(Stopwatch *s, ms_t now, int turns_q16)
{
    if (!s->running || s->cheater_flagged || turns_q16 < 65536) return 0;
    catch_cheat(s, now);
    s->cheater_fade = 0;
    return 1;
}

int stopwatch_stamp(const Stopwatch *s, ms_t now)
{
    if (now >= s->cheater_until || s->cheater_fade >= 10) return 0;
    return (10 - s->cheater_fade) * 256 / 10;
}

int stopwatch_crown(Stopwatch *s, ms_t now)
{
    int changed = 0;
    int fakes = 0;
    for (int i = 0; i < s->nlaps; i++) fakes |= s->laps[i].fake;
    if (fakes || s->cheater_until > 0) {
        int n = 0;
        for (int i = 0; i < s->nlaps; i++)
            if (!s->laps[i].fake) s->laps[n++] = s->laps[i];
        s->nlaps = n;
        s->cheater_until = 0;
        s->cheater_fade = 0;
        s->cheater_flagged = 0;
        changed = 1;
    }
    /* A dial reading zero has been either never used or cleared, and only
     * one of those is worth offering to undo. */
    if (!s->running && stopwatch_elapsed(s, now) == 0 && s->last_run > 0) {
        s->accum = s->last_run;
        changed = 1;
    }
    return changed;
}

/* ---- the countdown ------------------------------------------------------ */

void countdown_init(Countdown *c, ms_t length)
{
    c->running = 0;
    c->ends_at = 0;
    c->chosen = 0;
    countdown_set(c, length);
}

ms_t countdown_remaining(const Countdown *c, ms_t now)
{
    if (!c->running) return c->remaining;
    ms_t left = c->ends_at - now;
    return left > 0 ? left : 0;
}

int countdown_start_stop(Countdown *c, ms_t now)
{
    if (c->running) {
        c->remaining = countdown_remaining(c, now);
        c->running = 0;
    } else if (c->remaining > 0) {
        c->ends_at = now + c->remaining;
        c->total = c->remaining;
        c->running = 1;
    }
    return c->running;
}

void countdown_reset(Countdown *c)
{
    c->running = 0;
    c->remaining = 0;
}

void countdown_set(Countdown *c, ms_t ms)
{
    if (ms < 0) ms = 0;
    c->remaining = ms > A_DAY_MS ? A_DAY_MS : ms;
    c->total = c->remaining < 1000 ? 1000 : c->remaining;
    if (c->remaining > 0) c->chosen = c->remaining;
}

int countdown_crown(Countdown *c)
{
    if (c->running || c->remaining > 0 || c->chosen <= 0) return 0;
    ms_t back = c->chosen;
    countdown_set(c, back);
    return 1;
}

int countdown_again(Countdown *c, int glass)
{
    if (!c->running && !c->remaining) return countdown_crown(c);
    if (c->running || c->remaining != c->chosen) {
        c->running = 0;
        countdown_set(c, c->chosen);
        return 1;
    }
    if (glass) return 0;
    countdown_reset(c);
    return 1;
}

int countdown_done(const Countdown *c, ms_t now)
{
    return c->running && countdown_remaining(c, now) == 0;
}

/* The minute hand's grid: a length's grid, by how long it already is. */
static ms_t minute_grid(ms_t rel)
{
    if (rel < 5 * 60000LL) return 60000;
    if (rel < 30 * 60000LL) return 300000;
    if (rel < 120 * 60000LL) return 900000;
    return 3600000;
}

static const ms_t SECOND_DETENTS[] = {0, 5000, 10000, 15000, 20000, 25000, 30000, 45000, 60000};

ms_t countdown_step(ms_t ms, int hand, int dir)
{
    ms_t next;
    if (hand == HAND_SECOND) {
        /* Within the minute, the next mark either way. */
        ms_t base = ms / 60000 * 60000, rem = ms - base;
        int n = (int)(sizeof SECOND_DETENTS / sizeof *SECOND_DETENTS);
        next = ms;
        if (dir > 0) {
            for (int i = 0; i < n; i++)
                if (SECOND_DETENTS[i] > rem) { next = base + SECOND_DETENTS[i]; break; }
        } else {
            if (rem == 0) { base -= 60000; rem = 60000; }
            for (int i = n - 1; i >= 0; i--)
                if (SECOND_DETENTS[i] < rem) { next = base + SECOND_DETENTS[i]; break; }
        }
    } else {
        /* The grid of where the hand would go, so that going down from an
         * hour lands on the quarter below and not on the hour before. */
        ms_t grid = hand == HAND_HOUR ? 3600000 : minute_grid(dir > 0 ? ms : ms - 1);
        if (dir > 0) next = (ms / grid + 1) * grid;
        else next = ms <= 0 ? 0 : (ms - 1) / grid * grid;
    }
    if (next < 0) next = 0;
    if (next > A_DAY_MS) next = A_DAY_MS;
    return next;
}

/* ---- the hourglass ------------------------------------------------------ */

int countdown_turn(Countdown *c, ms_t now)
{
    /* An idle countdown is not turned (Hourglass.turns). */
    if (!c->running) return 0;
    c->ends_at = now + hourglass_turned(c->total, countdown_remaining(c, now));
    return 1;
}

ms_t hourglass_turned(ms_t total, ms_t remaining)
{
    ms_t t = total - remaining;
    return t < 0 ? 0 : t > total ? total : t;
}

static u32 isqrt64(unsigned long long v)
{
    unsigned long long r = 0, bit = 1ULL << 62;
    while (bit > v) bit >>= 2;
    while (bit) {
        if (v >= r + bit) { v -= r + bit; r = (r >> 1) + bit; }
        else r >>= 1;
        bit >>= 2;
    }
    return (u32)r;
}

int hourglass_level(ms_t total, ms_t remaining, int h)
{
    if (total < 1) total = 1;
    if (remaining <= 0) return 0;
    if (remaining >= total) return h * 256;
    /* fraction in Q16, its root in Q8: sqrt(f * 65536) = sqrt(f) * 256 */
    unsigned long long f = (unsigned long long)remaining * 65536 / (unsigned long long)total;
    return (int)(h * isqrt64(f * 65536) >> 8);
}

/* ---- with the console off -------------------------------------------------- */

void watches_clear(Watches *k)
{
    k->at = 0;
    k->sw_running = k->cd_running = 0;
    k->sw_ms = k->sw_last = k->cd_ms = k->cd_total = k->cheater_ms = 0;
    k->cheater_fade = k->nlaps = 0;
}

void watches_keep(Watches *k, const Stopwatch *s, const Countdown *c, ms_t now, ms_t utc)
{
    k->at = utc;
    k->sw_running = (u8)s->running;
    k->sw_ms = stopwatch_elapsed(s, now);
    k->sw_last = s->last_run;
    k->cd_running = (u8)c->running;
    k->cd_ms = countdown_remaining(c, now);
    k->cd_total = c->total;
    k->cheater_ms = s->cheater_until > now ? s->cheater_until - now : 0;
    k->cheater_fade = s->cheater_fade;
    k->nlaps = s->nlaps;
    for (int i = 0; i < s->nlaps; i++) k->laps[i] = s->laps[i];
}

ms_t watches_back(const Watches *k, Stopwatch *s, Countdown *c, ms_t now, ms_t utc, int known, ms_t late)
{
    ms_t gone = utc - k->at;
    if (gone < 0) known = 0;                 /* the clock was put back, or lost its time */
    if (!known) gone = 0;
    s->nlaps = k->nlaps;
    for (int i = 0; i < k->nlaps; i++) s->laps[i] = k->laps[i];
    s->last_run = k->sw_last;
    s->cheater_until = k->cheater_ms > gone ? now + k->cheater_ms - gone : 0;
    s->cheater_fade = k->cheater_fade;
    s->running = k->sw_running && known;
    s->accum = k->sw_ms;
    s->started_at = now - gone;
    /* Stopped at nothing it is a new one, of the last length chosen. */
    if (k->cd_ms <= 0) return 0;
    c->total = k->cd_total;
    c->remaining = k->cd_ms;
    c->running = k->cd_running && known;
    c->ends_at = now + k->cd_ms - gone;
    if (!c->running || c->ends_at > now - late) return 0;
    ms_t ago = now - c->ends_at;
    countdown_reset(c);
    return ago;
}

/* ---- readouts ------------------------------------------------------------ */

static char *two(char *p, long long v)
{
    *p++ = (char)('0' + v / 10 % 10);
    *p++ = (char)('0' + v % 10);
    return p;
}

void fmt_duration(char *buf, ms_t ms)
{
    /* In 32 bits (to 596 hours): one of these every frame, and a 64-bit
     * division is slow on the console. */
    char *p = buf;
    ms_t whole = absl(ms);
    int a = whole > 0x7FFFFFFF ? 0x7FFFFFFF : (int)whole;
    if (ms < 0) *p++ = '-';
    if (a < 3600000) {
        p = two(p, a / 60000); *p++ = '\''; *p++ = ':';
        p = two(p, a / 1000 % 60); *p++ = '"'; *p++ = ':';
        p = two(p, a / 10 % 100);
    } else {
        p = two(p, a / 3600000 % 100); *p++ = (char)0xC2; *p++ = (char)0xB0; *p++ = ':';
        p = two(p, a / 60000 % 60); *p++ = '\''; *p++ = ':';
        p = two(p, a / 1000 % 60); *p++ = '"';
    }
    *p = 0;
}
