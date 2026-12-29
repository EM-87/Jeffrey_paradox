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
#include "../src/nextring.h"
#include "../src/reminder.h"
#include "../src/digital.h"
#include "../src/place.h"
#include "../src/sun.h"
#include "../src/nocturnal.h"
#include "../src/hemisphere.h"
#include "../src/orrery.h"
#include "../src/flight.h"
#include "../src/deepsays.h"
#include "../src/deeptime.h"
#include "../src/song.h"
#include "../src/organ.h"
#include "../src/placeui.h"
#include "../src/helloui.h"
#include "../src/world.h"
#include "../src/around.h"
#include "../src/worldmap.h"
#include "../src/ball.h"
#include "../src/swing.h"
#include <math.h>
#include "../src/render.h"
#include "../src/shape.h"
#include "../src/text.h"
#include "../src/form.h"
#include "../src/words.h"
#include "../src/sand.h"
#include "../src/screens.h"
#include "../src/charts.h"
#include "../src/settings.h"
#include "../src/napui.h"
#include "../src/sundial.h"
#include "../src/daynight.h"
#include "../src/skyevents.h"
#include "../src/keyboard.h"
#include "../src/remindui.h"
#include "../src/calendar.h"
#include "../src/bells.h"
#include "../src/mix.h"
#include "../src/newyear.h"
#include "../src/nighttab.h"
#include "../src/snowfall.h"
#include "../src/dawn.h"
#include "../src/mission.h"
#include "../src/moon.h"
#include "../src/latin.h"
#include "../src/lunation.h"
#include "../src/beside.h"
#include <string.h>
#include <stdlib.h>
#include <sys/mman.h>
#include <sys/wait.h>
#include <unistd.h>

static int failures, checks;
#define CHECK(cond) do { checks++; if (!(cond)) { failures++; \
    printf("FAIL %s:%d: %s\n", __FILE__, __LINE__, #cond); } } while (0)

/* What the notes say, where the cartridge would keep it. */
static char texts[NOTE_TEXTS + 1][NOTE_BYTES];
static void text_fetch(int k, char out[NOTE_BYTES]) { memcpy(out, texts[k], NOTE_BYTES); }
static void text_store(int k, const char *s) { snprintf(texts[k], NOTE_BYTES, "%s", s); }

static u32 at(int y, int mo, int d, int h, int mi, int s)
{
    DateTime t = {y, mo, d, h, mi, s, 0};
    return civil_to_secs(&t);
}

static long long utc_of(int y, int m, int d, int h)
{
    DateTime t = {y, m, d, h, 0, 0, 0};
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

    /* The calendar people went by: the Thursday after which came a Friday
     * eleven days on; the ides of March; and Kepler's day of Creation. And
     * every day from there on is the one after the one before. */
    static const struct { int day, y, m, d, wday; } WAS[] = {
        {-152384, 1582, 10, 15, 5}, {-152385, 1582, 10, 4, 4}, {-746119, -43, 3, 15, 3}, {-2188360, -3992, 7, 24, 0},
        {-730121, 1, 1, 1, 6}, {-730122, 0, 12, 31, 5}, {0, 2000, 1, 1, 6}};
    for (unsigned i = 0; i < sizeof WAS / sizeof *WAS; i++) {
        int y, m, d;
        history_from_days(WAS[i].day, &y, &m, &d);
        CHECK(y == WAS[i].y && m == WAS[i].m && d == WAS[i].d);
        CHECK(civil_weekday(WAS[i].day) == WAS[i].wday);
    }
    ok = 1;
    int y0, m0, d0;
    history_from_days(-2189001, &y0, &m0, &d0);
    for (int z = -2189000; z < -150000; z++) {
        int y, m, d, leap = (y0 & 3) == 0;
        static const u8 LONG[12] = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
        history_from_days(z, &y, &m, &d);
        if (z == -152384) ok &= y == 1582 && m == 10 && d == 15;
        else if (d == 1) ok &= d0 == LONG[m0 - 1] + (m0 == 2 && leap) && (m == m0 + 1 ? y == y0 : m == 1 && m0 == 12 && y == y0 + 1);
        else ok &= d == d0 + 1 && m == m0 && y == y0;
        y0 = y; m0 = m; d0 = d;
    }
    CHECK(ok);
}

/* ---- time, wound ------------------------------------------------------------------- */

#define ENDLESS ((s64)3000000 * A_DAY)
/* So many milliseconds of it, by pictures of 33; how far it gets. */
static double fly(Flight *f, int ms, int way)
{
    flight_wound(f, way);
    for (int t = 0; t < ms; t += 33) flight_step(f, 33, flight_centuries(f->held), -ENDLESS, ENDLESS);
    return (double)f->at / A_DAY;
}
/* And until it is still: ms. */
static int lands(Flight *f)
{
    int ms = 0;
    flight_wound(f, 0);
    while (f->how != FLY_STILL && ms < 60000) { flight_step(f, 33, flight_centuries(f->held), -ENDLESS, ENDLESS); ms += 33; }
    return ms;
}

static void test_flight(void)
{
    /* A tap is a day, and three of them three, however close; back as well. */
    Flight f = {0};
    fly(&f, 60, 1);
    CHECK(lands(&f) < 300 && f.at == A_DAY && !f.speed);
    for (int i = 0; i < 3; i++) { fly(&f, 60, 1); fly(&f, 40, 0); }
    lands(&f);
    CHECK(f.at == 4 * A_DAY);
    for (int i = 0; i < 6; i++) { fly(&f, 40, -1); fly(&f, 40, 0); }
    lands(&f);
    CHECK(f.at == -2 * A_DAY);
    /* From the middle of a day, to a whole one. */
    f = (Flight){.at = 5 * A_DAY + 30000};
    fly(&f, 60, 1);
    lands(&f);
    CHECK(f.at == 6 * A_DAY);
    /* Held, the longer the faster; and let go of, it goes on: the longer the
     * faster it went, and never past what was coming, to a whole day. */
    double before = 0;
    int last = 0;
    for (int ms = 600; ms <= 9600; ms += 1000) {
        for (int way = -1; way <= 1; way += 2) {
            f = (Flight){0};
            double held = fly(&f, ms, way) * way, speed = f.speed * way;
            CHECK(held > 0 && speed > 0);
            int took = lands(&f);
            double all = (double)f.at / A_DAY * way;
            CHECK(!(f.at & (A_DAY - 1)) && !f.speed && all > held && took < 6000);
            /* So many seconds as at that speed, at the most. */
            CHECK(all - held < speed * 1.5 + 2);
            if (way > 0) {
                CHECK(all > before * 1.5 && took >= last - 200);
                before = all;
                last = took;
            }
        }
    }
    CHECK(before > 365 * 1500);
    /* It slows down all the way there, and gets faster all the while it is held. */
    f = (Flight){0};
    float v = 0;
    int ok = 1;
    flight_wound(&f, 1);
    for (int t = 0; t < 5000; t += 33) {
        flight_step(&f, 33, flight_centuries(f.held), -ENDLESS, ENDLESS);
        if (f.how == FLY_HELD) { ok &= f.speed >= v; v = f.speed; }
    }
    flight_wound(&f, 0);
    while (f.how != FLY_STILL) { flight_step(&f, 33, flight_centuries(f.held), -ENDLESS, ENDLESS); ok &= f.speed <= v * 1.001f; v = f.speed; }
    CHECK(ok);
    /* The other way, it brakes first. */
    f = (Flight){0};
    fly(&f, 3000, 1);
    s64 at = f.at;
    flight_wound(&f, -1);
    flight_step(&f, 33, flight_centuries(f.held), -ENDLESS, ENDLESS);
    CHECK(f.at > at && f.speed > 0);
    fly(&f, 1500, -1);
    CHECK(f.speed < 0);
    /* To anywhere there is, by itself, in a few seconds and to the point: and
     * to a chord slowly at the end. */
    static const double FAR[] = {1, 3.25, 30, 365, 17.4 * 365, -1900.0 * 365, 2100000};
    for (unsigned i = 0; i < sizeof FAR / sizeof *FAR; i++) {
        s64 goal = (s64)(FAR[i] * A_DAY);
        f = (Flight){0};
        flight_to(&f, goal, FLY_THERE);
        CHECK(lands(&f) < 9000 && f.at == goal);
        f = (Flight){0};
        flight_to(&f, goal, FLY_CHORD);
        int took = lands(&f);
        CHECK(took < 16500 && f.at == goal && (FAR[i] < 40 || took > 10000));
        f = (Flight){0};
        flight_to(&f, goal, FLY_SHADOW);
        CHECK(lands(&f) < 12000 && f.at == goal);
    }
    /* And no further than there is. */
    f = (Flight){0};
    flight_wound(&f, 1);
    for (int t = 0; t < 9000; t += 33) flight_step(&f, 33, 1e6f, -10 * A_DAY, 1000 * A_DAY);
    CHECK(f.at == 1000 * A_DAY);
}

/* ---- what the planets sing ------------------------------------------------------- */

static void test_song(void)
{
    /* The twenty, in order, the six in one chord on the day it is said and
     * not two days off; what each is, and the next after it. */
    static const struct { u8 on, minor; } NAME[CHORDS] = {
        {0, 0}, {0, 0}, {0, 0}, {4, 1}, {4, 1}, {4, 0}, {4, 1}, {4, 1}, {4, 0}, {4, 0},
        {4, 0}, {4, 0}, {4, 1}, {4, 1}, {4, 0}, {4, 1}, {4, 1}, {4, 1}, {4, 1}, {1, 1}};
    Song s;
    Part p;
    for (int k = 0; k < CHORDS; k++) {
        s64 day = song_chord(k);
        int minor, on = song_chord_name(k, &minor);
        CHECK(on == NAME[k].on && minor == NAME[k].minor);
        CHECK(!k || song_chord(k - 1) < day);
        song_at(&s, day, 0, 16, SING_ALL, &p);
        CHECK(s.chord == k && s.off < CENTS(8.0) && s.off > 0);
        for (int i = 0; i < PIPES; i++) CHECK(s.share[i] > 250 && p.open[i] == 16384 && p.note[i] == song_note(i, day));
        CHECK(p.bright > 16000);
        song_at(&s, day + 2 * 65536, 0, 16, SING_ALL, &p);
        CHECK(s.chord < 0 || k == 3);                        /* that one has another a week later */
        CHECK(song_chord_after(day) == (k + 1) % CHORDS && song_chord_after(day - 3 * 65536) == k);
    }
    /* Each of them, as near its middle and as far from it as its orbit is
     * lopsided: Kepler's own table, cents from the lowest to the highest. */
    static const double WIDE[PIPES] = {386, 336, 648, 116, 47, 1444};
    for (int i = 0; i < PIPES; i++) {
        int low = 1 << 30, high = -(1 << 30);
        double sum = 0;
        for (int d = 0; d < 11000; d += 3) {
            int n = song_note(i, (s64)d * 65536);
            low = n < low ? n : low;
            high = n > high ? n : high;
            sum += n;
        }
        CHECK(fabs((high - low) / 873.81333 - WIDE[i]) < WIDE[i] / 25 + 4);
        CHECK(low < song_middle(i, 0) && high > song_middle(i, 0));
        (void)sum;
    }
    /* Faster, they hum: the quick ones first, and in the end all of them. */
    int heard = PIPES;
    for (float pace = 1; pace < 400000; pace *= 1.5f) {
        song_at(&s, 0, pace, 33, SING_ALL, &p);
        int own = 0;
        for (int i = 0; i < PIPES; i++) {
            own += p.open[i] > 16000;
            CHECK(p.open[i] >= 16384 * 55 / 100 - 1 && p.open[i] <= 16384);
            if (i) CHECK(p.open[i] <= p.open[i - 1] + 330 || i == SING_VENUS || i == SING_EARTH);
        }
        CHECK(own <= heard);
        heard = own;
    }
    CHECK(!heard);
    for (int i = 0; i < PIPES; i++) CHECK(p.note[i] == song_middle(i, 0));
    /* Those that are not there are silent, and in tune with nobody. */
    song_at(&s, song_chord(17), 0, 16, 3u << SING_SATURN, &p);
    CHECK(!p.open[SING_EARTH] && p.open[SING_SATURN] && !s.share[SING_SATURN] && s.chord < 0);
}

/* The organ, run as the mixer does: what it gives, of 256 an eighth of a bit. */
static int organ_loudest(Organ *o, int lots)
{
    int acc[MIX_N], most = 0;
    for (int n = 0; n < lots; n++) {
        for (int k = 0; k < MIX_N; k++) acc[k] = 0;
        organ_run(o, acc);
        for (int k = 0; k < MIX_N; k++) { int a = abs(acc[k]); if (a > most) most = a; }
    }
    return most;
}

static void test_organ(void)
{
    static short church[ECHO_ROOM];
    static Organ o;
    Song s;
    Part p;
    /* A chord at three quarters in the church: within what there is, once it
     * has filled, with all the glasses over it; and it comes to an end. */
    song_at(&s, song_chord(17), 0, 16, SING_ALL, &p);
    p.loud = p.loud * 3 / 4;
    o.room = church;
    organ_sing(&o, &p);
    int most = organ_loudest(&o, 1000);
    CHECK(most > 60 * 256 && most < 128 * 256);
    organ_glasses(&o, 8, 0, 95, 256);
    most = organ_loudest(&o, 200);
    CHECK(most < 140 * 256);
    organ_rest(&o, 100);
    CHECK(organ_loudest(&o, 128) > 256);
    organ_loudest(&o, 900);
    CHECK(!o.on && organ_loudest(&o, 1) == 0);
    /* Sent away, it is gone in no time, and the church with it. */
    o.room = church;
    organ_sing(&o, &p);
    organ_loudest(&o, 100);
    organ_hush(&o);
    organ_loudest(&o, 5);
    CHECK(!o.on && !o.room && organ_loudest(&o, 1) == 0);
    /* Glasses alone, out in the open. */
    organ_glasses(&o, 3, 1, 95, 256);
    CHECK(o.on && organ_loudest(&o, 60) > 10 * 256);
    organ_loudest(&o, 900);
    CHECK(!o.on);
}

/* Holds a set of buttons for n frames; returns the last result. */
static int hold(SetClock *s, unsigned keys, int frames)
{
    int r = SC_EDITING;
    for (int i = 0; i < frames; i++) r = setclock_step(s, keys, i == 0 ? keys : 0);
    setclock_step(s, 0, 0);
    return r;
}

static void on_minutes(SetClock *s, u32 secs)
{
    setclock_open(s, secs);
    hold(s, K_DOWN, 1);
}

static void test_setclock(void)
{
    SetClock s;
    u32 t0 = at(2026, 12, 26, 10, 9, 30);
    setclock_open(&s, t0);
    CHECK(s.secs == at(2026, 12, 26, 10, 9, 0) && s.f.at == SC_HOUR);

    /* Down and up from field to field, left and right what each says: the
     * hour; the minutes, and the hour with them past sixty. */
    hold(&s, K_RIGHT, 1);
    CHECK(s.secs == at(2026, 12, 26, 11, 9, 0));
    hold(&s, K_DOWN, 1);
    CHECK(s.f.at == SC_MINUTE);
    hold(&s, K_LEFT, 1);
    CHECK(s.secs == at(2026, 12, 26, 11, 8, 0));
    for (int i = 0; i < 10; i++) hold(&s, K_LEFT, 1);
    CHECK(s.secs == at(2026, 12, 26, 10, 58, 0));
    for (int i = 0; i < 10; i++) hold(&s, K_RIGHT, 1);
    /* The day, the month and the year: A is on to the next as well. */
    hold(&s, K_A, 1);
    CHECK(s.f.at == SC_DAY);
    hold(&s, K_RIGHT, 1);
    CHECK(s.secs == at(2026, 12, 27, 11, 8, 0));
    hold(&s, K_DOWN, 1);
    CHECK(s.f.at == SC_MONTH);
    hold(&s, K_RIGHT, 1);
    CHECK(s.secs == at(2027, 1, 27, 11, 8, 0));
    hold(&s, K_A, 1);
    hold(&s, K_RIGHT, 1);
    CHECK(s.f.at == SC_YEAR && s.secs == at(2028, 1, 27, 11, 8, 0));
    hold(&s, K_A, 1);
    CHECK(s.f.at == SC_YEAR);                    /* for A the last one is the last, */
    hold(&s, K_LEFT, 1);
    hold(&s, K_UP, 1);
    hold(&s, K_LEFT, 1);
    hold(&s, K_UP, 1);
    hold(&s, K_LEFT, 1);
    CHECK(s.f.at == SC_DAY && s.secs == at(2026, 12, 26, 11, 8, 0));
    hold(&s, K_UP, 1);
    hold(&s, K_UP, 1);
    CHECK(s.f.at == SC_HOUR);
    hold(&s, K_UP, 1);
    CHECK(s.f.at == SC_YEAR);                    /* and for the cross the first comes after it, */
    hold(&s, K_UP, 200);
    CHECK(s.f.at == SC_HOUR);                    /* but not by holding it */
    /* The shoulders do nothing. */
    hold(&s, K_L, 1);
    hold(&s, K_R, 1);
    CHECK(s.f.at == SC_HOUR && s.secs == at(2026, 12, 26, 11, 8, 0));

    /* Held: once on the press, nothing until frame 24 (0.4 s: a short
     * press must not count twice), then every 6. */
    on_minutes(&s, at(2026, 12, 26, 10, 0, 0));
    hold(&s, K_RIGHT, 24);
    CHECK(s.secs == at(2026, 12, 26, 10, 1, 0));
    on_minutes(&s, at(2026, 12, 26, 10, 0, 0));
    hold(&s, K_RIGHT, 25);
    CHECK(s.secs == at(2026, 12, 26, 10, 2, 0));
    on_minutes(&s, at(2026, 12, 26, 10, 0, 0));
    hold(&s, K_RIGHT, 60);       /* 1 + frames 24, 30, ... 54 */
    CHECK(s.secs == at(2026, 12, 26, 10, 7, 0));

    /* The minute hand carries the hour and the date. */
    on_minutes(&s, at(2026, 12, 31, 23, 59, 0));
    hold(&s, K_RIGHT, 1);
    CHECK(s.secs == at(2027, 1, 1, 0, 0, 0));

    /* The ends of the RTC's range hold. */
    setclock_open(&s, at(2000, 1, 1, 0, 0, 0));
    hold(&s, K_LEFT, 1);
    CHECK(s.secs == at(2000, 1, 1, 0, 0, 0));
    setclock_open(&s, at(2099, 12, 31, 23, 59, 0));
    for (int i = 0; i < SC_FIELDS; i++) { hold(&s, K_RIGHT, 1); hold(&s, K_DOWN, 1); }
    CHECK(s.secs == at(2099, 12, 31, 23, 59, 0));

    setclock_open(&s, t0);
    CHECK(setclock_step(&s, K_START, K_START) == SC_SAVE);
    CHECK(s.secs % 60 == 0);
    CHECK(setclock_step(&s, K_B, K_B) == SC_CANCEL);
    CHECK(setclock_step(&s, K_A, K_A) == SC_EDITING);
}

/* The way through a form: another direction starts anew, two at once do
 * nothing, and held it goes on, faster. */
static void test_fields(void)
{
    Fields f = {0};
    int sum = 0;
    CHECK(fields_step(&f, 4, K_LEFT) == -1 && fields_step(&f, 4, K_LEFT) == 0);
    CHECK(fields_step(&f, 4, K_RIGHT) == 1 && fields_step(&f, 4, K_RIGHT | K_UP) == 0 && f.at == 0);
    CHECK(fields_step(&f, 4, 0) == 0 && fields_step(&f, 4, K_DOWN) == 0 && f.at == 1);
    fields_step(&f, 4, 0);
    for (int i = 0; i < 180; i++) sum += fields_step(&f, 4, K_RIGHT);
    CHECK(sum == 1 + 6 + 20 + 60 && f.at == 1);
    for (int i = 0; i < 100; i++) CHECK(!fields_step(&f, 4, K_DOWN));
    CHECK(f.at == 3);
    fields_step(&f, 4, 0);
    fields_step(&f, 4, K_DOWN);
    CHECK(f.at == 0);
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

/* What they are once the console has been off for a while. */
static void test_watches_kept(void)
{
    static Watches k;
    static Stopwatch s;
    Countdown c;
    const u16 at[3] = {1, 2, 3};
    const ms_t U = 850000000000LL;                   /* an instant, by the wall */
    stopwatch_init(&s);
    countdown_init(&c, 300000);
    stopwatch_start_stop(&s, 1000);
    stopwatch_lap_or_reset(&s, 5000, 4000, at);
    countdown_start_stop(&c, 2000);
    watches_keep(&k, &s, &c, 11000, U);              /* 10 s run; 291 s left */
    CHECK(k.sw_ms == 10000 && k.sw_running && k.cd_ms == 291000 && k.cd_total == 300000 && k.nlaps == 1);
    /* An hour later, on a console that has just been switched on. */
    stopwatch_init(&s);
    countdown_init(&c, 60000);
    ms_t ago = watches_back(&k, &s, &c, 50, U + 3600000, 1, 60000);
    CHECK(s.running && stopwatch_elapsed(&s, 50) == 3610000 && stopwatch_elapsed(&s, 1050) == 3611000);
    CHECK(s.nlaps == 1 && s.laps[0].ms == 4000 && s.laps[0].ang[1] == 2);
    CHECK(ago == 3600000 - 291000 && !c.running && c.remaining == 0 && c.chosen == 60000);
    /* A minute later: four of the five are left. */
    countdown_init(&c, 60000);
    CHECK(watches_back(&k, &s, &c, 50, U + 60000, 1, 60000) == 0);
    CHECK(c.running && countdown_remaining(&c, 50) == 231000 && c.total == 300000);
    /* Half a minute after it ran out: it still has to ring. */
    countdown_init(&c, 60000);
    CHECK(watches_back(&k, &s, &c, 50, U + 321000, 1, 60000) == 0 && countdown_done(&c, 50));
    /* No clock, or one that went back: nobody knows. They stop. */
    for (int i = 0; i < 2; i++) {
        stopwatch_init(&s);
        countdown_init(&c, 60000);
        CHECK(watches_back(&k, &s, &c, 50, i ? U - 1 : U + 5000, i, 60000) == 0);
        CHECK(!s.running && stopwatch_elapsed(&s, 90) == 10000 && s.nlaps == 1);
        CHECK(!c.running && c.remaining == 291000);
    }
    /* Stopped, they stay as they were; and a countdown at nothing is a new
     * one, of the last length. */
    stopwatch_init(&s);
    countdown_init(&c, 300000);
    stopwatch_start_stop(&s, 0);
    stopwatch_start_stop(&s, 700);
    countdown_reset(&c);
    watches_keep(&k, &s, &c, 900, U);
    stopwatch_init(&s);
    countdown_init(&c, 120000);
    CHECK(watches_back(&k, &s, &c, 0, U + 99999999, 1, 60000) == 0);
    CHECK(!s.running && stopwatch_elapsed(&s, 5) == 700 && c.remaining == 120000 && !c.running);
    /* The stamp wears off by the wall too. */
    stopwatch_init(&s);
    stopwatch_start_stop(&s, 0);
    stopwatch_lap_or_reset(&s, 1000, 9000, at);
    watches_keep(&k, &s, &c, 1000, U);
    CHECK(k.cheater_ms == CHEATER_MS && k.laps[0].fake);
    stopwatch_init(&s);
    watches_back(&k, &s, &c, 0, U + CHEATER_MS / 2, 1, 60000);
    CHECK(stopwatch_stamp(&s, 0) > 0 && stopwatch_stamp(&s, CHEATER_MS / 2) == 0);
    watches_back(&k, &s, &c, 0, U + CHEATER_MS, 1, 60000);
    CHECK(stopwatch_stamp(&s, 0) == 0 && s.laps[0].fake);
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
    /* By its one button: its length again, nothing, and its length. */
    countdown_start_stop(&c, 5000);
    CHECK(countdown_again(&c, 0) && !c.running && c.remaining == 180000);
    countdown_start_stop(&c, 5000);
    countdown_start_stop(&c, 65000);
    CHECK(c.remaining == 120000 && countdown_again(&c, 0) && c.remaining == 180000);
    CHECK(countdown_again(&c, 0) && !c.remaining && countdown_again(&c, 0) && c.remaining == 180000 && !c.running);
    CHECK(!countdown_again(&c, 1) && c.remaining == 180000);        /* a glass is never empty */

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

    char b[16];
    fmt_duration(b, 83456);
    CHECK(!strcmp(b, "01':23\":45"));
    fmt_duration(b, 3723000);
    CHECK(!strcmp(b, "01°:02':03\""));
    fmt_duration(b, -1500);
    CHECK(!strcmp(b, "-00':01\":50"));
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

/* Which rings next of some that are not to be changed, and when. */
static int next_alarm(const Alarms *l, u32 now, u32 *when)
{
    static const Reminders none;
    Alarms a = *l;
    Reminders r = none;
    NextRing n = {0};
    next_find(&n, &a, &r, now);
    *when = n.alarm_at;
    return n.alarm;
}

static int next_rem(const Reminders *l, u32 now, u32 *when)
{
    static const Alarms none;
    Alarms a = none;
    Reminders r = *l;
    NextRing n = {0};
    next_find(&n, &a, &r, now);
    *when = n.rem_at;
    return n.rem;
}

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
    CHECK(next_alarm(&l, wed, &when) == 0 && when == at(2026, 7, 16, 7, 0));
    l.a[0].enabled = 0;
    CHECK(next_alarm(&l, wed, &when) == 5 && when == at(2026, 7, 16, 7, 0));
    l.a[5].enabled = 0;
    CHECK(next_alarm(&l, wed, &when) == 3 && when == at(2026, 7, 16, 9, 0));
    l.a[3].enabled = 0;
    CHECK(next_alarm(&l, wed, &when) == -1 && when == NEVER);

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


/* A save as an older version wrote it: its first bytes, so many of them as
 * they are now, and their sum. The reminders had their labels with them. */
#define ALARMS_END (4 + 1 + 4 + 4 + MAX_ALARMS * (4 + 2 * MAX_TIMES + 2 + 2 + 4 + 4 + 2 * LABEL_LEN + 1))
static int as_version(u8 *buf, int version, int n)
{
    static u8 was[SAVE_BYTES];
    const int now = 5 + 4 * 2 + 4, old = 5 + 4 * 2 + 2 * LABEL_LEN + 1;
    if (buf[4] >= 13) {
        memcpy(was, buf, sizeof was);
        for (int i = 0; i < MAX_REMINDERS; i++) {
            const u8 *r = was + ALARMS_END + i * now;
            memcpy(buf + ALARMS_END + i * old, r, 13);
            memset(buf + ALARMS_END + i * old + 13, 0, 2 * LABEL_LEN + 1);
            strncpy((char *)buf + ALARMS_END + i * old + 13, r[13] ? texts[r[13]] : "", 2 * LABEL_LEN);
        }
        int rest = ALARMS_END + MAX_REMINDERS * now;
        memcpy(buf + ALARMS_END + MAX_REMINDERS * old, was + rest, (size_t)(SAVE_BYTES - (ALARMS_END + MAX_REMINDERS * old)));
    }
    n += MAX_REMINDERS * (old - now);
    u32 sum = 0x5A5A;
    buf[4] = (u8)version;
    for (int i = 0; i < n; i++) sum = (sum * 31 + buf[i]) & 0xFFFF;
    buf[n] = (u8)sum; buf[n + 1] = (u8)(sum >> 8);
    return 1;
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
    d.reminders.r[5].text = 9;
    d.reminders.r[5].timed = 1;
    text_store(9, "Dentista ñu");
    n = save_pack(&d, buf);
    CHECK(n <= SAVE_BYTES && save_unpack(&e, buf));
    CHECK(!strcmp(e.alarms.a[2].label, "P") && e.reminders.r[5].used && !e.reminders.r[4].used);
    CHECK(e.reminders.r[5].year == 2027 && e.reminders.r[5].month == 2 && e.reminders.r[5].day == 28);
    CHECK(e.reminders.r[5].minute == 600 && e.reminders.r[5].lead == 1440 && e.reminders.r[5].repeat == REPEAT_YEARLY);
    CHECK(e.reminders.r[5].text == 9 && e.reminders.r[5].timed && e.reminders.r[5].id == 3);
    d.face = 1; d.digital_style = 3;
    n = save_pack(&d, buf);
    CHECK(save_unpack(&e, buf) && e.face == 1 && e.digital_style == 3);
    CHECK(e.place == PLACE_HOME && !e.sun_civil);
    d.face = 2; d.place = 56; d.sun_civil = 1;
    n = save_pack(&d, buf);
    CHECK(save_unpack(&e, buf) && e.face == 2 && e.place == 56 && e.sun_civil == 1);
    CHECK(e.hemi_view == HEMI_HERE && !e.no_ring);
    d.face = 3; d.hemi_view = 2; d.no_ring = 1;
    n = save_pack(&d, buf);
    CHECK(save_unpack(&e, buf) && e.face == 3 && e.hemi_view == 2 && e.no_ring);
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
    /* The watches, as they were: a year of a stopwatch, and all its laps. */
    {
        Watches *w = &d.watches;
        d.on_watch = 2;
        w->at = 900000000123LL;
        w->sw_running = 1;
        w->sw_ms = 366LL * A_DAY_MS + 7;
        w->sw_last = 12345;
        w->cd_running = 1; w->cd_ms = 240000; w->cd_total = 300000;
        w->cheater_ms = 60001; w->cheater_fade = 3;
        w->nlaps = MAX_LAPS;
        for (int i = 0; i < MAX_LAPS; i++) {
            Lap l = {i * 1000003LL, i & 1, {(u16)(i * 11), (u16)(i * 1700), (u16)(65535 - i)}};
            w->laps[i] = l;
        }
        for (int i = 0; i < MAX_ALARMS; i++) alarm_new(&d.alarms.a[i], (u16)i, i);
        n = save_pack(&d, buf);
        CHECK(n <= SAVE_BYTES && save_unpack(&e, buf));
        const Watches *b = &e.watches;
        CHECK(e.on_watch == 2 && b->at == w->at && b->sw_running && b->sw_ms == w->sw_ms && b->sw_last == 12345);
        CHECK(b->cd_running && b->cd_ms == 240000 && b->cd_total == 300000);
        CHECK(b->cheater_ms == 60001 && b->cheater_fade == 3 && b->nlaps == MAX_LAPS);
        int same = 1;
        for (int i = 0; i < MAX_LAPS; i++) {
            same &= b->laps[i].ms == w->laps[i].ms && b->laps[i].fake == w->laps[i].fake;
            for (int h = 0; h < 3; h++) same &= b->laps[i].ang[h] == w->laps[i].ang[h];
        }
        CHECK(same);
        /* One from before they were kept has none of them. */
        int thirteen = 7, twelve = thirteen + 2, eleven = twelve + 1 + MAX_ALARMS, ten = eleven + 11 + MAX_ALARMS;
        int before = n - 2 - ten - (1 + 6 + 1 + 6 + 6 + 4 + 4 + 4 + 1 + 1 + MAX_LAPS * 13) - 2 - 2 * CITIES;
        CHECK(as_version(buf, 8, before) && save_unpack(&e, buf) && e.hemi_view == 2 && !e.on_watch);
        CHECK(!e.watches.sw_running && !e.watches.cd_running && !e.watches.nlaps && !e.watches.sw_ms);
        /* Nor has one from before the nights what was chosen of them. */
        d.nap = 3; d.dim = 2; d.night_from = 0; d.night_to = 23; d.chimes = CHIME_QUARTERS; d.bell = BELL_HORN;
        d.hush = 2; d.tick = d.flips = d.song = 0; d.beep = 2;
        d.alarms.a[4].sound = SOUND_ROOSTER;
        d.no_rise = 1;
        d.lang = ENGLISH;
        d.hours12 = 1;
        d.saver = 1; d.look = LOOK_LIGHT; d.ink = 3; d.weight = 2; d.aside = 2;
        d.digital_style = 4;
        d.reminders.r[7].read = 9861;
        for (int i = 0; i < MAX_ALARMS; i++) { d.alarms.a[i].dawn = (u8)(i % DAWNS); d.alarms.a[i].mission = (u8)(i % (MISSION_LEVELS + 1)); }
        n = save_pack(&d, buf);
        CHECK(n <= SAVE_BYTES && save_unpack(&e, buf));
        CHECK(e.no_rise == 1 && e.lang == ENGLISH && e.hours12 == 1);
        CHECK(e.saver && e.look == LOOK_LIGHT && e.ink == 3 && e.weight == 2 && e.aside == 2 && !e.digital_style && e.reminders.r[7].read == 9861 && !e.reminders.r[6].read);
        for (int i = 0; i < MAX_ALARMS; i++) CHECK(e.alarms.a[i].dawn == i % DAWNS && e.alarms.a[i].mission == i % (MISSION_LEVELS + 1));
        CHECK(e.nap == 3 && e.dim == 2 && e.night_from == 0 && e.night_to == 23 && e.chimes == CHIME_QUARTERS);
        CHECK(e.bell == BELL_HORN && e.hush == 2 && !e.tick && !e.flips && !e.song && e.beep == 2);
        CHECK(e.alarms.a[4].sound == SOUND_ROOSTER && !e.alarms.a[5].sound && e.on_watch == 2);
        /* From before the battery was to be saved: it is not; the orange lamp
         * is an ink; and what was chosen of its sounds stays. */
        CHECK(as_version(buf, 12, n - 2 - thirteen) && save_unpack(&e, buf));
        CHECK(!e.saver && !e.look && !e.weight && !e.no_ring && !e.aside && !e.reminders.r[7].read && e.lang == ENGLISH && e.hours12 && e.song);
        /* Its reminders all had an hour, and what they were called is a
         * note's text now. */
        CHECK(e.reminders.r[5].timed && e.reminders.r[5].minute == 600 && e.reminders.r[5].text == 6 && !strcmp(texts[6], "Dentista ñu"));
        /* And the alarms that a newcomer finds made are there too, off, as
         * many as fit: here, none did. */
        for (int i = 0; i < MAX_ALARMS; i++) CHECK(e.alarms.a[i].used == d.alarms.a[i].used && e.alarms.a[i].id == d.alarms.a[i].id);
        CHECK(e.digital_style == 0 && e.ink == INKS - 1 && !e.tick && !e.flips && e.beep == 2);
        /* Unless nothing was: then it has them as they come now. */
        d.beep = 0; d.digital_style = 2;
        CHECK(save_pack(&d, buf) == n && save_unpack(&e, buf) && !e.tick && !e.beep && !e.flips);
        CHECK(as_version(buf, 12, n - 2 - thirteen) && save_unpack(&e, buf) && e.tick && e.beep == 1 && e.flips && e.digital_style == 2 && !e.ink);
        d.beep = 2;
        save_pack(&d, buf);
        /* From before it spoke English: Spanish, and out of twenty-four. */
        CHECK(as_version(buf, 11, n - 2 - twelve) && save_unpack(&e, buf));
        CHECK(e.no_rise == 1 && e.lang == SPANISH && !e.hours12 && e.alarms.a[7].dawn == 7 % DAWNS);
        /* From before the dawns and the sums: it had neither, and it rises. */
        CHECK(as_version(buf, 10, n - 2 - eleven) && save_unpack(&e, buf));
        CHECK(e.nap == 3 && e.beep == 2 && e.alarms.a[4].sound == SOUND_ROOSTER && !e.no_rise);
        for (int i = 0; i < MAX_ALARMS; i++) CHECK(!e.alarms.a[i].dawn && !e.alarms.a[i].mission);
        CHECK(as_version(buf, 9, n - 2 - ten) && save_unpack(&e, buf));
        CHECK(!e.nap && !e.dim && e.night_from == 22 && e.night_to == 7 && !e.chimes && !e.alarms.a[4].sound);
        CHECK(e.on_watch == 2 && e.watches.nlaps == MAX_LAPS && e.alarms.a[11].used);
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
    int r = edit_step(e, held, held & ~ui_prev);
    edit_step(e, 0, 0);
    return r;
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
    /* A on a repeating one: off, and the offer, which is for another button:
     * A again is on again, all of it. */
    CHECK(list_press(&l, &as, K_A, wed, &slot) == LIST_CHANGED);
    CHECK(!as.a[0].enabled && l.offer > 0);
    CHECK(list_press(&l, &as, K_A, wed, &slot) == LIST_CHANGED);
    CHECK(as.a[0].enabled && !as.a[0].skipped && !l.offer);
    CHECK(list_press(&l, &as, K_RIGHT, wed, &slot) == LIST_NONE && as.a[0].enabled && !as.a[0].skipped);
    list_press(&l, &as, K_A, wed, &slot);
    CHECK(list_press(&l, &as, K_RIGHT, wed, &slot) == LIST_CHANGED);
    CHECK(as.a[0].enabled && as.a[0].skipped == at(2026, 7, 16, 7, 0) && !l.offer);
    /* Off again, the offer let go by: there is nothing to take. */
    list_press(&l, &as, K_A, wed, &slot);
    for (int i = 0; i < OFFER_FRAMES; i++) list_step(&l, &as, 0, 0, wed, &slot);
    CHECK(!l.offer);
    list_press(&l, &as, K_RIGHT, wed, &slot);
    CHECK(!as.a[0].enabled);
    list_press(&l, &as, K_A, wed, &slot);
    CHECK(as.a[0].enabled && as.a[0].skipped == 0);
    /* Down, to the one-shot: off without an offer. */
    list_press(&l, &as, K_DOWN, wed, &slot);
    CHECK(list_selected(&l, &as) == 1);
    list_press(&l, &as, K_A, wed, &slot);
    CHECK(!as.a[1].enabled && !l.offer);
    CHECK(list_press(&l, &as, K_SELECT, wed, &slot) == LIST_EDIT && slot == 1);
    CHECK(list_press(&l, &as, K_START, wed, &slot) == LIST_NEW && slot == 2);
    CHECK(list_press(&l, &as, K_L, wed, &slot) == LIST_NONE && list_press(&l, &as, K_R, wed, &slot) == LIST_NONE);
    /* One that comes back: the first A calls that off, and nothing else; the
     * next is the switch's again. Of another, A is its switch from the start. */
    list_press(&l, &as, K_A, wed, &slot);
    CHECK(as.a[1].enabled);
    l.back[1] = wed + 300;
    CHECK(list_press(&l, &as, K_A, wed, &slot) == LIST_CHANGED && !l.back[1] && as.a[1].enabled && !l.offer);
    CHECK(list_press(&l, &as, K_A, wed, &slot) == LIST_CHANGED && !as.a[1].enabled);
    l.back[0] = wed + 300;
    CHECK(list_press(&l, &as, K_A, wed, &slot) == LIST_CHANGED && as.a[1].enabled && l.back[0]);

    /* The editor: up and down the fields, left and right what they say. */
    AlarmEdit e;
    edit_open(&e, &as, 0, 0, 0);
    CHECK(e.w.times[0] == 420 && e.f.at == F_HOUR);
    edit_press(&e, K_LEFT);
    CHECK(e.w.times[0] == 360);
    edit_press(&e, K_A);                        /* to the minutes, and back */
    CHECK(e.f.at == F_MINUTE);
    edit_press(&e, K_RIGHT);
    CHECK(e.w.times[0] == 361);
    edit_press(&e, K_A);
    CHECK(e.f.at == F_HOUR);
    edit_press(&e, K_DOWN); edit_press(&e, K_DOWN);
    CHECK(e.f.at == F_WHICH && !e.t);
    edit_press(&e, K_RIGHT);                    /* there is only one: nowhere to go */
    CHECK(!e.t && edit_minute(&e) == 361);
    edit_press(&e, K_A);                        /* another: an hour after, to be set */
    CHECK(e.w.ntimes == 2 && e.w.times[1] == 421 && e.t == 1 && e.f.at == F_HOUR);
    edit_press(&e, K_RIGHT);
    CHECK(e.w.times[0] == 361 && e.w.times[1] == 481);
    edit_press(&e, K_DOWN); edit_press(&e, K_DOWN);
    edit_press(&e, K_LEFT);                     /* which: the first, the second, a third there could be */
    CHECK(!e.t && edit_minute(&e) == 361);
    edit_press(&e, K_RIGHT); edit_press(&e, K_RIGHT); edit_press(&e, K_RIGHT);
    CHECK(e.t == 2 && e.w.ntimes == 2 && edit_minute(&e) == 541);
    edit_press(&e, K_UP);                       /* left as it was, there is none */
    CHECK(e.t == 1 && e.f.at == F_MINUTE);
    edit_press(&e, K_DOWN);
    edit_press(&e, K_LEFT);
    edit_press(&e, K_A);                        /* the first taken away */
    CHECK(e.w.ntimes == 1 && !e.t && e.w.times[0] == 481);
    /* All there can be, and then no more. */
    for (int i = 1; i < MAX_TIMES; i++) {
        for (int k = 0; k < 4; k++) edit_press(&e, K_RIGHT);
        edit_press(&e, K_A);
        CHECK(e.w.ntimes == i + 1 && e.f.at == F_HOUR);
        edit_press(&e, K_DOWN); edit_press(&e, K_DOWN);
    }
    for (int k = 0; k < 6; k++) edit_press(&e, K_RIGHT);
    CHECK(e.t == MAX_TIMES - 1);
    while (e.w.ntimes > 1) edit_press(&e, K_A);
    edit_press(&e, K_DOWN);
    CHECK(e.f.at == F_DAYS);
    edit_press(&e, K_A);                        /* Monday out */
    CHECK(e.w.days == (ALL_DAYS & ~2));
    edit_press(&e, K_RIGHT); edit_press(&e, K_A);
    CHECK(e.w.days == (ALL_DAYS & ~6));
    edit_press(&e, K_SELECT);                   /* back to a preset, and round them */
    CHECK(e.w.days == ALL_DAYS);
    edit_press(&e, K_SELECT);
    CHECK(e.w.days == WEEKDAYS);
    edit_press(&e, K_SELECT); edit_press(&e, K_SELECT);
    CHECK(!e.w.days);
    edit_press(&e, K_SELECT);
    CHECK(e.w.days == ALL_DAYS);
    edit_press(&e, K_DOWN);
    CHECK(e.f.at == F_LABEL);
    /* The name: the keyboard, W, a, then OK with START. */
    edit_press(&e, K_A);
    CHECK(e.typing);
    edit_press(&e, K_RIGHT); edit_press(&e, K_A);                          /* W */
    edit_press(&e, K_DOWN); edit_press(&e, K_LEFT); edit_press(&e, K_A);   /* a */
    edit_press(&e, K_LEFT); edit_press(&e, K_A);                           /* ñ */
    CHECK(!strcmp(e.kb.text, "Wañ"));
    edit_press(&e, K_B);                                                   /* rubbed out */
    CHECK(e.typing && !strcmp(e.kb.text, "Wa"));
    /* What is held when it goes away does nothing in the form. */
    CHECK(edit_step(&e, K_START | K_DOWN, K_START | K_DOWN) == AE_EDITING && !e.typing && !strcmp(e.w.label, "Wa"));
    for (int i = 0; i < 9; i++) edit_step(&e, K_DOWN, 0);
    CHECK(e.f.at == F_LABEL);
    edit_step(&e, 0, 0);
    edit_press(&e, K_DOWN);
    /* What it sounds like: heard as it is chosen, and again with A. */
    CHECK(e.f.at == F_SOUND && e.w.sound == SOUND_BELLS);
    CHECK(edit_press(&e, K_LEFT) == AE_HEAR && e.w.sound == SOUND_BABY);
    CHECK(edit_press(&e, K_RIGHT) == AE_HEAR && e.w.sound == SOUND_BELLS);
    CHECK(edit_press(&e, K_A) == AE_HEAR && e.w.sound == SOUND_BELLS);
    /* The day that breaks before it: A gives it one, and then shows it. */
    edit_press(&e, K_DOWN);
    CHECK(e.f.at == F_DAWN && !e.w.dawn);
    edit_press(&e, K_LEFT);
    CHECK(!e.w.dawn && edit_press(&e, K_A) == AE_EDITING && e.w.dawn == 1);
    for (int i = 0; i < DAWNS + 2; i++) edit_press(&e, K_RIGHT);
    CHECK(e.w.dawn == DAWNS - 1 && edit_press(&e, K_A) == AE_SEE && e.w.dawn == DAWNS - 1);
    edit_press(&e, K_DOWN);
    edit_press(&e, K_RIGHT);
    CHECK(e.f.at == F_SNOOZE && e.w.snooze == 10);
    edit_press(&e, K_RIGHT); edit_press(&e, K_RIGHT);
    CHECK(e.w.snooze == 15);
    edit_press(&e, K_A);                        /* A goes round, to none */
    CHECK(!e.w.snooze);
    edit_press(&e, K_A);
    CHECK(e.w.snooze == 5);
    /* And the sum that stops it, as the dawn. */
    edit_press(&e, K_DOWN); edit_press(&e, K_DOWN);
    CHECK(e.f.at == F_MISSION && !e.w.mission && edit_press(&e, K_A) == AE_EDITING && e.w.mission == 1);
    for (int i = 0; i < MISSION_LEVELS + 2; i++) edit_press(&e, K_RIGHT);
    CHECK(e.w.mission == MISSION_LEVELS && edit_press(&e, K_A) == AE_TRY);
    edit_press(&e, K_DOWN);
    CHECK(e.f.at == F_DELETE);
    /* Whichever it is, it is in sight; and from the last to the first. */
    for (int i = 0; i < 2 * (F_DELETE + 1); i++) {
        CHECK(e.top >= 0 && e.top <= F_DELETE - F_LABEL + 1 - 5);
        CHECK(e.f.at < F_LABEL || (e.f.at - F_LABEL >= e.top && e.f.at - F_LABEL < e.top + 5));
        edit_press(&e, i < F_DELETE + 1 ? K_DOWN : K_UP);
    }
    CHECK(e.f.at == F_DELETE);
    CHECK(edit_press(&e, K_A) == AE_DELETE);
    CHECK(edit_press(&e, K_START) == AE_SAVE);
    CHECK(edit_press(&e, K_B) == AE_CANCEL);
    /* A new one has no delete. */
    edit_open(&e, &as, -1, 9, 8 * 60);
    edit_press(&e, K_UP);
    CHECK(e.f.at == F_MISSION && e.w.id == 9 && e.w.times[0] == 480 && !e.w.dawn && !e.w.mission);

    char buf[48];
    alarm_label(buf, &as.a[0], wed, alarm_next(&as.a[0], wed) - wed, 0);
    CHECK(!strcmp(buf, "dentro de 20 h 45 min"));

    /* The ones that come made: off, all of them, and none rings; each with
     * what its cards are to show there is; and only where there is room. */
    static Alarms made;
    alarm_examples(&made, ENGLISH);
    int n = 0, order[MAX_ALARMS];
    CHECK(alarms_sorted(&made, order) == 5);
    for (int i = 0; i < MAX_ALARMS; i++) {
        const Alarm *a = &made.a[i];
        if (!a->used) continue;
        n++;
        CHECK(!a->enabled && a->id == i + 1 && a->label[0] && strlen(a->label) <= LABEL_LEN);
        for (int k = 0; k < i; k++) CHECK(strcmp(a->label, made.a[k].label));
    }
    CHECK(n == 5 && made.a[0].dawn && made.a[0].mission && made.a[1].dawn && !made.a[2].dawn && !made.a[3].days);
    alarm_examples(&made, SPANISH);
    CHECK(!strcmp(made.a[5].label, "Despertar") && alarms_sorted(&made, order) == 10);
    alarm_examples(&made, SPANISH);
    CHECK(alarms_sorted(&made, order) == MAX_ALARMS);
}

/* ---- notes ------------------------------------------------------------------ */

/* How many fields there are, by going round them. */
static int nfields_of(const RemEdit *was)
{
    static RemEdit e;
    e = *was;
    e.typing = 0;
    e.w.timed = 1;
    e.f = (Fields){0};
    int n = 0;
    do { rem_edit_step(&e, K_DOWN, K_DOWN); rem_edit_step(&e, 0, 0); n++; } while (e.f.at && n < 20);
    return n;
}

static int note_press(RemEdit *e, unsigned key)
{
    int r = rem_edit_step(e, key, key);
    rem_edit_step(e, 0, 0);
    return r;
}

static void test_notes(void)
{
    static Reminders rs;
    static RemEdit e;
    DayList l;
    int slot, today = civil_days(2026, 12, 29);
    char text[NOTE_BYTES];
    memset(&rs, 0, sizeof rs);

    /* A new one opens on the keyboard: what it says, before anything else;
     * and it is for all of the day, and does not ring. */
    rem_edit_open(&e, &rs, -1, 1, 2026, 12, 30, today, 600);
    CHECK(e.typing && !e.w.timed && !e.w.rings && nfields_of(&e) == R_DELETE);
    note_press(&e, K_A);                        /* Q */
    CHECK(note_press(&e, K_SELECT) == AE_EDITING && !strcmp(e.kb.text, "Q "));
    note_press(&e, K_A);
    CHECK(!strcmp(e.kb.text, "Q q"));           /* a note has a capital where a sentence starts, not a word */
    note_press(&e, K_R); note_press(&e, K_A);
    CHECK(!strcmp(e.kb.text, "Q qQ"));          /* and R is shift as L is */
    note_press(&e, K_START);
    CHECK(!e.typing && !strcmp(e.text, "Q qQ") && e.f.at == R_TEXT);
    /* B rubs out, held it goes on; and with nothing left, pressed, it is
     * done. */
    note_press(&e, K_A);
    CHECK(e.typing && !strcmp(e.kb.text, "Q qQ"));
    note_press(&e, K_B);
    CHECK(!strcmp(e.kb.text, "Q q"));
    rem_edit_step(&e, K_B, K_B);
    for (int i = 0; i < 200; i++) rem_edit_step(&e, K_B, 0);
    CHECK(e.typing && !e.kb.text[0]);
    rem_edit_step(&e, 0, 0);
    note_press(&e, K_B);
    CHECK(!e.typing && !e.text[0]);
    /* As long as it can be, whatever its letters are. */
    note_press(&e, K_A);
    for (int i = 0; i < 200; i++) note_press(&e, K_A);
    CHECK(e.kb.len == NOTE_LEN && strlen(e.kb.text) == NOTE_LEN);
    kb_open(&e.kb, "", NOTE_LEN);
    for (int i = 0; i < 200; i++) { e.kb.row = 4; e.kb.col = 0; note_press(&e, K_A); }
    CHECK(e.kb.len == (NOTE_BYTES - 1) / 2 && strlen(e.kb.text) < NOTE_BYTES);
    note_press(&e, K_START);

    /* Its day, not before today; what it repeats. */
    note_press(&e, K_DOWN);
    note_press(&e, K_LEFT);
    CHECK(e.f.at == R_DAY && e.w.day == 29);
    note_press(&e, K_LEFT);
    CHECK(e.w.day == 29 && e.w.month == 12);
    for (int i = 0; i < 3; i++) note_press(&e, K_RIGHT);
    CHECK(e.w.day == 1 && e.w.month == 1 && e.w.year == 2027);
    note_press(&e, K_DOWN);
    note_press(&e, K_LEFT);
    CHECK(e.w.repeat == REPEAT_YEARLY);
    /* Its hour: none, and nowhere to stop at for its minutes; until it is
     * given one, or is to ring. */
    note_press(&e, K_DOWN);
    CHECK(e.f.at == R_HOUR);
    note_press(&e, K_DOWN);
    CHECK(e.f.at == R_RINGS);
    note_press(&e, K_UP);
    CHECK(e.f.at == R_HOUR);
    note_press(&e, K_RIGHT);
    CHECK(e.w.timed && e.w.minute == 600);
    note_press(&e, K_RIGHT);
    CHECK(e.w.minute == 660);
    note_press(&e, K_DOWN);
    note_press(&e, K_LEFT);
    CHECK(e.f.at == R_MINUTE && e.w.minute == 659);
    note_press(&e, K_DOWN);
    CHECK(e.f.at == R_RINGS && !e.w.rings);
    note_press(&e, K_RIGHT);
    CHECK(e.w.rings && !e.w.lead);
    note_press(&e, K_RIGHT);
    CHECK(e.w.rings && e.w.lead == 5);
    for (int i = 0; i < 20; i++) note_press(&e, K_RIGHT);
    CHECK(e.w.lead == 10080);
    note_press(&e, K_A);
    CHECK(!e.w.rings);
    note_press(&e, K_A);
    CHECK(e.w.rings && !e.w.lead);
    note_press(&e, K_UP); note_press(&e, K_UP);
    note_press(&e, K_A);                        /* without an hour there is nothing to ring at */
    CHECK(e.f.at == R_HOUR && !e.w.timed && !e.w.rings);
    note_press(&e, K_DOWN);
    note_press(&e, K_A);                        /* and to ring it takes one */
    CHECK(e.w.rings && e.w.timed && e.w.minute == 659);
    CHECK(note_press(&e, K_START) == AE_SAVE);

    /* Kept, and opened again: what it says comes from where it is kept. */
    rs.r[3] = e.w;
    rs.r[3].used = 1;
    rs.r[3].text = (u8)rems_free_text(&rs);
    text_store(rs.r[3].text, "Llamar a Ana");
    CHECK(rs.r[3].text == 1 && rems_free_text(&rs) == 2);
    note_text(&rs.r[3], text);
    CHECK(!strcmp(text, "Llamar a Ana"));
    rem_edit_open(&e, &rs, 3, 0, 0, 0, 0, today, 0);
    CHECK(!e.typing && !strcmp(e.text, "Llamar a Ana") && nfields_of(&e) == R_DELETE + 1);
    note_press(&e, K_UP);
    CHECK(e.f.at == R_DELETE && note_press(&e, K_A) == AE_DELETE);

    /* Its day, today or to come: it is edited, and there can be more. One
     * that has gone by is only to be read. */
    day_open(&l, 2027, 1, 1, today);
    CHECK(!l.past && day_step(&l, &rs, K_A, K_A, &slot) == DAY_EDIT && slot == 3);
    CHECK(day_step(&l, &rs, K_START, K_START, &slot) == DAY_NEW && slot == 0);
    CHECK(day_step(&l, &rs, K_R, K_R, &slot) == DAY_NONE);
    day_open(&l, 2027, 1, 1, civil_days(2027, 1, 1));
    CHECK(!l.past);
    day_open(&l, 2027, 1, 1, civil_days(2027, 1, 2));
    CHECK(l.past && day_step(&l, &rs, K_A, K_A, &slot) == DAY_READ && slot == 3);
    CHECK(day_step(&l, &rs, K_START, K_START, &slot) == DAY_NONE && day_step(&l, &rs, K_B, K_B, &slot) == DAY_BACK);

    /* On its day, until it is put away; and the next time, again. */
    rem_new(&rs.r[1], 2, 2027, 1, 1, 0);
    CHECK(rems_unread(&rs, 2026, 12, 31) == -1 && rems_unread(&rs, 2027, 1, 1) == 1);     /* the whole day's, first */
    rem_put_away(&rs.r[1], 2027, 1, 1);
    CHECK(rems_unread(&rs, 2027, 1, 1) == 3);
    rem_put_away(&rs.r[3], 2027, 1, 1);
    CHECK(rems_unread(&rs, 2027, 1, 1) == -1 && rems_unread(&rs, 2028, 1, 1) == 3);
    /* Without an hour it neither rings nor is on the dial; with one that
     * does not ring, neither. */
    u32 out[4];
    CHECK(rems_rings_between(&rs, (u32)utc_of(2027, 1, 1, 0), 86400, out, 4) == 1);
    rs.r[3].timed = 0;
    CHECK(!rems_rings_between(&rs, (u32)utc_of(2027, 1, 1, 0), 86400, out, 4));
    /* There is always a text that nobody has. */
    for (int i = 0; i < MAX_REMINDERS; i++) { rs.r[i].used = 1; rs.r[i].text = (u8)(i + 1); }
    CHECK(rems_free_text(&rs) == MAX_REMINDERS + 1);

    note_about(text, &rs.r[3]);
    CHECK(!strcmp(text, "cada año"));
    rs.r[3].timed = 1;
    note_about(text, &rs.r[3]);
    CHECK(!strcmp(text, "10:59 · cada año"));
}


/* ---- reminders: ReminderTest -------------------------------------------- */

static Reminder rm(int y, int mo, int d, int h, int mi, int repeat, int lead)
{
    Reminder r;
    rem_new(&r, 1, y, mo, d, h * 60 + mi);
    r.timed = r.rings = 1;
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
    u32 mor, eve, all;
    rems_days(&l, civil_days(2026, 12, 1), 31, &mor, &eve, &all);
    CHECK(mor == ((1u << 4) | (1u << 11) | (1u << 18) | (1u << 25)) && eve == 1u << 25 && !all);
    l.r[2].timed = 0;
    rems_days(&l, civil_days(2026, 12, 1), 31, &mor, &eve, &all);
    CHECK(all == ((1u << 4) | (1u << 11) | (1u << 18) | (1u << 25)) && eve == 1u << 25 && mor == 1u << 25);
    l.r[2].timed = 1;
    u32 when;
    CHECK(next_rem(&l, at(2026, 12, 26, 10, 0), &when) == 4 && when == at(2026, 12, 26, 18, 0));
    CHECK(next_rem(&l, at(2026, 12, 26, 19, 0), &when) == -1);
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
    /* The four big ones side by side, the seconds under them, on the right;
     * all inside the screen, and the line of the date clear of them. A
     * lamp's glow, and a leaf at its nearest, may come as far as the next
     * one's. */
    for (int k = 0; k < DSTYLES * 4; k++) {
        static Digital d;
        static u16 fb[SCR_W * SCR_H];
        paint = &PAINTS[k / DSTYLES & 1];
        digital_open(&d, k % DSTYLES, 0, 0, "123456", k < DSTYLES * 2 ? 0 : 2, fb);
        Rect note = digital_note_rect();
        for (int i = 0; i < DCELLS; i++) {
            Rect c = digital_cell(&d, i);
            CHECK(c.x0 >= 0 && c.x1 <= SCR_W && c.y0 >= 0 && c.y1 <= SCR_H);
            if (i && i != 4) CHECK(c.x0 >= digital_cell(&d, i - 1).x1 - 4);
            CHECK(rect_empty(rect_clip(c, note)));
        }
        CHECK(digital_cell(&d, 4).y0 >= digital_cell(&d, 0).y1 - 1);
    }
    paint = &PAINTS[0];
}

/* What a screen is made of: the same picture whether a thing is drawn at
 * once or a frame at a time. */
static u16 fb_a[SCR_W * SCR_H], fb_b[SCR_W * SCR_H];
static const Rect FULL = {0, 0, SCR_W, SCR_H};

static void test_digital_steps(void)
{
    /* Turning from one time to the next ends exactly where opening on the
     * next would have started, in every mechanism, and never draws outside
     * what it says it did: by night and by day, in whatever colour and
     * however heavy. */
    static Digital d, e;
    static u16 before[SCR_W * SCR_H];
    for (int k = 0; k < DSTYLES * 4; k++) {
        Rect dirty[DCELLS];
        int style = k % DSTYLES, ink = k % INKS, weight = k % DWEIGHTS;
        paint = &PAINTS[k / DSTYLES & 1];
        /* The other cities at the foot, or not: they are on nothing else. */
        int cities = k < DSTYLES * 2 ? 0 : CITIES;
        for (int i = 0; i < CITIES; i++) {
            digital_open(&e, style, ink, weight, "195959", CITIES, fb_b);
            Rect c = digital_city_rect(i, CITIES), all = digital_note_rect();
            for (int j = 0; j < DCELLS; j++) all = rect_union(all, digital_cell(&e, j));
            CHECK(rect_empty(rect_clip(c, all)) && all.y0 >= 0 && c.x0 >= 0 && c.x1 <= SCR_W);
            memcpy(before, fb_b, sizeof before);
            digital_draw_city(fb_b, &e, i, CITIES, "San Francisco +1", 1439 - i);
            int out = 0;
            for (int y = 0; y < SCR_H; y++)
                for (int x = 0; x < SCR_W; x++)
                    out += before[y * SCR_W + x] != fb_b[y * SCR_W + x] && (x < c.x0 || x >= c.x1 || y < c.y0 || y >= c.y1);
            CHECK(!out);
        }
        /* Also if there is another when it is not yet done with one. */
        digital_open(&d, style, ink, weight, "195959", cities, fb_a);
        int inside = 1, till = k & 1 ? 0 : 200;
        for (int ms = 0; ms <= till + 800; ms += 16) {
            memcpy(before, fb_a, sizeof before);
            int n = digital_step(&d, ms < till ? "213456" : "200000", ms, fb_a, dirty);
            CHECK(n <= DCELLS);
            for (int y = 0; y < SCR_H; y++)
                for (int x = 0; x < SCR_W; x++) {
                    if (before[y * SCR_W + x] == fb_a[y * SCR_W + x]) continue;
                    int in = 0;
                    for (int i = 0; i < n; i++)
                        in |= x >= dirty[i].x0 && x < dirty[i].x1 && y >= dirty[i].y0 && y < dirty[i].y1;
                    if (!in) inside = 0;
                }
        }
        CHECK(inside);
        digital_open(&e, style, ink, weight, "200000", cities, fb_b);
        digital_step(&e, "200000", 0, fb_b, dirty);
        CHECK(!memcmp(fb_a, fb_b, sizeof fb_a));
    }
    paint = &PAINTS[0];
}

/* ---- what everything is drawn with --------------------------------------- */

static int within(double v, double lo, double hi) { return v < lo ? 0 : v > hi ? 0 : 1; }
static double clampd(double v, double lo, double hi) { return v < lo ? lo : v > hi ? hi : v; }

/* White on black: how much of a pixel each shape covers, against the same
 * worked out in doubles for every pixel of the screen, so that nothing is
 * left out at a row's ends either. */
/* Where the bodies say they are drawn is all of where they are. */
static void test_orrery_parts(void)
{
    static u16 bare[SCR_W * SCR_H];
    int left = 0;
    orrery_draw_still(bare);
    for (int n = 0; n < 200; n++) {
        OrrerySky s;
        Rect at[ORRERY_PARTS];
        orrery_sky((long long)n * 86400 * 97 - 86400LL * 9000, &s);
        memcpy(fb_a, bare, sizeof fb_a);
        orrery_draw(fb_a, &s, at);
        for (int i = 0; i < ORRERY_PARTS; i++) copy_rect(fb_a, bare, at[i]);
        left += memcmp(fb_a, bare, sizeof fb_a) != 0;
    }
    CHECK(left == 0);
    /* Their rings, lit: a list of pixels that fits; and put out, nothing of it
     * is left, on either picture. */
    static u32 list[ORRERY_TRACE];
    static u16 still[SCR_W * SCR_H];
    u16 ends[LIT_RINGS + 1];
    orrery_trace(bare, list, ends);
    CHECK(ends[0] == 0 && ends[LIT_RINGS] < ORRERY_TRACE);
    memcpy(still, bare, sizeof still);
    memcpy(fb_a, bare, sizeof fb_a);
    for (int b = 0; b < LIT_RINGS; b++) {
        CHECK(ends[b] < ends[b + 1]);
        orrery_light(still, fb_a, list, ends, b, 256);
        CHECK(memcmp(still, bare, sizeof still) != 0 && !memcmp(still, fb_a, sizeof still));
        copy_rect(fb_a, bare, orrery_lit_rect(b));
        CHECK(!memcmp(fb_a, bare, sizeof still));
        orrery_light(still, fb_a, list, ends, b, 90);
        orrery_light(still, fb_a, list, ends, b, 0);
        CHECK(!memcmp(still, bare, sizeof still));
    }
    orrery_light_sun(still, 256);
    CHECK(memcmp(still, bare, sizeof still) != 0);
    orrery_light_sun(still, 0);
    CHECK(!memcmp(still, bare, sizeof still));
}

/* Saturn's ring, which the console has worked out, from what it is. */
static void test_saturn(void)
{
    const double r = 76 * 0.052 * 0.94, a = r * 2.1, b = r * .55, half = r * .17;
    int wrong = 0;
    for (int dy = -4; dy <= 5; dy++)
        for (int dx = -10; dx <= 10; dx++) {
            double k = sqrt(dx * dx / (a * a) + dy * dy / (b * b)), cov = 0;
            if (k > 0) cov = half - fabs(k - 1) * hypot(dx, dy) / k + .5;
            if (dy < 0 && abs(dx) < r) cov = 0;              /* behind it */
            int want = cov < 0 ? 0 : (int)(cov * 210);
            if (want > 210) want = 210;
            if (hypot(dx, dy) < r - .8) continue;            /* under it */
            if (abs(want - orrery_saturn_ring(dx, dy)) > 1) wrong++;
        }
    CHECK(wrong == 0);
}

/* The box with the cursor on it: as the plain one but for the light that its
 * line lets in, which only goes down from the edge in, is gone in four
 * pixels and is the same all round; and nothing of it out of the box, or of
 * what it is given to draw in. */
static void lit_boxes(void)
{
    static const struct { Rect r; int rad, width; } OF[] = {
        {{4, 22, 236, 64}, 8, 320}, {{10, 30, 143, 45}, 5, 256}, {{120, 20, 157, 47}, 5, 256}, {{30, 40, 61, 60}, 6, 256}, {{30, 40, 60, 60}, 3, 256}};
    int ok = 1;
    for (int k = 0; k < 5; k++) {
        const Rect r = OF[k].r;
        fill_rect(fb_a, FULL, 0);
        fill_rect(fb_b, FULL, 0);
        box_lined(fb_a, FULL, r, OF[k].rad, OF[k].width, 0x7FFF, 0x1084);
        box_lit(fb_b, FULL, r, OF[k].rad, OF[k].width, 0x7FFF, 0x1084);
        for (int y = 0; y < SCR_H; y++)
            for (int x = 0; x < SCR_W; x++) {
                int a = fb_a[y * SCR_W + x] & 31, b = fb_b[y * SCR_W + x] & 31;
                int in = x - r.x0 < r.x1 - 1 - x ? x - r.x0 : r.x1 - 1 - x, down = y - r.y0 < r.y1 - 1 - y ? y - r.y0 : r.y1 - 1 - y;
                if (in < 0 || down < 0) { ok &= !b; continue; }
                /* The corner's own middle is as deep as it gets. */
                int deep = in < down ? in : down;
                if (deep >= 5 && (in >= OF[k].rad || down >= OF[k].rad)) ok &= b == 4;
                ok &= b >= a - 3 && b <= a + 9;
                ok &= fb_b[y * SCR_W + x] == fb_b[(r.y0 + r.y1 - 1 - y) * SCR_W + r.x0 + r.x1 - 1 - x];
                if (down >= OF[k].rad && in > 0 && in < 8) ok &= b <= (fb_b[y * SCR_W + x + (x - r.x0 < r.x1 - 1 - x ? -1 : 1)] & 31);
            }
        ok &= (fb_b[(r.y0 + r.y1) / 2 * SCR_W + r.x0] & 31) == 31 && (fb_b[(r.y0 + r.y1) / 2 * SCR_W + r.x0 + 2] & 31) > 4;
        /* As much of it as there is room for. */
        const Rect c = {r.x0 + 3, r.y0 + 2, r.x1 - 7, r.y1 - 4};
        fill_rect(fb_a, FULL, 0);
        box_lit(fb_a, c, r, OF[k].rad, OF[k].width, 0x7FFF, 0x1084);
        for (int y = 0; y < SCR_H; y++)
            for (int x = 0; x < SCR_W; x++)
                ok &= fb_a[y * SCR_W + x] == (x >= c.x0 && x < c.x1 && y >= c.y0 && y < c.y1 ? fb_b[y * SCR_W + x] : 0);
    }
    CHECK(ok);
}

static void test_shapes(void)
{
    u32 seed = 12345;
    lit_boxes();
#define RND(n) ((int)((seed = seed * 1103515245u + 12345u) >> 8) % (n))
    int worst = 0;
    for (int n = 0; n < 300; n++) {
        int ax = RND(300 * 256) - 30 * 256, ay = RND(220 * 256) - 30 * 256;
        int bx = ax + RND(180 * 256) - 90 * 256, by = ay + RND(180 * 256) - 90 * 256;
        int hw = 60 + RND(1400), round = n & 1;
        if (n % 11 == 0) bx = ax;
        if (n % 13 == 0) by = ay;
        fill_rect(fb_a, FULL, 0);
        draw_stroke(fb_a, FULL, ax, ay, bx, by, hw, round, 0x7FFF);
        double dx = bx - ax, dy = by - ay, len = sqrt(dx * dx + dy * dy);
        double ux = len > 0 ? dx / len : 1, uy = len > 0 ? dy / len : 0;
        for (int y = 0; y < SCR_H; y++)
            for (int x = 0; x < SCR_W; x++) {
                double px = x * 256 + 128 - ax, py = y * 256 + 128 - ay;
                double t = px * ux + py * uy, d = fabs(px * uy - py * ux), cov;
                double e = t < 0 ? -t : t > len ? t - len : 0, most = hw * 2 < 256 ? hw * 2 : 256;
                if (round) cov = clampd(hw + 128 - hypot(e, d), 0, most);
                else {
                    cov = clampd(hw + 128 - d, 0, most);
                    cov = fmin(cov, fmin(clampd(t + 128, 0, 256), clampd(len - t + 128, 0, 256)));
                }
                int off = abs((fb_a[y * SCR_W + x] & 31) - (int)(cov * 31 / 256 + 0.5));
                if (off > worst) worst = off;
            }
    }
    CHECK(worst <= 2);
    worst = 0;
    for (int n = 0; n < 300; n++) {
        int cx = RND(240 * 256), cy = RND(160 * 256), disc = n & 1;
        int r = disc ? 0 : 300 + RND(80 * 256), half = disc ? 100 + RND(n % 3 ? 1500 : 80 * 256) : 40 + RND(n % 5 ? 300 : 2500);
        if (half > r && !disc) half = r;
        fill_rect(fb_a, FULL, 0);
        ring_put(fb_a, FULL, cx, cy, r, half, 0x7FFF, 256);
        double most = half * 2 < 256 ? half * 2 : 256;
        for (int y = 0; y < SCR_H; y++)
            for (int x = 0; x < SCR_W; x++) {
                double d = hypot(x * 256 + 128 - cx, y * 256 + 128 - cy);
                double cov = clampd(half + 128 - fabs(d - r), 0, most);
                int off = abs((fb_a[y * SCR_W + x] & 31) - (int)(cov * 31 / 256 + 0.5));
                if (off > worst) worst = off;
            }
    }
    CHECK(worst <= 3);
    /* A blend is between the two, at either end one of them, and never
     * spills from one channel into another. */
    int ok = 1;
    for (int n = 0; n < 200000; n++) {
        u16 a = (u16)RND(32768), b = (u16)RND(32768);
        int t = RND(257);
        u16 c = blend(a, b, t);
        for (int k = 0; k < 15; k += 5) {
            int x = a >> k & 31, y = b >> k & 31, z = c >> k & 31;
            if (!within(z, x < y ? x : y, x < y ? y : x) || !within(z - (x + (y - x) * t / 256.0), -1.1, 1.1)) ok = 0;
        }
    }
    CHECK(ok && blend(0x1234, 0x7FFF, 256) == 0x7FFF && blend(0x1234, 0x7FFF, 0) == 0x1234);
}

/* ---- the words, and the letters ------------------------------------------- */

static void test_words(void)
{
    char b[64];
    static const struct { u32 secs; const char *said[LANGUAGES]; } IN[] = {
        {0, {"ahora", "now"}}, {1, {"dentro de 1 min", "in 1 min"}}, {59 * 60 + 1, {"dentro de 1 h", "in 1 h"}},
        {7 * 3600 + 40 * 60, {"dentro de 7 h 40 min", "in 7 h 40 min"}}, {47 * 3600, {"dentro de 47 h", "in 47 h"}},
        {3 * 86400, {"dentro de 3 días", "in 3 days"}}};
    for (lang = 0; lang < LANGUAGES; lang++)
        for (unsigned i = 0; i < sizeof IN / sizeof *IN; i++) {
            *w_in(b, IN[i].secs, 0) = 0;
            CHECK(!strcmp(b, IN[i].said[lang]));
        }
    lang = SPANISH;
    *w_in(b, 3660, 1) = 0;                 CHECK(!strcmp(b, "en 1 h 1 min"));
    /* The hours out of twenty-four, and out of twelve. */
    static const struct { int minute; const char *said[2]; } HOUR[] = {
        {0, {"00:00", "12:00 am"}}, {5, {"00:05", "12:05 am"}}, {450, {"07:30", "7:30 am"}}, {719, {"11:59", "11:59 am"}},
        {720, {"12:00", "12:00 pm"}}, {779, {"12:59", "12:59 pm"}}, {780, {"13:00", "1:00 pm"}}, {1439, {"23:59", "11:59 pm"}}};
    for (hours12 = 0; hours12 < 2; hours12++)
        for (unsigned i = 0; i < sizeof HOUR / sizeof *HOUR; i++) {
            *w_hour(b, HOUR[i].minute) = 0;
            CHECK(!strcmp(b, HOUR[i].said[hours12]));
        }
    hours12 = 0;
    *w_num(b, 0) = 0;                      CHECK(!strcmp(b, "0"));
    *w_num(b, -2147483647 - 1) = 0;        CHECK(!strcmp(b, "−2147483648"));
    fmt_day(b, 2026, 12, 26, 1);           CHECK(!strcmp(b, "sáb 26 dic"));
    fmt_day(b, 2027, 1, 1, 0);             CHECK(!strcmp(b, "1 ene"));
    lang = ENGLISH;
    fmt_day(b, 2026, 12, 26, 1);           CHECK(!strcmp(b, "Sat 26 Dec"));
    /* The years there were before the first: there was no year nought. */
    static const struct { int y; const char *said[LANGUAGES]; } YEAR[] = {
        {2026, {"2026", "2026"}}, {1, {"1", "1"}}, {0, {"1 a. C.", "1 BC"}}, {-43, {"44 a. C.", "44 BC"}}, {-3992, {"3993 a. C.", "3993 BC"}}};
    for (lang = 0; lang < LANGUAGES; lang++)
        for (unsigned i = 0; i < sizeof YEAR / sizeof *YEAR; i++) {
            *w_year(b, YEAR[i].y) = 0;
            CHECK(!strcmp(b, YEAR[i].said[lang]));
        }
    lang = SPANISH;
    CHECK(str_same("abc", "abc") && !str_same("abc", "ab") && !str_same("", "a"));
    strcpy(b, "uno");
    CHECK(str_take(b, "dos") && !str_take(b, "dos") && !strcmp(b, "dos"));

    /* Every name there is, and everything said in Spanish, in letters the
     * faces have: each is wider with one more. */
    static const char *const SAID[] = {"áéíóúñüÁÉÍÓÚÑÜ", "¡Año nuevo!", "¿Qué hora es?", "dentro de 7 h 40 min · pospuesta",
                                       "40°25'N  3°42'O", "−1.234,5 %", "laborables, todos…"};
    const Font *const FACE[] = {&F_TINY, &F_SMALL, &F_TEXT, &F_BOLD};
    int ok = 1;
    const int said = (int)(sizeof SAID / sizeof *SAID);
    for (int f = 0; f < 4; f++)
        for (int i = 0; i < said + 2 * LANGUAGES * PLACE_COUNT; i++) {
            lang = (i - said + 2 * LANGUAGES * PLACE_COUNT) / PLACE_COUNT % LANGUAGES;
            const Place *place = &PLACES[i < said ? 0 : (i - said) % PLACE_COUNT];
            const char *q = i < said ? SAID[i] : i - said < LANGUAGES * PLACE_COUNT ? place_name(place) : place_land(place);
            while (*q) {
                char one[8] = {0};
                const char *r = q;
                int c = utf8_next(&r);
                memcpy(one, q, (size_t)(r - q));
                if (c <= 0 || text_wide(FACE[f], one) <= 0) { ok = 0; printf("no '%s' in face %d\n", one, f); }
                q = r;
            }
        }
    lang = SPANISH;
    CHECK(ok);
    /* A text stays inside its clip, and what is measured is what is drawn. */
    fill_rect(fb_a, FULL, 0);
    Rect clip = {20, 20, 60, 40};
    int end = text_put(fb_a, clip, 5 * 256, 36, "Weird Clock", &F_BOLD, 0x7FFF, 256);
    CHECK(end == 5 * 256 + text_wide(&F_BOLD, "Weird Clock"));
    ok = 1;
    for (int y = 0; y < SCR_H; y++)
        for (int x = 0; x < SCR_W; x++)
            if (fb_a[y * SCR_W + x] && (x < 20 || x >= 60 || y < 20 || y >= 40)) ok = 0;
    CHECK(ok);
    /* The buttons in a text take the room they say. */
    const char *keys = GL GR " campo   " GSTART " guardar   " GB " salir";
    fill_rect(fb_a, FULL, 0);
    CHECK(keys_put(fb_a, FULL, 10, 50, keys, &F_TINY, 0x7FFF, 0x7FFF) == 10 + keys_wide(keys, &F_TINY));
}

/* ---- the sand -------------------------------------------------------------- */

static void test_sand(void)
{
    static Sand s;
    static const ms_t LENGTH[] = {180000, 300000, 900000, 3600000};
    for (int k = 0; k < 4; k++) {
        ms_t total = LENGTH[k], from = k ? 60000 : total;
        sand_fill(&s, total, from);
        int all = sand_count(&s, 1) + sand_count(&s, 0);
        CHECK(all > 1000);
        /* Run as the console would, a tenth of a second at a time: no grain
         * is lost or made, those over the neck are what is left to run, and
         * at the end there is none. */
        int kept = 1, late = 0;
        for (ms_t left = from; left > 0; left -= 100) {
            sand_fall(&s, left, 6);
            int up = sand_count(&s, 1), down = sand_count(&s, 0);
            if (up + down != all) kept = 0;
            if (abs(up - (int)(all * left / total)) > all / 60 + 2) late++;
        }
        CHECK(kept);
        CHECK(late < 60);
        for (int i = 0; i < 60; i++) sand_fall(&s, 0, 6);
        CHECK(sand_count(&s, 1) == 0 && sand_count(&s, 0) == all);
        /* Turned over: all of it up again. */
        sand_turn(&s);
        CHECK(sand_count(&s, 1) == all && sand_count(&s, 0) == 0);
    }
    /* Drawn a frame at a time it is as drawn afresh; and once it is all
     * gone, the glass is as it was. */
    static Mask rows;
    static u16 glass[SCR_W * SCR_H];
    mask_clear(&rows);
    memset(glass, 0, sizeof glass);
    sand_draw_glass(glass, &THEMES[0]);
    memcpy(fb_a, glass, sizeof glass);
    memcpy(fb_b, glass, sizeof glass);
    sand_fill(&s, 180000, 180000);
    sand_draw(fb_a, glass, &s, &rows);
    for (ms_t left = 180000; left > 120000; left -= 17) {
        sand_fall(&s, left, 1);
        sand_draw(fb_a, glass, &s, &rows);
    }
    sand_undrawn(&s);
    sand_draw(fb_b, glass, &s, &rows);
    CHECK(!memcmp(fb_a, fb_b, sizeof fb_a));
    int off = 0;
    Rect g = sand_glass_rect();
    for (int y = 0; y < SCR_H; y++)
        for (int x = 0; x < SCR_W; x++)
            if (fb_a[y * SCR_W + x] && (x < g.x0 || x >= g.x1 || y < g.y0 || y >= g.y1)) off++;
    CHECK(off == 0);
    memset(s.grain, 0, sizeof s.grain);
    sand_draw(fb_a, glass, &s, &rows);
    CHECK(!memcmp(fb_a, glass, sizeof fb_a));
}

/* ---- the keyboard ------------------------------------------------------------ */

static void tap_key(Keyboard *k, unsigned key) { kb_step(k, key, key); kb_step(k, 0, 0); }

static void test_keyboard(void)
{
    static Keyboard k;
    kb_open(&k, "", 6);
    CHECK(k.shift && k.len == 0);
    tap_key(&k, K_A);                              /* Q, as a name begins */
    CHECK(!strcmp(k.text, "Q") && !k.shift);
    tap_key(&k, K_A);
    CHECK(!strcmp(k.text, "Qq"));
    tap_key(&k, K_SELECT);                         /* a space, and a capital after it */
    CHECK(!strcmp(k.text, "Qq ") && k.shift);
    tap_key(&k, K_DOWN);
    tap_key(&k, K_LEFT);                           /* Ñ: one letter, two bytes */
    tap_key(&k, K_A);
    CHECK(!strcmp(k.text, "Qq Ñ") && k.len == 4);
    tap_key(&k, K_B);
    CHECK(!strcmp(k.text, "Qq ") && k.len == 3);
    for (int i = 0; i < 9; i++) tap_key(&k, K_A);  /* and no more than fit */
    CHECK(k.len == 6);
    /* Either shoulder is shift. */
    int was = k.shift;
    tap_key(&k, K_L);
    CHECK(k.shift == !was);
    tap_key(&k, K_R);
    CHECK(k.shift == was);
    /* The space bar is one key wide to the cross, and types a space. */
    kb_open(&k, "a", 6);
    k.row = 4; k.col = 4;
    tap_key(&k, K_RIGHT);
    CHECK(k.col >= 5 && k.col <= 7);
    tap_key(&k, K_A);
    CHECK(!strcmp(k.text, "a "));
    tap_key(&k, K_RIGHT);
    CHECK(k.col == 8);
    tap_key(&k, K_RIGHT);
    kb_step(&k, 0, 0);
    CHECK(kb_step(&k, K_A, K_A) == KB_DONE);
}

/* ---- what is on a dial --------------------------------------------------------- */

static void test_daynight(void)
{
    static DayNight n;
    /* Madrid, the 26th of December: up at 08:37 and gone at 17:54. */
    daynight_of(&n, PLACE_HOME, (u32)utc_of(2026, 12, 26, 12));
    CHECK(n.turns && n.rise == 8 * 60 + 37 && n.set == 17 * 60 + 54);
    CHECK(n.dawn < n.rise && n.dawn > n.rise - 45 && n.dusk > n.set && n.dusk < n.set + 45);
    CHECK(daynight_sky(&n, (u32)utc_of(2026, 12, 26, 12)).kind == SKY_SUN);
    CHECK(daynight_sky(&n, (u32)utc_of(2026, 12, 26, 22)).kind == SKY_MOON);
    CHECK(daynight_sky(&n, (u32)utc_of(2026, 12, 26, 3)).kind == SKY_MOON);
    CHECK(daynight_sky(&n, (u32)utc_of(2026, 12, 26, 18)).kind == SKY_SETTING);
    /* It only goes down in the evening, and only comes up in the morning. */
    int last = -1, ok = 1;
    for (int m = n.set; m < n.dusk; m++) {
        DialSky s = daynight_sky(&n, (u32)utc_of(2026, 12, 26, 0) + (u32)m * 60);
        if (s.kind != SKY_SETTING || s.sunk < last) ok = 0;
        last = s.sunk;
    }
    CHECK(ok);
    last = 256;
    for (int m = n.dawn; m < n.rise; m++) {
        DialSky s = daynight_sky(&n, (u32)utc_of(2026, 12, 26, 0) + (u32)m * 60);
        if (s.kind != SKY_SETTING || s.sunk > last) ok = 0;
        last = s.sunk;
    }
    CHECK(ok);
    /* Longyearbyen: no sunrise in June, nor in December. */
    int far = 0;
    while (PLACES[far].lat < 7800 && far < PLACE_COUNT - 1) far++;
    if (PLACES[far].lat >= 7800) {
        daynight_of(&n, far, (u32)utc_of(2026, 6, 21, 12));
        CHECK(!n.turns && daynight_sky(&n, (u32)utc_of(2026, 6, 21, 1)).kind == SKY_SUN);
        daynight_of(&n, far, (u32)utc_of(2026, 12, 21, 12));
        CHECK(!n.turns && daynight_sky(&n, (u32)utc_of(2026, 12, 21, 12)).kind == SKY_MOON);
    }
}

static void test_skyevents(void)
{
    CHECK(sky_event(civil_days(2026, 8, 12)) == SKY_SUN_ECLIPSE);
    CHECK(sky_event(civil_days(2026, 12, 14)) == SKY_METEORS);
    CHECK(sky_event(civil_days(2026, 12, 25)) == SKY_NOTHING);
    /* Mars opposite the sun on the 16th of January 2025, give or take a day;
     * and at most once in two years. */
    int seen = 0;
    for (int d = civil_days(2025, 1, 14); d <= civil_days(2025, 1, 18); d++) seen += sky_opposed(d) == 0;
    CHECK(seen == 1);
    int gap = 9999, was = -9999;
    for (int d = civil_days(2024, 1, 1); d < civil_days(2060, 1, 1); d++)
        if (sky_opposed(d) == 0) { if (d - was < gap) gap = d - was; was = d; }
    CHECK(gap > 700 && gap < 900);
}

static void test_dials(void)
{
    static Screen s;
    DateTime t;
    civil_from_secs((u32)utc_of(2026, 12, 26, 22), &t);
    /* The instruments are as large as the screen lets them be, and all of
     * them inside it. */
    static const int DIALS[] = {MODE_CLOCK, MODE_SETTINGS, MODE_SET, MODE_ALARM_EDIT, MODE_STOPWATCH, MODE_COUNTDOWN};
    static const int SIDES[] = {0, 6, 8, 12};
    for (int k = 0; k < 4; k++) {
        screen_look(SIDES[k], 12, NUM_ARABIC, 1, 1);
        for (unsigned i = 0; i < sizeof DIALS / sizeof *DIALS; i++) {
            screen_init(&s, DIALS[i], &THEMES[0]);
            int r = s.dial.r >> 8;
            CHECK(s.dial.cx - r >= 0 && s.dial.cx + r <= SCR_W && s.dial.cy - r >= 0 && s.dial.cy + r <= SCR_H);
        }
    }
    screen_look(0, 12, NUM_ARABIC, 1, 1);
    screen_init(&s, MODE_CLOCK, &THEMES[0]);
    CHECK(screen_set_label(&s, &t) && !strcmp(s.label, "sáb 26 dic") && !screen_set_label(&s, &t));
    screen_init(&s, MODE_SETTINGS, &THEMES[0]);
    CHECK(screen_set_label(&s, &t) && !strcmp(s.label, "sáb 26"));
    screen_look(0, 12, NUM_ARABIC, 0, 1);
    screen_init(&s, MODE_CLOCK, &THEMES[0]);
    CHECK(!s.dial.label);
    screen_look(0, 12, NUM_ARABIC, 1, 1);

    /* The hands drawn only where they were and are give the picture they
     * would give drawn whole. */
    static Mask m;
    screen_init(&s, MODE_STOPWATCH, &THEMES[0]);
    screen_prerender(fb_b, &s);
    static u16 clean[SCR_W * SCR_H];
    memcpy(clean, fb_b, sizeof clean);
    memcpy(fb_a, clean, sizeof clean);
    chrono_angles(&s.dial, 12345, s.dial.ang);
    dial_draw_hands(fb_a, FULL, &s.dial, s.dial.ang);
    int ok = 1;
    for (int i = 1; i < 40; i++) {
        u16 now[HANDS];
        chrono_angles(&s.dial, 12345 + i * 4217, now);
        mask_clear(&m);
        for (int h = 0; h < HANDS; h++) {
            hand_mask(&s.dial, h, s.dial.ang[h], &m);
            hand_mask(&s.dial, h, now[h], &m);
            s.dial.ang[h] = now[h];
        }
        for (int y = m.y0; y < m.y1; y++)
            for (int x = m.lo[y]; x <= m.hi[y]; x++) fb_a[y * SCR_W + x] = clean[y * SCR_W + x];
        dial_draw_hands_masked(fb_a, &m, &s.dial, s.dial.ang);
        memcpy(fb_b, clean, sizeof clean);
        dial_draw_hands(fb_b, FULL, &s.dial, s.dial.ang);
        if (memcmp(fb_a, fb_b, sizeof fb_a)) ok = 0;
    }
    CHECK(ok);

    /* The reading, redrawn from the first figure that is another. */
    char was[READING_LEN] = {0}, b[READING_LEN];
    fill_rect(fb_a, FULL, PAGE_BG);
    ok = 1;
    for (ms_t v = 59000; v < 3720000; v += 61377) {
        fmt_duration(b, v);
        screen_draw_reading(fb_a, was, b, 0);
        char none[READING_LEN] = {0};
        fill_rect(fb_b, FULL, PAGE_BG);
        screen_draw_reading(fb_b, none, b, 0);
        if (memcmp(fb_a, fb_b, sizeof fb_a)) ok = 0;
    }
    CHECK(ok);
    fmt_glass(b, 300000);  CHECK(!strcmp(b, "05':00\""));
    fmt_glass(b, 299999);  CHECK(!strcmp(b, "05':00\""));
    fmt_glass(b, 1);       CHECK(!strcmp(b, "00':01\""));
    fmt_glass(b, 0);       CHECK(!strcmp(b, "00':00\""));
    CHECK(glass_length(300000) == 1 && glass_length(301000) == -1);
}

/* The earth with cities on it: what each one says keeps clear of what is
 * written in the corners, is all inside the screen, and goes with the next
 * drawing. */
static void test_earth_cities(void)
{
    static u16 still[SCR_W * SCR_H], bare[SCR_W * SCR_H], quick[SCR_W * SCR_H];
    static Dyes dyes;
    static BallQuick q;
    static Dots dots;
    int bad = 0, left = 0, kept = 0, seen = 0;
    for (int n = 0; n < 60; n++) {
        Earth e;
        EarthNote pn, was = {0};
        Rect dirty[HEMI_LINES];
        City c[CITIES];
        const Place *p = &PLACES[n * 97 % PLACE_COUNT];
        u32 now = (u32)utc_of(2026, 1 + n % 12, 26, n % 24) + (u32)n * 61, lon;
        int lat;
        hemi_sky(p, now, sun_at(now), &e, &pn);
        Look k = hemi_look(&e, n % HEMI_VIEWS, n % 3 != 0);
        hemi_over(&e, k, &lon, &lat);
        Ball b = hemi_ball(&e, lon, lat, hemi_radius(k));
        for (int i = 0; i < CITIES; i++) c[i] = (City){i, (n * 131 + i * i * 37) % PLACE_COUNT, n * 7 % 1440, i % 3 - 1, 0, 0};
        hemi_draw_round(still, k, 0);
        ball_draw(still, &b, 0, BALL_ROWS(b.r));
        memcpy(bare, still, sizeof bare);
        hemi_write(bare, &was, &pn, dirty);
        hemi_dress(bare, still, &e, &b, k, 0, 0);
        memcpy(fb_b, bare, sizeof fb_b);
        hemi_dress(fb_b, still, &e, &b, k, c, CITIES);
        for (int i = 0; i < CITIES; i++) {
            Rect w = hemi_word(i);
            bad += w.x0 < 0 || w.x1 > SCR_W || w.y0 < 0 || w.y1 > SCR_H;
        }
        hemi_dress(fb_b, still, &e, &b, k, 0, 0);
        left += memcmp(fb_b, bare, sizeof bare) != 0;
        if (getenv("V") && memcmp(fb_b, bare, sizeof bare)) {
            int x0 = 999, x1 = 0, y0 = 999, y1 = 0, m = 0;
            for (int i = 0; i < SCR_W * SCR_H; i++) if (fb_b[i] != bare[i]) { int x = i % SCR_W, y = i / SCR_W; m++; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; }
            printf("n %d view %d ring %d: %d pixels %d..%d %d..%d;", n, n % HEMI_VIEWS, k.ring, m, x0, x1, y0, y1);
            for (int i = 0; i < CITIES; i++) { Rect w = hemi_word(i); printf(" (%d %d %d %d)", w.x0, w.y0, w.x1, w.y1); }
            printf("\n");
        }
        /* On the move: of the last picture's dots there is nothing left once
         * they are lifted, wherever they were and whatever they were over. */
        b.dyes = &dyes;
        if (!n || n % 12 == 0) ball_dye(&dyes, b.day, b.night);
        hemi_undress(bare, still);
        ball_edge(bare, &b, 0, 1);
        dots.n = 0;
        ball_spin(&q, &b, BALL_COARSE);
        hemi_show(bare, 0, &q, &b, -1, 1);
        memcpy(quick, bare, sizeof quick);
        k.ring = 0;                                          /* for the beads are never lifted, but gone over */
        hemi_dots(bare, &e, &b, k, c, CITIES, &dots);
        seen += memcmp(bare, quick, sizeof quick) != 0 && dots.n == CITIES + 1;
        hemi_lift(bare, &dots);
        kept += memcmp(bare, quick, sizeof quick) == 0 && !dots.n;
    }
    CHECK(!bad && !left);
    CHECK(seen == 60 && kept == 60);
}

/* ---- a world that turns ----------------------------------------------------------- */

static u32 turn_deg(double deg) { return (u32)(s64)floor(deg / 360 * 4294967296.0 + .5); }
static int lat_deg(double deg) { return (int)floor(deg / 360 * 65536 + .5); }

/* The Earth in June from over somewhere, with the sun over somewhere else. */
static Ball over_earth(double lat, double lon, int r, double sun_lat, double sun_lon)
{
    Earth e = {.sun = turn_deg(sun_lon), .sun_lat = lat_deg(sun_lat), .month = 6};
    return hemi_ball(&e, turn_deg(lon), lat_deg(lat), r);
}

/* What there is at a place on it, or nothing if it is round the back. */
enum { BEHIND_IT = -1, DARK, SANDY, WET, WHITE_, OTHER };
static int there_is(const u16 *fb, const Ball *b, double lat, double lon)
{
    int at[3];
    ball_at(b, turn_deg(lon), lat_deg(lat), at);
    if (at[2] < 0) return BEHIND_IT;
    /* Of nine pixels, what most of it is. */
    int x = b->cx + (at[0] * b->r >> 14), y = b->cy - (at[1] * b->r >> 14), r = 0, g = 0, l = 0;
    for (int i = 0; i < 9; i++) {
        u16 c = fb[(y + i / 3 - 1) * SCR_W + x + i % 3 - 1];
        r += c & 31; g += c >> 5 & 31; l += c >> 10 & 31;
    }
    if (r < 30 && g < 30 && l < 36) return DARK;
    if (r > 120 && r - l < 50 && l - r < 50) return WHITE_;
    return r > l + 30 ? SANDY : l > r + 20 ? WET : OTHER;
}

static void test_ball(void)
{
    static Dyes dyes;
    static BallQuick q;
    static u16 good[SCR_W * SCR_H], quick[SCR_W * SCR_H];
    const u16 none = 0x7C1F;
    int at[3];
    /* What is under you is in the middle; what is a quarter of the way
     * round, on the edge; the north is up, and the rest is behind. */
    Ball b = over_earth(0, 30, 70, 0, 30);
    CHECK(b.sun[2] > 16300 && abs(b.sun[0]) < 40 && abs(b.sun[1]) < 40);
    ball_at(&b, turn_deg(30), 0, at);
    CHECK(at[2] > 16300 && abs(at[0]) < 40 && abs(at[1]) < 40);
    ball_at(&b, turn_deg(120), 0, at);
    CHECK(at[0] > 16300 && abs(at[1]) < 40 && abs(at[2]) < 40);
    ball_at(&b, turn_deg(77), lat_deg(90), at);
    CHECK(at[1] > 16300 && abs(at[0]) < 40 && abs(at[2]) < 40);
    ball_at(&b, turn_deg(210), 0, at);
    CHECK(at[2] < -16300);
    b = over_earth(90, 0, 70, 0, 0);
    ball_at(&b, turn_deg(90), 0, at);                       /* from over the pole, the east of below is the right */
    CHECK(at[0] > 16300 && abs(at[1]) < 40);
    ball_at(&b, 0, 0, at);
    CHECK(at[1] < -16300);
    /* The maps the right way round, with the good picture and with the
     * quick one: deserts, seas and ice where they are. */
    static const struct { double lat, lon; int is; } LAND[] = {
        {23, 5, SANDY}, {20, 47, SANDY}, {-25, 133, SANDY}, {0, -30, WET}, {0, -140, WET}, {-30, 80, WET}, {40, -40, WET},
        {-85, 0, WHITE_}, {75, -40, WHITE_}, {-80, 120, WHITE_}};
    int wrong[2] = {0}, dark[2] = {0}, looked = 0;
    double off = 0, worst = 0, edge = 0;
    int bands = 0, holes = 0, out = 0, copied = 0;
    b = over_earth(0, 0, 76, 23, 0);
    ball_dye(&dyes, b.day, b.night);
    for (int n = 0; n < 30; n++) {
        double lat = n < 10 ? LAND[n].lat : (n * 37) % 181 - 90, lon = n < 10 ? LAND[n].lon + 20 : n * 83 % 360 - 180;
        int r = 62 + n % 15;
        /* With the sun fifty degrees off, or behind. */
        b = over_earth(lat, lon, r, lat > 40 ? lat - 50 : lat < -40 ? lat + 50 : 0, lon + (n % 2 ? 40 : -40));
        b.dyes = &dyes;
        for (int i = 0; i < SCR_W * SCR_H; i++) good[i] = quick[i] = fb_a[i] = none;
        ball_draw(good, &b, 0, BALL_ROWS(r));
        for (int from = 0; from < BALL_ROWS(r); from += 14) ball_draw(fb_a, &b, from, from + 14);
        bands += memcmp(fb_a, good, sizeof good) != 0;
        ball_spin(&q, &b, BALL_EVEN);
        ball_show(quick, &q);
        ball_spin(&q, &b, BALL_ODD);
        ball_show(quick, &q);
        for (int i = 0; i < 4; i++) ball_edge(quick, &b, i, 4);
        /* All of it is there, and nothing further out; and each pixel is
         * much as it is in the other. */
        double all = 0, most = 0, rim = 0;
        int k = 0, m = 0;
        for (int y = 0; y < SCR_H; y++) for (int x = 0; x < SCR_W; x++) {
            double d = hypot(x + .5 - b.cx, y + .5 - b.cy);
            u16 a = good[y * SCR_W + x], c = quick[y * SCR_W + x];
            if (d < r + 1 && c == none) holes++;
            if (d > r + BALL_AIR + 1 && (a != none || c != none)) out++;
            double e = (abs((a & 31) - (c & 31)) + abs((a >> 5 & 31) - (c >> 5 & 31)) + abs((a >> 10 & 31) - (c >> 10 & 31))) / 3.0;
            if (d < r - 4) { all += e; k++; if (e > most) most = e; }
            if (d > r - 1 && d < r + 2 && c != none) { rim += e; m++; }
        }
        off += all / k / 30;
        edge += rim / m / 30;
        if (all / k > worst) worst = all / k;
        for (int i = 0; i < 10; i++) {
            int is = there_is(good, &b, LAND[i].lat, LAND[i].lon);
            ball_at(&b, turn_deg(LAND[i].lon), lat_deg(LAND[i].lat), at);
            int lit = (at[0] * b.sun[0] + at[1] * b.sun[1] + at[2] * b.sun[2]) >> 14;
            if (at[2] < 9000 || lit < 6000) continue;        /* foreshortened, or by the evening's light; */
            double half = sqrt(2 + 2 * b.sun[2] / 16384.0);
            if (LAND[i].is == WET && (lit + at[2]) / half > 15000) continue;         /* or the sun is in it */
            looked++;
            if (getenv("V") && is != LAND[i].is) printf("over %.0f %.0f, sun %d %d %d: at %.0f %.0f there is %d and not %d\n",
                                                        lat, lon, b.sun[0], b.sun[1], b.sun[2], LAND[i].lat, LAND[i].lon, is, LAND[i].is);
            wrong[0] += is != LAND[i].is;
            wrong[1] += there_is(quick, &b, LAND[i].lat, LAND[i].lon) != LAND[i].is;
        }
        /* The same with the sun behind: the night. */
        b = over_earth(lat, lon, r, -lat, lon + 180);
        b.dyes = &dyes;
        ball_draw(good, &b, 0, BALL_ROWS(r));
        ball_spin(&q, &b, BALL_COARSE);
        ball_show(quick, &q);
        for (int i = 0; i < 10; i++) {
            if (LAND[i].is != WET) continue;
            int is = there_is(good, &b, LAND[i].lat, LAND[i].lon);
            ball_at(&b, turn_deg(LAND[i].lon), lat_deg(LAND[i].lat), at);
            if (at[2] < 5000) continue;                      /* or by the edge, which is by itself */
            dark[0] += is != DARK;
            dark[1] += there_is(quick, &b, LAND[i].lat, LAND[i].lon) != DARK;
        }
        /* And the edge from one to another: it, and not more. */
        for (int i = 0; i < SCR_W * SCR_H; i++) fb_a[i] = fb_b[i] = none;
        ball_edge(fb_a, &b, 0, 1);
        ball_edge_show(fb_b, fb_a, &b, 0, 1);
        copied += memcmp(fb_a, fb_b, sizeof(u16) * SCR_W * SCR_H) != 0;
    }
    CHECK(looked > 20 && !wrong[0] && !wrong[1]);
    CHECK(!dark[0] && !dark[1]);
    CHECK(!bands && !holes && !out && !copied);
    CHECK(off < 1.6 && worst < 3 && edge < 4);
    if (getenv("V")) printf("ball: %d looked at, wrong %d %d, not dark %d %d; off by %.2f, %.2f the most, %.2f at the edge\n",
                            looked, wrong[0], wrong[1], dark[0], dark[1], off, worst, edge);
}

static void test_swing(void)
{
    /* Held, it gathers speed and no more than there is; let go of when it is
     * going fast it goes on, further than it was, and comes home and stays,
     * a touch past it at the most each time. */
    for (int ms = 17; ms <= 50; ms += 11)
        for (int held = 60; held < 2000; held += held / 2) {
            Swing s = {0};
            int t = 0, still = 0;
            float far = 0, fast = 0;
            for (; t < held; t += ms) CHECK(swing_step(&s, -1, 300, ms));
            float at = s.at, rate = s.rate;
            CHECK(at < 0 && rate < 0 && rate >= -300);
            while (s.how != SWING_HOME && t < 20000) {
                swing_step(&s, 0, 300, ms);
                t += ms;
                if (s.at < far) far = s.at;
                if (s.rate > fast) fast = s.rate;
            }
            CHECK(t < 9000 + held && far < at && s.at == 0 && s.rate == 0);
            CHECK(rate > -150 || far < at - 40);             /* it had way on it */
            CHECK(fast <= 1440);
            still = swing_step(&s, 0, 300, ms);
            CHECK(!still && s.at == 0);
        }
    /* The other way, it brakes sooner than it gathered. */
    Swing s = {0};
    int up = 0, down = 0;
    while (s.rate < 290) { swing_step(&s, 1, 300, 17); up++; }
    while (s.rate > 0) { swing_step(&s, -1, 300, 17); down++; }
    CHECK(down * 3 < up);
    /* Sent home from somewhere, it goes there without a push, faster the
     * further it is, and hardly past it; and it can be told of another place
     * on the way. */
    int last = 0;
    for (int from = 10; from <= 360; from += 50) {
        s = (Swing){0};
        swing_roll(&s, (float)-from);
        int t = 0;
        float past = 0;
        while (s.how != SWING_HOME && t < 9000) { swing_step(&s, 0, 330, 33); t += 33; if (s.at > past) past = s.at; }
        CHECK(t < 2400 && t >= last && past < 2.5f);
        last = t;
    }
    swing_roll(&s, 90);
    for (int i = 0; i < 10; i++) swing_step(&s, 0, 330, 33);
    float going = s.rate;
    CHECK(s.at < 80 && going < -100);
    swing_roll(&s, s.at + 40);
    CHECK(s.rate == going);
    swing_step(&s, 0, 330, 17);
    CHECK(s.rate < 0);
}

/* ---- the settings ----------------------------------------------------------------- */

static int set_press(SettingsUI *u, unsigned key, SaveData *d)
{
    int r = settings_step(u, key, key, d);
    settings_step(u, 0, 0, d);
    return r;
}

static void test_settings(void)
{
    static SaveData d;
    SettingsUI u;
    save_defaults(&d);
    settings_open(&u);
    CHECK(set_press(&u, K_A, &d) == SET_CLOCK);
    CHECK(set_press(&u, K_UP, &d) == SET_NONE && u.row == ST_TIME);
    CHECK(set_press(&u, K_DOWN, &d) == SET_MOVED && u.row == ST_PLACE);
    CHECK(set_press(&u, K_A, &d) == SET_PLACE && d.place == PLACE_HOME);
    CHECK(set_press(&u, K_SELECT, &d) == SET_SLEEP);
    /* Another city: there or not; and A, to choose it. */
    CHECK(set_press(&u, K_DOWN, &d) == SET_MOVED && u.row == ST_CITY && d.city[0] == NO_CITY);
    CHECK(set_press(&u, K_RIGHT, &d) == SET_KEPT && d.city[0] < PLACE_COUNT);
    CHECK(set_press(&u, K_LEFT, &d) == SET_KEPT && d.city[0] == NO_CITY && set_press(&u, K_A, &d) == SET_CITY);
    d.city[0] = 77;
    set_press(&u, K_LEFT, &d);
    CHECK(d.city[0] == NO_CITY && set_press(&u, K_LEFT, &d) == SET_KEPT && d.city[0] == 77);
    d.city[0] = NO_CITY;
    set_press(&u, K_UP, &d);
    /* Round the pages, each where it was left; and none longer than the
     * screen. */
    int rows[TABS] = {0};
    for (int i = 0; i < ST_ROWS; i++) rows[settings_tab(i)]++;
    for (int t = 0; t < TABS; t++) {
        CHECK(rows[t] >= 1 && rows[t] <= 7);
        CHECK(set_press(&u, K_R, &d) == SET_MOVED && settings_tab(u.row) == (t + 1) % TABS);
    }
    CHECK(u.row == ST_PLACE);
    CHECK(set_press(&u, K_L, &d) == SET_MOVED && settings_tab(u.row) == TAB_BATTERY);
    /* What the battery is saved with is seen on the dial. */
    CHECK(u.row == ST_SLEEP && set_press(&u, K_A, &d) == SET_SLEEP);
    set_press(&u, K_DOWN, &d);
    CHECK(u.row == ST_NAP && !settings_nap(&d) && set_press(&u, K_A, &d) == SET_KEPT && settings_nap(&d) == 1);
    CHECK(set_press(&u, K_LEFT, &d) == SET_KEPT && set_press(&u, K_LEFT, &d) == SET_KEPT && settings_nap(&d) == 60);
    set_press(&u, K_DOWN, &d);
    CHECK(u.row == ST_SAVER && !d.saver && set_press(&u, K_A, &d) == SET_LOOK && d.saver);
    CHECK(set_press(&u, K_LEFT, &d) == SET_LOOK && !d.saver && set_press(&u, K_DOWN, &d) == SET_NONE);
    CHECK(set_press(&u, K_L, &d) == SET_MOVED && u.row == ST_LOOK && d.look == LOOK_AUTO);
    for (int i = 0; i < LOOKS; i++) CHECK(set_press(&u, K_A, &d) == SET_PAINT && d.look == (i + 1) % LOOKS);
    set_press(&u, K_DOWN, &d);
    CHECK(!settings_dim(&d) && set_press(&u, K_RIGHT, &d) == SET_KEPT && settings_dim(&d) > 0);
    CHECK(settings_night(&d, 23 * 3600) && settings_night(&d, 86400 * 5) && !settings_night(&d, 7 * 3600)
          && settings_night(&d, 7 * 3600 - 1) && !settings_night(&d, 22 * 3600 - 1));
    d.night_from = 1; d.night_to = 6;
    CHECK(settings_night(&d, 3600) && !settings_night(&d, 0) && !settings_night(&d, 6 * 3600));
    d.night_to = 1;
    for (int h = 0; h < 24; h++) CHECK(!settings_night(&d, (u32)h * 3600));
    /* What sounds is heard as it is chosen, and A only hears it again. */
    u.row = ST_CHIMES;
    CHECK(set_press(&u, K_LEFT, &d) == SET_HEARD && d.chimes == CHIME_QUARTERS);
    CHECK(set_press(&u, K_A, &d) == SET_HEAR && d.chimes == CHIME_QUARTERS);
    set_press(&u, K_DOWN, &d);
    for (int i = 0; i < BELLS; i++) CHECK(set_press(&u, K_RIGHT, &d) == SET_HEARD && d.bell == (i + 1) % BELLS);
    set_press(&u, K_DOWN, &d);
    CHECK(d.tick && set_press(&u, K_A, &d) == SET_KEPT && !d.tick);
    u.row = ST_SKY;
    CHECK(set_press(&u, K_DOWN, &d) == SET_NONE);
    CHECK(set_press(&u, K_A, &d) == SET_LOOK && d.no_sky == 1);
    set_press(&u, K_UP, &d);
    CHECK(set_press(&u, K_LEFT, &d) == SET_LOOK && d.no_date == 1);
    set_press(&u, K_UP, &d);
    for (int i = 0; i < MOTIONS; i++) CHECK(set_press(&u, K_RIGHT, &d) == SET_LOOK && d.motion == (i + 1) % MOTIONS);
    /* Every combination of them makes a dial. */
    for (d.shape = 0; d.shape < SHAPES; d.shape++)
        for (d.numerals = 0; d.numerals < NUMERAL_STYLES; d.numerals++)
            for (d.hours24 = 0; d.hours24 < 2; d.hours24++) {
                static Screen s;
                screen_look(settings_sides(&d), settings_hours(&d), settings_numerals(&d), 1, 1);
                screen_init(&s, MODE_CLOCK, &THEMES[d.theme]);
                screen_prerender(fb_a, &s);
            }
    screen_look(0, 12, NUM_ARABIC, 1, 1);
    CHECK(set_press(&u, K_B, &d) == SET_BACK);
}

/* The card that puts the console to sleep: only without the wire, and with
 * something to ring, is there anything to choose. Asleep is what is offered,
 * wherever the time goes on without the console; and when nobody is there to
 * choose, only if nothing is lost by it. */
static void test_nap(void)
{
    u32 now = (u32)utc_of(2026, 12, 27, 23), at = (u32)utc_of(2026, 12, 28, 7);
    static const char *const LONG = "ÑÑÑÑÑÑÑÑÑÑÑÑÑÑÑÑ";
    for (int k = 0; k < 8; k++) {
        Nap n = {k & 1, k >> 1 & 1, k & 4 ? at : NEVER, "Medicinas", 9};
        if (n.wakes && !n.clock) continue;
        nap_open(&n);
        int rings = n.at != NEVER, choice = n.clock && !n.wakes && rings;
        CHECK(nap_choice(&n) == choice);
        CHECK(n.deep == n.clock && nap_safe(&n) == (n.clock && (n.wakes || !rings)));
        int was = n.deep;
        CHECK(nap_step(&n, K_RIGHT) == (choice ? NAP_MOVED : NAP_NONE) && n.deep == (choice ? !was : was));
        CHECK(nap_step(&n, K_A) == NAP_GO && nap_step(&n, K_B) == NAP_BACK && nap_step(&n, 0) == NAP_NONE);
        nap_draw(fb_a, &n, now);
        n.at = rings ? now + 86400 * 20 : NEVER;
        n.what = LONG;
        nap_draw(fb_a, &n, now);
        /* Nothing touches the sides. */
        int clean = 1;
        for (int y = 0; y < SCR_H; y++)
            for (int x = 0; x < 3; x++) clean &= fb_a[y * SCR_W + x] == PAGE_BG && fb_a[y * SCR_W + 239 - x] == PAGE_BG;
        CHECK(clean);
    }
}

/* Everything that says something is drawn, whatever it says. */
static void test_screens(void)
{
    static Alarms as;
    static AlarmList l;
    static Reminders rs;
    static DayList dl;
    for (int i = 0; i < MAX_ALARMS; i++) {
        alarm_new(&as.a[i], (u16)(i + 1), i * 97 % 1440);
        as.a[i].days = (u8)(i * 23 & ALL_DAYS);
        as.a[i].ntimes = (u8)(1 + i % MAX_TIMES);
        for (int k = 1; k < as.a[i].ntimes; k++) as.a[i].times[k] = (u16)((i * 97 + 200 * k) % 1440);
        for (int k = 0; k < i; k++) { as.a[i].label[2 * k] = (char)0xC3; as.a[i].label[2 * k + 1] = (char)0x91; }
    }
    list_open(&l);
    for (int i = 0; i < MAX_ALARMS + 3; i++) {
        int slot;
        alarmui_draw_list(fb_a, &as, &l, (u32)utc_of(2026, 12, 26, 22));
        list_step(&l, &as, K_DOWN, K_DOWN, (u32)utc_of(2026, 12, 26, 22), &slot);
        list_step(&l, &as, 0, 0, (u32)utc_of(2026, 12, 26, 22), &slot);
    }
    CHECK(l.sel == MAX_ALARMS - 1 && l.top == MAX_ALARMS - FORM_ROWS);
    /* What an alarm says of itself never reaches its hour, which is the same
     * wherever it is: the column before it is empty. */
    {
        static Alarms one;
        int clean = 1;
        for (int i = 0; i < 1440; i += 7) {
            alarm_new(&one.a[0], 1, i);
            list_open(&l);
            form_forget();
            alarmui_draw_list(fb_a, &one, &l, (u32)utc_of(2026, 12, 26, 22));
            for (int y = 36; y < 50; y++) clean &= fb_a[y * SCR_W + 133] == CARD_UP;
        }
        CHECK(clean);
    }
    for (int i = 0; i < 14; i++) {
        rem_new(&rs.r[i], (u16)(i + 1), 2026, 12, 26, i * 60);
        rs.r[i].repeat = (u8)(i % REPEATS);
        rs.r[i].timed = i % 3 != 0;
        rs.r[i].lead = (u16)(i * 700);
    }
    for (int k = 0; k < 2; k++) {
        day_open(&dl, 2026, 12, 26, civil_days(2026, 12, 26) + k);
        form_forget();
        day_draw(fb_a, &dl, &rs);
    }
    for (int y = 2000; y < 2100; y += 9)
        for (int m = 1; m <= 12; m++) {
            Month mo = {.kind = (y / 9 + m) % 3, .year = y, .month = m, .today = 1 + m, .morning = 0x55555555, .evening = 0x33333333};
            cal_draw(fb_a, &mo);
            Rect a = cal_cell(y, m, 1), b = cal_cell(y, m, civil_days_in_month(y, m)), w = cal_weeks_rect();
            CHECK(a.x0 >= w.x0 && a.y0 >= w.y0 && b.y1 <= w.y1 && b.x1 <= w.x1);
        }
}

/* A form drawn only where it changed is the same picture as drawn from
 * nothing, whatever is done to it. */
static AlarmList pl;
static AlarmEdit pe;
static RemEdit pr;
static DayList pd;
static SetClock ps;
static SettingsUI pu;
static Alarms pas;
static Reminders prs;
static SaveData psd;
static PlaceUI pp;
static Mission pm;
static u32 pnow;

static void draw_form(u16 *fb, int which)
{
    switch (which) {
    case 0: alarmui_draw_list(fb, &pas, &pl, pnow); break;
    case 1: alarmui_draw_edit(fb, &pe); break;
    case 2: rem_edit_draw(fb, &pr); break;
    case 3: day_draw(fb, &pd, &prs); break;
    case 4: setclock_draw(fb, &ps, SOURCE_RTC_LOST); break;
    case 5: settings_draw(fb, &pu, &psd, pnow, SOURCE_RTC); break;
    case 6: placeui_draw(fb, &pp, PLACE_HOME, pnow); break;
    case 7: mission_draw(fb, &pm, "Medicinas · 07:00"); break;
    }
}

static void test_only_what_changed(void)
{
    static const unsigned PRESS[] = {K_UP, K_DOWN, K_LEFT, K_RIGHT, K_L, K_R, K_A, K_UP, K_DOWN, K_RIGHT, K_SELECT, K_A | K_UP};
    save_defaults(&psd);
    pnow = (u32)utc_of(2026, 12, 26, 22);
    for (int i = 0; i < 5; i++) {
        alarm_new(&pas.a[i], (u16)(i + 1), i * 97 % 1440);
        pas.a[i].days = (u8)(i * 23 & ALL_DAYS);
        pas.a[i].ntimes = (u8)(1 + i % 3);
        for (int k = 1; k < pas.a[i].ntimes; k++) pas.a[i].times[k] = (u16)((i * 97 + 200 * k) % 1440);
        rem_new(&prs.r[i], (u16)(i + 1), 2026, 12, 26, i * 60);
        prs.r[i].repeat = (u8)(i % REPEATS);
        prs.r[i].timed = i != 2;
        prs.r[i].text = (u8)(i + 1);
        text_store(i + 1, i & 1 ? "Comprar pan" : "Llamar al fontanero por lo de la gotera del baño, y que traiga la pieza");
    }
    u32 seed = 7;
    for (int which = 0; which < 8; which++) {
        int differ = 0, drawn = 0;
        list_open(&pl);
        edit_open(&pe, &pas, 1, 0, 0);
        rem_edit_open(&pr, &prs, 1, 0, 0, 0, 0, civil_days(2026, 12, 26), 0);
        day_open(&pd, 2026, 12, 26, civil_days(2026, 12, 26));
        setclock_open(&ps, pnow);
        settings_open(&pu);
        mission_open(&pm, 5, 99);
        { static SaveData at; save_defaults(&at); at.place = 14; at.city[1] = 3; placeui_open(&pp, &at, -1); }
        memset(fb_a, 0, sizeof fb_a);
        memset(fb_b, 0, sizeof fb_b);
        form_forget();
        draw_form(fb_a, which);
        for (int n = 0; n < 250; n++) {
            seed = seed * 1103515245u + 12345u;
            unsigned hit = PRESS[(seed >> 16) % (sizeof PRESS / sizeof *PRESS)];
            int slot;
            for (int up = 0; up < 2; up++) {
                unsigned held = up ? 0 : hit;
                hit = up ? 0 : hit;
                switch (which) {
                case 0: list_step(&pl, &pas, held, hit, pnow, &slot); break;
                case 1: edit_step(&pe, held, hit); break;
                case 2: rem_edit_step(&pr, held, hit); break;
                case 3: day_step(&pd, &prs, held, hit, &slot); break;
                case 4: setclock_step(&ps, held, hit); break;
                case 5: settings_step(&pu, held, hit, &psd); break;
                case 6: placeui_step(&pp, held, hit, PLACE_HOME, place_to_utc(&PLACES[PLACE_HOME], pnow)); break;
                case 7: mission_step(&pm, held, hit); mission_pass(&pm, 1 + (int)(seed >> 24) % 9); pm.yes = 0; break;
                }
            }
            if (n % 40 == 39) pnow += 60;
            pl.knob = 0;                 /* on its way it is drawn by itself */
            draw_form(fb_a, which);
            for (Rect r; form_changed(&r); ) drawn += (r.x1 - r.x0) * (r.y1 - r.y0);
            form_forget();
            draw_form(fb_b, which);
            differ += memcmp(fb_a, fb_b, sizeof fb_a) != 0;
        }
        if (differ) printf("form %d: %d of 250\n", which, differ);
        CHECK(differ == 0);
        /* And it is a part of it: under a third of the screen a time, or,
         * of the list of places, which goes by, what it takes of it. */
        CHECK(drawn / 250 < SCR_W * SCR_H / (which == 6 ? 2 : 3));
    }
}

/* ---- places and their clocks -------------------------------------------- */

#include "placeref.h"

static const Place *the_place(const char *name) { return &PLACES[place_named(name)]; }

/* The offset a minute before and a minute after a change, UTC. */
static int changes(const char *name, int y, int m, int d, int h, int mi, int before, int after)
{
    const Place *p = the_place(name);
    DateTime t = {y, m, d, h, mi, 0, 0};
    long long at = civil_to_secs(&t);
    return p && place_offset_utc(p, at - 60) == before && place_offset_utc(p, at + 60) == after;
}

static void test_place(void)
{
    /* The next change, to the second; and none where there is none. */
    {
        const Place *m = &PLACES[PLACE_HOME];
        DateTime a = {2026, 12, 27, 7, 0, 0, 0}, b = {2027, 3, 28, 1, 0, 0, 0}, c = {2027, 10, 31, 1, 0, 0, 0};
        long long from = civil_to_secs(&a), first = civil_to_secs(&b), second = civil_to_secs(&c);
        CHECK(place_next_change(m, from, from + 400 * 86400LL) == first);
        CHECK(place_next_change(m, first, first + 400 * 86400LL) == second);
        CHECK(place_next_change(m, from, from + 86400) == from + 86400);
        CHECK(place_next_change(the_place("Tokio"), from, from + 400 * 86400LL) == from + 400 * 86400LL);
    }
    CHECK(!strcmp(place_name(&PLACES[PLACE_HOME]), "Madrid"));
    /* 2026's changes, from the IANA database, in UTC. */
    CHECK(changes("Madrid", 2026, 3, 29, 1, 0, 60, 120));
    CHECK(changes("Madrid", 2026, 10, 25, 1, 0, 120, 60));
    CHECK(changes("Londres", 2026, 3, 29, 1, 0, 0, 60));
    CHECK(changes("Nueva York", 2026, 3, 8, 7, 0, -300, -240));
    CHECK(changes("Nueva York", 2026, 11, 1, 6, 0, -240, -300));
    CHECK(changes("Los Ángeles", 2026, 3, 8, 10, 0, -480, -420));
    CHECK(changes("Sídney", 2026, 4, 4, 16, 0, 660, 600));
    CHECK(changes("Sídney", 2026, 10, 3, 16, 0, 600, 660));
    CHECK(changes("Auckland", 2026, 4, 4, 14, 0, 780, 720));
    CHECK(changes("Auckland", 2026, 9, 26, 14, 0, 720, 780));
    CHECK(changes("Santiago", 2026, 4, 5, 3, 0, -180, -240));
    CHECK(changes("Santiago", 2026, 9, 6, 4, 0, -240, -180));
    CHECK(changes("El Cairo", 2026, 4, 23, 22, 0, 120, 180));
    CHECK(changes("El Cairo", 2026, 10, 29, 21, 0, 180, 120));
    CHECK(changes("Tokio", 2026, 7, 1, 0, 0, 540, 540));
    CHECK(changes("Katmandú", 2026, 1, 1, 0, 0, 345, 345));
    /* Local to UTC, summer and winter; the hour shown twice is the first. */
    const Place *mad = the_place("Madrid");
    DateTime w = {2026, 12, 26, 12, 0, 0, 0}, su = {2026, 7, 1, 12, 0, 0, 0};
    CHECK(place_to_utc(mad, civil_to_secs(&w)) == (long long)civil_to_secs(&w) - 3600);
    CHECK(place_to_utc(mad, civil_to_secs(&su)) == (long long)civil_to_secs(&su) - 7200);
    DateTime twice = {2026, 10, 25, 2, 30, 0, 0};
    CHECK(place_to_utc(mad, civil_to_secs(&twice)) == (long long)civil_to_secs(&twice) - 7200);
    DateTime first = {2000, 1, 1, 0, 30, 0, 0};
    CHECK(place_to_utc(mad, civil_to_secs(&first)) == -1800);
    /* All of them, against Python's reading of the same database: winter
     * and summer, and both sides of every change of every rule for forty
     * years. */
    int ok = 1;
    CHECK((int)(sizeof REF_YEAR / sizeof *REF_YEAR) == PLACE_COUNT);
    for (int i = 0; i < PLACE_COUNT; i++) {
        const Place *p = &PLACES[i];
        if (place_offset_utc(p, REF_JAN) != REF_YEAR[i][0] || place_offset_utc(p, REF_JUL) != REF_YEAR[i][1]) {
            printf("offset of %s: %d %d\n", place_name(p), place_offset_utc(p, REF_JAN), place_offset_utc(p, REF_JUL));
            ok = 0;
        }
    }
    for (int i = 0; i < (int)(sizeof REF_CHANGE / sizeof *REF_CHANGE); i++) {
        const Place *p = &PLACES[REF_CHANGE[i].place];
        if (place_offset_utc(p, REF_CHANGE[i].at) != REF_CHANGE[i].is) {
            printf("%s at %u: %d, not %d\n", place_name(p), (unsigned)REF_CHANGE[i].at,
                   place_offset_utc(p, REF_CHANGE[i].at), REF_CHANGE[i].is);
            ok = 0;
        }
    }
    CHECK(ok);
    /* Every place on the Earth, and none of them twice. */
    ok = 1;
    for (int i = 0; i < PLACE_COUNT; i++) {
        const Place *p = &PLACES[i];
        if (p->lat < -9000 || p->lat > 9000 || p->lon < -18000 || p->lon > 18000) ok = 0;
        if (p->std % 15 || p->std < -720 || p->std > 840 || !place_land(p)[0]) ok = 0;
        for (int k = 0; k < i; k++)
            for (int l = 0; l < LANGUAGES; l++) if (!strcmp(PLACES[k].names[l], p->names[l])) ok = 0;
    }
    CHECK(ok);
    /* By name, in each language: each once, and each letter's where it says. */
    for (lang = 0; lang < LANGUAGES; lang++) {
        static u8 met[2000];
        const u16 *order = PLACE_ORDER[lang], *from = PLACE_AT[lang];
        memset(met, 0, sizeof met);
        for (int i = 0; i < PLACE_COUNT; i++) met[order[i]]++;
        for (int i = 0; i < PLACE_COUNT; i++) ok &= met[i] == 1 && order[place_rank(i)] == i;
        CHECK(ok);
        int letters = (int)strlen(PLACE_LETTERS[lang]);
        CHECK(from[0] == 0 && from[letters] == PLACE_COUNT);
        for (int l = 0; l < letters; l++) {
            ok &= from[l] < from[l + 1];
            for (int i = from[l]; i < from[l + 1]; i++) {
                const char *nm = place_name(&PLACES[order[i]]);
                if ((nm[0] & 0x80) == 0 && nm[0] != PLACE_LETTERS[lang][l]) ok = 0;
            }
        }
        CHECK(ok);
    }
    lang = ENGLISH;
    CHECK(!strcmp(place_name(the_place("Nueva York")), "New York") && !strcmp(place_land(the_place("Nueva York")), "United States"));
    lang = SPANISH;
    CHECK(!strcmp(place_land(the_place("Nueva York")), "Estados Unidos"));
    /* Where the hours are out of twelve. */
    static const char *const TWELVE[] = {"Nueva York", "Sídney", "Nueva Delhi", "El Cairo", "Toronto", "Manila"},
                      *const NOT[] = {"Madrid", "París", "Londres", "Berlín", "Tokio", "Roma"};
    for (unsigned i = 0; i < sizeof TWELVE / sizeof *TWELVE; i++) CHECK(place_twelve(the_place(TWELVE[i])));
    for (unsigned i = 0; i < sizeof NOT / sizeof *NOT; i++) CHECK(!place_twelve(the_place(NOT[i])));
    /* Round the world and back, the same way and the other, from anywhere. */
    for (int home = 0; home < PLACE_COUNT; home += 97) {
        int at = home, n = 0, west = 0, turns = 0;
        do {
            int to = place_tour(at, home, 1);
            CHECK(to != at && place_tour(to, home, -1) == at);
            if (PLACES[to].lon < PLACES[at].lon) turns++;
            west |= PLACES[to].lon < 0;
            at = to;
            n++;
        } while (at != home && n < 200);
        CHECK(n >= 50 && n <= 51 && turns == 1 && west);
    }
    char buf[16];
    place_fmt_lat(buf, 4042);
    CHECK(!strcmp(buf, "40°25'N"));
    place_fmt_lon(buf, -370);
    CHECK(!strcmp(buf, "3°42'O"));
    lang = ENGLISH;
    place_fmt_lon(buf, -370);
    CHECK(!strcmp(buf, "3°42'W"));
    lang = SPANISH;
    place_fmt_lon(buf, 15121);
    CHECK(!strcmp(buf, "151°12'E"));
}

/* Choosing one: up and down the list, by letters, and the question. */
static int place_press(PlaceUI *u, unsigned key, long long utc)
{
    int r = placeui_step(u, key, key, PLACE_HOME, utc);
    placeui_step(u, 0, 0, PLACE_HOME, utc);
    return r;
}


static void place_open(PlaceUI *u, int place)
{
    static SaveData d;
    save_defaults(&d);
    d.place = (u16)place;
    placeui_open(u, &d, -1);
}

static void test_placeui(void)
{
    PlaceUI u;
    long long utc = utc_of(2026, 12, 26, 21);
    place_open(&u, PLACE_HOME);
    CHECK(placeui_place(&u) == PLACE_HOME && u.top < u.row && u.top + 3 > u.row);
    CHECK(place_press(&u, K_A, utc) == PU_CHOSEN && place_press(&u, K_B, utc) == PU_BACK);
    /* M's first, then L's, and round by Z; and forward. */
    CHECK(place_press(&u, K_L, utc) == PU_MOVED && !strcmp(place_name(&PLACES[placeui_place(&u)]), "Macao") && u.top == u.row - 1);
    CHECK(place_press(&u, K_L, utc) == PU_MOVED && place_name(&PLACES[placeui_place(&u)])[0] == 'L');
    for (int i = 0; i < 12; i++) place_press(&u, K_L, utc);
    CHECK(place_name(&PLACES[placeui_place(&u)])[0] == 'Z');
    CHECK(place_press(&u, K_R, utc) == PU_MOVED && u.row == 0 && u.top == 0);
    CHECK(place_press(&u, K_UP, utc) == PU_NONE && place_press(&u, K_LEFT, utc) == PU_NONE);
    for (int i = 0; i < PLACE_COUNT; i++) place_press(&u, K_DOWN, utc);
    CHECK(u.row == PLACE_COUNT - 1 && u.top == PLACE_COUNT - 4 && place_press(&u, K_RIGHT, utc) == PU_NONE);
    /* Held, the whole list goes by in some eight seconds. */
    int frames = 0;
    while (u.row && frames < 1000) { placeui_step(&u, K_UP, frames ? 0 : K_UP, PLACE_HOME, utc); frames++; }
    CHECK(u.row == 0 && frames < 500);
    placeui_step(&u, 0, 0, PLACE_HOME, utc);
    /* A place with this one's time is taken as it is; one with another asks. */
    place_open(&u, place_named("París"));
    CHECK(place_press(&u, K_A, utc) == PU_CHOSEN);
    place_open(&u, place_named("Tokio"));
    CHECK(place_press(&u, K_A, utc) == PU_MOVED && u.asking);
    CHECK(place_press(&u, K_B, utc) == PU_MOVED && !u.asking);
    place_press(&u, K_A, utc);
    CHECK(place_press(&u, K_RIGHT, utc) == PU_MOVED && place_press(&u, K_A, utc) == PU_CHOSEN);
    CHECK(place_press(&u, K_LEFT, utc) == PU_MOVED && place_press(&u, K_A, utc) == PU_TRAVELLED);
    CHECK(placeui_place(&u) == place_named("Tokio"));
    /* One for the world clock is just taken, whatever its time; and where
     * there is none, one is offered. */
    static SaveData d;
    save_defaults(&d);
    placeui_open(&u, &d, 2);
    CHECK(placeui_place(&u) == place_named("Nueva York") && place_press(&u, K_A, utc) == PU_CHOSEN);
    d.city[2] = (u16)place_named("Lima");
    placeui_open(&u, &d, 2);
    CHECK(placeui_place(&u) == place_named("Lima"));
    /* In English it is another list: London is where Londres is not. */
    lang = ENGLISH;
    place_open(&u, place_named("Londres"));
    CHECK(placeui_place(&u) == place_named("Londres") && u.row == place_rank(place_named("Londres")));
    int last = -1;
    char was[64] = "";
    placeui_step(&u, K_L, K_L, PLACE_HOME, utc);
    for (int i = 0; i < 40; i++) {
        const char *nm = place_name(&PLACES[placeui_place(&u)]);
        if (nm[0] >= 'A' && was[0] >= 'A' && !(nm[0] & 0x80) && nm[0] != was[0]) last = i;
        strcpy(was, nm);
        place_press(&u, K_R, utc);
    }
    CHECK(last > 20);
    lang = SPANISH;
    /* The first time there is no doubt either, nor anything to go back to;
     * and the row in sight has one after it all the same. */
    save_defaults(&d);
    placeui_open_first(&u, &d);
    CHECK(placeui_place(&u) == PLACE_HOME && u.top == u.row - 1);
    while (placeui_place(&u) != place_named("Tokio") && place_press(&u, K_DOWN, utc) == PU_MOVED) CHECK(u.top == u.row - 1);
    CHECK(placeui_place(&u) == place_named("Tokio") && place_press(&u, K_A, utc) == PU_CHOSEN && !u.asking);
    CHECK(place_press(&u, K_B, utc) == PU_BACK);
    while (place_press(&u, K_RIGHT, utc) == PU_MOVED) {}
    CHECK(u.row == PLACE_COUNT - 1 && u.top == PLACE_COUNT - 3);
}

/* ---- the first start ------------------------------------------------------------------ */

static void test_hello(void)
{
    CHECK(lang == SPANISH && hello_step(0) == HE_NONE && hello_step(K_LEFT) == HE_NONE && hello_step(K_L) == HE_NONE);
    CHECK(hello_step(K_RIGHT) == HE_OTHER && hello_step(K_R) == HE_OTHER && hello_step(K_UP) == HE_OTHER && hello_step(K_DOWN) == HE_OTHER);
    CHECK(hello_step(K_A) == HE_CHOSEN && hello_step(K_START) == HE_CHOSEN && hello_step(K_B) == HE_NONE && hello_step(K_SELECT) == HE_NONE);
    CHECK(hello_place() == place_named("Madrid"));
    lang = ENGLISH;
    CHECK(hello_step(K_RIGHT) == HE_NONE && hello_step(K_LEFT) == HE_OTHER && hello_step(K_UP) == HE_OTHER);
    CHECK(hello_place() == place_named("Londres") && !strcmp(place_name(&PLACES[hello_place()]), "London"));
    lang = SPANISH;
    CHECK(place_named("Madrid") == PLACE_HOME && place_named("London") == -1 && place_named("") == -1);
    /* It leaves its dial alone: whatever there was round it is its own. */
    static Screen s;
    screen_init(&s, MODE_HELLO, &THEMES[0]);
    CHECK(HAS_DIAL(MODE_HELLO) && !NO_SECONDS(MODE_HELLO) && !IS_CHRONO(MODE_HELLO));
    for (int k = 0; k < 2; k++) {
        lang = k;
        screen_prerender(fb_a, &s);
        memcpy(fb_b, fb_a, sizeof fb_b);
        form_forget();
        hello_draw(fb_a);
        Rect c;
        int over = 0, r = s.dial.r / 256 + 1;
        for (int y = -r; y <= r; y++)
            for (int x = -r; x <= r; x++) {
                int at = (s.dial.cy + y) * SCR_W + s.dial.cx + x;
                if (x * x + y * y < r * r) over += fb_a[at] != fb_b[at];
            }
        CHECK(!over);
        /* The other one, and nothing more than the first time to be drawn. */
        while (form_changed(&c)) {}
        hello_draw(fb_a);
        CHECK(!form_changed(&c));
    }
    lang = SPANISH;
}

/* ---- the world clock ---------------------------------------------------------------- */

static void test_world(void)
{
    static SaveData d;
    City c[CITIES];
    save_defaults(&d);
    CHECK(!world_any(&d) && !world_cities(&d, 0, 0, sun_at(0), c));
    static const char *const NAMES[CITIES] = {"Nueva York", "Tokio", "Londres", "Sídney"};
    for (int i = 0; i < CITIES; i++) world_put(&d, i, place_named(NAMES[i]));
    /* A quarter past ten at night in Madrid, the day after Christmas: in New
     * York the sun is about to set, and in Tokyo to rise. */
    static const int MINUTE[CITIES] = {16 * 60 + 14, 6 * 60 + 14, 21 * 60 + 14, 8 * 60 + 14};
    static const int DAYS[CITIES] = {0, 1, 0, 1}, UP[CITIES] = {1, 0, 0, 1};
    u32 local = (u32)utc_of(2026, 12, 26, 22) + 14 * 60;
    long long utc = place_to_utc(&PLACES[PLACE_HOME], local);
    CHECK(world_cities(&d, utc, local, sun_at(utc), c) == CITIES);
    for (int i = 0; i < CITIES; i++)
        CHECK(c[i].slot == i && c[i].minute == MINUTE[i] && c[i].days == DAYS[i] && c[i].up == UP[i]);
    char s[48];
    *world_say(s, &c[1]) = 0;
    CHECK(!strcmp(s, "Tokio +1"));
    /* The first night there is, seen from the other side of the world. */
    CHECK(world_cities(&d, 1800, 5400, sun_at(1800), c) == CITIES && c[0].days == -1
          && c[0].minute == 19 * 60 + 30);
    /* The sun is up by integers where it is by doubles, but for a few
     * minutes either side of its rising. */
    int wrong = 0;
    for (int k = 0; k < 2000; k++) {
        long long at = 852076800LL + (long long)k * 127931;
        SunDay sun = sun_at(at);
        d.city[0] = (u16)(k * 37 % PLACE_COUNT);
        world_cities(&d, at, (u32)at, sun, c);
        const Place *p = &PLACES[d.city[0]];
        double high = sun_altitude(p->lat / 100.0, sun_hour_angle(at, p->lon / 100.0, sun.eot), sun.dec);
        if (high > -0.6 || high < -1.1) wrong += c[0].up != (high > -0.833);
    }
    CHECK(!wrong);
    /* A city is in one place only; what is offered is not there yet, and
     * has another time. */
    save_defaults(&d);
    for (int i = 0; i < CITIES; i++) {
        int k = world_offer(&d);
        CHECK(PLACES[k].std != PLACES[d.place].std);
        for (int j = 0; j < i; j++) CHECK(d.city[j] != k);
        world_put(&d, i, k);
    }
    world_put(&d, 3, d.city[0]);
    CHECK(d.city[0] == NO_CITY && d.city[3] == place_named("Nueva York"));
    char *e = world_ahead(s, -210);
    *e = 0;
    CHECK(!strcmp(s, "-3:30 h"));
    /* Whatever the shape, the small dials and their names touch neither the
     * big one nor what rings round it, and keep to their rectangles. (Round
     * a square, which goes further up, a name does where it is longer than
     * its dial.) */
    static u16 big[SCR_W * SCR_H], small[SCR_W * SCR_H];
    static const int SIDES[] = {0, 4, 6, 8, 12};
    for (int k = 0; k < 5; k++) {
        Screen sc;
        screen_look(SIDES[k], 12, NUM_ARABIC, 1, 1);
        screen_init(&sc, MODE_CLOCK, &THEMES[k]);
        fill_rect(big, (Rect){0, 0, SCR_W, SCR_H}, PAGE_BG);
        fill_rect(small, (Rect){0, 0, SCR_W, SCR_H}, PAGE_BG);
        dial_prerender(big, &sc.dial);
        for (int a = 0; a < 65536; a += 256) dial_draw_mark(big, &sc.dial, (u16)a, MARK_ALARM, 0x7FFF);
        for (int i = 0; i < CITIES; i++) {
            Rect r = world_dial_rect(i);
            City t = {i, place_named("Santiago de Compostela"), 754, -1, 60, i & 1};
            world_name(small, &t);
            world_dial(small, &sc.dial, (r.x0 + r.x1) / 2, (r.y0 + r.y1) / 2, t.up);
            world_hands(small, &sc.dial, &t);
        }
        int both = 0, out = 0;
        for (int y = 0; y < SCR_H; y++)
            for (int x = 0; x < SCR_W; x++) {
                int at = y * SCR_W + x, in = 0;
                if (small[at] == PAGE_BG) continue;
                both += big[at] != PAGE_BG && (SIDES[k] != 4 || (y > 11 && y < SCR_H - 11));
                for (int i = 0; i < CITIES; i++) {
                    Rect r = world_rect(i);
                    in |= x >= r.x0 && x < r.x1 && y >= r.y0 && y < r.y1;
                }
                out += !in;
            }
        if (both || out) printf("shape %d: both %d out %d\n", SIDES[k], both, out);
        CHECK(!both && !out);
    }
    screen_look(0, 12, NUM_ARABIC, 1, 1);
}

static void test_around(void)
{
    /* The name of every place fits in its corner, whole, and nothing that
     * is written there is under what is put back of the disc. */
    int ok = 1;
    static u16 ones[SCR_W * SCR_H];
    memset(ones, 0xFF, sizeof ones);
    memset(fb_a, 0, sizeof fb_a);
    for (int i = 0; i < PLACE_COUNT * LANGUAGES; i++) {
        Rect dirty[AROUND_PLACE];
        lang = i / PLACE_COUNT;
        const Place *p = &PLACES[i % PLACE_COUNT];
        if (!around_place(fb_a, place_name(p), p->lat, p->lon, 0x7FFF, 0, dirty)) {
            printf("does not fit: %s\n", place_name(p));
            ok = 0;
        }
        for (int k = 0; k < AROUND_PLACE; k++) ok &= dirty[k].x1 <= SCR_W / 2 && dirty[k].y1 <= 46;
        /* And leaves nothing of the one before it. */
        memset(fb_b, 0, sizeof fb_b);
        around_place(fb_b, place_name(p), p->lat, p->lon, 0x7FFF, 0, dirty);
        if (memcmp(fb_a, fb_b, sizeof fb_a)) { printf("something left under %s\n", place_name(p)); ok = 0; }
    }
    lang = SPANISH;
    CHECK(ok);
    memset(fb_a, 0, sizeof fb_a);
    around_restore(fb_a, ones, 34, 218);
    static const Rect SAID[] = {{0, 3, 0, 17}, {0, 17, 0, 44}, {1, 3, 0, 21}, {1, 21, 0, 31}, {1, 31, 0, 43},
                                {2, 134, 0, 145}, {2, 145, 0, 156}};
    for (unsigned i = 0; i < sizeof SAID / sizeof *SAID; i++) {
        Rect r = around_room(SAID[i].x0, SAID[i].y0, SAID[i].y1);
        if (SAID[i].y1 == 44) r = around_room(TOP_LEFT, 36, 44);
        for (int y = r.y0; y < r.y1; y++) for (int x = r.x0; x < r.x1; x++) ok &= !fb_a[y * SCR_W + x];
    }
    CHECK(ok);
    CHECK(fb_a[80 * SCR_W + 34] && fb_a[80 * SCR_W + 217] && fb_a[8 * SCR_W + 120] && fb_a[158 * SCR_W + 60]);
    /* With nothing but the disc, only that: all of it, and a pixel more at
     * the most. */
    memset(fb_a, 0, sizeof fb_a);
    around_alone(1);
    around_restore(fb_a, ones, 34, 218);
    around_alone(0);
    for (int y = 0; y < SCR_H; y++)
        for (int x = 0; x < SCR_W; x++) {
            int dx = 2 * (x - AROUND_X) + 1, dy = 2 * (y - AROUND_Y) + 1, d2 = dx * dx + dy * dy;
            if (d2 < 4 * AROUND_R * AROUND_R) ok &= fb_a[y * SCR_W + x] != 0;
            else if (abs(dx) > 5 && d2 > 4 * (AROUND_R + 3) * (AROUND_R + 3)) ok &= !fb_a[y * SCR_W + x];
        }
    CHECK(ok);
}

static void test_worldmap(void)
{
    /* Every place on the window that is shown for it, and Greenwich and the
     * equator where they are. */
    int ok = 1, x, y;
    for (int i = 0; i < PLACE_COUNT; i++) {
        int top = map_top(&PLACES[i], PU_MAP_H);
        map_spot(&PLACES[i], 0, top, &x, &y);
        ok &= top >= 0 && top + PU_MAP_H <= 120 && x >= 0 && x <= SCR_W * 256 && y >= 0 && y < PU_MAP_H * 256;
    }
    CHECK(ok);
    Place nought = {{"", ""}, 0, 0, 0, 0, 0};
    map_spot(&nought, 0, 6, &x, &y);
    CHECK(x == 120 * 256 && y == 54 * 256);
    /* At noon in Greenwich in March it is day there and night across the
     * world; half a day later, the other way. */
    map_draw(fb_a, 0, 94, 6, utc_of(2026, 3, 20, 12));
    map_draw(fb_b, 0, 94, 6, utc_of(2026, 3, 21, 0));
    int bright[2][2] = {{0}};
    for (int k = 0; k < 2; k++)
        for (int yy = 20; yy < 80; yy++)
            for (int xx = 0; xx < SCR_W; xx++) {
                u16 c = (k ? fb_b : fb_a)[yy * SCR_W + xx];
                bright[k][xx >= 60 && xx < 180] += (c & 31) + (c >> 5 & 31) + (c >> 10 & 31);
            }
    /* The half with the day on it is lighter than itself at night. */
    CHECK(bright[0][1] > 2 * bright[1][1] && bright[1][0] > 2 * bright[0][0]);
}

/* ---- the Sun ------------------------------------------------------------- */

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

/* The day going by on the sundial: at each hour of it, what the sky is then;
 * and however it got there, the plate is what it would be drawn at once,
 * and nothing has changed but what it says has. */
static void test_day_goes(void)
{
    static u16 day[SCR_W * SCR_H], night[SCR_W * SCR_H], was[SCR_W * SCR_H];
    static const struct { const char *place; int mo, d, civil; } AT[] = {
        {"Madrid", 6, 21, 1}, {"Madrid", 12, 26, 0}, {"Sídney", 12, 21, 1}, {"Tromsø", 6, 21, 1}, {"Quito", 3, 20, 0}};
    for (int i = 0; i < 5; i++) {
        const Place *p = the_place(AT[i].place);
        DateTime t = {2026, AT[i].mo, AT[i].d, 11, 20, 0, 0};
        u32 now = civil_to_secs(&t);
        SunDay sun = sun_at(place_to_utc(p, now));
        SunSky k0, k, there;
        SunNote n0, n, note;
        sundial_sky(p, now, sun, AT[i].civil, &k0, &n0);
        sundial_draw_day(day, &k0);
        sundial_draw_night(night, &k0);
        SunRun run = {0};
        Mask new;
        int same = 1, kept = 1, wide = 0, closed = 0;
        for (int j = 0; j < SCR_W * SCR_H; j++) fb_a[j] = day[j];
        for (int step = 0; step <= 144; step++) {
            float far = step * 2.5f;                  /* ten minutes at a time */
            k = k0;
            n = n0;
            sundial_later(&k, &n, far);
            sundial_sky(p, now + (u32)(step * 600), sun, AT[i].civil, &there, &note);
            double off = (k.hours - there.hours) - 24.0 * floor((k.hours - there.hours + 12.0) / 24.0);
            same &= k.utc == there.utc && fabs(off) < 0.001 && fabs(k.alt - there.alt) < 0.02 && n.rise == n0.rise;
            if (AT[i].civil) same &= n.clock == (11 * 60 + 20 + step * 10) % 1440 && fabs(k.clock_alt - there.clock_alt) < 0.02;
            same &= note.solar < 0 || abs(note.solar - n.solar) <= 1;
            for (int j = 0; j < SCR_W * SCR_H; j++) was[j] = fb_a[j];
            mask_clear(&new);
            int wants = sundial_wants(&run, &k);
            int yet = sundial_draw_plate(fb_a, &run, wants & WANTS_DAY ? day : 0, wants & WANTS_NIGHT ? night : 0, &k, 34, &new);
            for (int j = 0; j < SCR_W * SCR_H; j++)
                if (fb_a[j] != was[j] && (j / SCR_W < new.y0 || j / SCR_W >= new.y1 || j % SCR_W < new.lo[j / SCR_W] || j % SCR_W > new.hi[j / SCR_W])) kept = 0;
            if (yet) { closed++; continue; }
            /* At once, over the still picture. */
            SunRun one = {0};
            int regime = sundial_regime(&k);
            for (int j = 0; j < SCR_W * SCR_H; j++) fb_b[j] = day[j];
            sundial_draw_plate(fb_b, &one, regime != SUN_NIGHT ? day : 0, regime != SUN_DAY ? night : 0, &k, 0, &new);
            for (int j = 0; j < SCR_W * SCR_H; j++) wide += fb_a[j] != fb_b[j];
        }
        CHECK(same);
        CHECK(kept);
        CHECK(wide == 0);
        /* Where there is a night, it takes its time to open, and to close. */
        CHECK(i == 3 ? !closed : closed >= 8);
    }
    /* The clock's shadow comes out of the sun's. */
    SunSky k = {.lat = 40, .hours = 1, .clock_hours = 3, .dec = 10, .alt = 50};
    sundial_clock_at(&k, 13.5);
    CHECK(k.civil && fabs(k.clock_hours + 10.5) < 1e-9 && k.clock_alt < 0);
}

/* The orrery against dates from the almanac: at an opposition or an
 * inferior conjunction two planets share a heliocentric longitude; at a
 * full moon the Moon stands where the Earth does, seen from the Sun. */
static double orr_at(int y, int mo, int d, int h, int mi, int body)
{
    DateTime t = {y, mo, d, h, mi, 0, 0};
    OrrerySky s;
    orrery_sky((long long)civil_to_secs(&t), &s);
    return s.turn[body] * (360.0 / 4294967296.0);
}

static double orr_apart(double a, double b)
{
    double d = fmod(a - b + 540.0, 360.0) - 180.0;
    return d < 0 ? -d : d;
}

static int any(int n)
{
    static unsigned seed = 7;
    seed = seed * 1103515245u + 12345u;
    return (int)(seed >> 16) % n;
}

/* The cartridge's memory, and how many bytes more can be written before the
 * console is switched off. */
static u8 chip[32768];
static int power;
static void chip_read(unsigned at, u8 *buf, int n) { memcpy(buf, chip + at, (size_t)n); }
static void chip_write(unsigned at, const u8 *buf, int n)
{
    for (int i = 0; i < n; i++)
        if (chip[at + (unsigned)i] != buf[i] && power > 0) { chip[at + (unsigned)i] = buf[i]; power--; }
}

/* Something to be told by which save it is: all over it, and of another length. */
static void nth_save(SaveData *d, int n)
{
    save_defaults(d);
    d->countdown_ms = (u32)n * 1000;
    alarm_new(&d->alarms.a[n % MAX_ALARMS], (u16)n, n % 1440);
    d->watches.nlaps = n % 7;
    d->night_to = (u8)(n % 24);
}
static int is_nth(const SaveData *d, int n)
{
    static SaveData e;
    static u8 a[SAVE_BYTES], b[SAVE_BYTES];
    nth_save(&e, n);
    save_pack(&e, a);
    if (!save_unpack(&e, a)) return 0;           /* as it comes back: some of it is put right */
    int len = save_pack(&e, a);
    return save_pack(d, b) == len && !memcmp(a, b, (size_t)len);
}

/* Switched off at any moment, there is a save: the one it was writing, or
 * the one before. */
static void test_twice_kept(void)
{
    static SaveData d, e;
    static u8 buf[SAVE_BYTES], was[sizeof chip];
    static const u8 BLANK[] = {0xFF, 0, 0x57};
    Kept k, l;
    for (int blank = 0; blank < 3; blank++) {
        /* New, or as other programs leave it. */
        memset(chip, BLANK[blank], sizeof chip);
        CHECK(!save_load(&k, &d, buf, chip_read) && d.countdown_ms == 300000);
        power = 1 << 30;
        int all = 1;
        for (int n = 1; n <= 600; n++) {
            nth_save(&d, n);
            save_store(&k, &d, buf, chip_write);
            all &= save_load(&l, &e, buf, chip_read) && is_nth(&e, n) && l.slot == k.slot && l.number == k.number;
        }
        CHECK(all);
        /* The only one of the versions before, and the first save after it. */
        memset(chip, BLANK[blank], sizeof chip);
        nth_save(&d, 7);
        save_pack(&d, chip);
        CHECK(save_load(&k, &e, buf, chip_read) && is_nth(&e, 7));
        int old = 7;
        for (int round = 0; round < 3; round++) {
            /* Cut at every byte there is to write. */
            memcpy(was, chip, sizeof chip);
            Kept from = k;
            int cut = 0, lost = 0, news = 0, stuck = 0;
            for (;; cut++) {
                memcpy(chip, was, sizeof chip);
                k = from;
                power = cut;
                nth_save(&d, old + 20);
                save_store(&k, &d, buf, chip_write);
                int whole = power > 0, any = save_load(&l, &e, buf, chip_read);
                int new = any && is_nth(&e, old + 20);
                lost += !any || (!new && !is_nth(&e, old)) || (whole && !new);
                news += new;
                /* And it goes on from there. */
                power = 1 << 30;
                nth_save(&d, 3);
                save_store(&l, &d, buf, chip_write);
                stuck += !save_load(&l, &e, buf, chip_read) || !is_nth(&e, 3);
                if (whole) break;
            }
            CHECK(cut > 10 && !lost && !stuck && news >= 1 && news <= 3);
            memcpy(chip, was, sizeof chip);
            k = from;
            nth_save(&d, old += 20);
            save_store(&k, &d, buf, chip_write);
        }
    }
}

/* The clock through some days, as the program keeps it: it jumps when its
 * place does, and whatever is due rings, there and then. */
typedef struct { long long utc; int rem, idx; } Rung;
#define RUNG 160
static int live(const Place *p, long long from, long long to, Alarms *l, Reminders *r, Rung *out)
{
    NextRing n = {0};
    int zone = place_offset_utc(p, from), k = 0;
    long long utc = from;
    next_forget(&n);
    next_find(&n, l, r, (u32)(utc + zone * 60));
    while (k < RUNG) {
        long long jump = place_next_change(p, utc, to + 1), next = to + 1;
        if (n.alarm >= 0 && n.alarm_at - zone * 60 < next) next = (long long)n.alarm_at - zone * 60;
        if (n.rem >= 0 && n.rem_at - zone * 60 < next) next = (long long)n.rem_at - zone * 60;
        if (jump <= next && jump <= to) {
            utc = jump + any(4);                 /* seen a little late */
            int was = zone;
            zone = place_offset_utc(p, utc);
            next_jumped(&n, l, r, (u32)(utc + zone * 60), p, zone, (zone - was) * 60);
            continue;
        }
        if (next > to) break;
        if (next > utc) utc = next;
        u32 now = (u32)(utc + zone * 60);
        int rem = !(n.alarm >= 0 && now >= n.alarm_at);
        out[k++] = (Rung){(long long)(rem ? n.rem_at : n.alarm_at) - zone * 60, rem, rem ? n.rem : n.alarm};
        next_rang(&n, l, r, now, rem);
    }
    return k;
}

/* When a time of the wall's is, worked out the long way: the instant it says
 * so, the first of two if that is yet to come; or, if it never does, the one
 * that it would have. */
static long long meant(const Place *p, long long local, long long after)
{
    long long last = 0;
    for (long long utc = local - 15 * 3600; utc <= local + 15 * 3600; utc += 900) {
        if (utc + place_offset_utc(p, utc) * 60 != local) continue;
        last = utc;
        if (utc > after) break;
    }
    if (last) return last;
    for (long long utc = local - 15 * 3600; ; utc += 900)
        if (utc + place_offset_utc(p, utc) * 60 > local) return local - place_offset_utc(p, utc - 900) * 60LL;
}

static int later(const void *a, const void *b)
{
    long long d = ((const Rung *)a)->utc - ((const Rung *)b)->utc;
    return d ? (d > 0 ? 1 : -1) : 0;
}

/* The two nights of the year, or none: whatever there is rings once, when it
 * is to, and in the seconds it said it would. */
static void test_nextring(void)
{
    static Alarms l;
    static Reminders r;
    static Rung got[RUNG], want[RUNG];
    int nights = 0, wrong = 0, said_wrong = 0;
    for (int t = 0; t < 1200; t++) {
        const Place *p = &PLACES[any(PLACE_COUNT)];
        int year = 2024 + any(40), month = 1 + any(12);
        long long from = utc_of(year, month, 1 + any(28), 0), jump = place_next_change(p, from, from + 400 * 86400LL);
        if (jump >= from + 400 * 86400LL) { if (t % 8) continue; jump = from + 86400; }
        else nights++;
        /* Not from the middle of an hour that comes twice: what was missed of
         * it by then would not be told from what has rung. */
        int back = place_offset_utc(p, jump - 1) - place_offset_utc(p, jump);
        from = jump - 60 * (any(t & 1 ? 2880 : 300) + (back > 0 ? back : 0) + 1);
        long long to = from + 4 * 86400;
        memset(&l, 0, sizeof l);
        memset(&r, 0, sizeof r);
        int k = 0, zone = place_offset_utc(p, from), day0 = (int)((from + zone * 60) / 86400);
        long long local = from + zone * 60;
        for (int i = 0; i < 6; i++) {
            Alarm *a = &l.a[i];
            alarm_new(a, (u16)(i + 1), 0);
            a->days = i == 1 ? WEEKDAYS : i == 2 ? WEEKENDS : i < 4 ? ALL_DAYS : 0;
            a->ntimes = (u8)(1 + any(3));
            for (int j = 0; j < a->ntimes; j++) a->times[j] = (u16)(i == 3 ? any(96) * 15 : any(20) * 15);
            /* An hour of a one-shot's is over when it has been, the first time after it is set. */
            for (int j = 0; j < a->ntimes; j++) {
                int twice = 0;
                for (int m = 0; m < j; m++) twice |= a->times[m] == a->times[j];
                if (twice) continue;
                for (int d = day0 - 1; d < day0 + 6; d++) {
                    long long at = d * 86400LL + a->times[j] * 60, utc = meant(p, at, from + 1);
                    if (!alarm_rings_on(a, civil_weekday(d)) || utc <= from + 1) continue;
                    if (utc <= to) want[k++] = (Rung){utc, 0, i};
                    if (alarm_once(a)) break;
                }
            }
        }
        for (int i = 0; i < 5; i++) {
            DateTime d;
            civil_from_secs((u32)((day0 + any(4)) * 86400u), &d);
            rem_new(&r.r[i], (u16)(i + 1), d.year, d.month, d.day, any(20) * 15);
            r.r[i].timed = r.r[i].rings = 1;
            r.r[i].repeat = i == 4 ? REPEAT_WEEKLY : REPEAT_NEVER;
            long long utc = meant(p, rem_first(&r.r[i]), from);
            if (utc > from && utc <= to) want[k++] = (Rung){utc, 1, i};
        }
        qsort(want, (size_t)k, sizeof *want, later);
        /* What each says of itself, before anything rings. */
        NextRing n = {0};
        Alarms la = l;
        Reminders lr = r;
        next_find(&n, &la, &lr, (u32)local);
        for (int i = 0; i < 6; i++) {
            long long in = next_in(&n, &la.a[i], (u32)local, p, zone);
            int found = 0;
            for (int j = 0; j < k && !found; j++)
                if (!want[j].rem && want[j].idx == i) {
                    found = 1;
                    said_wrong += want[j].utc != from + in;
                }
            said_wrong += !found && from + in <= to;
        }
        int m = live(p, from, to, &l, &r, got);
        /* The reminders, one by one; the alarms of a same moment as one. */
        int gi = 0, bad = 0;
        for (int i = 0; i < k; i++) {
            if (want[i].rem) continue;
            if (i && !want[i - 1].rem && want[i - 1].utc == want[i].utc) continue;
            int same = 0;
            for (int j = 0; j < i; j++) same |= !want[j].rem && want[j].utc == want[i].utc;
            if (same) continue;
            while (gi < m && got[gi].rem) gi++;
            bad |= gi >= m || got[gi].utc != want[i].utc;
            gi++;
        }
        while (gi < m && got[gi].rem) gi++;
        bad |= gi < m;
        for (int i = 0; i < 5; i++) {
            int w = 0, g = 0;
            long long wu = 0, gu = 0;
            for (int j = 0; j < k; j++) if (want[j].rem && want[j].idx == i) { w++; wu += want[j].utc; }
            for (int j = 0; j < m; j++) if (got[j].rem && got[j].idx == i) { g++; gu += got[j].utc; }
            bad |= w != g || wu != gu;
        }
        /* The one-shots are off, and off only, if they are over. */
        for (int i = 4; i < 6; i++) {
            int left = 0;
            for (int j = 0; j < l.a[i].ntimes; j++) {
                int d = day0 - 1;
                while (meant(p, d * 86400LL + l.a[i].times[j] * 60, from + 1) <= from + 1) d++;
                left |= meant(p, d * 86400LL + l.a[i].times[j] * 60, from + 1) > to;
            }
            bad |= l.a[i].enabled != left;
        }
        wrong += bad;
        if (bad && wrong < 4) {
            printf("%s, from %lld, jump %lld: %d wanted, %d got\n", place_name(p), from, jump, k, m);
            for (int i = 0; i < k || i < m; i++)
                printf("  %s%d %8lld   %s%d %8lld\n", i < k ? want[i].rem ? "r" : "a" : "-", i < k ? want[i].idx : 0, i < k ? want[i].utc - jump : 0,
                       i < m ? got[i].rem ? "r" : "a" : "-", i < m ? got[i].idx : 0, i < m ? got[i].utc - jump : 0);
        }
    }
    CHECK(nights > 400 && !wrong && !said_wrong);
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
    /* All the way there is, against the same worked out in doubles: the giants
     * lean on one another, and that has to come round with them. */
    static const struct { double t, lon[8]; } FAR[] = {
        {-59.93, {239.047, 328.847, 139.825, 227.453, 308.826, 247.999, 199.438, 170.892}},
        {-35.50, {349.859, 358.785, 123.812, 186.929, 290.069, 229.453, 228.068, 109.004}},
        {-12.25, {194.354, 98.252, 108.465, 236.183, 291.858, 204.550, 100.068, 149.001}},
        {-4.90, {75.678, 4.070, 103.614, 165.647, 277.744, 188.467, 11.823, 313.316}},
        {5.30, {107.351, 5.834, 96.893, 269.204, 273.810, 42.250, 59.628, 22.093}},
        {9.98, {173.370, 270.234, 93.816, 207.366, 88.000, 1.031, 275.848, 323.491}}};
    for (unsigned i = 0; i < sizeof FAR / sizeof *FAR; i++)
        for (int b = 0; b < 8; b++) CHECK(orr_apart(orrery_longitude(b, FAR[i].t), FAR[i].lon[b]) < 0.02);
    /* And against JPL's own (Horizons, DE441), from the calendar's first day to
     * its last: the elements are good from 3000 BC on, and in the thousand
     * years there are before that they are not half a pixel worse. */
    static const struct { int jd; double lon[8]; } JPL[] = {
        {262545, {339.560, 239.473, 82.016, 197.962, 303.985, 246.293, 198.426, 170.750}},
        {389512, {134.552, 256.961, 300.679, 140.521, 61.051, 182.623, 249.827, 209.992}},
        {625307, {261.568, 29.406, 145.422, 216.611, 208.327, 152.723, 126.853, 181.293}},
        {1209702, {308.555, 307.455, 129.932, 113.887, 169.309, 258.773, 143.866, 76.343}},
        {1940195, {296.979, 292.787, 109.619, 221.048, 26.985, 225.485, 70.451, 126.517}},
        {2816787, {236.623, 346.907, 85.665, 224.211, 147.087, 25.615, 284.281, 327.834}}};
    for (unsigned i = 0; i < sizeof JPL / sizeof *JPL; i++)
        for (int b = 0; b < 8; b++)
            CHECK(orr_apart(orrery_longitude(b, (JPL[i].jd - 2451545) / 36525.0), JPL[i].lon[b]) < (b < OR_JUPITER ? 0.08 : 0.6));
    /* An alignment, as Android's: fewer than three is none. */
    OrrerySky s;
    orrery_sky(0, &s);
    int n = 0;
    for (int b = 0; b < 8; b++) n += (s.aligned >> b) & 1;
    CHECK(n == 0 || n >= 3);
}

static long long utc_min(int y, int mo, int d, int h, int mi) { return utc_of(y, mo, d, h) + 60 * mi; }

/* The Moon against another's ephemeris (PyEphem, of the VSOP87 and the
 * ELP2000): when and where; how far from the Sun along the ecliptic, how
 * much of it is lit, how high and where it is, how far, what it shows of its
 * sides, and when it comes up next and goes down. */
static void test_moonsky(void)
{
    static const struct { int utc, lat, lon; double phase, lit, alt, az, km, side, top; int rise, set; } REF[] = {
        {1337671202, 4042, -370, 37.5, 10.5, 1.08, 53.96, 378931, 6.05, -6.42, 1337760728, 1337728547},
        {548563996, -3460, -5838, 283.1, 38.8, -21.09, 115.72, 382669, -7.90, 1.55, 548570492, 548617337},
        {1592975436, 3757, 12700, 55.3, 21.7, 47.84, 128.77, 404190, 0.45, 6.67, 1593049182, 1593006527},
        {1707665179, -3393, 1842, 31.5, 7.4, 44.25, 303.73, 400524, -4.96, 1.89, 1707722810, 1707679002},
        {1482723311, 130, 10385, 343.3, 2.2, 61.91, 172.22, 372493, 4.06, 4.14, 1482792042, 1482746630},
        {1807131032, 6442, -2195, 31.8, 7.6, 16.77, 265.66, 402180, 1.90, 4.88, 1807169625, 1807141943},
        {1588920084, 4042, -370, 196.3, 98.0, -6.73, 248.87, 382683, -5.20, -1.51, 1588971944, 1589007508},
        {1400227407, -3460, -5838, 216.7, 90.0, 68.21, 280.39, 405725, -1.02, 6.43, 1400283260, 1400249137},
        {1138251922, 3757, 12700, 336.0, 4.4, 17.81, 225.69, 406424, 1.53, -4.78, 1138311292, 1138258973},
        {62288247, 6978, -1899, 79.7, 41.3, 2.58, 232.39, 404536, -1.15, 6.83, 62345746, 62291234},
        {1804633855, -3393, 1842, 41.4, 12.7, -47.58, 239.90, 397348, 3.57, 6.20, 1804666650, 1804707764},
        {999917037, 130, 10385, 263.7, 55.6, 23.69, 291.76, 398114, 5.30, 2.04, 999968016, 999923522},
        {1666358331, 6442, -2195, 336.5, 4.2, 20.69, 205.41, 393828, 5.31, 0.06, 1666421804, 1666373440},
        {534836507, 4042, -370, 154.9, 95.2, -5.31, 293.01, 358966, -1.23, 6.42, 534873446, 534925624},
    };
    MoonSky s;
    long long rise, set;
    for (unsigned i = 0; i < sizeof REF / sizeof *REF; i++) {
        moon_sky(REF[i].utc, REF[i].lat, REF[i].lon, &s);
        CHECK(orr_apart(s.phase * 360.0 / 65536, REF[i].phase) < 0.08);
        CHECK(fabs(s.lit - REF[i].lit) < 0.7);
        CHECK(fabs(s.alt - REF[i].alt) < 0.8 && orr_apart(s.az, REF[i].az) < 1.0);
        CHECK(fabs(s.km - REF[i].km) < 40);
        /* The middle of its disc, on its own ground. */
        double top = asin(s.north[2] / 16384.0), side = asin(s.east[2] / 16384.0 / cos(top));
        CHECK(fabs(top * 57.29578 - REF[i].top) < 0.1 && fabs(side * 57.29578 - REF[i].side) < 0.1);
        moon_rise_set(REF[i].utc, REF[i].lat, REF[i].lon, &rise, &set);
        CHECK(llabs(rise - REF[i].rise) < 45 && llabs(set - REF[i].set) < 45);
    }
    /* Meeus, examples 47.a, 48.a and 53.a, 12 April 1992: its distance; the
     * angle of its axis from the north, and of the middle of its lit edge,
     * towards the east, which is to the left. */
    moon_sky(utc_min(2000, 1, 1, 0, 0) - 2820 * 86400LL - 59, 4500, 0, &s);
    CHECK(abs(s.km - 368410) < 40 && s.lit == 68);
    CHECK(orr_apart(atan2(-s.north[0], s.north[1]) * 57.29578, 15.08) < 0.1);
    CHECK(orr_apart(atan2(-s.sun[0], s.sun[1]) * 57.29578, 285.0) < 0.1);
    /* December 2026: new, a quarter, full and the last, UTC. */
    CHECK(orr_apart(moon_phase((u32)utc_min(2026, 12, 9, 0, 52)) / 65536.0 * 360, 0) < 0.05);
    CHECK(orr_apart(moon_phase((u32)utc_min(2026, 12, 17, 5, 43)) / 65536.0 * 360, 90) < 0.05);
    CHECK(orr_apart(moon_phase((u32)utc_min(2026, 12, 24, 1, 28)) / 65536.0 * 360, 180) < 0.05);
    CHECK(orr_apart(moon_phase((u32)utc_min(2026, 12, 30, 18, 59)) / 65536.0 * 360, 270) < 0.05);
    /* While it is up, when it came up; and while it is not, the next time. */
    static const int PASS[][5] = {
        {1592975436, 3757, 12700, 1592959455, 1593006527},   {1707665179, -3393, 1842, 1707633125, 1707679002},
        {1482723311, 130, 10385, 1482701995, 1482746630},    {1807131032, 6442, -2195, 1807083073, 1807141943},
        {1400227407, -3460, -5838, 1400193631, 1400249137},  {999917037, 130, 10385, 999878649, 999923522},
    };
    for (unsigned i = 0; i < sizeof PASS / sizeof *PASS; i++) {
        CHECK(moon_pass(PASS[i][0], PASS[i][1], PASS[i][2], &rise, &set));
        CHECK(llabs(rise - PASS[i][3]) < 45 && llabs(set - PASS[i][4]) < 45);
        /* From just before it came up, the same; and from just after it goes
         * down, another. */
        CHECK(!moon_pass(PASS[i][3] - 120, PASS[i][1], PASS[i][2], &rise, &set));
        CHECK(llabs(rise - PASS[i][3]) < 45 && llabs(set - PASS[i][4]) < 45);
        CHECK(!moon_pass(PASS[i][4] + 120, PASS[i][1], PASS[i][2], &rise, &set));
        CHECK(rise > PASS[i][4] && set > rise);
    }
    /* In Spitsbergen, all day up at Christmas and never two weeks before. */
    CHECK(moon_pass(utc_min(2026, 12, 24, 0, 0), 7822, 1565, &rise, &set) && rise == NEVER_MOON && set == NEVER_MOON);
    CHECK(!moon_pass(utc_min(2026, 12, 9, 0, 0), 7822, 1565, &rise, &set) && rise == NEVER_MOON && set == NEVER_MOON);
    moon_rise_set(utc_min(2026, 12, 24, 0, 0), 7822, 1565, &rise, &set);
    moon_sky(utc_min(2026, 12, 24, 0, 0), 7822, 1565, &s);
    CHECK(rise == NEVER_MOON && set == NEVER_MOON && s.alt > 30);
    moon_rise_set(utc_min(2026, 12, 9, 0, 0), 7822, 1565, &rise, &set);
    moon_sky(utc_min(2026, 12, 9, 0, 0), 7822, 1565, &s);
    CHECK(rise == NEVER_MOON && set == NEVER_MOON && s.alt < -30);
    /* It comes up leaning back, stands up at its highest and goes down leaning
     * forward: the other way in the south, where it is upside down. */
    for (int south = 0; south < 2; south++) {
        int lat = south ? -4042 : 4042, lean[9], ok = 1;
        moon_rise_set(utc_min(2026, 12, 20, 0, 0), lat, -370, &rise, &set);
        if (set < rise) moon_rise_set(rise - 60, lat, -370, &rise, &set);
        for (int k = 0; k <= 8; k++) {
            moon_sky(rise + (set - rise) * k / 8, lat, -370, &s);
            lean[k] = (short)s.lean * (south ? -1 : 1);
            ok &= south ? s.north[1] < -14000 : s.north[1] > 14000;
        }
        for (int k = 0; k < 4; k++) ok &= lean[k] < -2000 && abs(lean[k] + lean[8 - k]) < 1000;
        CHECK(ok && abs(lean[4]) < 900);
    }
}

/* At any time and wherever it is, overhead too, a direction is as long as
 * another, or it would be drawn stretched. */
static void test_moonsky_anywhere(void)
{
    static const int WHERE[][2] = {{4042, -370}, {130, 10385}, {-120, 3682}, {1943, -9913}, {-7785, 16667}, {9000, 0}};
    MoonSky s;
    double worst = 0;
    int lit = 1;
    for (int i = 0; i < 6000; i++) {
        moon_sky(i * 525949LL + i * 7, WHERE[i % 6][0], WHERE[i % 6][1], &s);
        const short *v[3] = {s.sun, s.east, s.north};
        for (int k = 0; k < 3; k++) {
            double off = fabs(sqrt((double)v[k][0] * v[k][0] + (double)v[k][1] * v[k][1] + (double)v[k][2] * v[k][2]) / 16384 - 1);
            if (off > worst) worst = off;
        }
        lit &= fabs(s.lit - 50 * (1 - cos(s.phase * 6.2831853 / 65536))) < 1.5;
    }
    CHECK(worst < 0.001 && lit);
}

/* How far apart the middles of the Moon and of the Earth's shadow are. */
static int from_shadow(long long utc, MoonSky *s)
{
    moon_sky(utc, 0, 0, s);
    return (int)isqrt((u32)(s->shade[0] * s->shade[0] + s->shade[1] * s->shade[1]));
}

static void test_eclipses(void)
{
    /* The five years the app has written down (SkyEvents.kt), all of them. */
    static const struct { short y; signed char m, d, moon; const char *says; } APP[] = {
        {2026, 2, 17, 0, "Eclipse anular de sol"}, {2026, 3, 3, 1, "Eclipse total de luna, "}, {2026, 8, 12, 0, "Eclipse total de sol"},
        {2026, 8, 28, 1, "Eclipse parcial de luna, "}, {2027, 2, 6, 0, "Eclipse anular de sol"}, {2027, 8, 2, 0, "Eclipse total de sol"},
        {2028, 1, 12, 1, "Eclipse parcial de luna, "}, {2028, 1, 26, 0, "Eclipse anular de sol"}, {2028, 7, 6, 1, "Eclipse parcial de luna, "},
        {2028, 7, 22, 0, "Eclipse total de sol"}, {2028, 12, 31, 1, "Eclipse total de luna, "}, {2029, 6, 26, 1, "Eclipse total de luna, "},
        {2029, 12, 20, 1, "Eclipse total de luna, "}, {2030, 6, 1, 0, "Eclipse anular de sol"}, {2030, 6, 15, 1, "Eclipse parcial de luna, "},
        {2030, 11, 25, 0, "Eclipse total de sol"}};
    char buf[48];
    for (unsigned i = 0; i < sizeof APP / sizeof *APP; i++) {
        int day = civil_days(APP[i].y, APP[i].m, APP[i].d);
        fmt_sky(buf, day);
        CHECK(sky_event(day) == (APP[i].moon ? SKY_MOON_ECLIPSE : SKY_SUN_ECLIPSE));
        CHECK(!strncmp(buf, APP[i].says, strlen(APP[i].says)));
    }
    /* And others, as NASA's catalogues have them, to two minutes: theirs is
     * the orbits' time. */
    const struct { long long at; int grade; } NASA[] = {
        {utc_min(2001, 1, 9, 20, 21), EC_TOTAL}, {utc_min(2001, 7, 5, 14, 56), EC_PARTIAL}, {utc_min(2015, 4, 4, 12, 1), EC_TOTAL},
        {utc_min(2027, 2, 20, 23, 14), EC_DUSK}, {utc_min(2028, 12, 31, 16, 53), EC_TOTAL}, {utc_min(2029, 6, 26, 3, 23), EC_TOTAL},
        {utc_min(2029, 12, 20, 22, 43), EC_TOTAL}};
    long long at;
    for (unsigned i = 0; i < sizeof NASA / sizeof *NASA; i++) {
        int grade = moon_eclipse(NASA[i].at - 86400, &at);
        CHECK(grade == NASA[i].grade && llabs(at + 69 - NASA[i].at) < 120);
    }
    /* Where the Moon is says the same (moonsky.h), of every full one of the
     * century: how deep in the shadow it goes, and when. */
    int all = 0, ok = 1, late = 0;
    long long next = -1;
    int grade = moon_eclipse(0, &next);
    for (int k = 0; k < 1236; k++) {
        /* The full moon, from its phase: to some minutes. */
        long long full = utc_min(2000, 1, 21, 4, 40) + (long long)(k * 29.530588861 * 86400);
        MoonSky s;
        for (int i = 0; i < 3; i++) full -= (short)(moon_phase((u32)full) - 32768) * 2551443LL / 65536;
        while (grade >= 0 && next < full - 86400) grade = moon_eclipse(next + 60, &next);
        int told = grade >= 0 && next < full + 86400, d = from_shadow(told ? next : full, &s);
        /* How deep its nearest edge is: in the dark, or the dusk. */
        int dark = s.dark + 256 - d, dusk = s.dusk + 256 - d;
        if (!told) { ok &= dusk < 0.62 * 512; continue; }
        all++;
        if (grade == EC_TOTAL) ok &= dark > 0.985 * 512;
        else if (grade == EC_PARTIAL) ok &= dark > -0.015 * 512 && dark < 1.015 * 512;
        else ok &= dark < 0.015 * 512 && dusk > 0.58 * 512;
        /* And at no other time deeper: but for a pixel. */
        late += from_shadow(next - 600, &s) + 3 < d || from_shadow(next + 600, &s) + 3 < d;
    }
    CHECK(ok && !late && all > 190);
    /* None, after the last. */
    CHECK(moon_eclipse(utc_min(2099, 12, 1, 0, 0), &at) == -1);
    /* Its day is where one is: at 22:42 in Greenwich, it is another in Tokyo. */
    int day = civil_days(2029, 12, 20);
    CHECK(sky_event(day) == SKY_MOON_ECLIPSE && sky_event(day + 1) == SKY_NOTHING);
    fmt_sky(buf, day);
    CHECK(!strcmp(buf, "Eclipse total de luna, 22:42"));
    sky_from(the_place("Tokio"));
    CHECK(sky_event(day) == SKY_NOTHING && sky_event(day + 1) == SKY_MOON_ECLIPSE);
    fmt_sky(buf, day + 1);
    CHECK(!strcmp(buf, "Eclipse total de luna, 07:42"));
    sky_from(the_place("Madrid"));
    fmt_sky(buf, day);
    CHECK(!strcmp(buf, "Eclipse total de luna, 23:42"));
    sky_from(0);
}

static long moon_light(const u16 *fb, int x0, int x1)
{
    long sum = 0;
    for (int y = MOON_Y - 40; y < MOON_Y + 40; y++) for (int x = x0; x < x1; x++) sum += fb[y * SCR_W + x] >> 5 & 31;
    return sum;
}

static void test_moon(void)
{
    /* What each phase is called, on the day nearest and between them. */
    CHECK(moon_name(0) == 0 && moon_name(65000) == 0 && moon_name(1000) == 0 && moon_name(1200) == 1);
    CHECK(moon_name(16384) == 2 && moon_name(20000) == 3 && moon_name(32768) == 4 && moon_name(31700) == 4);
    CHECK(moon_name(40000) == 5 && moon_name(49152) == 6 && moon_name(60000) == 7 && moon_name(64000) == 7);
    MoonSky s;
    /* Of a lunation, at every turn it may be held: nothing outside its place,
     * and the page round it whole. */
    static u16 blank[SCR_W * SCR_H];
    for (int i = 0; i < SCR_W * SCR_H; i++) blank[i] = MOON_PAGE;
    Rect r = moon_rect();
    int out = 0, holes = 0;
    long most = 0, least = 1L << 30;
    for (int d = 0; d < 30; d++) {
        moon_sky(utc_min(2026, 12, 9, 12, 0) + d * 86400LL, 4042, -370, &s);
        memcpy(fb_a, blank, sizeof fb_a);
        moon_draw(fb_a, &s, (u16)(d * 9173));
        for (int y = 0; y < SCR_H; y++) for (int x = 0; x < SCR_W; x++) {
            int far = (x - MOON_X) * (x - MOON_X) + (y - MOON_Y) * (y - MOON_Y), page = fb_a[y * SCR_W + x] == MOON_PAGE;
            if ((x < r.x0 || x >= r.x1 || y < r.y0 || y >= r.y1 || far > MOON_R * (MOON_R + 1)) && !page) out++;
        }
        /* Drawn over another, the same: it leaves none of it. */
        moon_draw(fb_a, &s, 0);
        memcpy(fb_b, blank, sizeof fb_b);
        moon_draw(fb_b, &s, 0);
        holes += memcmp(fb_a, fb_b, sizeof fb_a) != 0;
        /* And half of its pixels, and then the others, are all of them. */
        memcpy(fb_a, blank, sizeof fb_a);
        moon_draw(fb_a, &s, 5000);
        moon_draw_part(fb_a, &s, 0, MOON_THESE);
        holes += memcmp(fb_a, fb_b, sizeof fb_a) == 0;
        moon_draw_part(fb_a, &s, 0, MOON_THOSE);
        holes += memcmp(fb_a, fb_b, sizeof fb_a) != 0;
        long left = moon_light(fb_b, MOON_X - 60, MOON_X), right = moon_light(fb_b, MOON_X, MOON_X + 60);
        if (left + right > most) most = left + right;
        if (left + right < least) least = left + right;
        /* Waxing it is lit on the right, and waning on the left. */
        int age = s.phase >> 8;
        if (age > 45 && age < 83) CHECK(right > 2 * left);
        if (age > 173 && age < 211) CHECK(left > 2 * right);
    }
    CHECK(!out && !holes);
    CHECK(most > 9600 * 12 && least < 9600 * 3);
    /* In the Earth's shadow, half way in it is dark on the left, where it goes
     * first; and all in, all of it red, and nothing round it touched. */
    moon_sky(utc_min(2028, 12, 31, 13, 0), 4042, -370, &s);
    CHECK(s.dusk == 0);
    moon_draw(fb_a, &s, 0);
    long full = moon_light(fb_a, MOON_X - 60, MOON_X + 60);
    moon_sky(utc_min(2028, 12, 31, 15, 45), 4042, -370, &s);
    moon_draw(fb_a, &s, 0);
    CHECK(s.dusk && moon_light(fb_a, MOON_X, MOON_X + 60) > 3 * moon_light(fb_a, MOON_X - 60, MOON_X) / 2);
    moon_sky(utc_min(2028, 12, 31, 16, 52), 4042, -370, &s);
    memcpy(fb_a, blank, sizeof fb_a);
    moon_draw(fb_a, &s, 0);
    CHECK(moon_light(fb_a, MOON_X - 60, MOON_X + 60) < full * 2 / 5);
    memcpy(fb_b, fb_a, sizeof fb_b);
    moon_draw(fb_b, &s, 9000);
    moon_draw_part(fb_b, &s, 0, MOON_THOSE);
    moon_draw_part(fb_b, &s, 0, MOON_THESE);
    CHECK(!memcmp(fb_a, fb_b, sizeof fb_a));
    int red = 0, grey = 0;
    out = 0;
    for (int y = 0; y < SCR_H; y++) for (int x = 0; x < SCR_W; x++) {
        int c = fb_a[y * SCR_W + x], far = (x - MOON_X) * (x - MOON_X) + (y - MOON_Y) * (y - MOON_Y);
        if (far > MOON_R * (MOON_R + 1)) out += c != MOON_PAGE;
        else if (far < (MOON_R - 2) * (MOON_R - 2)) { if ((c & 31) > (c >> 10)) red++; else grey++; }
    }
    CHECK(!out && grey * 50 < red);

    /* Down south the other way round. */
    moon_sky(utc_min(2026, 12, 17, 12, 0), -3460, -5838, &s);
    moon_draw(fb_b, &s, 0);
    CHECK(moon_light(fb_b, MOON_X - 60, MOON_X) > 2 * moon_light(fb_b, MOON_X, MOON_X + 60));

    /* What is said, from one thing to another, is as if said from nothing; it
     * keeps out of the disc, and there is no line but what is cleared. */
    static const MoonNote SAY[] = {
        {"Madrid", 5, 88, 37, 90, 30, 0, 2026, 12, 27, 0, 1337, 679, 0},
        {"Madrid", 5, 88, 37, 90, 31, 0, 2026, 12, 27, 0, 1337, 679, 0},
        {"Madrid", 5, 79, 0, 0, 31, 1, 2026, 12, 28, 0, MOON_UNSAID, MOON_UNSAID, -1},
        {"Madrid", 6, 48, 0, 0, 31, 2, 2026, 12, 29, 0, 39, 730, -1},
        {"Madrid", 0, 0, 0, 0, 31, 12, 2027, 1, 8, 1, MOON_UNSAID, MOON_UNSAID, -1},
        {"Madrid", 7, 3, 0, 0, 31, 370, 2028, 1, 1, 1, 600, MOON_NEVER, -1},
        {"Madrid", 2, 50, 0, 0, 31, -1, 2026, 12, 26, 0, MOON_NEVER, 1439, -1},
        {"Santiago de Compostela", 4, 100, 88, 315, 1439, 0, 2026, 12, 27, 0, 1, 1200, 1},
        {"Santiago de Compostela", 3, 77, 0, 0, 0, 0, 2026, 12, 28, 0, 1, 1200, 1},
        {"Longyearbyen", 1, 5, 9, 225, 0, 0, 2026, 12, 28, 0, MOON_NEVER, MOON_UNSAID, 1},
        {"Longyearbyen", 4, 100, 9, 225, 0, 0, 2026, 12, 28, 0, MOON_UNSAID, MOON_NEVER, 0},
        {"Longyearbyen", 4, 100, 9, 225, 0, 0, 2026, 12, 28, 0, MOON_UNSAID, 700, 0},
        {"Madrid", 1, 5, 9, 225, 0, 0, 2026, 12, 28, 0, MOON_NEVER, MOON_NEVER, -1},
        {"Madrid", 4, 100, 9, 225, 0, 0, 2029, 12, 20, 0, 1054, 534, -1, 1 + EC_TOTAL, 1422},
        {"Madrid", 4, 100, 9, 225, 0, 0, 2029, 12, 20, 0, 1054, 534, -1, 1 + EC_DUSK, 1422},
        {"Madrid", 4, 100, 9, 225, 0, 0, 2029, 12, 20, 0, 1054, 534, -1, 1 + EC_DUSK, 13},
        {"Madrid", 4, 100, 9, 225, 0, 0, 2029, 12, 20, 0, 1054, 534, -1},
    };
    MoonNote was = {0};
    Rect dirty[MOON_LINES];
    int same = 1, within = 1, few = 1;
    memcpy(fb_a, blank, sizeof fb_a);
    for (unsigned i = 0; i < sizeof SAY / sizeof *SAY; i++) {
        memcpy(fb_b, fb_a, sizeof fb_b);
        int n = moon_write(fb_a, &was, &SAY[i], dirty);
        few &= n <= MOON_LINES;
        for (int k = 0; k < SCR_W * SCR_H; k++) if (fb_a[k] != fb_b[k]) {
            int x = k % SCR_W, y = k / SCR_W, in = 0;
            for (int j = 0; j < n; j++) in |= x >= dirty[j].x0 && x < dirty[j].x1 && y >= dirty[j].y0 && y < dirty[j].y1;
            within &= in && (x - MOON_X) * (x - MOON_X) + (y - MOON_Y) * (y - MOON_Y) > MOON_R * (MOON_R + 1);
        }
        MoonNote none = {0};
        memcpy(fb_b, blank, sizeof fb_b);
        moon_write(fb_b, &none, &SAY[i], dirty);
        if (memcmp(fb_a, fb_b, sizeof fb_a)) { printf("something else said at %u\n", i); same = 0; }
        if (i == 0) few &= moon_write(fb_a, &was, &SAY[i], dirty) == 0;
        if (i == 1) few &= n == 1;                       /* a minute: the time alone */
    }
    CHECK(same && within && few);
}

static void test_hemisphere(void)
{
    /* The hours round the rim: noon under the sun, on the right; six in
     * the evening a quarter turn anticlockwise from over the north pole,
     * clockwise from under the south. */
    CHECK(hemi_bearing(HEMI_NORTH, 0) == 0 && hemi_bearing(HEMI_NORTH, turn_deg(90)) == 16384);
    CHECK(hemi_bearing(HEMI_SOUTH, turn_deg(90)) == 49152 && hemi_bearing(HEMI_NORTH, turn_deg(180)) == 32768);
    /* Madrid at one in the afternoon, the 26th of December: noon in
     * Greenwich, the sun over the meridian near it and over the tropic of
     * Capricorn; in Madrid it is a quarter of an hour before its noon. */
    DateTime t = {2026, 12, 26, 13, 0, 0, 6};
    u32 now = civil_to_secs(&t), lon;
    Earth e;
    EarthNote pn;
    int lat, at[3];
    hemi_sky(&PLACES[0], now, sun_at(civil_days(2026, 12, 26) * 86400LL + 43200), &e, &pn);
    CHECK(abs((int)e.sun) < (int)turn_deg(1) && abs(e.sun_lat - lat_deg(-23.4)) < lat_deg(.3));
    CHECK(abs(pn.solar - (12 * 60 - 15)) <= 2);
    CHECK(pn.clock == 13 * 60 && e.month == 12);
    CHECK(abs((int)(e.zone - turn_deg(15))) < 4);
    /* An hour later, or before, or two days: the sun is as much further
     * west, and both clocks go with it. */
    Earth l = hemi_later(&e, 15);
    EarthNote n = hemi_note_later(&pn, 15);
    CHECK(abs((int)(e.sun - l.sun - turn_deg(15))) < 2000 && l.lon == e.lon && l.zone == e.zone);
    CHECK(n.clock == 14 * 60 && n.solar == pn.solar + 60);
    n = hemi_note_later(&pn, -15 * 14);
    CHECK(n.clock == 23 * 60 && n.solar == pn.solar - 14 * 60 + 1440);
    l = hemi_later(&e, 720);
    n = hemi_note_later(&pn, -720);
    CHECK(abs((int)(e.sun - l.sun)) < 2000 && n.clock == pn.clock && n.solar == pn.solar);
    /* From over each: the sun is nailed at the right of the poles, and you
     * are in the middle of what is seen from over you. */
    for (int v = 0; v < HEMI_VIEWS; v++) {
        Look k = hemi_look(&e, v, 1);
        hemi_over(&e, k, &lon, &lat);
        Ball b = hemi_ball(&e, lon, lat, hemi_radius(k));
        CHECK(k.ring == (v <= HEMI_SOUTH) && b.r == (k.ring ? 62 : 76) && hemi_radius(hemi_look(&e, v, 0)) == 76);
        if (v == HEMI_HERE) {
            ball_at(&b, e.lon, e.lat, at);
            CHECK(at[2] > 16300);
        } else CHECK(b.sun[0] > 14000 && b.sun[0] > 6 * abs(b.sun[1]) - 40000);
        /* And round a pole, it is where the ring has its hour. */
        if (!k.ring) continue;
        for (int hour = 0; hour < 24; hour += 3) {
            u32 from_sun = turn_deg((hour - 12) * 15);
            u16 a = hemi_bearing(v, from_sun);
            ball_at(&b, e.sun + from_sun, 0, at);
            CHECK(abs(at[0] - icos(a)) < 60 && abs(at[1] - isin(a)) < 60);
        }
    }
    /* From the side, whoever is in the north is always on the near side of
     * it, whatever the hour: the sun is on the right in the morning, and on
     * the left in the afternoon. */
    int behind = 0, sides = 0;
    for (int h = 0; h < 48; h++) {
        u32 s = now + (u32)h * 1800;
        hemi_sky(&PLACES[0], s, sun_at(place_to_utc(&PLACES[0], s)), &e, &pn);
        Look k = hemi_look(&e, HEMI_GLOBE, 1);
        hemi_over(&e, k, &lon, &lat);
        Ball b = hemi_ball(&e, lon, lat, 76);
        ball_at(&b, e.lon, e.lat, at);
        behind += at[2] < 0;
        sides += k.left == (pn.solar >= 720) && (k.left ? b.sun[0] < -13000 : b.sun[0] > 13000);
    }
    CHECK(!behind && sides == 48);
}

/* ---- what is heard ------------------------------------------------------------- */

/* The strokes of a peal, in all, and when the last begins. */
static int strokes(int bell, int chimes, int hour, int minute, int *last)
{
    Ring r[RINGS];
    int n = bells_peal(bell, chimes, hour, minute, r), all = 0;
    *last = 0;
    for (int i = 0; i < n; i++) {
        int at = r[i].at + (r[i].times - 1) * r[i].every;
        all += r[i].times;
        if (at > *last) *last = at;
    }
    return all;
}

static void test_bells(void)
{
    int last;
    Ring r[RINGS];
    /* Nothing, unless it is asked for; and then only at its minutes. */
    for (int b = 0; b < BELLS; b++) {
        CHECK(!bells_peal(b, CHIME_NONE, 12, 0, r));
        for (int m = 0; m < 60; m++) {
            CHECK(!bells_peal(b, CHIME_HOURS, 5, m, r) == (m != 0 && !(b == BELL_SHIP && m == 30)));
            CHECK(!bells_peal(b, CHIME_HALVES, 5, m, r) == (m % 30 != 0));
            CHECK(!bells_peal(b, CHIME_QUARTERS, 5, m, r) == (m % (b == BELL_SHIP ? 30 : 15) != 0));
        }
    }
    /* A wall clock counts to twelve, and strikes the half once. */
    CHECK(strokes(BELL_COUNT, CHIME_HOURS, 0, 0, &last) == 12 && last == 11 * 1300);
    CHECK(strokes(BELL_COUNT, CHIME_HOURS, 12, 0, &last) == 12);
    CHECK(strokes(BELL_COUNT, CHIME_HOURS, 13, 0, &last) == 1 && last == 0);
    CHECK(strokes(BELL_COUNT, CHIME_HALVES, 13, 30, &last) == 1);
    /* The quarters are pairs, one the first and three the last. */
    CHECK(strokes(BELL_COUNT, CHIME_QUARTERS, 9, 15, &last) == 2 && last == 170);
    CHECK(strokes(BELL_COUNT, CHIME_QUARTERS, 9, 45, &last) == 6 && last == 2 * 620 + 170);
    /* A ship's: eight at noon, at four and at eight; one at half past twelve
     * and seven at half past three, in pairs and one alone. */
    CHECK(strokes(BELL_SHIP, CHIME_HOURS, 12, 0, &last) == 8 && last == 3 * 1500 + 400);
    CHECK(strokes(BELL_SHIP, CHIME_HOURS, 16, 0, &last) == 8);
    CHECK(strokes(BELL_SHIP, CHIME_HOURS, 20, 0, &last) == 8);
    CHECK(strokes(BELL_SHIP, CHIME_HOURS, 12, 30, &last) == 1);
    CHECK(strokes(BELL_SHIP, CHIME_HOURS, 15, 30, &last) == 7 && last == 3 * 1500);
    CHECK(strokes(BELL_GONG, CHIME_HOURS, 11, 0, &last) == 1);
    /* The horn's last is the long one, even when it is the only one. */
    CHECK(bells_peal(BELL_HORN, CHIME_HOURS, 1, 0, r) == 1 && r[0].what == SND_HORN_LAST);
    CHECK(bells_peal(BELL_HORN, CHIME_HOURS, 3, 0, r) == 2 && r[0].what == SND_HORN && r[0].times == 2);
    CHECK(r[1].what == SND_HORN_LAST && r[1].at == 1900);
    CHECK(strokes(BELL_BEEP, CHIME_HOURS, 23, 0, &last) == 11 && last == 2000);
    /* An alarm's is over before it begins again. */
    for (int s = 0; s < ALARM_SOUNDS; s++) {
        int again, n = bells_alarm(s, r, &again);
        CHECK(n >= 1 && bells_ms(r, n) < again && again < bells_ms(r, n) + 3200);
    }
}

static s8 heard[1 << 19];

/* All there is to hear, from now on: how many samples until it is over. */
static int hear(Mixer *m)
{
    int n = 0, more;
    do {
        more = mix_run(m, heard + n);
        n += MIX_OUT;
    } while (more && n + MIX_OUT <= (int)sizeof heard);
    return n;
}

static int first_sound(int from, int n)
{
    while (from < n && heard[from] < 3 && heard[from] > -3) from++;
    return from;
}

static void test_mix(void)
{
    static Mixer m;
    memset(&m, 0, sizeof m);
    /* Nothing to hear is nothing, and says so at once. */
    int n = hear(&m), top = 0;
    CHECK(n == 3 * MIX_OUT);
    for (int i = 0; i < n; i++) CHECK(!heard[i]);
    /* A tick at its sample, and the next ones to the sample; the picture's
     * own time in between is nobody's. */
    mix_cue(&m, SND_TICK, 256, m.now + 1000, 3, MIX_MS(100));
    n = hear(&m);
    int a = first_sound(0, n), b = first_sound(a + 2000, n), c = first_sound(b + 2000, n);
    CHECK(a >= 2000 && a <= 2016);
    CHECK(b - a == (MIX_MS(100) & ~1) * 2 && c - b == b - a);
    /* What is asked for too late sounds with the next lot. */
    mix_cue(&m, SND_TICK, 256, m.now - 5000, 1, 0);
    n = hear(&m);
    CHECK(first_sound(0, n) < 16);
    /* Each by itself: as long as it says, as loud as it can be told, not cut
     * at the top, and silence after it. */
    for (int s = 0; s < SOUNDS; s++) {
        mix_cue(&m, s, 256, m.now, 1, 0);
        n = hear(&m);
        int most = 0, cut = 0, ms = mix_ms(s);
        for (int i = 0; i < n; i++) { if (abs(heard[i]) > most) most = abs(heard[i]); cut += abs(heard[i]) >= 127; }
        CHECK(most >= 9 && cut < 40);
        CHECK(abs(n * 1000 / (2 * MIX_RATE) - ms) < 40);
        CHECK(!heard[n - 1] && !heard[n - 200]);
        if (most > top) top = most;
    }
    CHECK(top > 120);
    /* Half as loud is half. */
    int loud[2];
    for (int k = 0; k < 2; k++) {
        mix_cue(&m, SND_GONG, k ? 128 : 256, m.now, 1, 0);
        n = hear(&m);
        loud[k] = 0;
        for (int i = 0; i < n; i++) loud[k] += abs(heard[i]);
    }
    CHECK(abs(loud[0] - 2 * loud[1]) < loud[0] / 20);
    /* Hushed, it dies away in a moment, and what was to come does not. */
    mix_cue(&m, SND_GONG, 256, m.now, 1, 0);
    mix_cue(&m, SND_GONG, 256, m.now + 8000, 1, 0);
    for (int i = 0; i < 20; i++) mix_run(&m, heard);
    mix_hush(&m);
    n = hear(&m);
    CHECK(n < 2 * MIX_RATE / 10);
    /* More at a time than there are voices: the one with the least to say
     * makes way, and nothing breaks. */
    for (int i = 0; i < CUES; i++) mix_cue(&m, i & 1 ? SND_TICK : SND_COUNT, 60, m.now + (u32)i * 40, 1, 0);
    n = hear(&m);
    CHECK(abs(n * 1000 / (2 * MIX_RATE) - mix_ms(SND_COUNT)) < 80);
    /* The square wave's: only that it begins, and with which. */
    mix_cue(&m, SND_PULSE, 200, m.now + 5, 2, MIX_MS(160));
    int begun[2] = {-1, -1}, k = 0, lot = 0;
    do {
        n = mix_run(&m, heard);
        if (m.pip && k < 2) { CHECK(m.pip == SND_PULSE - SOUNDS + 1 && m.pip_vol == 200); begun[k++] = lot; }
        lot++;
    } while (n);
    CHECK(k == 2 && begun[0] == 0 && begun[1] == 20);
}

/* ---- the last night of a year ---------------------------------------------- */

static u32 at_date(int y, int m, int d, int h, int min, int s)
{
    DateTime t = {y, m, d, h, min, s, 0};
    return civil_to_secs(&t);
}

static void test_newyear(void)
{
    int year = 0, seen;
    CHECK(newyear_since(at_date(2026, 12, 30, 23, 59, 59), 999, &year) == NIGHT_FAR);
    CHECK(newyear_since(at_date(2026, 12, 31, 0, 0, 0), 0, &year) == -86400000 && year == 2027);
    CHECK(newyear_since(at_date(2026, 12, 31, 23, 59, 59), 500, &year) == -500 && year == 2027);
    CHECK(newyear_since(at_date(2027, 1, 1, 0, 0, 0), 0, &year) == 0 && year == 2027);
    CHECK(newyear_since(at_date(2027, 1, 1, 0, 9, 59), 999, &year) == 599999);
    CHECK(newyear_since(at_date(2027, 1, 1, 0, 10, 0), 0, &year) == NIGHT_FAR);
    CHECK(newyear_since(at_date(2028, 12, 31, 12, 0, 0), 0, &year) == -43200000 && year == 2029);
    /* A grape a minute; twelve of them from a minute to twelve until the
     * first stroke; and then one less at each. */
    for (int k = 1; k <= STROKES; k++) {
        int comes = -12 * 60000 + (k - 1) * 60000, eaten = (k - 1) * STROKE_EVERY;
        CHECK(!newyear_grape(k, comes) && newyear_grape(k, comes + 350) == 128 && newyear_grape(k, comes + 700) == 256);
        CHECK(newyear_grape(k, eaten) == 256 && newyear_grape(k, eaten + 130) == 128 && !newyear_grape(k, eaten + 260));
        CHECK(!newyear_grape(k, NIGHT_FAR));
    }
    for (int s = 0; s <= 256; s++) CHECK((grape_step(s) == 0) == (s == 0) && grape_step(s) <= GRAPE_STEPS);
    CHECK(grape_step(256) == GRAPE_STEPS);
    CHECK(newyear_ball(-60000) == 0 && newyear_ball(-59300) == 256 && newyear_ball(LAST_STROKE + 4000) == 256
          && newyear_ball(LAST_STROKE + 4700) == 0);
    CHECK(newyear_fall(-26800) == 0 && newyear_fall(-22300) == 2048 && newyear_fall(-17800) == 4096 && newyear_fall(5) == 4096);

    char s[48], *second;
    CHECK(newyear_said(-15000, &seen) == SAID_QUARTERS && seen == 16);
    CHECK(newyear_said(-15790 + 250, &seen) == SAID_QUARTERS && seen == 8);
    CHECK(newyear_said(-300, &seen) == SAID_NOTHING && seen == 0);
    CHECK(newyear_said(LAST_STROKE + 5000, &seen) == SAID_HAPPY && seen == 16 && !newyear_said(LAST_STROKE, &seen));
    newyear_words(s, SAID_HAPPY, 2027);
    CHECK(!strcmp(s, "¡Feliz 2027!") && !said_split(s));
    newyear_words(s, SAID_QUARTERS, 2027);
    second = said_split(s);
    CHECK(!strcmp(s, "Los cuartos:") && second && !strcmp(second, "¡todavía no!"));

    CHECK(newyear_air(-86400000) == AIR_SNOW && newyear_air(LAST_STROKE + 259) == AIR_SNOW
          && newyear_air(LAST_STROKE + 260) == AIR_PAPER && newyear_air(NIGHT_OVER) == AIR_CLEAR && newyear_air(NIGHT_FAR) == AIR_CLEAR);
    CHECK(newyear_snows(-3600000) && newyear_snows(-3600000 + 6999) && !newyear_snows(-3600000 + 7000)
          && newyear_snows(-12 * 60000 - 30000) && !newyear_snows(60000));
    CHECK(newyear_lying(-86400000) == 0 && newyear_lying(-43200000) == 2048 && newyear_lying(0) == 4096
          && newyear_lying(LAST_STROKE + 300) == 0);
    for (int t = -86400000, was = 0; t < 0; t += 61000) { CHECK(newyear_lying(t) >= was); was = newyear_lying(t); }

    /* The bells: the ball's, the four quarters of a high one and a low one,
     * and the twelve; one after another, and the roll ends as the ball does. */
    for (int i = 1; i < BELLS_RUNG; i++) CHECK(newyear_bell(i).at > newyear_bell(i - 1).at);
    CHECK(newyear_bell(0).what == SND_BALL && newyear_bell(1).what == SND_HIGH && newyear_bell(2).what == SND_LOW);
    CHECK(newyear_bell(9).at == 0 && newyear_bell(9).what == SND_HOUR && newyear_bell(BELLS_RUNG - 1).at == LAST_STROKE);
    CHECK(abs(newyear_bell(0).at + ROLL_TURNS * BALL_TURN_BLOCKS * SOUND_BLOCK * 1000 / MIX_RATE - BALL_LANDS) <= 1);
    CHECK(abs(mix_ms(SND_BALL_COMES) - ROLL_FIRST * mix_ms(SND_BALL)) <= ROLL_FIRST);

    /* In English there are none of them: ten seconds counted down, and the
     * paper as the year begins. */
    CHECK(newyear_rings());
    lang = ENGLISH;
    CHECK(!newyear_rings() && !newyear_grape(3, -30000) && !newyear_ball(-20000));
    CHECK(newyear_air(-1) == AIR_SNOW && newyear_air(0) == AIR_PAPER && newyear_said(-10001, &seen) == SAID_NOTHING);
    for (int t = -10000; t < 0; t += 125) CHECK(newyear_said(t, &seen) == SAID_COUNT + (-t + 999) / 1000 && seen >= 4 && seen <= 16);
    CHECK(newyear_said(-4500, &seen) == SAID_COUNT + 5 && seen == 16);
    newyear_words(s, SAID_COUNT + 5, 2027);
    CHECK(!strcmp(s, "5") && newyear_said(500, &seen) == SAID_HAPPY && seen == 16);
    newyear_words(s, SAID_HAPPY, 2027);
    CHECK(!strcmp(s, "Happy 2027!"));
    lang = SPANISH;
}

/* On every dial there is: each thing keeps to its rectangle, and what is
 * round it stays as it was. */
static void test_newyear_dial(void)
{
    static u16 bare[SCR_W * SCR_H], fb[SCR_W * SCR_H];
    static const int SIDES[] = {0, 4, 6, 8, 12}, NUMERALS[] = {NUM_ARABIC, NUM_ROMAN, NUM_NONE};
    for (int look = 0; look < 30; look++) {
        Screen sc;
        screen_look(SIDES[look % 5], look % 2 ? 24 : 12, NUMERALS[look % 3], 1, 1);
        screen_init(&sc, MODE_CLOCK, &THEMES[look % THEME_COUNT]);
        const Dial *d = &sc.dial;
        str_take(sc.label, "jue 31 dic");
        sc.dial.sky = (DialSky){SKY_MOON, 0, 20000};
        screen_prerender(bare, &sc);
        int outside = 0, left = 0, marks = 0, others = 0;
        for (int k = 1; k <= STROKES; k++) {
            Rect r = grape_rect(d, k), all = dial_numeral_rect(d, k);
            memcpy(fb, bare, sizeof fb);
            grape_draw(fb, d, k, GRAPE_STEPS);
            for (int py = 0; py < SCR_H; py++)
                for (int px = 0; px < SCR_W; px++) {
                    int i = py * SCR_W + px;
                    if (fb[i] == bare[i]) {
                        /* What is left of the numeral, where the grape is not. */
                        if (px >= all.x0 && px < all.x1 && py >= all.y0 && py < all.y1 && bare[i] != d->theme->face
                            && hypot(px + .5 - d->cx, py + .5 - d->cy) * 256 < dial_marks_from(d) - 400) left++;
                        continue;
                    }
                    if (px < r.x0 || px >= r.x1 || py < r.y0 || py >= r.y1) outside++;
                    if (hypot(px + .5 - d->cx, py + .5 - d->cy) * 256 > dial_marks_from(d) + 300) marks++;
                    for (int j = 1; j <= STROKES + 2; j++) {
                        Rect o = j > STROKES + 1 ? dial_label_rect(d) : j > STROKES ? dial_sky_rect(d) : dial_numeral_rect(d, j);
                        if (j != k && px > o.x0 && px < o.x1 - 1 && py > o.y0 && py < o.y1 - 1 && bare[i] != d->theme->face) others++;
                    }
                }
            CHECK(rect_empty(rect_clip(r, said_rect(d, SAID_QUARTERS))));
        }
        /* On a square, which is smaller, a grape's shadow just reaches them. */
        CHECK(!outside && !left && marks <= (d->sides ? 16 : 0) && !others);
        /* The snow: within the case; whole under its top; as deep as the
         * second hand is long, no more. */
        for (int part = 0; part <= 4096; part += 512) {
            int depth = lying_depth(d, part), out = 0, holes = 0, ap = dial_apothem(d);
            Rect r = dial_lying_rect(d, depth);
            u8 top[SCR_W], foot[SCR_W];
            dial_room(d, 0, top, foot);
            memcpy(fb, bare, sizeof fb);
            lying_draw(fb, d, depth);
            for (int i = 0; i < SCR_W * SCR_H; i++) {
                int px = i % SCR_W, py = i / SCR_W, in = px >= r.x0 && px < r.x1 && py >= r.y0 && py < r.y1;
                if (fb[i] != bare[i] && (!in || py < top[px] || py > foot[px] + 2)) out++;
                if (depth && py >= top[px] && py <= foot[px] && py * 256 > d->cy * 256 + ap * 99 / 100 - depth + 600
                    && fb[i] == bare[i]) holes++;
            }
            CHECK(!out && !holes);
        }
        CHECK(abs(dial_apothem(d) * 99 / 100 - lying_depth(d, 4096) - dial_apothem(d) * 82 / 100) < 300);
        /* What is said keeps to its place, and off the moon. */
        for (int said = SAID_QUARTERS; said <= SAID_HAPPY; said++) {
            int out = 0;
            Rect s = said_rect(d, said), moon = dial_sky_rect(d);
            memcpy(fb, bare, sizeof fb);
            said_draw(fb, d, said, 2027, 16);
            CHECK(memcmp(fb, bare, sizeof fb));
            for (int i = 0; i < SCR_W * SCR_H; i++) {
                int px = i % SCR_W, py = i / SCR_W;
                if (fb[i] != bare[i] && (px < s.x0 || px >= s.x1 || py < s.y0 || py >= s.y1)) out++;
                if (fb[i] != bare[i] && bare[i] != d->theme->face && px >= moon.x0 && px < moon.x1 && py >= moon.y0) out++;
            }
            CHECK(!out);
        }
    }
    screen_look(0, 12, NUM_ARABIC, 1, 1);
}

static void test_snowfall(void)
{
    static Snow s;
    static const int SIDES[] = {0, 4, 6, 8, 12};
    for (int k = 0; k < 6; k++) {
        Screen sc;
        Falling f;
        screen_look(k < 5 ? SIDES[k] : 0, 12, NUM_ARABIC, 1, 1);
        screen_init(&sc, MODE_CLOCK, &THEMES[0]);
        if (k < 5) snow_in_dial(&s, &sc.dial, 77u + (u32)k);
        else snow_in_screen(&s, 5);
        int level = k < 5 ? 140 * 256 : 152 * 256, out = 0, few = FLAKES, wrong = 0;
        for (int t = 0; t < 1500; t++) {
            snow_step(&s, 1, 1, level);
            int n = 0;
            for (int i = 0; i < FLAKES; i++) {
                if (!snow_look(&s, i, &f)) continue;
                int x = f.x + 4, y = f.y + 4;
                n++;
                if (x < s.x0 || x > s.x1 || y < s.top[x] - 1 || y > s.foot[x] + 1 || y > (level >> 8) + 3) out++;
                if (f.tile < TILES_FLAKES || f.tile >= TILES_PAPER || f.hue) wrong++;
            }
            if (t > 700 && n < few) few = n;
        }
        CHECK(!out && !wrong && few > 45);
        /* No more: what there is comes down, and that is all. */
        int t = 0;
        while (snow_step(&s, 0, 1, level) && t < 2000) t++;
        CHECK(t > 100 && t < 900);
        /* The paper goes everywhere, and all of it comes down and lies. */
        snow_throw(&s);
        int high = 0, lying = 0, wide[SCR_W / 16 + 1] = {0}, columns = 0;
        for (t = 0; t < 1200; t++) {
            snow_step(&s, 0, 1, level);
            for (int i = 0; i < FLAKES; i++) {
                if (!snow_look(&s, i, &f)) { wrong++; continue; }
                int x = f.x + 4, y = f.y + 4;
                if (x < s.x0 || x > s.x1 || y < s.top[x] || y > s.foot[x]) out++;
                if (f.tile < TILES_PAPER || f.tile >= NIGHT_TILES || f.hue < 1 || f.hue > HUES) wrong++;
                if (y < s.cy - s.unit / 2) high++;
            }
        }
        for (int i = 0; i < FLAKES; i++) {
            snow_look(&s, i, &f);
            lying += f.tile >= TILES_PAPER + 16;
            wide[(f.x + 4) / 16] = 1;
        }
        for (int i = 0; i <= SCR_W / 16; i++) columns += wide[i];
        CHECK(!out && !wrong && high > 500 && lying == FLAKES && columns >= (k < 5 ? 4 : 10));
        for (t = 0; t < FLAKES; t++) snow_step(&s, 0, 0, level);
        CHECK(!snow_step(&s, 0, 0, level) && !snow_look(&s, 0, &f));
    }
}

/* How well one colour reads on another: what the web asks of a text (WCAG),
 * from 1, not at all, to 21. */
static double light_of(u16 c)
{
    double l = 0;
    static const double SHARE[3] = {.2126, .7152, .0722};
    for (int i = 0; i < 3; i++) {
        double v = (c >> 5 * i & 31) / 31.0;
        l += SHARE[i] * (v <= .04045 ? v / 12.92 : pow((v + .055) / 1.055, 2.4));
    }
    return l + .05;
}
static double reads(u16 a, u16 b) { double p = light_of(a), q = light_of(b); return p > q ? p / q : q / p; }

static void test_dawn(void)
{
    static const int MIN[] = {0, 1, 3, 5, 10};
    for (int i = 0; i < DAWNS; i++) CHECK(dawn_minutes(i) == MIN[i]);
    CHECK(!dawn_minutes(-1) && !dawn_minutes(DAWNS) && !dawn_minutes(200));
    /* It only gets lighter, from none to all of it, and slowly at first. */
    for (int i = 1; i < DAWNS; i++) {
        ms_t of = MIN[i] * 60000LL;
        int last = 0, back = 0, jump = 0;
        CHECK(dawn_light(-5, of) == 0 && dawn_light(0, of) == 0 && dawn_light(of, of) == DAYLIGHT && dawn_light(of * 9, of) == DAYLIGHT);
        CHECK(dawn_light(of / 4, of) < DAYLIGHT / 6 && dawn_light(of / 2, of) < DAYLIGHT / 2 - DAYLIGHT / 10);
        for (ms_t t = 0; t <= of; t += of / 1000) {
            int l = dawn_light(t, of);
            back += l < last;
            if (l - last > jump) jump = l - last;
            last = l;
        }
        CHECK(!back && jump <= 4);
    }
    /* So does the sky, all over; it is the same on both sides, but for the
     * chequer; and what is written on it can be read, once there is light. */
    double was[3] = {0, 0, 0}, time = 99, less = 99;
    int darker = 0, uneven = 0;
    for (int l = 0; l <= DAYLIGHT; l += 16) {
        dawn_sky(fb_a, l);
        for (int part = 0; part < 3; part++) {
            double sum = 0;
            for (int y = part * 54; y < part * 54 + 52; y++) for (int x = 0; x < SCR_W; x++) sum += light_of(fb_a[y * SCR_W + x]);
            darker += sum < was[part] - 1;
            was[part] = sum;
        }
        for (int y = 0; y < SCR_H; y++) for (int x = 0; x < 119; x++) {
            u16 p = fb_a[y * SCR_W + 119 - x], q = fb_a[y * SCR_W + 120 + x];
            for (int c = 0; c < 15; c += 5) uneven += abs((p >> c & 31) - (q >> c & 31)) > 2;
        }
        if (l < 160) continue;
        for (int y = 62; y < 94; y++) for (int x = 64; x < 176; x++) { double r = reads(dawn_ink(l), fb_a[y * SCR_W + x]); if (r < time) time = r; }
        for (int y = 98; y < 110; y++) for (int x = 78; x < 162; x++) { double r = reads(dawn_less(l), fb_a[y * SCR_W + x]); if (r < less) less = r; }
    }
    CHECK(!darker && !uneven);
    CHECK(time > 2.5 && less > 2.5);
    dawn_sky(fb_a, 0);
    CHECK(light_of(fb_a[80 * SCR_W + 120]) < .055 && light_of(fb_a[159 * SCR_W + 120]) < .055);
    dawn_sky(fb_a, DAYLIGHT + 50);
    CHECK(fb_a[DAWN_SUN_Y * SCR_W + 120] == DAWN_SUN && light_of(fb_a[159 * SCR_W + 5]) > .8);
}

/* What is asked, worked out again from what it says. */
static int worked_out(const Problem *p)
{
    const char *s = p->text;
    char op = 0;
    int v[3] = {0, 0, 0}, n = 0;
    if ((u8)s[0] == 0xE2) {                                  /* a root */
        int x = atoi(s + 3), r = 0;
        while (r * r < x) r++;
        return r * r == x ? r : -1;
    }
    for (; *s; s++) {
        if (*s >= '0' && *s <= '9') v[n] = v[n] * 10 + *s - '0';
        else if ((*s == '+' || *s == 'x') && !op) { op = *s; n++; }
        else if ((u8)*s == 0xC3) { op = '*'; n++; }          /* times */
    }
    if (op == '+') return v[0] + v[1];
    if (op == '*') return v[0] * v[1];
    v[2] = atoi(p->more + 2);
    return (v[2] - v[1]) % v[0] ? -1 : (v[2] - v[1]) / v[0];
}

/* From key to key to that one, and pressed. */
static int pad(Mission *m, int key)
{
    int r = MS_NONE;
    while (m->key % 3 != key % 3) { mission_step(m, K_RIGHT, K_RIGHT); mission_step(m, 0, 0); }
    while (m->key / 3 != key / 3) { mission_step(m, K_DOWN, K_DOWN); mission_step(m, 0, 0); }
    r = mission_step(m, K_A, K_A);
    mission_step(m, 0, 0);
    return r;
}
static int type_in(Mission *m, int v)
{
    char s[12];
    snprintf(s, sizeof s, "%d", v);
    for (char *c = s; *c; c++) if (pad(m, *c == '0' ? 10 : *c - '1') != MS_MOVED) return 0;
    return !strcmp(m->typed, s);
}

static void test_mission(void)
{
    static const int MOST[] = {0, 9, 96, 171, 361, 31};
    for (int level = 1; level <= MISSION_LEVELS; level++) {
        u32 seed = (u32)level * 77u;
        int wrong = 0, out = 0, wide = 0, two = 0, same = 0;
        char last[12] = "";
        for (int i = 0; i < 3000; i++) {
            Problem p;
            mission_problem(&p, level, &seed);
            wrong += worked_out(&p) != p.answer;
            out += p.answer < 1 || p.answer > MOST[level];
            wide += text_px(&F_MID, p.text) > 124 || text_px(&F_MID, p.more) > 124;
            two += p.more[0] != 0;
            same += !strcmp(p.text, last);
            strcpy(last, p.text);
        }
        CHECK(!wrong && !out && !wide);
        CHECK(level < 5 ? !two : two > 1200 && two < 1800);
        CHECK(same < 3000 / 8);
    }
    /* Answered on the pad: right; wrong, and another; rubbed out; left. */
    for (int level = 1; level <= MISSION_LEVELS; level++) {
        Mission m;
        mission_open(&m, level, 1234u);
        CHECK(m.key == 4 && !m.typed[0]);
        CHECK(type_in(&m, m.p.answer) && mission_step(&m, K_START, K_START) == MS_RIGHT && m.yes);
        CHECK(mission_step(&m, K_B, K_B) == MS_NONE);           /* there is nothing left to press */
        mission_open(&m, level, 4321u);
        CHECK(type_in(&m, m.p.answer) && pad(&m, 11) == MS_RIGHT);
        mission_open(&m, level, 4321u);
        Problem was = m.p;
        CHECK(type_in(&m, was.answer + 1) && pad(&m, 11) == MS_WRONG && m.no == NO_FRAMES);
        CHECK(mission_step(&m, K_A, K_A) == MS_NONE);
        int n = 0;
        while (mission_pass(&m, 1)) n++;
        CHECK(n == NO_FRAMES && !m.no && !m.typed[0]);
        CHECK(strcmp(m.p.text, was.text) || strcmp(m.p.more, was.more));
        CHECK(worked_out(&m.p) == m.p.answer);
    }
    Mission m;
    mission_open(&m, 3, 5u);
    CHECK(mission_step(&m, K_START, K_START) == MS_WRONG);      /* nothing is not an answer */
    mission_pass(&m, NO_FRAMES);
    CHECK(type_in(&m, 9071) && pad(&m, 0) == MS_NONE && !strcmp(m.typed, "9071"));
    CHECK(pad(&m, 9) == MS_MOVED && !strcmp(m.typed, "907"));
    mission_step(&m, 0, 0);
    for (int i = 0; i < 3; i++) CHECK(mission_step(&m, K_B, K_B) == MS_MOVED);
    CHECK(!m.typed[0] && mission_step(&m, K_B, K_B) == MS_LEFT);
    /* The cross, held, goes on, and round the edges. */
    m.key = 0;
    mission_step(&m, K_LEFT, K_LEFT); mission_step(&m, 0, 0);
    CHECK(m.key == 2);
    mission_step(&m, K_UP, K_UP); mission_step(&m, 0, 0);
    CHECK(m.key == 11);
    int moved = 0;
    for (int i = 0; i < 120; i++) moved += mission_step(&m, K_DOWN, i ? 0 : K_DOWN) == MS_MOVED;
    CHECK(moved > 6 && moved < 60);
}

/* What rings has room for all it says, in its worst case, by night and by
 * day. */
static void test_ringing(void)
{
    for (int k = 0; k < 8; k++) {
        RingLook r = {"ÑÑÑÑÑÑÑÑÑÑÑÑÑÑÑÑ", 1438, k & 1 ? 12 : 0, k & 2 ? 10 : 0, k & 4 ? 3 : 0, 0, 1};
        alarmui_draw_ring(fb_a, &r);
        int clean = 1;
        for (int y = 0; y < SCR_H; y++)
            for (int x = 0; x < 2; x++) clean &= fb_a[y * SCR_W + x] == PAGE_BG && fb_a[y * SCR_W + 239 - x] == PAGE_BG;
        CHECK(clean);
        r.day = 1;
        alarmui_draw_ring(fb_b, &r);
        dawn_sky(fb_a, DAYLIGHT);
        for (int y = 0; y < SCR_H; y++)
            for (int x = 0; x < 2; x++) clean &= fb_a[y * SCR_W + x] == fb_b[y * SCR_W + x] && fb_a[y * SCR_W + 239 - x] == fb_b[y * SCR_W + 239 - x];
        CHECK(clean && memcmp(fb_a, fb_b, sizeof fb_a));
    }
}

/* ---- all it says ------------------------------------------------------------ */

/* In both languages and with the hours both ways; and in both looks, too,
 * each of those with each of the others. */
#define EVERY_WORD for (int way = 0; way < 4 && (lang = way & 1, hours12 = way >> 1, 1); way++)
static const int LEAD_OF[] = {0, 5, 10, 15, 30, 60, 120, 1440, 10080};
#define EVERY_WAY for (int way = 0; way < 4 && (lang = way & 1, hours12 = way >> 1, paint_take((way ^ way >> 1) & 1), 1); way++)

/* How well, at least, a line has to be told from what it is on (text.h);
 * less, where something is faint to say that it is over, or off. */
static int clear_enough = 190;

/* Whether nothing was cut since the last time, nor written over anything else
 * (text.h), and all of it can be read; but what, or its end, which may be
 * cut. */
static int whole(const char *where, const char *but)
{
    size_t n = but ? strlen(but) : 0, m = strlen(text_bad[0]);
    int bad = text_overs || (text_cuts && !(but && m <= n && !strcmp(text_bad[0], but + n - m)));
    if (bad) printf("%s, %d %d: %d cut, %d over another: '%s' '%s'\n", where, lang, hours12, text_cuts, text_overs, text_bad[0], text_bad[1]);
    int clear = text_clarity(), faint = clear < clear_enough;
    if (faint) printf("%s, %d %d, by %s: '%s' cannot be read, %d\n", where, lang, hours12, DAYLIT ? "day" : "night", text_faintest, clear);
    text_cuts = text_overs = 0;
    text_forget();
    return !bad && !faint;
}

static void test_said_settings(void)
{
    static SaveData d;
    u32 now = (u32)utc_of(2026, 9, 30, 12) + 34 * 60;
    whole("", 0);
    EVERY_WAY {
        /* Every row, with everything it can say. */
        SettingsUI u;
        int ok = 1;
        save_defaults(&d);
        settings_open(&u);
        for (u.row = 0; u.row < ST_ROWS; u.row++)
            for (int k = 0; k < 26; k++) {
                form_forget();
                settings_draw(fb_a, &u, &d, now + (u32)k * 15 * 86400, k % 3);
                ok &= whole("the settings", 0);
                set_press(&u, K_RIGHT, &d);
            }
        for (int k = 0; k < PLACE_COUNT; k++) {
            d.city[0] = (u16)k;
            u.row = ST_CITY;
            form_forget();
            settings_draw(fb_a, &u, &d, now, 0);
            ok &= whole("a city", place_name(&PLACES[k]));
        }
        CHECK(ok);
    }
}

static void test_said_forms(void)
{
    static Alarms as;
    static Reminders rs;
    static const u8 SOME[] = {0, ALL_DAYS, WEEKDAYS, WEEKENDS, 0x2A};
    u32 now = (u32)utc_of(2026, 9, 30, 12) + 34 * 60;
    whole("", 0);
    EVERY_WAY {
        const char *const name = T("Medicinas", "Medicines");
        int ok = 1;
        /* The list of alarms: whatever it is one says of itself. */
        for (int k = 0; k < 400; k++) {
            AlarmList l;
            Alarm *a = &as.a[0];
            list_open(&l);
            alarm_new(a, 1, k * 107 % 1440);
            a->days = SOME[k % 5];
            a->ntimes = (u8)(1 + k / 5 % MAX_TIMES);
            for (int t = 1; t < a->ntimes; t++) a->times[t] = (u16)((k * 107 + 211 * t) % 1440);
            if (k & 1) strcpy(a->label, name);
            l.in[0] = (u32)(k * 6007 % (7 * 86400));
            if (k % 7 == 0) l.back[0] = now + (u32)k * 97;
            if (k % 11 == 0) a->enabled = 0;
            if (k % 13 == 0 && a->days) alarm_skip_next(a, now);
            if (k % 11 == 0 && k % 2) { l.offer = 9; l.offer_id = 1; }
            form_forget();
            alarmui_draw_list(fb_a, &as, &l, now);
            clear_enough = a->enabled ? 190 : 115;
            ok &= whole("the alarms", 0);
            clear_enough = 190;
        }
        /* Its editor: every row, and everything it can be. */
        for (int k = 0; k < 2 * (F_DELETE + 1); k++) {
            static AlarmEdit e;
            edit_open(&e, &as, k > F_DELETE ? 0 : -1, 2, 754);
            if (k == 3) strcpy(e.w.label, name);
            for (int i = 0; i < k % (F_DELETE + 1); i++) edit_press(&e, K_DOWN);
            for (int i = 0; i < 24; i++) {
                form_forget();
                alarmui_draw_edit(fb_a, &e);
                ok &= whole("an alarm", 0);
                int at = e.f.at;
                edit_press(&e, at == F_WHICH && i % 3 == 0 ? K_RIGHT : at == F_DAYS && i % 3 == 0 ? K_SELECT : i % 3 == 1 && at <= F_DAYS ? K_A : i < 12 ? K_RIGHT : K_LEFT);
                e.f.at = at;
            }
        }
        CHECK(ok);
        /* A day, a note's form, and the note itself. */
        for (int k = 0; k < 240; k++) {
            static DayList dl;
            static RemEdit e;
            Reminder *r = &rs.r[0];
            rem_new(r, 1, 2026, 1 + k % 12, 1 + k % 28, k * 107 % 1440);
            r->repeat = (u8)(k % REPEATS);
            r->timed = k % 3 != 0;
            r->rings = r->timed && k % 5;
            r->text = (u8)(1 + k % 3);
            text_store(1, name);
            text_store(2, T("Llamar al fontanero por lo de la gotera del baño, y que traiga la pieza.",
                            "Call the plumber about the leak in the bathroom, and have the part come."));
            text_store(3, "");
            r->lead = (u16)LEAD_OF[k % 9];
            day_open(&dl, r->year, r->month, r->day, civil_days(2026, 6, 15));
            form_forget();
            day_draw(fb_a, &dl, &rs);
            ok &= whole("a day", texts[2]);
            rem_edit_open(&e, &rs, k & 1 ? 0 : -1, 2, 2026, 9, 1 + k % 30, civil_days(2026, 1, 1), k * 107 % 1440);
            e.typing = 0;
            for (int i = 0; i < k % 8; i++) note_press(&e, K_DOWN);
            for (int i = 0; i < 12; i++) {
                form_forget();
                rem_edit_draw(fb_a, &e);
                ok &= whole("a note's form", 0);
                note_press(&e, e.f.at == R_TEXT ? K_DOWN : K_RIGHT);
            }
            char said[NOTE_BYTES];
            NoteLook look = {r, said, civil_days(r->year, r->month, r->day), k % 4 ? k * 7 % 1440 : -1, k % 3, 3, k % 5 == 0};
            note_text(r, said);
            note_draw(fb_a, &look);
            ok &= whole("a note", 0);
            RingLook rung = {said, r->minute, 0, k & 1 ? 5 : 0, 0, 0, 0, r, r->lead};
            alarmui_draw_ring(fb_a, &rung);
            ok &= whole("a note that rings", 0);
        }
        CHECK(ok);
        /* The time to be set, and the keyboard. */
        for (int k = 0; k < 40; k++) {
            static SetClock s;
            static Keyboard kb;
            setclock_open(&s, now + (u32)k * 11 * 86400 + (u32)k * 3607);
            s.f.at = k % SC_FIELDS;
            form_forget();
            setclock_draw(fb_a, &s, k % 3);
            ok &= whole("to set it", 0);
            kb_open(&kb, k & 1 ? "MMMMMMMMMMMMMMMM" + 16 - LABEL_LEN : name, LABEL_LEN);
            kb.row = k % KB_ROWS;
            kb.col = k % KB_COLS;
            kb_draw(fb_a, &kb, T("Nombre de la alarma", "The alarm's name"));
            ok &= whole("the keyboard", 0);
            kb_open(&kb, k & 1 ? "MMMMMMMMMMMMMMMMMMMM MMMMMMMMMMMMMMMMMMMM MMMMMMMMMMMM" : texts[2], NOTE_LEN);
            kb.row = k % KB_ROWS;
            kb.col = k % KB_COLS;
            kb_draw(fb_a, &kb, T("Qué dice la nota", "What the note says"));
            ok &= whole("the keyboard of a note", 0);
        }
        CHECK(ok);
    }
    lang = SPANISH;
    hours12 = 0;
}

static void test_said_cards(void)
{
    static SaveData d;
    u32 now = (u32)utc_of(2026, 9, 30, 12) + 34 * 60;
    whole("", 0);
    EVERY_WAY {
        const char *const name = T("Medicinas", "Medicines");
        int ok = 1;
        /* The places: the list from one end to the other, and the question
         * there is over one with another time. */
        static PlaceUI u;
        save_defaults(&d);
        for (int k = 0; k < PLACE_COUNT; k++) {
            d.place = PLACE_ORDER[lang][k];
            placeui_open(&u, &d, -1);
            if (k & 1) placeui_step(&u, K_A, K_A, PLACE_HOME, place_to_utc(&PLACES[PLACE_HOME], now));
            form_forget();
            placeui_draw(fb_a, &u, PLACE_HOME, now);
            ok &= whole("the places", 0);
            placeui_open_first(&u, &d);
            form_forget();
            placeui_ask(fb_a);
            placeui_draw(fb_a, &u, PLACE_HOME, now);
            ok &= whole("where it is", 0);
        }
        form_forget();
        hello_draw(fb_a);
        ok &= whole("which language", 0);
        CHECK(ok);
        /* To sleep; and what there is to stop when it rings. */
        for (int k = 0; k < 64; k++) {
            Nap n = {k & 1, k >> 1 & 1, k & 4 ? now + 3600u * (u32)(k * 5) : NEVER, k & 8 ? name : T("Cuenta atrás", "Countdown"), 9};
            nap_open(&n);
            if (k & 16) nap_step(&n, K_RIGHT);
            nap_draw(fb_a, &n, now);
            ok &= whole("to sleep", 0);
            RingLook r = {k & 8 ? name : T("Recordatorio", "Reminder"), 630 + k * 3, k & 1 ? 12 : k & 2, k & 4 ? 10 : 0, k & 16 ? 3 : 0, k & 1, 1};
            alarmui_draw_ring(fb_a, &r);
            ok &= whole("what rings", 0);
            /* As dark as the room to begin with. */
            int light = k * DAYLIGHT / 63;
            alarmui_draw_dawn(fb_a, light, 1200 + k, name, 754);
            clear_enough = light < 340 ? 115 : 190;
            ok &= whole("the dawn", 0);
            clear_enough = 190;
        }
        CHECK(ok);
        /* The sums, every one of every rung. */
        for (int k = 0; k < 200; k++) {
            static Mission m;
            mission_open(&m, 1 + k % MISSION_LEVELS, (u32)k * 7919u);
            if (k & 8) { m.typed[0] = '9'; m.typed[1] = '0'; m.typed[2] = '9'; m.typed[3] = '1'; m.typed[4] = 0; }
            form_forget();
            mission_draw(fb_a, &m, hours12 ? "Medicines · 12:38 pm" : "Medicinas · 12:38");
            ok &= whole("a sum", 0);
        }
        CHECK(ok);
        /* The months, and the words of the sky under them: fainter, the
         * days that are over. */
        clear_enough = 140;
        for (int k = 0; k < 24 * 3; k++) {
            Month mo = {.kind = k % 3, .year = 2026 + k / 36, .month = 1 + k / 3 % 12, .today = 1 + k / 3, .past = k / 3,
                        .morning = 0x55555555, .evening = 0x33333333, .whole = 0x0F0F0F0F};
            cal_draw(fb_a, &mo);
            ok &= whole("a month", 0);
        }
        /* In Latin, with the longest year there is, and each of its days as
         * they called it. */
        for (int m = 1; m <= 12; m++) {
            Month mo = {.kind = CAL_LATIN, .year = 2088, .month = m};
            cal_draw(fb_a, &mo);
            ok &= whole("a month in Latin", 0);
            for (int d = 1; d <= civil_days_in_month(2088, m); d++) {
                cal_draw_title(fb_a, &mo, d);
                ok &= whole("a day in Latin", 0);
            }
        }
        /* Two years of moons, and every day of them: on black, in either
         * look. */
        int look = DAYLIT;
        paint_take(0);
        for (int day = civil_days(2028, 1, 20); day < civil_days(2030, 1, 20); day++) {
            static Lunation l;
            static MoonDay d;
            const Place *home = &PLACES[day % 3 ? PLACE_HOME : place_named("Sídney")];
            sky_from(home);
            lunation_of(day, home, &l);
            l.today = civil_days(2028, 12, 31);
            lunation_day(&l, home, day, (long long)l.today * 86400, &d);
            lunation_draw_page(fb_a, &l, &d);
            ok &= whole("a moon's page", 0);
        }
        sky_from(0);
        paint_take(look);
        clear_enough = 190;
        CHECK(ok);
        for (int day = civil_days(2026, 1, 1); day < civil_days(2060, 1, 1); day++) {
            static DayList dl;
            static const Reminders none;
            if (sky_event(day) == SKY_NOTHING) continue;
            int y, m, of;
            civil_from_days(day, &y, &m, &of);
            day_open(&dl, y, m, of, day - (day & 1));
            form_forget();
            day_draw(fb_a, &dl, &none);
            ok &= whole("the sky of a day", 0);
        }
        CHECK(ok);
    }
    lang = SPANISH;
    hours12 = 0;
}

/* ---- the calendars ----------------------------------------------------------------- */

static int same_picture(const u16 *a, const u16 *b) { return !memcmp(a, b, SCR_W * SCR_H * sizeof *a); }

static void test_latin(void)
{
    static const struct { short y; signed char m, d; const char *said; } DAY[] = {
        {2026, 12, 25, "VIII KAL IAN"}, {2027, 3, 15, "ID MAR"}, {2027, 3, 14, "PRID ID MAR"}, {2027, 1, 1, "KAL IAN"},
        {2027, 1, 5, "NON IAN"}, {2027, 7, 14, "PRID ID IVL"}, {2026, 12, 31, "PRID KAL IAN"}, {2027, 1, 14, "XIX KAL FEB"},
        {2027, 2, 24, "VI KAL MAR"}, {2028, 2, 24, "BIS VI KAL MAR"}, {2028, 2, 25, "VI KAL MAR"}, {2028, 2, 23, "VII KAL MAR"},
        {2028, 2, 29, "PRID KAL MAR"}, {2027, 9, 23, "IX KAL OCT"}, {2027, 10, 7, "NON OCT"}, {2027, 10, 2, "VI NON OCT"}};
    char buf[40];
    int ok = 1;
    for (unsigned i = 0; i < sizeof DAY / sizeof *DAY; i++) {
        w_latin(buf, DAY[i].y, DAY[i].m, DAY[i].d);
        if (!str_same(buf, DAY[i].said)) { printf("  %d-%d-%d is not %s\n", DAY[i].y, DAY[i].m, DAY[i].d, buf); ok = 0; }
    }
    CHECK(ok);
    /* The number goes down by one a day, or it is another mark's. */
    for (int year = 2027; year < 2029; year++)
        for (int m = 1; m <= 12; m++)
            for (int d = 2; d <= civil_days_in_month(year, m); d++) {
                w_latin(buf, year, m, d);
                ok &= !latin_mark(m, d) == (buf[0] != 'N' && buf[0] != 'K' && !(buf[0] == 'I' && buf[1] == 'D'));
            }
    CHECK(ok);
    w_roman(buf, 1999); CHECK(str_same(buf, "MCMXCIX"));
    w_roman(buf, 2026); CHECK(str_same(buf, "MMXXVI"));
}

/* A day drawn again in its square is as it was; and with the cursor, and
 * without it again. */
static void test_calendars(void)
{
    int same = 1, inside = 1;
    sky_from(&PLACES[PLACE_HOME]);
    for (int k = 0; k < 12; k++) {
        paint_take(k & 1);
        Month m = {.kind = k % 3, .south = k > 8, .year = 2026 + k, .month = 1 + k * 5 % 12, .today = k & 2 ? 11 : 0, .past = k & 2 ? 10 : k & 4 ? 31 : 0,
                   .morning = 0x12345678u >> k, .evening = 0x0F1E2D3Cu >> k, .whole = 0x11224488u >> k};
        cal_draw(fb_a, &m);
        memcpy(fb_b, fb_a, sizeof fb_a);
        for (int d = civil_days_in_month(m.year, m.month); d; d--) {
            Rect c = cal_cell(m.year, m.month, d);
            cal_draw_day(fb_a, &m, d, 1);
            for (int i = 0; i < SCR_W * SCR_H; i++) {
                int x = i % SCR_W, y = i / SCR_W;
                inside &= fb_a[i] == fb_b[i] || (x >= c.x0 && x < c.x1 && y >= c.y0 && y < c.y1);
            }
            cal_draw_day(fb_a, &m, d, 0);
        }
        same &= same_picture(fb_a, fb_b);
    }
    CHECK(same);
    CHECK(inside);
    paint_take(0);
    sky_from(0);
}

static void test_lunation(void)
{
    static Lunation l, last;
    static MoonDay d, was;
    const Place *home = &PLACES[PLACE_HOME];
    /* The whole century: each after the other, of so many days, and any day
     * of them is of its own. */
    int ok = 1, short_ = 0, n = 0, blue = 0;
    lunation_of(5, home, &last);
    CHECK(last.number == 953 && lunation_first(&last) == 5);
    for (int day = last.on[QUARTERS]; day < civil_days(2099, 12, 31); day = last.on[QUARTERS]) {
        lunation_of(day, home, &l);
        int days = lunation_days(&l);
        ok &= l.number == last.number + 1 && lunation_first(&l) == day && days >= 29 && days <= 30;
        /* Within three minutes of its next one's, however it was come to. */
        ok &= llabs(l.at[NEW_MOON] - last.at[QUARTERS]) < 60;
        for (int q = 0; q < QUARTERS; q++) {
            int apart = l.on[q + 1] - l.on[q];
            ok &= apart >= 6 && apart <= 9 && abs((short)(moon_phase(l.at[q]) - q * 16384)) < 4;
        }
        last = l;
        lunation_of(day + n % days, home, &l);
        ok &= l.number == last.number && l.on[2] == last.on[2] && l.name == last.name;
        short_ += days == 29;
        blue += l.name == 12;
        n++;
    }
    CHECK(ok);
    /* A mean one is of 29.53 days; and a year in 2.7 has a thirteenth. */
    CHECK(n > 1230 && n < 1240 && abs(short_ * 100 / n - 47) < 3 && blue > 34 && blue < 45);
    lunation_of(0, home, &l);
    CHECK(l.number == 952 && lunation_first(&l) == civil_days(1999, 12, 7));

    /* Known ones. */
    static const struct { short y; signed char m, d, name; short number; } FULL[] = {
        {2026, 12, 24, 11, 1286}, {2026, 5, 31, 12, 1279}, {2023, 8, 31, 12, 1245}, {2020, 10, 1, 13, 1209}, {2020, 10, 31, 12, 1210},
        {2027, 1, 22, 0, 1287}, {2025, 10, 7, 13, 1271}, {2025, 9, 7, 8, 1270}, {2025, 11, 5, 10, 1272}, {2026, 9, 26, 13, 1283}, {2028, 12, 31, 12, 1311}};
    for (unsigned i = 0; i < sizeof FULL / sizeof *FULL; i++) {
        int day = civil_days(FULL[i].y, FULL[i].m, FULL[i].d);
        lunation_of(day, home, &l);
        if (l.on[FULL_MOON] != day || l.name != FULL[i].name || l.number != FULL[i].number) {
            printf("  the full moon of %d-%d-%d: %d days off, name %d, number %d\n", FULL[i].y, FULL[i].m, FULL[i].d, l.on[FULL_MOON] - day, l.name, l.number);
            ok = 0;
        }
    }
    CHECK(ok);
    /* The harvest is half a year away on the other side; and there it is lit
     * from the other one. */
    lunation_of(civil_days(2027, 3, 22), &PLACES[place_named("Buenos Aires")], &l);
    CHECK(l.south && l.name == 13);

    /* From any day to any other of it, with the cursor and without it: as if
     * it had been drawn anew; and what is not as it was is told. */
    static u16 before[SCR_W * SCR_H], room[SCR_W * SCR_H];
    static const struct { short y; signed char m, d; } PAGE[] = {{2026, 12, 29}, {2028, 12, 31}, {2027, 8, 2}, {2027, 6, 18}};
    unsigned seed = 11;
    int same = 1, told = 1;
    for (int k = 0; k < 4; k++) {
        const Place *p = k == 3 ? &PLACES[place_named("Sídney")] : home;
        int day = civil_days(PAGE[k].y, PAGE[k].m, PAGE[k].d);
        sky_from(p);
        lunation_of(day, p, &l);
        l.today = k == 1 ? lunation_first(&l) : k == 2 ? l.on[QUARTERS] - 1 : civil_days(2026, 12, 29);
        l.morning = 0x2108421; l.evening = 0x2102021; l.whole = 0x2104811;
        lunation_day(&l, p, day, day * 86400LL + 43200, &d);
        lunation_draw(fb_a, room, &l, &d);
        /* And whatever there was in the room it is drawn in, none of it shows. */
        for (int i = 0; i < SCR_W * SCR_H; i++) room[i] = 0x7FFF;
        lunation_draw(fb_b, room, &l, &d);
        same &= same_picture(fb_a, fb_b);
        for (int i = 0; i < 60; i++) {
            Rect dirty[LUNATION_PARTS];
            was = d;
            seed = seed * 1103515245 + 12345;
            /* A day on or back, mostly; and then the other end of it. */
            int days = lunation_days(&l), to = was.day - lunation_first(&l) + (i % 7 == 6 ? (int)(seed >> 16) % days : i % 11 < 6 ? 1 : days - 1);
            lunation_day(&l, p, lunation_first(&l) + (i % 9 == 8 ? was.day - lunation_first(&l) : to % days), day * 86400LL + 43200, &d);
            d.cross = i % 9 == 8 ? !was.cross : was.cross;
            if (!was.cross && !d.cross) d = was;
            memcpy(before, fb_a, sizeof before);
            Rect hub = lunation_draw_hub(fb_a, room, &d, 1);
            int n = lunation_move(fb_a, &l, &was, &d, dirty);
            told &= n <= LUNATION_PARTS;
            lunation_draw(fb_b, room, &l, &d);
            same &= same_picture(fb_a, fb_b);
            for (int j = 0; j < SCR_W * SCR_H; j++) {
                if (fb_a[j] == before[j]) continue;
                int x = j % SCR_W, y = j / SCR_W, in = x >= hub.x0 && x < hub.x1 && y >= hub.y0 && y < hub.y1;
                for (int r = 0; r < n; r++) in |= x >= dirty[r].x0 && x < dirty[r].x1 && y >= dirty[r].y0 && y < dirty[r].y1;
                told &= in;
            }
        }
    }
    CHECK(same);
    CHECK(told);
    sky_from(0);
    text_cuts = text_overs = 0;
    text_forget();
}

/* ---- the charts ------------------------------------------------------------------ */


static void test_charts(void)
{
    /* The scale: its ends, that it never goes back, and that it is right to a
     * sixteenth of a pixel. */
    double whole_ = chart_along(A_DAY_MS);
    CHECK(chart_along(0) == 0 && chart_along(1000) == 0 && chart_along(999) == 0 && whole_ > 91 * 256 && whole_ < 92 * 256);
    CHECK(chart_along(A_DAY_MS * 5) == (int)whole_ && chart_along(-60000) == chart_along(60000));
    int back = 0, last = 0, off = 0;
    for (ms_t ms = 1000; ms < A_DAY_MS; ms += 1 + ms / 911) {
        int x = chart_along(ms);
        back += x < last;
        off += fabs(x - log(ms / 1000.) / log(86400) * whole_) > 16;
        last = x;
    }
    CHECK(!back && !off);

    /* Whatever happens to one, it is what it would be drawn anew; and what
     * is not as it was is told. */
    static Chart c, fresh;
    static u16 was[SCR_W * SCR_H];
    static Stopwatch w;
    static Mask out;
    Dial d = {.hours = 12, .theme = &THEMES[0], .cx = 80, .cy = 80, .r = 73 * 256};
    unsigned seed = 7;
    int ok = 1, told = 1;
    for (int day = 0; day < 2; day++) {
        paint_take(day);
        const Theme *t = theme_worn(day ? 0 : 3);
        stopwatch_init(&w);
        for (int i = 0; i < 400; i++) {
            static ms_t ms;
            seed = seed * 1103515245 + 12345;
            unsigned r = seed >> 16;
            /* On by a frame, mostly; by a lot, sometimes; and below zero. */
            if (!i || r % 23 == 0) ms = (ms_t)((r * 7919LL) % 90000000) - 3000000;
            else ms += r % 5 ? 17 : r % 7 * 911;
            if (r % 17 == 3) stopwatch_lap_or_reset(&w, 1000, ms, (u16[3]){0, 0, 0});
            w.running = 1;
            if (r % 41 == 5) w.nlaps = 0;
            ChartLook l = {.ms = ms, .ran = r / 32 % 3 ? -1 : ms < 0 ? 0 : ms / 3, .total = i / 100 & 1 ? 300000 + i / 10 * 1000 : 0,
                           .laps = w.laps, .nlaps = w.nlaps, .bead = i / 7 % 5 - 1, .start = i / 50 & 1 ? ICON_PLAY : ICON_PAUSE,
                           .back = i / 30 % 4 ? ICON_FLAG + i / 30 % 4 : 0, .stamp = i / 60 % 3 * 120};
            if (l.bead > 2) l.bead = -1;
            u16 at[HANDS];
            chrono_angles(&d, ms, at);
            for (int h = 0; h < 3; h++) l.at[h] = at[h];
            if (!i) { chart_draw(fb_a, &c, &l, t); continue; }
            memcpy(was, fb_a, sizeof was);
            mask_clear(&out);
            /* Forty of them, and one more: they are as many. */
            if (l.nlaps == MAX_LAPS) c.is.nlaps = -1;
            chart_move(fb_a, &c, &l, t, &out);
            chart_draw(fb_b, &fresh, &l, t);
            ok &= same_picture(fb_a, fb_b);
            for (int k = 0; k < SCR_W * SCR_H; k++)
                if (fb_a[k] != was[k]) {
                    int x = k % SCR_W, y = k / SCR_W;
                    told &= y >= out.y0 && y < out.y1 && x >= out.lo[y] && x <= out.hi[y];
                }
        }
        CHECK(ok);
        CHECK(told);
    }
    paint_take(0);

    /* A ring at nothing has nothing lit, and all of it at the end. */
    ChartLook l = {.ran = -1, .bead = -1};
    chart_draw(fb_a, &c, &l, &THEMES[0]);
    for (int h = 0; h < 3; h++) l.at[h] = 65535;
    chart_draw(fb_b, &c, &l, &THEMES[0]);
    int lit = 0, still = 0;
    for (int k = 0; k < SCR_W * SCR_H; k++) {
        int x = k % SCR_W - 80, y = k / SCR_W - 80, r2 = x * x + y * y;
        if (r2 < 62 * 62 || r2 > 78 * 78 || fb_a[k] == PAGE_BG) continue;
        lit += fb_a[k] != fb_b[k];
        still += fb_a[k] == fb_b[k];
    }
    CHECK(lit > 4500 && still < 60);
    /* And the column is out of the rings' way. */
    CHECK(chart_laps_rect().x0 > 160 && screen_under_rect(BY_RINGS).x0 > 160 && screen_ended_rect(BY_RINGS).x0 > 160);
}

/* What is said beside the watches. */
static void test_said_watches(void)
{
    whole("", 0);
    EVERY_WAY {
        int ok = 1;
        for (int hand = 0; hand < HANDS; hand++) {
            fill_rect(fb_a, FULL, PAGE_BG);
            screen_draw_unit(fb_a, hand, hand & 1 ? BY_RINGS : BY_DIAL);
            ok &= whole("what sets the countdown", 0);
            fill_rect(fb_a, FULL, PAGE_BG);
            screen_draw_unit(fb_a, hand, hand & 1 ? BY_DIAL : BY_RINGS);
            ok &= whole("what sets the other", 0);
        }
        for (int by = BY_DIAL; by <= BY_RINGS; by++) {
            char at_[24];
            *w_hour(w_str(at_, T("a las ", "at ")), 1438) = 0;
            fill_rect(fb_a, FULL, PAGE_BG);
            screen_draw_ended(fb_a, by, T("el 28 nov", "on 28 Nov"), at_);
            ok &= whole("when it ran out", 0);
        }
        CHECK(ok);
        /* A chart, with all it can have: and its laps, the most there are. */
        static Chart c;
        static Lap laps[MAX_LAPS];
        for (int i = 0; i < MAX_LAPS; i++) laps[i] = (Lap){.ms = 1000LL << i / 2, .fake = i == 37};
        for (int k = 0; k < 2; k++) {
            ChartLook l = {.ms = k ? 86399990 : -35999990, .ran = k ? 86399990 : 4000, .total = A_DAY_MS, .laps = laps,
                           .nlaps = MAX_LAPS, .at = {1, 40000, 65535}, .bead = k, .start = ICON_PLAY, .back = ICON_FLAG, .stamp = 256};
            const Theme *t = theme_worn(0);
            chart_draw(fb_a, &c, &l, t);
            chart_draw_laps(fb_a, laps, MAX_LAPS, t);
            screen_draw_unit(fb_a, -1, BY_RINGS);
            chart_draw_laps(fb_a, laps, MAX_LAPS, t);
            clear_enough = 140;             /* the laps before the last */
            ok &= whole("a chart", 0);
            clear_enough = 190;
        }
        CHECK(ok);
    }
    lang = SPANISH;
    hours12 = 0;
}

/* What is said round the faces. */
static void test_said_round(void)
{
    static const int MINUTE[] = {0, 754, 1439, 600, 1330, 77};
    whole("", 0);
    EVERY_WAY {
        int ok = 1, look = DAYLIT;
        Rect dirty[16];
        for (int k = 0; k < PLACE_COUNT; k++) {
            const Place *p = &PLACES[k];
            int m1 = MINUTE[k % 6], m2 = MINUTE[k / 6 % 6];
            MoonNote moon = {place_name(p), k % 8, k % 101, k % 91, k * 7 % 360, m1, k % 3 ? 0 : k % 2 ? k * 60 : -k, 2026, 1 + k % 12, 28,
                             k % 6 == 3, k % 13 ? m2 : MOON_NEVER, k % 17 ? m1 : MOON_NEVER, k % 3 - 1,
                             k % 5 == EC_RING ? 0 : k % 5 < EC_GRADES ? 1 + k % 5 : 0, m2};
            MoonNote no_moon = {0};
            paint_take(0);                  /* the sky's are always by night */
            fill_rect(fb_a, FULL, MOON_PAGE);
            moon_write(fb_a, &no_moon, &moon, dirty);
            ok &= whole("the moon", 0);
            SunNote sun = {place_name(p), p->lat, p->lon, k % 5 ? m1 : -1, k % 3 ? -1 : m2, m2, m1, k % 9 < 3 ? k % 9 : 0, k % 4 ? -1 : m2};
            SunNote no_sun = {0};
            paint_take(look);
            fill_rect(fb_a, FULL, PAGE_BG);
            sundial_write(fb_a, &no_sun, &sun, dirty);
            ok &= whole("the sundial", 0);
            EarthNote earth = {place_name(p), p->lat, p->lon, m1, m2, k & 1};
            EarthNote no_earth = {0};
            paint_take(0);
            fill_rect(fb_a, FULL, EARTH_BG);
            hemi_write(fb_a, &no_earth, &earth, dirty);
            ok &= whole("the earth", 0);
            /* From the first year there is to the last; in a line, on the
             * way to a chord, or there. */
            OrreryDate day = {-3993 + k * 6993 / PLACE_COUNT, 1 + k % 12, 28, k % 7, k % 5 ? (k - 300) * 2417L : k % 3 - 1,
                              k % 3 ? 0 : (unsigned)k & 255, k % 3 == 1 ? 1 + k % CHORDS : 0, k & 1};
            OrreryDate no_day = {0};
            fill_rect(fb_a, FULL, PAGE_BG);
            orrery_write(fb_a, &no_day, &day, dirty);
            ok &= whole("the planets", 0);
            paint_take(look);
        }
        CHECK(ok);
        /* The digits' line: what there is on it is not on anything else. */
        for (int k = 0; k < DSTYLES * 12; k++) {
            static Digital d;
            char date[16];
            fmt_day(date, 2026, 1 + k % 12, 28, 1);
            digital_open(&d, k % DSTYLES, k % INKS, k % DWEIGHTS, "123456", 0, fb_a);
            memcpy(fb_b, fb_a, sizeof fb_b);
            digital_draw_note(fb_a, &d, date, 754, 754);
            ok &= whole("the digits", 0);
            /* Its bell and the alarm after it, further on than the date; and
             * the sun or the moon after that. */
            int ends = 8 + text_px(&F_TEXT, date);
            if (ends > (hours12 ? 78 : 84)) { printf("%s ends at %d\n", date, ends); ok = 0; }
            int lit = 0, free = 1;
            Rect n = digital_note_rect();
            for (int y = n.y0; y < n.y1; y++)
                for (int x = 0; x < SCR_W; x++) {
                    if (x > 167 && x < n.x1) lit += fb_a[y * SCR_W + x] != DIGITAL_BG && x < 184;
                    if (x >= n.x1) free &= fb_a[y * SCR_W + x] == fb_b[y * SCR_W + x];
                }
            ok &= free && (hours12 ? lit > 30 : !lit);
        }
        CHECK(ok);
    }
    lang = SPANISH;
    hours12 = 0;
}

/* ---- all the time there is ------------------------------------------------------------ */

/* The app's own sums (DeepTime), out of whole numbers. */
static double slow(double s, double a, double b)
{
    double x = (s - a) / (b - a);
    x = x < 0 ? 0 : x > 1 ? 1 : x;
    return x * x * (3 - 2 * x);
}

static int when_is(double s, const char *es, const char *en)
{
    char buf[80];
    int ok = 1;
    for (lang = 0; lang < LANGUAGES; lang++) {
        *deep_when(buf, (int)lround(s * A_STOP)) = 0;
        if (strcmp(buf, lang ? en : es)) { ok = 0; printf("%g: %s\n", s, buf); }
    }
    lang = SPANISH;
    return ok;
}

static void test_deep(void)
{
    /* What there is at every place of the road: the same as the app's, within
     * a hundredth; and it never jumps, but from one kind of light to the other
     * where the end is the beginning. */
    double worst = 0, most = 0;
    DeepLook was = {0}, d;
    for (int i = 0; i <= DEEP_ROUND * 200; i++) {
        double s = DEEP_BEGINNING + i / 200.0;
        deep_look(&d, (int)lround(s * A_STOP));
        if (s >= DEEP_BEGINNING + DEEP_ROUND) s -= DEEP_ROUND;
        int all = s > DEEP_DARK;
        double o = fabs(all ? DEEP_ROUND - s : s);
#define SAME(field, app) do { double by = fabs(d.field / 4096.0 - (app)); if (by > worst) worst = by; \
                              by = i % (DEEP_ROUND * 200) ? abs(d.field - was.field) / 4096.0 : 0; if (by > most) most = by; } while (0)
        SAME(calendar, 1 - slow(o, 0, .8));
        SAME(fog, all ? 0 : 1 - slow(s, -17, -16.55));
        SAME(heat, slow(-s, 17, 17.9));
        SAME(begun, slow(s, 12.35, 13));
        SAME(stars, slow(s, -16.6, -15.4) * (1 - slow(s, 8.25, 9)) * slow(fabs(s), 0, .8));
        SAME(galaxy, slow(s, -15.9, -15.2) * (1 - slow(s, -14.75, -14.3)));
        SAME(disc, slow(s, -14.7, -14.05) * (1 - slow(s, -13.95, -12.9)));
        SAME(there[OR_JUPITER], slow(s, -13.98, -13.75) * (1 - slow(s, 10, 10.12)));
        SAME(there[OR_EARTH], slow(s, -13.5, -13.15) * (1 - slow(s, 5.88, 5.98)));
        SAME(there[OR_MOON], slow(s, -13, -12.75) * (1 - slow(s, 5.88, 5.98)));
        SAME(moon_out, .76 + .24 * slow(s, -13, -5) + .16 * slow(s, 2, 5));
        SAME(rings, .32 + .68 * slow(s, -5, -4.6));
        double young = 1 + .7 * (1 - slow(s, -14.2, -13.2)) - .1 * (1 - slow(s, -13, 0)), old = young + 5.9 * slow(s, 5.1, 6);
        d.sun_size /= 6;
        SAME(sun_size, (old + (.3 - old) * slow(s, 6.05, 6.45)) / 6);
        SAME(sun, slow(s, -14.35, -14) * (1 - .45 * slow(s, 7, 8) - .55 * slow(s, 8, 8.9)));
        SAME(sun_red, fmax(1 - slow(s, -14.1, -13.3), slow(s, 5.1, 5.9) * (1 - slow(s, 6.05, 6.3))));
        SAME(sun_white, slow(s, 6.05, 6.35) * (1 - .6 * slow(s, 7.5, 8.5)));
        SAME(veil_shows, slow(s, 6.05, 6.35) * (1 - slow(s, 6.9, 7.5)));
        SAME(andromeda, slow(s, 7.2, 8) * (1 - slow(s, 8.1, 8.8)));
        SAME(last_star, slow(s, 8.5, 8.85) * (1 - slow(s, 9, 9.12)));
        SAME(hole, slow(s, 10.2, 10.7) * (1 - slow(s, 11, 11.08)));
        SAME(hole_size, 1 - .7 * pow(slow(s, 10.5, 11), 2));
        SAME(steam, slow(s, 4.55, 5) * (1 - slow(s, 5.1, 5.4)));
        SAME(ice, .16 * slow(s, -8, -7) * (1 - slow(s, 3.6, 4.4)) + .22 * slow(s, -3.6, -3) * (1 - slow(s, -1.25, -.95)) +
                  .84 * (1 - slow(fabs(s + 6.17), .03, .1)));
        CHECK(abs(d.turns - (int)((all ? s - DEEP_ROUND : s) * 1.27 * 65536)) < 40);
        was = d;
    }
#undef SAME
    CHECK(worst < 0.004 && most < 0.2);

    /* And when that is, in words. */
    CHECK(when_is(-18, "hace 13.800 millones de años", "13.8 billion years ago"));
    CHECK(when_is(-17, "380.000 años después del principio", "380,000 years after the beginning"));
    CHECK(when_is(-16, "280 millones de años después del principio", "280 million years after the beginning"));
    CHECK(when_is(-14, "hace 4.570 millones de años", "4.57 billion years ago"));
    CHECK(when_is(-9, "hace 3.480 millones de años", "3.48 billion years ago"));
    CHECK(when_is(-4, "hace 66 millones de años", "66 million years ago"));
    CHECK(when_is(-1, "hace 11.600 años", "11,600 years ago"));
    CHECK(when_is(0, "", ""));
    CHECK(when_is(2, "dentro de 1,29 millones de años", "in 1.29 million years"));
    CHECK(when_is(5, "dentro de mil millones de años", "in a billion years"));
    CHECK(when_is(8, "dentro de 10.000 millones de años", "in 10 billion years"));
    CHECK(when_is(9, "dentro de 100 billones de años", "in 100 trillion years"));
    CHECK(when_is(10, "dentro de 10^37 años", "in 10^37 years"));
    CHECK(when_is(11, "dentro de 10^100 años", "in 10^100 years"));
    CHECK(when_is(11.5, "dentro de 10^200 años", "in 10^200 years"));
    CHECK(when_is(12, "", "") && when_is(12.5, "", ""));
    CHECK(when_is(-17.9, "10^−38 segundos después del principio", "10^−38 seconds after the beginning"));
    /* A second into it is at 50.77 - 7.5 of the 56.35 powers there are. */
    CHECK(when_is(-18 + 43.29 / 56.3493, "un segundo después del principio", "a second after the beginning"));
    CHECK(when_is(-18 + 46 / 56.3493, "8 minutos después del principio", "8 minutes after the beginning"));
    CHECK(when_is(-.5, "hace 8.300 años", "8,300 years ago"));
    /* From one stop to the next, all of them go one way. */
    for (int i = 0; i < DEEP_ROUND * 64; i++) {
        char es[80], en[80];
        lang = SPANISH;
        *deep_when(es, DEEP_BEGINNING * A_STOP + i * (A_STOP / 64)) = 0;
        lang = ENGLISH;
        *deep_when(en, DEEP_BEGINNING * A_STOP + i * (A_STOP / 64)) = 0;
        lang = SPANISH;
        CHECK(strlen(es) < 60 && strlen(en) < 60 && !strstr(es, "  ") && !!*es == !!*en);
    }
    for (int k = DEEP_BEGINNING; k <= DEEP_DARK; k++) {
        if (!k) continue;
        for (lang = 0; lang < LANGUAGES; lang++) CHECK(strlen(deep_name(k)) > 5 && strlen(deep_story(k)) > 60 && strlen(deep_story(k)) < 230);
        lang = SPANISH;
        CHECK(deep_nearest(k * A_STOP + 20000) == k && deep_nearest(k * A_STOP - 20000) == k && deep_nearness(k * A_STOP) == ALL_OF);
    }
    CHECK(deep_nearest(DEEP_DARK * A_STOP + 40000) == DEEP_BEGINNING && !deep_nearness(A_STOP / 2));
    /* All of the rail is of one way and the other of half a turn each. */
    CHECK(deep_angle(0) == 0 && deep_angle(6 * A_STOP) > TURN(86) && deep_angle(6 * A_STOP) < TURN(87));
    CHECK(deep_angle(-9 * A_STOP) > TURN(272) && deep_angle(-9 * A_STOP) < TURN(273));
    CHECK(deep_angle(DEEP_DARK * A_STOP + 32767) - TURN(179.9) < TURN(0.2));
}

/* So long with a button held, or none, as the console has it. */
static double drive(DeepRoad *r, int ms, float *jump)
{
    double at = r->at;
    for (int t = 0; t < ms; t += 33) {
        float was = r->speed;
        road_step(r, 33);
        if (jump && fabsf(r->speed - was) > *jump) *jump = fabsf(r->speed - was);
    }
    return r->at - at;
}

static void test_deep_road(void)
{
    /* A tap is a stop, and three of them three, and it takes its time. */
    DeepRoad r = {0};
    float jump = 0;
    road_step_on(&r, -1);
    drive(&r, 1400, &jump);
    CHECK(!road_still(&r) && r.at < -.9);
    drive(&r, 200, &jump);
    CHECK(road_still(&r) && r.at == -1 && !r.speed && road_at(&r) == -A_STOP);
    for (int i = 0; i < 3; i++) { road_step_on(&r, -1); drive(&r, 100, &jump); }
    drive(&r, 3500, &jump);
    CHECK(road_still(&r) && r.at == -4);
    road_step_on(&r, 1);
    drive(&r, 500, &jump);
    road_step_on(&r, -1);
    drive(&r, 3000, &jump);
    CHECK(r.at == -4);
    /* Held, it goes on through the stops, and slower by each. */
    road_run(&r, -1);
    double fast = 0, slowest = 9;
    for (int i = 0; i < 100; i++) {
        drive(&r, 33, &jump);
        if (i > 25) { if (-r.speed > fast) fast = -r.speed; if (-r.speed < slowest) slowest = -r.speed; }
    }
    CHECK(fast > 1.9 && fast < 2.2 && slowest > .6 && slowest < .8 && r.at < -6);
    /* Let go of, at the next one, and not past it. */
    double next = floor(r.at);
    road_let_go(&r);
    drive(&r, 3600, &jump);
    CHECK(road_still(&r) && (r.at == next || r.at == next + 1));
    CHECK(jump < .4);
    /* Round by the end: after the dark, the beginning. */
    r = (DeepRoad){.at = DEEP_DARK};
    road_step_on(&r, 1);
    drive(&r, 700, 0);
    CHECK(road_at(&r) > DEEP_DARK * A_STOP || road_at(&r) < -17 * A_STOP);
    drive(&r, 1000, 0);
    CHECK(r.at == DEEP_BEGINNING);
    road_step_on(&r, -1);
    drive(&r, 1700, 0);
    CHECK(r.at == DEEP_DARK);
    /* Home by the side it is on; and running it stops at the calendar. */
    r = (DeepRoad){.at = -14};
    road_home(&r);
    drive(&r, 2000, 0);
    CHECK(r.at > -14 && r.at < 0);
    drive(&r, 1700, 0);
    CHECK(r.at == 0 && road_still(&r));
    r = (DeepRoad){.at = 10};
    road_home(&r);
    drive(&r, 3600, 0);
    CHECK(r.at == 0 && road_still(&r));
    r = (DeepRoad){.at = -1};
    road_run(&r, 1);
    drive(&r, 3000, 0);
    CHECK(r.at == 0 && road_still(&r));
    r = (DeepRoad){.at = 0};
    road_run(&r, 1);
    drive(&r, 1000, 0);
    CHECK(r.at > .5 && r.way == 1);
}

/* What is told of every stop: all of it, in both languages, beside the disc
 * and not on it, with nothing cut nor over anything else; and the counter,
 * which is only written again if it reads otherwise. */
static void test_deep_says(void)
{
    static u16 fb[SCR_W * SCR_H];
    char was[DEEP_WHEN] = {0};
    Rect took[2];
    DeepSaid d;
    whole("", 0);
    for (lang = 0; lang < LANGUAGES; lang++)
        for (int k = DEEP_BEGINNING; k <= DEEP_DARK; k++) {
            char where[24];
            snprintf(where, sizeof where, "deep stop %d", k);
            fill_rect(fb, (Rect){0, 0, SCR_W, SCR_H}, PAGE_BG);
            deep_set(&d, k);
            CHECK(d.stop == k);
            if (!k) { CHECK(!d.lines); continue; }
            /* All the words there are. */
            const char *all[3] = {deep_name(k), deep_story(k), deep_credit(k)};
            int letters = 0, set = 0;
            for (int i = 0; i < 3; i++) for (const char *p = all[i]; p && *p; p++) letters += *p != ' ';
            for (int i = 0; i < d.lines; i++) for (int j = 0; j < d.line[i].n; j++) set += d.line[i].s[j] != ' ';
            CHECK(letters == set && d.names >= 1 && d.names <= 2 && d.lines < DEEP_LINES);
            for (int i = 0; i < d.lines; i++) deep_line(fb, &d, i, 256);
            was[0] = 0;
            CHECK(deep_counter(fb, k * A_STOP, 256, was, took) && !deep_counter(fb, k * A_STOP, 256, was, took));
            CHECK(deep_counter(fb, k * A_STOP, 128, was, took));
            CHECK(whole(where, 0));
            /* The disc is where it goes to, and there is air round it. */
            int on = 0;
            for (int y = 0; y < SCR_H; y++)
                for (int x = 0; x < SCR_W; x++) {
                    int dx = 2 * (x - AROUND_X + DEEP_ASIDE) + 1, dy = 2 * (y - AROUND_Y) + 1;
                    on += fb[y * SCR_W + x] != PAGE_BG && dx * dx + dy * dy < 4 * (AROUND_R + 3) * (AROUND_R + 3);
                }
            CHECK(!on);
        }
    lang = 0;
    /* It goes to the left, never back, by two pixels at a time; and the words
     * are there once it has got there. */
    int before = 0;
    for (int s = 0; s <= A_STOP; s += 64) {
        int a = deep_aside(s);
        CHECK(a >= before && !(a & 1) && a == deep_aside(-s));
        CHECK(!deep_beside(s) || a == DEEP_ASIDE);
        before = a;
    }
    CHECK(before == DEEP_ASIDE && deep_beside(A_STOP) == ALL_OF && !deep_aside(0));
}

/* ---- what stands beside a face ----------------------------------------------------- */

/* A dial moved aside to there, with a mark at every hour and half past; or a
 * disc, or the sundial's plate: on a clean page. */
enum { A_PLATE = -2, A_DISC };
static Screen beside_scr;
static int beside_what;
static void beside_put(u16 *fb, int side, int sides)
{
    beside_what = sides;
    if (sides == A_DISC) {
        fill_rect(fb, (Rect){0, 0, SCR_W, SCR_H}, SPACE);
        disc_put(fb, (Rect){0, 0, SCR_W, SCR_H}, (AROUND_X + side * ASIDE_DISC) * 256, AROUND_Y * 256, AROUND_R * 256, RED, 256);
        beside_open(side, 0, 0, SPACE);
        return;
    }
    if (sides == A_PLATE) {
        /* With each of the mottoes over it. */
        static u16 still[SCR_W * SCR_H];
        SunSky k = {.lat = 40.4, .hours = 1, .dec = -20, .alt = 25};
        fill_rect(fb, (Rect){0, 0, SCR_W, SCR_H}, PAGE_BG);
        for (int day = 1; day <= MOTTOES; day++) {
            k.doy = day;
            sundial_draw_day(still, &k);
            for (int i = 0; i < SCR_W * SCR_H; i++) if (still[i] != PAGE_BG) fb[i + side * ASIDE_DISC] = still[i];
        }
        beside_open(side, 0, 1, PAGE_BG);
        return;
    }
    screen_look(sides, 12, NUM_ARABIC, 1, 1);
    screen_init(&beside_scr, MODE_CLOCK, theme_worn(0));
    Dial middle = beside_scr.dial;
    beside_scr.dial.cx += side * aside_by(sides);
    beside_scr.nmarks = MAX_MARKS;
    for (int twice = 0; twice < 3; twice++) {
        for (int i = 0; i < MAX_MARKS; i++) beside_scr.marks[i] = (u16)((i + 8 * twice) * 65536 / 24);
        if (!twice) screen_prerender(fb, &beside_scr);
        else for (int i = 0; i < MAX_MARKS; i++) dial_draw_mark(fb, &beside_scr.dial, beside_scr.marks[i], MARK_ALARM, RED);
    }
    beside_scr.dial = middle;
    beside_open(side, &beside_scr.dial, 0, PAGE_BG);
}

/* One of the five, of a certain day and hour: whatever there may be to say. */
static void beside_drawn(u16 *fb, int which, int k)
{
    static const char *const NOTES[] = {0, "", "20:00 Cena", "Llamar al fontanero por lo de la gotera del baño, y que traiga la pieza"};
    static const char *const SOUNDS[] = {"", "Medicinas", "Alarma", "Cuenta atrás"};
    static SaveData d;
    static DayNight sun;
    static City city[CITIES];
    u32 now = (u32)utc_of(2026, 1, 1, 0) + (u32)k * (86400u * 11 / 7) + (u32)k * 60 * 37;
    DateTime t;
    char sky[32], when[32];
    save_defaults(&d);
    d.place = (u16)(k % 3 ? place_named("Madrid") : place_named("Tromsø"));
    civil_from_secs(now, &t);
    daynight_of(&sun, d.place, now);
    if (which == 0) {
        int today = (int)(now / 86400u), next = sky_next(today);
        CHECK(next >= today && next < today + 183);
        fmt_sky_two(sky, when, next, next == today);
        CHECK(*sky && *when);
        BesideDay b = {t, &sun, (u16)(k * 977), k * 7 % 101, NOTES[k % 4], k % 3, sky, when, next == today};
        beside_day(fb, &b);
    } else if (which == 1) {
        int days = k % 4 ? k * 5 - 300 : 0, eclipse = k % 5 == 1 ? 1 + k % 4 : 0;
        if (eclipse == 2) eclipse = 1;
        MoonNote m = {"Madrid", k % 8, k * 7 % 101, k % 90 - 10, k * 17 % 360, t.hour * 60 + t.min, days, t.year, t.month, t.day,
                      t.year != 2026, k % 9 ? k * 97 % 1440 : MOON_NEVER, k % 10 ? k * 31 % 1440 : MOON_NEVER, k % 3 - 1, eclipse, k * 53 % 1440};
        beside_moon(fb, &m, 356400 + k * 137, days ? NO_DAY : (int)(now / 86400u) + k % 30, days ? NO_DAY : (int)(now / 86400u) + (k + 15) % 30);
    } else if (which == 2 || which == 3) {
        BesidePlace b = {place_name(&PLACES[d.place]), PLACES[d.place].lat, PLACES[d.place].lon, k & 1, k % 24 * 60 - 720,
                         k * 97 % 1440, t.hour * 60 + t.min, which == 3, RED, CYAN, t, &sun};
        if (which == 3 && k % 7 == 0) b.solar = -1;
        beside_place(fb, &b);
    } else {
        static const char *const FOUR[] = {"Tokio", "Nueva York", "Londres", "Sídney"};
        for (int i = 0; i < k % 5; i++) d.city[i] = (u16)place_named(FOUR[i]);
        long long utc = place_to_utc(&PLACES[d.place], now);
        int n = world_cities(&d, utc, now, sun_at(utc), city), rings = k / 5 % 4;
        u32 in = (u32)(k * 6007 % (12 * 86400));
        static const char *const WHERE[] = {0, "vie 25 dic 2099", "Ittoqqortoormiit", 0}, *const ABOUT[] = {0, "100 % de luna", "12:38 am", 0},
                                 *const SOLAR[] = {"hora solar 20:58", "solar time 20:58", "solar 10:58 am", "solar 12:58 am"};
        const char *about = beside_what != A_PLATE || k % 8 < 4 ? ABOUT[k % 4] : SOLAR[hours12 ? 2 + k % 2 : lang];
        BesideTime b = {t, WHERE[k % 4] ? WHERE[k % 4] : place_name(&PLACES[d.place]), WHERE[k % 4] != 0, about, &sun, k % 3 ? sun.rise : -1,
                        rings, now + in, in, SOUNDS[rings], city, n};
        beside_time(fb, &b);
    }
}

static void test_beside(void)
{
    static const signed char OF[] = {A_PLATE, A_DISC, 0, 4, 6, 8, 12};
    static u16 face[SCR_W * SCR_H];
    /* The weeks of the year. */
    CHECK(week_of(civil_days(2026, 12, 29)) == 53 && week_of(civil_days(2027, 1, 3)) == 53 && week_of(civil_days(2027, 1, 4)) == 1);
    CHECK(week_of(civil_days(2024, 12, 30)) == 1 && week_of(civil_days(2021, 1, 3)) == 53 && week_of(civil_days(2000, 1, 1)) == 52);
    CHECK(week_of(civil_days(2000, 1, 3)) == 1 && week_of(civil_days(2025, 12, 28)) == 52 && week_of(civil_days(2025, 12, 29)) == 1);
    for (unsigned s = 0; s < sizeof OF; s++)
        for (int side = -1; side <= 1; side += 2) {
            /* By day and by night by turns: but the sky's, always by night. */
            paint_take(OF[s] != A_DISC && s % 2 == 0);
            /* It is all on the screen, marks and all; and the room beside it
             * has nothing of it, and goes as near as that. */
            u16 page = OF[s] == A_DISC ? SPACE : PAGE_BG;
            int off = 0, on = 0, wide = 0;
            beside_put(face, side, OF[s]);
            for (int y = 0; y < SCR_H; y++) {
                Rect r = beside_room(y, y + 1);
                for (int x = 0; x < 6; x++) off += face[y * SCR_W + (side < 0 ? x : SCR_W - 1 - x)] == theme_worn(0)->rim;
                for (int x = r.x0; x < r.x1; x++) on += face[y * SCR_W + x] != page;
                if (side < 0) while (r.x0 > 0 && face[y * SCR_W + r.x0 - 1] == page) { r.x0--; wide++; if (y < 12 || y > 148) break; }
                else while (r.x1 < SCR_W && face[y * SCR_W + r.x1] == page) { r.x1++; wide++; if (y < 12 || y > 148) break; }
            }
            if (off || on || wide > 9 * SCR_H) printf("sides %d at %d: %d off, %d on, %d wide\n", OF[s], side, off, on, wide);
            CHECK(!off && !on && wide <= 9 * SCR_H);
            whole("", 0);
            EVERY_WORD for (int which = 0; which < 5; which++) {
                /* Which of them it can have there. */
                if (which != 4 ? side > 0 || (OF[s] >= 0 ? which != 0 : OF[s] == A_PLATE ? which != 3 : which != 1 && which != 2) : side < 0) continue;
                int ok = 1, kept = 1, same = 1;
                for (int k = 0; k < 420; k += 1 + s) {
                    char where[60];
                    snprintf(where, sizeof where, "beside %d sides, panel %d, %d", OF[s], which, k);
                    memcpy(fb_a, face, sizeof fb_a);
                    beside_open(side, OF[s] < 0 ? 0 : &beside_scr.dial, OF[s] == A_PLATE, page);
                    beside_drawn(fb_a, which, k);
                    /* A long note may be cut; and the longest city beside the
                     * narrowest, or with a letter after its hour, where it is
                     * another day besides. */
                    ok &= whole(where, which == 0 ? "Llamar al fontanero por lo de la gotera del baño, y que traiga la pieza"
                                       : which == 4 && (OF[s] == 6 || hours12) ? place_name(the_place("Nueva York")) : 0);
                    for (int y = 0; y < SCR_H; y++) {
                        Rect r = beside_room(y, y + 1);
                        for (int x = 0; x < SCR_W; x++)
                            if (x < r.x0 || x >= r.x1) kept &= fb_a[y * SCR_W + x] == face[y * SCR_W + x];
                    }
                    /* A minute later, or more: what it says it has drawn is all
                     * that is another, and it is as if it were drawn anew. */
                    int next = which == 4 ? k + 20 : which == 0 ? k + 4 : k + 1;
                    if (which == 0 && (k % 4 < 2)) continue;
                    memcpy(fb_b, fb_a, sizeof fb_b);
                    beside_drawn(fb_a, which, next);
                    Rect r;
                    while (beside_changed(&r)) copy_rect(fb_b, fb_a, r);
                    same &= !memcmp(fb_a, fb_b, sizeof fb_a);
                    memcpy(fb_b, face, sizeof fb_b);
                    beside_open(side, OF[s] < 0 ? 0 : &beside_scr.dial, OF[s] == A_PLATE, page);
                    beside_drawn(fb_b, which, next);
                    for (int i = 0; i < SCR_W * SCR_H && same; i++)
                        if (fb_a[i] != fb_b[i]) { printf("%s: not as anew, at %d, %d\n", where, i % SCR_W, i / SCR_W); break; }
                    same &= !memcmp(fb_a, fb_b, sizeof fb_a);
                    text_cuts = text_overs = 0;
                    text_forget();
                }
                if (!ok || !kept || !same) printf("sides %d, panel %d: whole %d, kept %d, same %d\n", OF[s], which, ok, kept, same);
                CHECK(ok && kept && same);
            }
        }
    lang = SPANISH;
    hours12 = 0;
}

/* ---- all of them ------------------------------------------------------------------- */

#define T_(name) {#name, test_##name}
static const struct { const char *name; void (*run)(void); } TESTS[] = {
    T_(said_settings), T_(said_forms), T_(dawn), T_(said_cards), T_(said_watches), T_(latin), T_(calendars), T_(lunation),
    T_(charts), T_(said_round), T_(mission), T_(ringing), T_(newyear), T_(newyear_dial), T_(snowfall),
    T_(bells), T_(mix), T_(beside), T_(place), T_(placeui), T_(hello), T_(world), T_(earth_cities), T_(ball), T_(swing), T_(around),
    T_(worldmap), T_(sun), T_(nocturnal), T_(day_goes), T_(hemisphere), T_(orrery), T_(moonsky), T_(moonsky_anywhere),
    T_(moon), T_(zone), T_(nextring), T_(twice_kept), T_(digital), T_(digital_steps),
    T_(only_what_changed), T_(orrery_parts), T_(saturn), T_(shapes), T_(words), T_(sand), T_(keyboard),
    T_(daynight), T_(skyevents), T_(eclipses), T_(dials), T_(settings), T_(nap), T_(screens),
    T_(reminders), T_(alarmui), T_(notes), T_(save), T_(alarms), T_(stopwatch), T_(countdown),
    T_(watches_kept), T_(flight), T_(deep), T_(deep_road), T_(deep_says), T_(song), T_(organ), T_(civil), T_(setclock), T_(fields), T_(spring), T_(wind),
};
#undef T_
#define MANY (int)(sizeof TESTS / sizeof TESTS[0])

/* Each by itself, in a process of its own, so that none of them leaves
 * anything to another; as many at a time as the machine has processors. With
 * a word, only those that have it in their name. */
int main(int argc, char **argv)
{
    note_fetch = text_fetch;
    note_store = text_store;
    int *all = mmap(0, 2 * sizeof *all, PROT_READ | PROT_WRITE, MAP_SHARED | MAP_ANONYMOUS, -1, 0);
    long hands = sysconf(_SC_NPROCESSORS_ONLN);
    if (all == MAP_FAILED) return 1;
    int broken = 0, at_work = 0;
    for (int i = 0; i < MANY || at_work; ) {
        if (i < MANY && at_work < hands) {
            int k = i++;
            if (argc > 1 && !strstr(TESTS[k].name, argv[1])) continue;
            at_work++;
            if (fork()) continue;
            TESTS[k].run();
            __sync_fetch_and_add(&all[0], checks);
            __sync_fetch_and_add(&all[1], failures);
            exit(0);
        }
        int how;
        wait(&how);
        at_work--;
        broken += how != 0;
    }
    if (broken) printf("FAIL: %d of them did not get to their end\n", broken);
    printf("%d checks, %d failed\n", all[0], all[1]);
    return all[1] || broken;
}
