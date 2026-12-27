/* clock.c — see clock.h.
 *
 * With a clock in the cartridge, the instant its second changes is seen by
 * asking it every frame about when it should; the fraction of a second is
 * the processor's cycles since then. The rest of the second it is left
 * alone. Without one, the console counts its own cycles from a time set by
 * hand. */
#include "clock.h"
#include "frame.h"
#include "hw.h"
#include "rtc.h"
#include "../src/civil.h"
#include "../src/screens.h"

int source;
u32 now_secs;
int rtc_offset;
u32 rtc_cost;

static u32 edge;                 /* cycles() when that second began */
static int edge_seen;            /* and whether that was seen */
static u32 asked;                /* cycles() when it was last asked */
static u32 soft_last;            /* the count's last look at cycles() */
static u32 soft_rem;             /* cycles into its second */
static int shifted;              /* the cartridge's is to be written at its next second */

u32 clock_build_time(void)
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

void clock_init(void)
{
    int r = rtc_init();
    source = r == RTC_OK ? SOURCE_RTC : r == RTC_LOST ? SOURCE_RTC_LOST : SOURCE_SOFT;
    if (source == SOURCE_SOFT) now_secs = clock_build_time();
    soft_last = asked = cycles();
}

/* Into the cartridge's; and whether it took: within a second or two of what
 * was written. */
static void write_through(u32 secs)
{
    DateTime t, there;
    civil_from_secs(secs, &t);
    rtc_write(&t);
    shifted = 0;
    rtc_offset = 0;
    if (rtc_read(&there)) {
        int diff = (int)(secs - civil_to_secs(&there));
        if (diff > 2 || diff < -2) rtc_offset = diff;
    }
}

static void ask(u32 c)
{
    DateTime t;
    if (!rtc_read(&t)) return;
    rtc_cost = cycles() - c;
    u32 s = civil_to_secs(&t) + (u32)rtc_offset, gone = c - edge;
    /* Whether it was the second before that the frame before. */
    int fresh = now_secs && c - asked < 2 * CYCLES_PER_FRAME;
    asked = c;
    if (s == now_secs) return;
    /* Where the second should have begun, by the last one. */
    u32 due = edge + (s - now_secs) * CYCLES_PER_SECOND;
    if (fresh) {
        /* It changed since the frame before. As expected, give or take that
         * frame: then when expected, so that a hand that glides does not
         * stumble; or just now, if the two clocks have drifted apart. */
        edge = edge_seen && c - due < CYCLES_PER_FRAME + CYCLES_PER_FRAME / 8 ? due : c;
        edge_seen = 1;
        if (shifted) write_through(s);
    } else if (edge_seen && gone >= CYCLES_PER_SECOND) {
        edge = due;                      /* not looked at for a while */
    } else {
        edge = c;                        /* before its time: look for the next */
        edge_seen = 0;
    }
    now_secs = s;
}

int clock_tick(void)
{
    u32 c = cycles();
    if (source == SOURCE_SOFT) {
        soft_rem += c - soft_last;
        soft_last = c;
        while (soft_rem >= CYCLES_PER_SECOND) { soft_rem -= CYCLES_PER_SECOND; now_secs++; }
        return (int)(soft_rem >> 8);
    }
    /* Three frames before it is due, and until it comes. */
    if (!edge_seen || c - edge >= CYCLES_PER_SECOND - 3 * CYCLES_PER_FRAME) ask(c);
    if (!edge_seen) return 0;
    int f = (int)(c - edge) >> 8;
    return f < 0 ? 0 : f > 65535 ? 65535 : f;
}

int clock_exact(void) { return source == SOURCE_SOFT || edge_seen; }
u32 clock_edge(void) { return source == SOURCE_SOFT ? soft_last - soft_rem : edge; }
int clock_settled(void) { return source == SOURCE_RTC && edge_seen && !shifted; }

void clock_woke(void)
{
    edge_seen = 0;
    asked = cycles() - 3 * CYCLES_PER_FRAME;
    ask(cycles());
}

void clock_set(u32 secs)
{
    if (source == SOURCE_SOFT) {
        now_secs = secs;
        soft_rem = 0;
        soft_last = cycles();
        return;
    }
    write_through(secs);
    source = SOURCE_RTC;
    now_secs = secs;
    edge = asked = cycles();
    edge_seen = 1;
}

void clock_shift(int by)
{
    now_secs += (u32)by;
    if (source == SOURCE_SOFT) return;
    rtc_offset += by;
    shifted = 1;
}

/* The cycles are 2^24 a second, so a millisecond is a thousandth of that:
 * kept as a remainder in cycles times a thousand, shifted rather than
 * divided. Called every frame, well inside the 256 s the counter takes to
 * come round. */
ms_t clock_ms(void)
{
    static ms_t ms;
    static u32 last;
    static unsigned long long rem;
    u32 c = cycles();
    rem += (unsigned long long)(c - last) * 1000;
    last = c;
    ms += (ms_t)(rem >> 24);
    rem &= 0xFFFFFF;
    return ms;
}
