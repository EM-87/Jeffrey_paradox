/* tests/test_core.c — the platform-free core, on the host.
 *
 *   make test
 */
#include <stdio.h>
#include "../src/civil.h"
#include "../src/setclock.h"
#include "../src/keys.h"
#include "../src/wind.h"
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

int main(void)
{
    test_civil();
    test_setclock();
    test_spring();
    test_wind();
    printf("%d checks, %d failed\n", checks, failures);
    return failures != 0;
}
