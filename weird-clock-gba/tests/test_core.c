/* tests/test_core.c — the platform-free core, on the host.
 *
 *   make test
 */
#include <stdio.h>
#include "../src/civil.h"
#include "../src/setclock.h"
#include "../src/keys.h"
#include "../src/wind.h"
#include "../src/chrono.h"
#include "../src/alarm.h"
#include "../src/save.h"
#include "../src/alarmui.h"
#include "../src/reminder.h"
#include "../src/digital.h"
#include "../src/place.h"
#include "../src/sun.h"
#include "../src/nocturnal.h"
#include "../src/hemisphere.h"
#include "../src/orrery.h"
#include <math.h>
#include "../src/keys.h"
#include "../src/render.h"
#include <string.h>
#include <stdlib.h>
#include <math.h>

static int failures, checks;
#define CHECK(cond) do { checks++; if (!(cond)) { failures++; \
    printf("FAIL %s:%d: %s\n", __FILE__, __LINE__, #cond); } } while (0)

static u32 at(int y, int mo, int d, int h, int mi, int s)
{
    DateTime t = {y, mo, d, h, mi, s, 0};
    return civil_to_secs(&t);
}

static void test_civil(void)
{
    CHECK(civil_days(2000, 1, 1) == 0);
    CHECK(civil_weekday(0) == 6);                          /* Saturday */
    CHECK(civil_weekday(civil_days(2026, 12, 26)) == 6);   /* Saturday */
    CHECK(civil_weekday(civil_days(2026, 12, 18)) == 5);   /* Friday */
    CHECK(civil_weekday(civil_days(2099, 12, 31)) == 4);   /* Thursday */
    CHECK(civil_days_in_month(2000, 2) == 29);
    CHECK(civil_days_in_month(2100, 2) == 28);
    CHECK(civil_days_in_month(2028, 2) == 29);
    CHECK(civil_days_in_month(2027, 2) == 28);

    /* Every day of the RTC's range, there and back, one after the other. */
    int prev = -1, ok = 1;
    for (int y = 2000; y <= 2099; y++)
        for (int m = 1; m <= 12; m++)
            for (int d = 1; d <= civil_days_in_month(y, m); d++) {
                int z = civil_days(y, m, d), yy, mm, dd;
                civil_from_days(z, &yy, &mm, &dd);
                if (z != prev + 1 || yy != y || mm != m || dd != d) ok = 0;
                prev = z;
            }
    CHECK(ok);

    DateTime t;
    civil_from_secs(at(2026, 12, 26, 10, 9, 30), &t);
    CHECK(t.year == 2026 && t.month == 12 && t.day == 26);
    CHECK(t.hour == 10 && t.min == 9 && t.sec == 30 && t.wday == 6);
    civil_from_secs(at(2099, 12, 31, 23, 59, 59), &t);
    CHECK(t.year == 2099 && t.month == 12 && t.day == 31 && t.sec == 59);

    CHECK(civil_add_months(at(2028, 1, 31, 8, 0, 0), 1) == at(2028, 2, 29, 8, 0, 0));
    CHECK(civil_add_months(at(2027, 1, 31, 8, 0, 0), 1) == at(2027, 2, 28, 8, 0, 0));
    CHECK(civil_add_months(at(2026, 12, 15, 0, 0, 0), 1) == at(2027, 1, 15, 0, 0, 0));
    CHECK(civil_add_months(at(2028, 2, 29, 0, 0, 0), 12) == at(2029, 2, 28, 0, 0, 0));
    CHECK(civil_add_months(at(2000, 3, 1, 0, 0, 0), -12) == at(2000, 3, 1, 0, 0, 0));
    CHECK(civil_add_months(at(2099, 6, 1, 0, 0, 0), 12) == at(2099, 6, 1, 0, 0, 0));

    DateTime bad = {2026, 2, 29, 0, 0, 0, 0};
    CHECK(!civil_valid(&bad));
    DateTime good = {2028, 2, 29, 23, 59, 59, 0};
    CHECK(civil_valid(&good));

    ok = 1;
    for (int v = 0; v < 100; v++)
        if (civil_from_bcd(civil_to_bcd(v)) != v) ok = 0;
    CHECK(ok);
    CHECK(civil_to_bcd(59) == 0x59 && civil_from_bcd(0x23) == 23);
}

/* Holds a set of buttons for n frames; returns the last result. */
static int hold(SetClock *s, unsigned keys, int frames)
{
    int r = SC_EDITING;
    for (int i = 0; i < frames; i++) r = setclock_step(s, keys, i == 0 ? keys : 0);
    setclock_step(s, 0, 0);
    return r;
}

static void test_setclock(void)
{
    SetClock s;
    u32 t0 = at(2026, 12, 26, 10, 9, 30);
    setclock_open(&s, t0);
    CHECK(s.secs == at(2026, 12, 26, 10, 9, 0));

    hold(&s, K_UP, 1);
    CHECK(s.secs == at(2026, 12, 26, 10, 10, 0));
    hold(&s, K_DOWN, 1);
    hold(&s, K_DOWN, 1);
    CHECK(s.secs == at(2026, 12, 26, 10, 8, 0));
    hold(&s, K_A | K_UP, 1);
    CHECK(s.secs == at(2026, 12, 26, 11, 8, 0));
    hold(&s, K_RIGHT, 1);
    CHECK(s.secs == at(2026, 12, 27, 11, 8, 0));
    hold(&s, K_A | K_RIGHT, 1);
    CHECK(s.secs == at(2027, 1, 27, 11, 8, 0));
    hold(&s, K_R, 1);
    CHECK(s.secs == at(2028, 1, 27, 11, 8, 0));
    hold(&s, K_L, 1);
    hold(&s, K_A | K_LEFT, 1);
    hold(&s, K_LEFT, 1);
    CHECK(s.secs == at(2026, 12, 26, 11, 8, 0));

    /* Held: once on the press, nothing until frame 24 (0.4 s: a short
     * press must not count twice), then every 6. */
    setclock_open(&s, at(2026, 12, 26, 10, 0, 0));
    hold(&s, K_UP, 24);
    CHECK(s.secs == at(2026, 12, 26, 10, 1, 0));
    setclock_open(&s, at(2026, 12, 26, 10, 0, 0));
    hold(&s, K_UP, 25);
    CHECK(s.secs == at(2026, 12, 26, 10, 2, 0));
    setclock_open(&s, at(2026, 12, 26, 10, 0, 0));
    hold(&s, K_UP, 60);       /* 1 + frames 24, 30, ... 54 */
    CHECK(s.secs == at(2026, 12, 26, 10, 7, 0));

    /* The minute hand carries the hour and the date. */
    setclock_open(&s, at(2026, 12, 31, 23, 59, 0));
    hold(&s, K_UP, 1);
    CHECK(s.secs == at(2027, 1, 1, 0, 0, 0));

    /* The ends of the RTC's range hold. */
    setclock_open(&s, at(2000, 1, 1, 0, 0, 0));
    hold(&s, K_DOWN, 1);
    CHECK(s.secs == at(2000, 1, 1, 0, 0, 0));
    setclock_open(&s, at(2099, 12, 31, 23, 59, 0));
    hold(&s, K_UP, 1);
    hold(&s, K_RIGHT, 1);
    CHECK(s.secs == at(2099, 12, 31, 23, 59, 0));

    /* A modifier change restarts the count, so A pressed mid-hold does not
     * race. */
    setclock_open(&s, at(2026, 12, 26, 10, 0, 0));
    setclock_step(&s, K_UP, K_UP);
    setclock_step(&s, K_UP | K_A, K_A);
    CHECK(s.secs == at(2026, 12, 26, 11, 1, 0));

    setclock_open(&s, t0);
    CHECK(setclock_step(&s, K_START, K_START) == SC_SAVE);
    CHECK(s.secs % 60 == 0);
    CHECK(setclock_step(&s, K_B, K_B) == SC_CANCEL);
    CHECK(setclock_step(&s, K_A, K_A) == SC_EDITING);
}

/* The spring against androidx's own closed form (SpringForce, underdamped):
 * stiffness 38, damping 0.30, from rest at x0. */
static double spring_exact(double x0, double t)
{
    double w = sqrt(38.0), z = 0.30, a = z * w, wd = w * sqrt(1 - z * z);
    return exp(-a * t) * (x0 * cos(wd * t) + a * x0 / wd * sin(wd * t));
}

static void test_spring(void)
{
    const double dt = 280896.0 / 16777216.0;
    /* An hour wound forward, let go. */
    long long x = 3600LL * 256, v = 0;
    double worst = 0, low = 0;
    int frames = 0;
    while ((x || v) && frames < 2000) {
        spring_step(&x, &v);
        frames++;
        double want = spring_exact(3600.0, frames * dt), got = x / 256.0;
        if (fabs(got - want) > worst) worst = fabs(got - want);
        if (got < low) low = got;
    }
    CHECK(worst < 0.5);                  /* half a second, out of an hour */
    /* It overshoots by e^(-zπ/√(1-z²)) = 37 %: twenty-two minutes. */
    CHECK(low < -3600 * 0.36 && low > -3600 * 0.38);
    /* And comes to rest when androidx would: the swing has to die down to
     * 0.015 s, which from an hour is e^(-zωt) = 4e-6, nearly 7 s. The
     * hands are long still by then: the last 4 s are under a second. */
    CHECK(x == 0 && v == 0);
    CHECK(frames > 5 * 60 && frames < 7 * 60);

    /* A small nudge settles too, and never sticks short of zero. */
    x = 100; v = 0; frames = 0;
    while ((x || v) && frames < 2000) { spring_step(&x, &v); frames++; }
    CHECK(x == 0 && frames < 5 * 60);
}

static void test_wind(void)
{
    Wind w;
    wind_reset(&w);
    CHECK(!wind_busy(&w));
    /* Nothing held, nothing moves, whatever the time does. */
    wind_step(&w, 0, 256, 12);
    CHECK(!wind_busy(&w));
    /* A alone does nothing (it is the cursor, later). */
    wind_step(&w, K_A, 256, 12);
    CHECK(!wind_busy(&w));

    /* Up winds the second hand forward an eighth of a turn a second at
     * first: 60/480 s a frame. */
    wind_step(&w, K_UP, 0, 12);
    CHECK(w.winding && w.x == (60LL * 256 * wind_rate(0)) >> 16);
    CHECK(w.x > 30 && w.x < 34);         /* 0.125 s, Q8 */
    /* With A, the minute hand: sixty times more; with B the hour hand,
     * twelve times more again. Changing hand starts the ramp again. */
    wind_reset(&w);
    wind_step(&w, K_UP | K_A, 0, 12);
    CHECK(w.hand == WIND_MINUTE && w.x == (3600LL * 256 * wind_rate(0)) >> 16);
    wind_reset(&w);
    wind_step(&w, K_DOWN | K_B, 0, 12);
    CHECK(w.hand == WIND_HOUR && w.x == -((43200LL * 256 * wind_rate(0)) >> 16));
    wind_reset(&w);
    wind_step(&w, K_DOWN | K_B, 0, 24);  /* a 24-hour dial's hour hand */
    CHECK(w.x == -((86400LL * 256 * wind_rate(0)) >> 16));

    /* The ramp: flat for half a second, two turns a second from three. */
    CHECK(wind_rate(0) == wind_rate(30));
    CHECK(wind_rate(31) > wind_rate(30));
    CHECK(wind_rate(180) == 65536 / 30 && wind_rate(1000) == 65536 / 30);

    /* While held the time shown stands still: the real time's progress is
     * taken back out. */
    wind_reset(&w);
    for (int i = 0; i < 10; i++) wind_step(&w, K_UP, 4, 12);
    long long ten = 0;
    for (int i = 0; i < 10; i++) ten += (60LL * 256 * wind_rate(i)) >> 16;
    CHECK(w.x == ten - 40);

    /* Let go: the spring. It moves, and settles at zero. */
    long long before = w.x;
    wind_step(&w, 0, 4, 12);
    CHECK(!w.winding && w.x < before);
    for (int i = 0; i < 600 && wind_busy(&w); i++) wind_step(&w, 0, 4, 12);
    CHECK(!wind_busy(&w));

    /* Caught on the way back: it stops where it is, speed gone. */
    wind_reset(&w);
    for (int i = 0; i < 100; i++) wind_step(&w, K_UP | K_A, 0, 12);
    for (int i = 0; i < 5; i++) wind_step(&w, 0, 0, 12);
    CHECK(w.v != 0);
    long long caught = w.x;
    wind_step(&w, K_UP | K_A, 0, 12);
    CHECK(w.v == 0 && w.held == 1 && w.x > caught);

    /* No further than three days either way. */
    wind_reset(&w);
    for (int i = 0; i < 2000; i++) wind_step(&w, K_UP | K_B, 0, 24);
    CHECK(w.x == WIND_MAX_Q8);
    wind_reset(&w);
    for (int i = 0; i < 2000; i++) wind_step(&w, K_DOWN | K_B, 0, 24);
    CHECK(w.x == -WIND_MAX_Q8);
}

/* ChronographTest.kt, case by case, and the rest of chrono.h. */
static void test_stopwatch(void)
{
    Stopwatch w;
    u16 ang[3] = {0, 0, 0};
    stopwatch_init(&w);
    CHECK(stopwatch_elapsed(&w, 5000) == 0 && !w.running);
    /* A running one counts, and a stopped one holds. */
    CHECK(stopwatch_start_stop(&w, 1000));
    CHECK(stopwatch_elapsed(&w, 4000) == 3000);
    CHECK(!stopwatch_start_stop(&w, 4000));
    CHECK(stopwatch_elapsed(&w, 9000) == 3000);
    /* A second run adds to the first. */
    stopwatch_start_stop(&w, 10000);
    stopwatch_start_stop(&w, 11500);
    CHECK(stopwatch_elapsed(&w, 20000) == 4500);
    /* The lower pusher, stopped: back to nothing, and remembered. */
    CHECK(stopwatch_lap_or_reset(&w, 20000, 0, ang) == 0);
    CHECK(stopwatch_elapsed(&w, 20000) == 0 && w.last_run == 4500);
    /* Resetting twice keeps the last race. */
    stopwatch_lap_or_reset(&w, 20000, 0, ang);
    CHECK(w.last_run == 4500);
    /* The crown, at zero: the last race back. */
    CHECK(stopwatch_crown(&w, 20000));
    CHECK(stopwatch_elapsed(&w, 20000) == 4500);

    /* Laps: honest within 400 ms, fake beyond, and the stamp. */
    stopwatch_init(&w);
    stopwatch_start_stop(&w, 0);
    CHECK(stopwatch_lap_or_reset(&w, 10000, 10300, ang) == 1);
    CHECK(w.nlaps == 1 && !w.laps[0].fake && stopwatch_stamp(&w, 10000) == 0);
    stopwatch_lap_or_reset(&w, 20000, 25000, ang);
    CHECK(w.nlaps == 2 && w.laps[1].fake && w.laps[1].ms == 25000);
    /* The fake lap itself counts as the first tenth washed off. */
    CHECK(w.cheater_fade == 1 && stopwatch_stamp(&w, 20000) == 230);
    for (int i = 0; i < 8; i++) stopwatch_lap_or_reset(&w, 21000 + i, 21000 + i, ang);
    CHECK(stopwatch_stamp(&w, 30000) > 0);
    stopwatch_lap_or_reset(&w, 30000, 30000, ang);
    CHECK(w.cheater_fade == 10 && stopwatch_stamp(&w, 30000) == 0);
    /* And ten minutes put it away too. */
    stopwatch_lap_or_reset(&w, 40000, 99000, ang);
    CHECK(w.cheater_fade == 1 && stopwatch_stamp(&w, 40000) > 0);
    CHECK(stopwatch_stamp(&w, 40000 + CHEATER_MS) == 0);
    /* Forty laps kept, the oldest dropped. */
    for (int i = 0; i < 50; i++) stopwatch_lap_or_reset(&w, 50000 + i, 50000 + i, ang);
    CHECK(w.nlaps == MAX_LAPS && w.laps[MAX_LAPS - 1].ms == 50049);
    /* The crown takes the fakes and the stamp away. */
    stopwatch_lap_or_reset(&w, 60000, 1, ang);
    CHECK(w.laps[w.nlaps - 1].fake);
    CHECK(stopwatch_crown(&w, 60000));
    CHECK(!w.laps[w.nlaps - 1].fake && stopwatch_stamp(&w, 60000) == 0);

    /* Winding a running one a full turn forward is cheating; once a grab. */
    stopwatch_init(&w);
    stopwatch_grab(&w);
    CHECK(!stopwatch_wound(&w, 0, 70000));            /* stopped: nothing to cheat */
    stopwatch_start_stop(&w, 0);
    CHECK(!stopwatch_wound(&w, 100, 65535));
    CHECK(stopwatch_wound(&w, 100, 65536));
    CHECK(stopwatch_stamp(&w, 200) == 256);
    CHECK(!stopwatch_wound(&w, 300, 200000));
    stopwatch_grab(&w);
    CHECK(stopwatch_wound(&w, 400, 200000));
}

static void test_countdown(void)
{
    Countdown c;
    countdown_init(&c, 10000);
    CHECK(countdown_start_stop(&c, 0));
    CHECK(countdown_remaining(&c, 4000) == 6000);
    CHECK(countdown_remaining(&c, 99000) == 0);
    CHECK(countdown_done(&c, 99000) && !countdown_done(&c, 4000));
    /* Pausing holds what was left; starting again resumes from there. */
    countdown_init(&c, 10000);
    countdown_start_stop(&c, 0);
    countdown_start_stop(&c, 4000);
    CHECK(countdown_remaining(&c, 9000) == 6000);
    countdown_start_stop(&c, 9000);
    CHECK(countdown_remaining(&c, 11000) == 4000);
    /* Nothing left: it will not start. */
    countdown_reset(&c);
    CHECK(!countdown_start_stop(&c, 0) && !c.running);
    /* Winding sets the length it is drawn against, never zero to it. */
    countdown_set(&c, 45000);
    CHECK(c.remaining == 45000 && c.total == 45000);
    countdown_set(&c, 0);
    CHECK(c.total > 0);
    countdown_set(&c, 3 * A_DAY_MS);
    CHECK(c.remaining == A_DAY_MS);
    /* The crown: from zero, the last length set. */
    countdown_set(&c, 180000);
    countdown_reset(&c);
    CHECK(countdown_crown(&c) && c.remaining == 180000);
    CHECK(!countdown_crown(&c));                 /* not over something */

    /* The magnets. The minute hand: minutes up to five... */
    CHECK(countdown_step(0, HAND_MINUTE, 1) == 60000);
    CHECK(countdown_step(240000, HAND_MINUTE, 1) == 300000);
    /* ...fives up to half an hour, quarters up to two hours, then hours. */
    CHECK(countdown_step(300000, HAND_MINUTE, 1) == 600000);
    CHECK(countdown_step(1800000, HAND_MINUTE, 1) == 2700000);
    CHECK(countdown_step(7200000, HAND_MINUTE, 1) == 10800000);
    /* Down, onto the grid of where it lands. */
    CHECK(countdown_step(300000, HAND_MINUTE, -1) == 240000);
    CHECK(countdown_step(1800000, HAND_MINUTE, -1) == 1500000);
    CHECK(countdown_step(90000, HAND_MINUTE, -1) == 60000);
    CHECK(countdown_step(0, HAND_MINUTE, -1) == 0);
    /* Off the grid, the next mark, not a whole step. */
    CHECK(countdown_step(61000, HAND_MINUTE, 1) == 120000);
    CHECK(countdown_step(61000, HAND_MINUTE, -1) == 60000);
    /* The hour hand: hours. The second hand: its marks in the minute. */
    CHECK(countdown_step(61000, HAND_HOUR, 1) == 3600000);
    CHECK(countdown_step(25000, HAND_SECOND, 1) == 30000);
    CHECK(countdown_step(30000, HAND_SECOND, 1) == 45000);
    CHECK(countdown_step(45000, HAND_SECOND, 1) == 60000);
    CHECK(countdown_step(60000, HAND_SECOND, -1) == 45000);
    CHECK(countdown_step(65000, HAND_SECOND, -1) == 60000);
    CHECK(countdown_step(0, HAND_SECOND, -1) == 0);
    /* A day at most. */
    CHECK(countdown_step(A_DAY_MS, HAND_HOUR, 1) == A_DAY_MS);

    /* Turned while it runs: a third gone of three minutes, two thirds
     * left become a third; stopped, nothing happens. */
    countdown_init(&c, 180000);
    countdown_start_stop(&c, 0);
    CHECK(countdown_turn(&c, 60000) && countdown_remaining(&c, 60000) == 60000);
    CHECK(c.total == 180000);
    countdown_start_stop(&c, 60000);
    CHECK(!countdown_turn(&c, 70000) && countdown_remaining(&c, 70000) == 60000);

    /* The hourglass: turned, what had run through is left. */
    CHECK(hourglass_turned(180000, 60000) == 120000);
    CHECK(hourglass_turned(180000, 180000) == 0);
    CHECK(hourglass_turned(180000, 999999) == 0);
    CHECK(hourglass_turned(180000, -5) == 180000);
    /* The level is the root of the fraction: a quarter left, half high. */
    CHECK(hourglass_level(400, 100, 40) == 20 * 256);
    CHECK(hourglass_level(400, 400, 40) == 40 * 256);
    CHECK(hourglass_level(400, 0, 40) == 0);

    char b[12];
    fmt_duration(b, 83456);
    CHECK(!strcmp(b, "01:23:45"));
    fmt_duration(b, 3723000);
    CHECK(!strcmp(b, "01:02:03"));
    fmt_duration(b, -1500);
    CHECK(!strcmp(b, "-00:01:50"));
}


/* ---- alarms: AlarmTest, AlarmSchedulerTest, SkipOnceTest, the rim ------ */

static u32 when_(int y, int mo, int d, int h, int mi) { return at(y, mo, d, h, mi, 0); }
#define at(y, mo, d, h, mi) when_(y, mo, d, h, mi)

static Alarm al(int h, int m, int days)
{
    Alarm a;
    alarm_new(&a, 1, h * 60 + m);
    a.days = (u8)days;
    return a;
}

static void field(u32 s, DateTime *t) { civil_from_secs(s, t); }

static void test_alarms(void)
{
    DateTime t;
    /* AlarmTest */
    Alarm a = al(7, 0, 0);
    CHECK(alarm_once(&a));
    a.days = ALL_DAYS;
    CHECK(!alarm_once(&a));
    a.days = WEEKDAYS;
    for (int w = 0; w < 7; w++) CHECK(alarm_rings_on(&a, w) == (w >= 1 && w <= 5));
    a.days = WEEKENDS;
    for (int w = 0; w < 7; w++) CHECK(alarm_rings_on(&a, w) == (w == 0 || w == 6));
    CHECK((WEEKDAYS | WEEKENDS) == ALL_DAYS && (WEEKDAYS & WEEKENDS) == 0);
    a = al(14, 0, ALL_DAYS);
    a.times[1] = 22 * 60; a.times[2] = 8 * 60; a.times[3] = 14 * 60; a.ntimes = 4;
    u16 ts[MAX_TIMES];
    CHECK(alarm_all_times(&a, ts) == 3 && ts[0] == 480 && ts[1] == 840 && ts[2] == 1320);

    /* AlarmSchedulerTest: Wednesday 15 July 2026, 10:15. */
    u32 wed = at(2026, 7, 15, 10, 15);
    field(alarm_next(&(Alarm){0}, 0), &t);              /* (no crash on an empty one) */
    a = al(18, 30, ALL_DAYS); field(alarm_next(&a, wed), &t);
    CHECK(t.day == 15 && t.hour == 18 && t.min == 30);
    a = al(7, 0, ALL_DAYS); field(alarm_next(&a, wed), &t);
    CHECK(t.day == 16 && t.hour == 7);
    a = al(10, 15, ALL_DAYS); field(alarm_next(&a, wed), &t);
    CHECK(t.day == 16);
    a = al(7, 0, WEEKDAYS); field(alarm_next(&a, at(2026, 7, 17, 20, 0)), &t);
    CHECK(t.wday == 1 && t.day == 20);
    a = al(9, 0, WEEKENDS); field(alarm_next(&a, wed), &t);
    CHECK(t.wday == 6 && t.day == 18);
    a = al(7, 0, 0); field(alarm_next(&a, wed), &t);
    CHECK(t.day == 16 && t.hour == 7);
    Alarm pills = al(8, 0, ALL_DAYS);
    pills.times[1] = 14 * 60; pills.times[2] = 22 * 60; pills.ntimes = 3;
    field(alarm_next(&pills, wed), &t);
    CHECK(t.day == 15 && t.hour == 14);
    field(alarm_next(&pills, at(2026, 7, 15, 23, 30)), &t);
    CHECK(t.day == 16 && t.hour == 8);
    /* Always in the future, and a weekday alarm always on a weekday. */
    int ok = 1;
    for (int h = 0; h < 24; h++)
        for (int m = 0; m < 3; m++) {
            int masks[3] = {ALL_DAYS, WEEKDAYS, WEEKENDS};
            a = al(h, 7 * m, masks[m]);
            for (int nh = 0; nh < 24; nh += 5) {
                u32 now = at(2026, 7, 15, nh, 30), n = alarm_next(&a, now);
                field(n, &t);
                if (n <= now || !alarm_rings_on(&a, t.wday)) ok = 0;
            }
        }
    CHECK(ok);
    a = al(7, 0, ALL_DAYS); field(alarm_next(&a, at(2026, 7, 31, 22, 0)), &t);
    CHECK(t.month == 8 && t.day == 1);
    field(alarm_next(&a, at(2026, 12, 31, 22, 0)), &t);
    CHECK(t.year == 2027 && t.month == 1 && t.day == 1);

    /* SkipOnceTest */
    a = al(9, 0, ALL_DAYS);
    u32 first = alarm_next(&a, wed);
    alarm_skip_next(&a, wed);
    CHECK(a.enabled && a.skipped == first && alarm_skipping(&a, wed));
    CHECK(alarm_next(&a, wed) == first + 86400);
    CHECK(alarm_next(&a, first + 10) == first + 86400);   /* only one let off */
    CHECK(alarm_next(&a, first + 86400 + 10) == first + 2 * 86400);
    CHECK(!alarm_skipping(&a, first + 10));                /* been and gone */
    alarm_switch(&a, 1, wed);
    CHECK(a.skipped == 0 && alarm_next(&a, wed) == first);
    alarm_switch(&a, 0, wed);
    CHECK(!a.enabled && a.skipped == 0);

    /* A one-shot with two hours rings at each once, then switches off. */
    a = al(12, 0, 0);
    a.times[1] = 18 * 60; a.ntimes = 2;
    alarm_switch(&a, 1, wed);
    CHECK(a.armed == wed);
    u32 left[MAX_TIMES];
    CHECK(alarm_left(&a, wed, left) == 2);
    alarm_rang(&a, at(2026, 7, 15, 12, 0));
    CHECK(a.enabled);
    CHECK(alarm_left(&a, at(2026, 7, 15, 12, 0), left) == 1);
    alarm_rang(&a, at(2026, 7, 15, 18, 0));
    CHECK(!a.enabled);
    /* Its hours gone (ten minutes late), it is armed again from now. */
    a = al(12, 0, 0);
    alarm_switch(&a, 1, wed);
    CHECK(alarm_since_when(&a, at(2026, 7, 15, 12, 20)) && a.armed == at(2026, 7, 15, 12, 20));
    CHECK(!alarm_since_when(&a, at(2026, 7, 15, 12, 21)));
    /* The clock put back. */
    CHECK(alarm_since_when(&a, wed) && a.armed == wed);

    /* The list. */
    static Alarms l;
    for (int i = 0; i < MAX_ALARMS; i++) l.a[i].used = 0;
    alarm_new(&l.a[3], 1, 9 * 60);
    alarm_new(&l.a[0], 2, 7 * 60);
    alarm_new(&l.a[5], 3, 7 * 60);
    int ord[MAX_ALARMS];
    CHECK(alarms_sorted(&l, ord) == 3 && ord[0] == 0 && ord[1] == 5 && ord[2] == 3);
    CHECK(alarms_next_id(&l) == 4);
    u32 when;
    CHECK(alarms_next(&l, wed, &when) == 0 && when == at(2026, 7, 16, 7, 0));
    l.a[0].enabled = 0;
    CHECK(alarms_next(&l, wed, &when) == 5 && when == at(2026, 7, 16, 7, 0));
    l.a[5].enabled = 0;
    CHECK(alarms_next(&l, wed, &when) == 3 && when == at(2026, 7, 16, 9, 0));
    l.a[3].enabled = 0;
    CHECK(alarms_next(&l, wed, &when) == -1 && when == NEVER);

    /* The rim: an alarm with two hours is two marks; a day it does not
     * ring has none; the one let off is not marked. (AlarmsOnTheRimTest,
     * 22 December 2026 a Tuesday.) */
    for (int i = 0; i < MAX_ALARMS; i++) l.a[i].used = 0;
    l.a[0] = al(7, 0, ALL_DAYS);
    l.a[0].times[1] = 19 * 60; l.a[0].ntimes = 2;
    u32 marks[8], tue = at(2026, 12, 22, 0, 0);
    CHECK(alarms_rings_between(&l, tue, 86400, tue, marks, 8) == 2);
    l.a[0].days = 1 << 1;                                  /* Mondays */
    CHECK(alarms_rings_between(&l, tue, 86400, tue, marks, 8) == 0);
    l.a[0].days = ALL_DAYS;
    alarm_skip_next(&l.a[0], tue);
    CHECK(alarms_rings_between(&l, tue, 86400, tue, marks, 8) == 1 && marks[0] == at(2026, 12, 22, 19, 0));
    l.a[0].enabled = 0;
    CHECK(alarms_rings_between(&l, tue, 86400, tue, marks, 8) == 0);
}


static void test_save(void)
{
    static SaveData d, e;
    static u8 buf[SAVE_BYTES];
    save_defaults(&d);
    d.rtc_offset = -3600;
    d.countdown_ms = 90000;
    alarm_new(&d.alarms.a[2], 7, 7 * 60 + 30);
    d.alarms.a[2].days = WEEKDAYS;
    d.alarms.a[2].times[1] = 1200; d.alarms.a[2].ntimes = 2;
    d.alarms.a[2].skipped = 123456789;
    int n = save_pack(&d, buf);
    CHECK(n <= SAVE_BYTES);
    CHECK(save_unpack(&e, buf));
    CHECK(e.rtc_offset == -3600 && e.countdown_ms == 90000);
    CHECK(e.alarms.a[2].used && e.alarms.a[2].days == WEEKDAYS && e.alarms.a[2].times[0] == 450);
    CHECK(e.alarms.a[2].ntimes == 2 && e.alarms.a[2].times[1] == 1200);
    CHECK(e.alarms.a[2].skipped == 123456789 && e.alarms.a[2].id == 7 && !e.alarms.a[0].used);
    /* Labels and reminders. */
    d.alarms.a[2].label[0] = 'P'; d.alarms.a[2].label[1] = 0;
    rem_new(&d.reminders.r[5], 3, 2027, 2, 28, 600);
    d.reminders.r[5].repeat = REPEAT_YEARLY;
    d.reminders.r[5].lead = 1440;
    { const char *s2 = "DENTISTA ÑU"; int i = 0; while ((d.reminders.r[5].label[i] = s2[i]) != 0) i++; }
    n = save_pack(&d, buf);
    CHECK(n <= SAVE_BYTES && save_unpack(&e, buf));
    CHECK(!strcmp(e.alarms.a[2].label, "P") && e.reminders.r[5].used && !e.reminders.r[4].used);
    CHECK(e.reminders.r[5].year == 2027 && e.reminders.r[5].month == 2 && e.reminders.r[5].day == 28);
    CHECK(e.reminders.r[5].minute == 600 && e.reminders.r[5].lead == 1440 && e.reminders.r[5].repeat == REPEAT_YEARLY);
    CHECK(!strcmp(e.reminders.r[5].label, "DENTISTA ÑU") && e.reminders.r[5].id == 3);
    d.face = 1; d.digital_style = 4;
    n = save_pack(&d, buf);
    CHECK(save_unpack(&e, buf) && e.face == 1 && e.digital_style == 4);
    CHECK(e.place == PLACE_HOME && !e.sun_civil);
    d.face = 2; d.place = 56; d.sun_civil = 1;
    n = save_pack(&d, buf);
    CHECK(save_unpack(&e, buf) && e.face == 2 && e.place == 56 && e.sun_civil == 1);
    CHECK(e.hemi_view == 0);
    d.face = 3; d.hemi_view = 2;
    n = save_pack(&d, buf);
    CHECK(save_unpack(&e, buf) && e.face == 3 && e.hemi_view == 2);
    /* A version 1 save, as the SP has: the alarms, no labels, no reminders. */
    {
        static u8 v1[SAVE_BYTES];
        u8 *q = v1;
        const char *mg = "WCLK";
        for (int i = 0; i < 4; i++) *q++ = (u8)mg[i];
        *q++ = 1;
        u32 off = (u32)-60, cms = 120000;
        for (int i = 0; i < 4; i++) *q++ = (u8)(off >> 8 * i);
        for (int i = 0; i < 4; i++) *q++ = (u8)(cms >> 8 * i);
        for (int i = 0; i < MAX_ALARMS; i++) {
            u8 rec[24] = {0};
            if (i == 1) { rec[0] = 1; rec[1] = 1; rec[2] = WEEKDAYS; rec[3] = 1; rec[4] = 450 & 255; rec[5] = 450 >> 8; rec[12] = 5; rec[14] = 9; }
            for (int k = 0; k < 24; k++) *q++ = rec[k];
        }
        int m = (int)(q - v1);
        u32 sum = 0x5A5A;
        for (int i = 0; i < m; i++) sum = (sum * 31 + v1[i]) & 0xFFFF;
        *q++ = (u8)sum; *q++ = (u8)(sum >> 8);
        CHECK(save_unpack(&e, v1));
        CHECK(e.rtc_offset == -60 && e.countdown_ms == 120000);
        CHECK(e.alarms.a[1].used && e.alarms.a[1].days == WEEKDAYS && e.alarms.a[1].times[0] == 450);
        CHECK(e.alarms.a[1].id == 9 && e.alarms.a[1].label[0] == 0 && !e.reminders.r[0].used);
    }
    n = save_pack(&d, buf);
    /* A byte changed, a blank save: the defaults. */
    buf[40] ^= 1;
    CHECK(!save_unpack(&e, buf) && e.countdown_ms == 300000 && !e.alarms.a[2].used);
    for (int i = 0; i < SAVE_BYTES; i++) buf[i] = 0xFF;
    CHECK(!save_unpack(&e, buf));
}


/* One frame of buttons: what is held, and what was not held the frame before. */
static unsigned ui_prev;
static int list_press(AlarmList *l, Alarms *as, unsigned held, u32 now, int *slot)
{
    int r = list_step(l, as, held, held & ~ui_prev, now, slot);
    ui_prev = held;
    int r2 = list_step(l, as, 0, 0, now, slot);
    ui_prev = 0;
    return r != LIST_NONE ? r : r2;
}
static int edit_press(AlarmEdit *e, unsigned held)
{
    int r = edit_step(e, held, held & ~ui_prev, 0);
    int r2 = edit_step(e, 0, 0, held);
    return r != AE_EDITING ? r : r2;
}

static void test_alarmui(void)
{
    static Alarms as;
    for (int i = 0; i < MAX_ALARMS; i++) as.a[i].used = 0;
    u32 wed = at(2026, 7, 15, 10, 15);
    alarm_new(&as.a[0], 1, 7 * 60);            /* every day */
    alarm_new(&as.a[1], 2, 9 * 60);
    as.a[1].days = 0;                          /* once */
    AlarmList l;
    list_open(&l);
    int slot;
    /* L on a repeating one: off, and the offer; L again takes it. */
    CHECK(list_press(&l, &as, K_L, wed, &slot) == LIST_CHANGED);
    CHECK(!as.a[0].enabled && l.offer > 0);
    CHECK(list_press(&l, &as, K_L, wed, &slot) == LIST_CHANGED);
    CHECK(as.a[0].enabled && as.a[0].skipped == at(2026, 7, 16, 7, 0) && !l.offer);
    /* Off again, the offer let go by: L is plainly on. */
    list_press(&l, &as, K_L, wed, &slot);
    for (int i = 0; i < OFFER_FRAMES; i++) list_step(&l, &as, 0, 0, wed, &slot);
    CHECK(!l.offer);
    list_press(&l, &as, K_L, wed, &slot);
    CHECK(as.a[0].enabled && as.a[0].skipped == 0);
    /* Down, to the one-shot: off without an offer. */
    list_press(&l, &as, K_DOWN, wed, &slot);
    CHECK(list_selected(&l, &as) == 1);
    list_press(&l, &as, K_L, wed, &slot);
    CHECK(!as.a[1].enabled && !l.offer);
    CHECK(list_press(&l, &as, K_A, wed, &slot) == LIST_EDIT && slot == 1);
    CHECK(list_press(&l, &as, K_R, wed, &slot) == LIST_NEW && slot == 2);

    /* The editor. */
    AlarmEdit e;
    edit_open(&e, &as, 0, 0, 0);
    CHECK(e.w.times[0] == 420 && e.field == F_TIME);
    edit_press(&e, K_UP);
    CHECK(e.w.times[0] == 421);
    edit_press(&e, K_A | K_DOWN);
    CHECK(e.w.times[0] == 361);
    CHECK(e.a_alone == 0);
    edit_press(&e, K_RIGHT);                    /* to "a new one" */
    CHECK(e.t == 1);
    edit_press(&e, K_A);                        /* added: an hour after */
    CHECK(e.w.ntimes == 2 && e.w.times[1] == 421);
    edit_press(&e, K_A);                        /* and taken away */
    CHECK(e.w.ntimes == 1);
    edit_press(&e, K_R);
    CHECK(e.field == F_DAYS);
    edit_press(&e, K_A);                        /* Monday out */
    CHECK(e.w.days == (ALL_DAYS & ~2));
    edit_press(&e, K_UP);                       /* back to a preset */
    CHECK(e.w.days == ALL_DAYS);
    edit_press(&e, K_DOWN);
    CHECK(e.w.days == WEEKDAYS);
    edit_press(&e, K_R);
    CHECK(e.field == F_LABEL);
    /* The name: the keyboard, B, H, then OK with START. */
    edit_press(&e, K_A);
    CHECK(e.typing);
    edit_press(&e, K_RIGHT); edit_press(&e, K_A);            /* B */
    edit_press(&e, K_DOWN); edit_press(&e, K_LEFT); edit_press(&e, K_A);   /* H */
    edit_press(&e, K_DOWN); edit_press(&e, K_LEFT); edit_press(&e, K_LEFT);
    edit_press(&e, K_LEFT); edit_press(&e, K_LEFT); edit_press(&e, K_LEFT);
    edit_press(&e, K_LEFT); edit_press(&e, K_A);              /* Ñ */
    edit_press(&e, K_B);                                      /* rubbed out */
    CHECK(e.typing && !strcmp(e.kb.text, "BH"));
    CHECK(edit_press(&e, K_START) == AE_EDITING && !e.typing && !strcmp(e.w.label, "BH"));
    edit_press(&e, K_R);
    edit_press(&e, K_UP);
    CHECK(e.w.snooze == 10);
    edit_press(&e, K_L); edit_press(&e, K_L); edit_press(&e, K_L); edit_press(&e, K_L);
    CHECK(e.field == F_DELETE);
    CHECK(edit_press(&e, K_A) == AE_DELETE);
    CHECK(edit_press(&e, K_START) == AE_SAVE);
    /* A new one has no delete. */
    edit_open(&e, &as, -1, 9, 8 * 60);
    edit_press(&e, K_L);
    CHECK(e.field == F_LIMIT && e.w.id == 9 && e.w.times[0] == 480);

    char buf[24];
    alarm_label(buf, &as.a[0], wed);
    CHECK(!strcmp(buf, "EN 20H45"));
    alarm_note(buf, &as, wed);
    CHECK(!strcmp(buf, "JUE 07:00"));
}


/* ---- reminders: ReminderTest -------------------------------------------- */

static Reminder rm(int y, int mo, int d, int h, int mi, int repeat, int lead)
{
    Reminder r;
    rem_new(&r, 1, y, mo, d, h * 60 + mi);
    r.repeat = (u8)repeat;
    r.lead = (u16)lead;
    return r;
}
#define RM(...) rm(__VA_ARGS__)

static void test_reminders(void)
{
    DateTime t;
    Reminder r = RM(2026, 3, 15, 9, 0, REPEAT_NEVER, 0);
    CHECK(rem_occurs_on(&r, 2026, 3, 15) && !rem_occurs_on(&r, 2027, 3, 15));
    CHECK(!rem_occurs_on(&r, 2026, 4, 15) && !rem_occurs_on(&r, 2026, 3, 16));
    r.repeat = REPEAT_YEARLY;
    CHECK(rem_occurs_on(&r, 2026, 3, 15) && rem_occurs_on(&r, 2030, 3, 15));
    CHECK(!rem_occurs_on(&r, 2025, 3, 15) && !rem_occurs_on(&r, 2027, 4, 15));
    r.repeat = REPEAT_MONTHLY;
    CHECK(rem_occurs_on(&r, 2026, 3, 15) && rem_occurs_on(&r, 2026, 12, 15) && rem_occurs_on(&r, 2027, 1, 15));
    CHECK(!rem_occurs_on(&r, 2026, 2, 15) && !rem_occurs_on(&r, 2026, 4, 16));

    r.repeat = REPEAT_NEVER;
    civil_from_secs(rem_next(&r, at(2026, 6, 1, 12, 0)), &t);
    CHECK(t.year == 2026 && t.month == 3 && t.day == 15);
    r.repeat = REPEAT_YEARLY;
    civil_from_secs(rem_next(&r, at(2026, 6, 1, 12, 0)), &t);
    CHECK(t.year == 2027 && t.month == 3 && t.day == 15);
    civil_from_secs(rem_next(&r, at(2026, 1, 1, 12, 0)), &t);
    CHECK(t.year == 2026);
    r.repeat = REPEAT_MONTHLY;
    civil_from_secs(rem_next(&r, at(2026, 3, 20, 12, 0)), &t);
    CHECK(t.month == 4 && t.day == 15);
    r = RM(2026, 1, 31, 9, 0, REPEAT_MONTHLY, 0);
    civil_from_secs(rem_next(&r, at(2026, 2, 5, 12, 0)), &t);
    CHECK(t.month == 3 && t.day == 31);
    r = RM(2024, 2, 29, 9, 0, REPEAT_YEARLY, 0);
    civil_from_secs(rem_next(&r, at(2026, 6, 1, 12, 0)), &t);
    CHECK(t.year == 2028 && t.month == 2 && t.day == 29);
    int ok = 1;
    for (int rep = REPEAT_WEEKLY; rep <= REPEAT_YEARLY; rep++)
        for (int mo = 1; mo <= 12; mo++) {
            r = RM(2020, 5, 20, 9, 0, rep, 0);
            u32 now = at(2026, mo, 10, 12, 0);
            if (rem_next(&r, now) <= now) ok = 0;
        }
    CHECK(ok);

    r = RM(2026, 3, 15, 9, 0, REPEAT_WEEKLY, 0);
    CHECK(rem_occurs_on(&r, 2026, 3, 22) && rem_occurs_on(&r, 2026, 3, 29) && rem_occurs_on(&r, 2026, 4, 5));
    CHECK(!rem_occurs_on(&r, 2026, 3, 16) && !rem_occurs_on(&r, 2026, 3, 21) && !rem_occurs_on(&r, 2026, 3, 8));
    ok = 1;
    for (int w = 0; w <= 30; w++) {
        int y, mo, d;
        civil_from_days(civil_days(2026, 3, 15) + 7 * w, &y, &mo, &d);
        if (!rem_occurs_on(&r, y, mo, d)) ok = 0;
    }
    CHECK(ok);
    civil_from_secs(rem_next(&r, at(2026, 3, 18, 12, 0)), &t);
    CHECK(t.day == 22 && t.wday == 0 && t.hour == 9);
    r = RM(2026, 12, 27, 9, 0, REPEAT_WEEKLY, 0);
    CHECK(rem_occurs_on(&r, 2027, 1, 3) && !rem_occurs_on(&r, 2027, 1, 2));

    r = RM(2026, 3, 15, 9, 0, REPEAT_YEARLY, 30);
    u32 now = at(2026, 1, 1, 12, 0);
    CHECK(rem_next(&r, now) - rem_ring_at(&r, now) == 1800);
    civil_from_secs(rem_ring_at(&r, now), &t);
    CHECK(t.hour == 8 && t.min == 30);
    r = RM(2026, 3, 15, 9, 0, REPEAT_NEVER, 7 * 24 * 60);
    civil_from_secs(rem_ring_at(&r, now), &t);
    CHECK(t.day == 8 && t.month == 3);
    r = RM(2026, 1, 5, 9, 0, REPEAT_WEEKLY, 24 * 60);
    CHECK(rem_ring_at(&r, at(2026, 1, 10, 12, 0)) == at(2026, 1, 11, 9, 0));
    CHECK(rem_ring_at(&r, at(2026, 1, 11, 9, 1)) == at(2026, 1, 18, 9, 0));
    CHECK(rem_ring_at(&r, at(2026, 1, 12, 8, 0)) == at(2026, 1, 18, 9, 0));
    r = RM(2026, 1, 5, 9, 0, REPEAT_NEVER, 24 * 60);
    CHECK(rem_ring_at(&r, at(2026, 1, 4, 12, 0)) == at(2026, 1, 4, 9, 0));
    r = RM(2026, 3, 15, 9, 0, REPEAT_NEVER, 0);
    CHECK(rem_next(&r, now) == rem_ring_at(&r, now));

    /* The list. */
    static Reminders l;
    for (int i = 0; i < MAX_REMINDERS; i++) l.r[i].used = 0;
    l.r[4] = RM(2026, 12, 26, 18, 0, REPEAT_NEVER, 0);
    l.r[1] = RM(2026, 12, 26, 9, 30, REPEAT_NEVER, 0); l.r[1].id = 2;
    l.r[2] = RM(2026, 12, 5, 9, 0, REPEAT_WEEKLY, 0); l.r[2].id = 3; l.r[2].rings = 0;
    int idx[8];
    CHECK(rems_on_day(&l, 2026, 12, 26, idx, 8) == 3 && idx[0] == 2 && idx[1] == 1 && idx[2] == 4);
    u32 mor, eve;
    rems_month(&l, 2026, 12, &mor, &eve);
    CHECK(mor == ((1u << 4) | (1u << 11) | (1u << 18) | (1u << 25)) && eve == 1u << 25);
    u32 when;
    CHECK(rems_next_ring(&l, at(2026, 12, 26, 10, 0), &when) == 4 && when == at(2026, 12, 26, 18, 0));
    CHECK(rems_next_ring(&l, at(2026, 12, 26, 19, 0), &when) == -1);
    CHECK(rems_next_id(&l) == 4);
    CHECK(!rems_purge(&l, at(2027, 12, 1, 0, 0)));
    CHECK(rems_purge(&l, at(2027, 12, 28, 0, 0)) && !l.r[4].used && l.r[2].used);
}

/* ---- the digital face's mechanisms -------------------------------------- */

static void test_digital(void)
{
    /* A leaf: upright, then over, landing at 0.64 and coming up off it
     * twice, lower each time, never past its stop. */
    CHECK(digital_leaf_angle(0, 640) == 0 && digital_leaf_angle(640, 640) == 180 * 256);
    int top = 0, ok = 1;
    for (int t = 0; t <= 640; t += 5) {
        int a = digital_leaf_angle(t, 640);
        if (a > 180 * 256) ok = 0;
        if (t < 400 && a < top) ok = 0;            /* falling, it only falls */
        if (a > top) top = a;
    }
    CHECK(ok);
    CHECK(digital_leaf_angle(410, 640) > 179 * 256);           /* landed */
    int least = 180 * 256;
    for (int t = 420; t <= 640; t += 2) if (digital_leaf_angle(t, 640) < least) least = digital_leaf_angle(t, 640);
    CHECK(least < 175 * 256 && least > 160 * 256);             /* and up off it, a little */
    /* A drum goes six or seven per cent past and comes back. */
    int most = 0;
    for (int t = 0; t <= 520; t += 4) if (digital_drum_turn(t, 520) > most) most = digital_drum_turn(t, 520);
    CHECK(most >= 256 * 105 / 100 && most <= 256 * 108 / 100);
    CHECK(digital_drum_turn(0, 520) == 0 && digital_drum_turn(520, 520) == 256);
    /* The shutter only goes forward, slow at both ends. */
    ok = 1;
    for (int t = 1; t <= 540; t++) if (digital_sweep(t, 540) < digital_sweep(t - 1, 540)) ok = 0;
    CHECK(ok && digital_sweep(0, 540) == 0 && digital_sweep(540, 540) == 65536);
    CHECK(digital_sweep(54, 540) < 65536 / 20 && digital_sweep(270, 540) == 32768);
    /* The cells sit in a row, the seconds small at the end, inside the screen. */
    for (int i = 0; i < DCELLS; i++) {
        Rect c = digital_cell(i);
        CHECK(c.x0 >= 0 && c.x1 <= SCR_W && c.y0 >= 0);
        if (i) CHECK(c.x0 > digital_cell(i - 1).x1);
    }
    CHECK(digital_cell(4).y1 == digital_cell(0).y1);
}

/* ---- places and their clocks -------------------------------------------- */

static const Place *place_named(const char *name)
{
    for (int i = 0; i < PLACE_COUNT; i++) if (!strcmp(PLACES[i].name, name)) return &PLACES[i];
    return 0;
}

/* The offset a minute before and a minute after a change, UTC. */
static int changes(const char *name, int y, int m, int d, int h, int mi, int before, int after)
{
    const Place *p = place_named(name);
    DateTime t = {y, m, d, h, mi, 0, 0};
    long long at = civil_to_secs(&t);
    return p && place_offset_utc(p, at - 60) == before && place_offset_utc(p, at + 60) == after;
}

static void test_place(void)
{
    CHECK(!strcmp(PLACES[PLACE_HOME].name, "MADRID"));
    /* 2026's changes, from the IANA database, in UTC. */
    CHECK(changes("MADRID", 2026, 3, 29, 1, 0, 60, 120));
    CHECK(changes("MADRID", 2026, 10, 25, 1, 0, 120, 60));
    CHECK(changes("LONDRES", 2026, 3, 29, 1, 0, 0, 60));
    CHECK(changes("NUEVA YORK", 2026, 3, 8, 7, 0, -300, -240));
    CHECK(changes("NUEVA YORK", 2026, 11, 1, 6, 0, -240, -300));
    CHECK(changes("LOS ÁNGELES", 2026, 3, 8, 10, 0, -480, -420));
    CHECK(changes("SÍDNEY", 2026, 4, 4, 16, 0, 660, 600));
    CHECK(changes("SÍDNEY", 2026, 10, 3, 16, 0, 600, 660));
    CHECK(changes("AUCKLAND", 2026, 4, 4, 14, 0, 780, 720));
    CHECK(changes("AUCKLAND", 2026, 9, 26, 14, 0, 720, 780));
    CHECK(changes("SANTIAGO", 2026, 4, 5, 3, 0, -180, -240));
    CHECK(changes("SANTIAGO", 2026, 9, 6, 4, 0, -240, -180));
    CHECK(changes("EL CAIRO", 2026, 4, 23, 22, 0, 120, 180));
    CHECK(changes("EL CAIRO", 2026, 10, 29, 21, 0, 180, 120));
    CHECK(changes("TOKIO", 2026, 7, 1, 0, 0, 540, 540));
    CHECK(changes("KATMANDÚ", 2026, 1, 1, 0, 0, 345, 345));
    /* Local to UTC, summer and winter; the hour shown twice is the first. */
    const Place *mad = place_named("MADRID");
    DateTime w = {2026, 12, 26, 12, 0, 0, 0}, su = {2026, 7, 1, 12, 0, 0, 0};
    CHECK(place_to_utc(mad, civil_to_secs(&w)) == (long long)civil_to_secs(&w) - 3600);
    CHECK(place_to_utc(mad, civil_to_secs(&su)) == (long long)civil_to_secs(&su) - 7200);
    DateTime twice = {2026, 10, 25, 2, 30, 0, 0};
    CHECK(place_to_utc(mad, civil_to_secs(&twice)) == (long long)civil_to_secs(&twice) - 7200);
    DateTime first = {2000, 1, 1, 0, 30, 0, 0};
    CHECK(place_to_utc(mad, civil_to_secs(&first)) == -1800);
    /* Every place on the Earth, named in the font's letters. */
    int ok = 1;
    for (int i = 0; i < PLACE_COUNT; i++) {
        const Place *p = &PLACES[i];
        if (p->lat < -9000 || p->lat > 9000 || p->lon < -18000 || p->lon > 18000) ok = 0;
        if (p->std % 15 || p->std < -720 || p->std > 840 || text_width(p->name, FONT_5X7) > 78) ok = 0;
    }
    CHECK(ok);
    char buf[16];
    place_fmt_lat(buf, 4042);
    CHECK(!strcmp(buf, "40°25'N"));
    place_fmt_lon(buf, -370);
    CHECK(!strcmp(buf, "3°42'O"));
    place_fmt_lon(buf, 15121);
    CHECK(!strcmp(buf, "151°12'E"));
}

/* ---- the Sun ------------------------------------------------------------- */

static long long utc_of(int y, int m, int d, int h)
{
    DateTime t = {y, m, d, h, 0, 0, 0};
    return civil_to_secs(&t);
}

static int near(double a, double b, double tol) { return fabs(a - b) <= tol; }

static void test_sun(void)
{
    /* Android's Ephemeris, run in Python at these instants; NOAA's agrees
     * to 0.003 degrees and 0.05 minutes. */
    SunDay s = sun_at(utc_of(2026, 12, 26, 12));
    CHECK(near(s.dec, -23.3517, 0.001) && near(s.eot, -0.524, 0.002));
    s = sun_at(utc_of(2026, 6, 21, 12));
    CHECK(near(s.dec, 23.4358, 0.001) && near(s.eot, -1.806, 0.002));
    s = sun_at(utc_of(2026, 11, 3, 12));
    CHECK(near(s.dec, -15.1489, 0.001) && near(s.eot, 16.475, 0.002));
    s = sun_at(utc_of(2026, 2, 11, 12));
    CHECK(near(s.dec, -13.9233, 0.001) && near(s.eot, -14.181, 0.002));
    s = sun_at(utc_of(2000, 1, 1, 12));
    CHECK(near(s.dec, -23.0335, 0.001) && near(s.eot, -3.282, 0.002));
    s = sun_at(utc_of(2099, 7, 4, 0));
    CHECK(near(s.dec, 22.8472, 0.001) && near(s.eot, -4.581, 0.002));
    /* Madrid at noon UTC: before its solar noon, 26 degrees up. */
    s = sun_at(utc_of(2026, 12, 26, 12));
    double ha = sun_hour_angle(utc_of(2026, 12, 26, 12), -3.70, s.eot);
    CHECK(near(ha, -3.8310, 0.001));
    CHECK(near(sun_altitude(40.42, ha, s.dec), 26.1286, 0.001));
    /* Sunrise and sunset; the almanac's are 08:37 and 17:55. */
    int rise, set;
    CHECK(sun_rise_set(40.42, -3.70, s, 60, &rise, &set) && rise == 8 * 60 + 37 && set == 17 * 60 + 54);
    s = sun_at(utc_of(2026, 6, 21, 10));
    CHECK(sun_rise_set(40.42, -3.70, s, 120, &rise, &set) && rise == 6 * 60 + 45 && set == 21 * 60 + 48);
    CHECK(!sun_rise_set(78.22, 15.65, s, 120, &rise, &set));            /* the midnight sun */
    s = sun_at(utc_of(2026, 12, 26, 2));
    CHECK(sun_rise_set(-33.87, 151.21, s, 660, &rise, &set) && rise == 5 * 60 + 43 && set == 20 * 60 + 7);
    CHECK(near(sun_hour_angle(-1800, 0, 0), 172.5, 1e-9));              /* before 2000 */
}

#undef at
static double turn_diff(double a, double b)      /* a - b, in degrees, -180..180 */
{
    double d = (a - b) * 180.0 / 3.14159265358979;
    return d - 360.0 * floor((d + 180.0) / 360.0);
}

static void test_nocturnal(void)
{
    CHECK(noct_nightness(0.0) == 0.0);
    CHECK(noct_nightness(-2.0) == 0.0);
    CHECK(noct_nightness(-10.0) == 1.0);
    CHECK(noct_nightness(-30.0) == 1.0);
    CHECK(fabs(noct_nightness(-6.0) - 0.5) < 1e-9);
    /* GMST at J2000.0, 2000-01-01 12:00 UT: 280.46°. */
    CHECK(fabs(noct_gmst(43200) * 180.0 / 3.14159265358979 - 280.4606) < 0.01);
    /* A sidereal day later, the same again. */
    CHECK(fabs(turn_diff(noct_gmst(43200 + 86164), noct_gmst(43200))) < 0.01);
    /* The sky turns round the pole: anticlockwise facing north, clockwise
     * facing south, a quarter in six sidereal hours. */
    long long t0 = (long long)civil_days(2026, 12, 26) * 86400 + 21 * 3600;
    NightSky n = {t0, 40.42, -3.70, 21.0, -23.4}, n6 = n;
    n6.utc += 21541;
    CHECK(fabs(turn_diff(noct_arm(&n6), noct_arm(&n)) + 90.0) < 0.5);
    NightSky s = {t0, -33.87, 151.21, 21.0, -23.4}, s6 = s;
    s6.utc += 21541;
    CHECK(fabs(turn_diff(noct_arm(&s6), noct_arm(&s)) - 90.0) < 0.5);
    /* Madrid, the 26th of December at 21:00 UTC: Dubhe is east of the
     * pole, low, the arm about three o'clock (the host's sol_noche). */
    double a = noct_arm(&n) * 180.0 / 3.14159265358979;
    CHECK(a > 60.0 && a < 120.0);
}

/* The orrery against dates from the almanac: at an opposition or an
 * inferior conjunction two planets share a heliocentric longitude; at a
 * full moon the Moon stands where the Earth does, seen from the Sun. */
static double orr_at(int y, int mo, int d, int h, int mi, int body)
{
    DateTime t = {y, mo, d, h, mi, 0, 0};
    OrrerySky s;
    orrery_sky((long long)civil_to_secs(&t), &s);
    return s.lon[body];
}

static double orr_apart(double a, double b)
{
    double d = fmod(a - b + 540.0, 360.0) - 180.0;
    return d < 0 ? -d : d;
}

/* The summer time kept: Madrid's clock goes on at 02:00 on the last
 * Sunday of March and back at 03:00 on the last of October, once. */
static void test_zone(void)
{
    const Place *m = &PLACES[PLACE_HOME];
    DateTime a = {2027, 3, 28, 1, 59, 0, 0}, b = {2027, 3, 28, 2, 0, 0, 0};
    DateTime c = {2027, 10, 31, 2, 59, 0, 0}, d = {2027, 10, 31, 3, 0, 0, 0};
    int want;
    CHECK(place_zone_fix(m, civil_to_secs(&a), 60, &want) == 0 && want == 60);
    CHECK(place_zone_fix(m, civil_to_secs(&b), 60, &want) == 60 && want == 120);
    CHECK(place_zone_fix(m, civil_to_secs(&b) + 3600, 120, &want) == 0);
    CHECK(place_zone_fix(m, civil_to_secs(&c), 120, &want) == 0);
    CHECK(place_zone_fix(m, civil_to_secs(&d), 120, &want) == -60 && want == 60);
    /* Moved back to 02:00, in winter now: not again. */
    CHECK(place_zone_fix(m, civil_to_secs(&d) - 3600, 60, &want) == 0);
    CHECK(place_zone_fix(m, civil_to_secs(&d) - 3600 + 59 * 60, 60, &want) == 0);
    CHECK(place_zone_of(m, civil_to_secs(&a)) == 60);
    CHECK(place_zone_of(m, civil_to_secs(&b) + 3600) == 120);
    /* The save keeps it. */
    static SaveData s1, s2;
    static u8 buf[SAVE_BYTES];
    save_defaults(&s1);
    CHECK(s1.rtc_zone == ZONE_UNKNOWN);
    s1.rtc_zone = -300;
    save_pack(&s1, buf);
    CHECK(save_unpack(&s2, buf) && s2.rtc_zone == -300);
}

static void test_orrery(void)
{
    /* The Earth at J2000, opposite the Sun's 280.46°. */
    CHECK(orr_apart(orr_at(2000, 1, 1, 12, 0, OR_EARTH), 100.46) < 0.5);
    /* Mars at opposition, 16 Jan 2025 02:38 UTC. */
    CHECK(orr_apart(orr_at(2025, 1, 16, 2, 38, OR_MARS), orr_at(2025, 1, 16, 2, 38, OR_EARTH)) < 0.3);
    /* Venus between us and the Sun, 23 Mar 2025 01:00 UTC. */
    CHECK(orr_apart(orr_at(2025, 3, 23, 1, 0, OR_VENUS), orr_at(2025, 3, 23, 1, 0, OR_EARTH)) < 0.3);
    /* Jupiter at opposition, 7 Dec 2024 21:00 UTC. */
    CHECK(orr_apart(orr_at(2024, 12, 7, 21, 0, OR_JUPITER), orr_at(2024, 12, 7, 21, 0, OR_EARTH)) < 0.3);
    /* Full moon, 24 Dec 2026 01:28 UTC. */
    CHECK(orr_apart(orr_at(2026, 12, 24, 1, 28, OR_MOON), orr_at(2026, 12, 24, 1, 28, OR_EARTH)) < 0.5);
    /* New moon, 9 Dec 2026 00:52 UTC: the Moon where the Sun is. */
    CHECK(orr_apart(orr_at(2026, 12, 9, 0, 52, OR_MOON), orr_at(2026, 12, 9, 0, 52, OR_EARTH) + 180) < 0.5);
    /* Neptune's year, and Mercury's. */
    double t0 = sun_centuries(0);
    double n0 = orrery_longitude(OR_NEPTUNE, t0), n1 = orrery_longitude(OR_NEPTUNE, t0 + 164.8 / 100);
    CHECK(orr_apart(n0, n1) < 2.5);
    CHECK(orr_apart(orrery_longitude(OR_MERCURY, t0), orrery_longitude(OR_MERCURY, t0 + 87.969 / 36525)) < 2.0);
    /* An alignment, as Android's: fewer than three is none. */
    OrrerySky s;
    orrery_sky(0, &s);
    int n = 0;
    for (int b = 0; b < 8; b++) n += (s.aligned >> b) & 1;
    CHECK(n == 0 || n >= 3);
}

static void test_hemisphere(void)
{
    /* The hours round the rim: noon under the sun, on the right; six in
     * the evening a quarter turn anticlockwise from over the north pole,
     * clockwise from under the south. */
    CHECK(fabs(hemi_bearing(HEMI_NORTH, 12.0)) < 1e-9);
    CHECK(fabs(hemi_bearing(HEMI_NORTH, 18.0) - 90.0) < 1e-9);
    CHECK(fabs(hemi_bearing(HEMI_SOUTH, 18.0) + 90.0) < 1e-9);
    CHECK(fabs(fabs(hemi_bearing(HEMI_NORTH, 0.0)) - 180.0) < 1e-9);
    double o[3];
    hemi_project(HEMI_NORTH, 90.0, 0.0, o);                  /* the pole, the middle */
    CHECK(fabs(o[0]) < 1e-9 && fabs(o[1]) < 1e-9 && o[2] > 0.99);
    hemi_project(HEMI_NORTH, 0.0, 90.0, o);                  /* east of the sun: up */
    CHECK(fabs(o[0]) < 1e-9 && fabs(o[1] + 1.0) < 1e-9);
    hemi_project(HEMI_SOUTH, 0.0, 90.0, o);                  /* and from under, down */
    CHECK(fabs(o[1] - 1.0) < 1e-9);
    hemi_project(HEMI_SOUTH, 40.0, 0.0, o);                  /* the north round the back */
    CHECK(o[2] < 0);
    hemi_project(HEMI_GLOBE, 0.0, 0.0, o);                   /* under the sun: the right edge */
    CHECK(fabs(o[0] - 1.0) < 1e-9 && fabs(o[2]) < 1e-9);
    hemi_project(HEMI_GLOBE, 0.0, -90.0, o);                 /* six in the morning faces you */
    CHECK(o[2] > 0.9);
    CHECK(fabs(hemi_cos_zenith(-23.4, 0.0, -23.4) - 1.0) < 1e-9);
    CHECK(fabs(hemi_cos_zenith(0.0, 90.0, 0.0)) < 1e-9);
    /* Madrid at one in the afternoon, the 26th of December: noon in
     * Greenwich, the sun over the meridian near it and over the tropic of
     * Capricorn; in Madrid it is a quarter of an hour before its noon. */
    DateTime t = {2026, 12, 26, 13, 0, 0, 6};
    Earth e;
    EarthPanel pn;
    hemi_sky(&PLACES[0], civil_to_secs(&t), sun_at(civil_days(2026, 12, 26) * 86400LL + 43200), HEMI_NORTH, &e, &pn);
    CHECK(fabs(e.sub_lon) < 1.0 && fabs(e.sub_lat + 23.4) < 0.3);
    CHECK(abs(pn.solar - (12 * 60 - 15)) <= 2);
    CHECK(pn.clock == 13 * 3600 && e.month == 12);
    CHECK(fabs(e.zone_lon - 15.0) < 1e-9);
}

int main(void)
{
    test_place();
    test_sun();
    test_nocturnal();
    test_hemisphere();
    test_orrery();
    test_zone();
    test_digital();
    test_reminders();
    test_alarmui();
    test_save();
    test_alarms();
    test_stopwatch();
    test_countdown();
    test_civil();
    test_setclock();
    test_spring();
    test_wind();
    printf("%d checks, %d failed\n", checks, failures);
    return failures != 0;
}
