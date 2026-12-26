/* tests/test_core.c — the platform-free core, on the host.
 *
 *   make test
 */
#include <stdio.h>
#include "../src/civil.h"
#include "../src/setclock.h"
#include "../src/keys.h"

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

int main(void)
{
    test_civil();
    test_setclock();
    printf("%d checks, %d failed\n", checks, failures);
    return failures != 0;
}
