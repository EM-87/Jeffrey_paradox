/* chimes.c — what the clock sounds like by itself (app.h): the hours it
 * strikes, its tick, the digits' beep and the clack of their cards, the
 * hands being wound and the pushers; and the bells of the last night of a
 * year. What rings is ringing.c's and watches.c's.
 *
 * What goes with a second is asked for a little before it begins, so that
 * it falls on it whatever is being drawn, and is heard when the hand is
 * seen to move: some two frames later. */
#include "app.h"
#include "frame.h"
#include "hw.h"
#include "sound.h"
#include "../src/newyear.h"
#include "../src/settings.h"

#define MS (CYCLES_PER_SECOND / 1000)
#define SEEN (36 * MS)
#define BEFORE (200 * MS)

/* By night, softer (ten decibels, as on the phone) or not at all. */
#define SOFT (LOUD * 5 / 16)
static int by_night(void) { return sd.hush == 0 ? LOUD : sd.hush == 1 ? SOFT : 0; }
static int own(void) { return settings_night(&sd, now_secs) ? by_night() : LOUD; }

/* Something rings, or the time is being set, or nobody is there. */
static int quiet_card(void)
{
    return ringing() || scr.mode == MODE_DAWN || scr.mode == MODE_ASLEEP || scr.mode == MODE_SET || watches_sounding();
}

static void strike(int chimes, int hour, int minute, int vol, u32 at)
{
    Ring r[RINGS];
    sound_ring(r, bells_peal(sd.bell, chimes, hour, minute, r), vol, at);
}

static void beep(int vol, u32 at)
{
    sound_at(SND_BEEP, vol, at, 1, 0);
    if (sd.beep == 2) sound_at(SND_BEEP, vol * 3 / 4, at + 180 * MS, 1, 0);
}

static void card_falls(int small, int vol, u32 at)
{
    static u8 which;                 /* no two running alike */
    which = (u8)(which * 5 + 7);
    sound_at(small ? SND_CARD_SMALL_0 + (which >> 3) % CARD_SMALL_CUTS : SND_CARD_0 + (which >> 3) % CARD_CUTS, vol, at, 1, 0);
}

/* The Puerta del Sol's, each asked for before a card could take long to
 * draw, and as loud as they are whatever the hours are to be. Whoever comes
 * in the middle hears the rest. */
#define SOON 450
static void year_bells(void)
{
    static int next, was = NIGHT_FAR;
    int t = party_since(in.frac), second = party_since(0);
    if (t == NIGHT_FAR || t < was) next = 0;
    was = t;
    if (t == NIGHT_FAR || quiet_card()) return;
    for (; next < BELLS_RUNG; next++) {
        Stroke b = newyear_bell(next);
        if (b.at - t > SOON) return;
        u32 at = clock_edge() + (u32)((b.at - second) * MS) + SEEN;
        if (b.what != SND_BALL) {
            if (b.at > t - 60) sound_at(b.what, LOUD, at, 1, 0);
            continue;
        }
        /* It lasts nine seconds: at the turn it will be at by then. */
        int gone = t + 60 - b.at, turn = gone <= 0 ? 0 : gone * (MIX_RATE / 64) / (BALL_TURN_BLOCKS * 1000) + 1;
        if (turn < ROLL_TURNS) sound_roll(at, turn);
    }
}

void chimes_tick(void)
{
    static u32 said;
    if (!clock_exact()) return;
    year_bells();
    u32 at = clock_edge(), since = cycles() - at, s = now_secs;
    if (since > CYCLES_PER_SECOND - BEFORE) { s++; at += CYCLES_PER_SECOND; }
    else if (since > CYCLES_PER_SECOND / 2) return;      /* it has gone by */
    if (s == said) return;
    int follows = s == said + 1;     /* or the time has been set, or it was asleep */
    said = s;
    if (quiet_card()) return;
    int vol = own(), asked = settings_asked();
    at += SEEN;
    /* That midnight has its own, and a rehearsal is of no hour. */
    int year, midnight = !sd.no_party && newyear_since(s, 0, &year) == 0;
    if (s % 60 == 0 && follows && !midnight && !party_rehearsing()) strike(sd.chimes, (int)(s % 86400 / 3600), (int)(s / 60 % 60), vol, at);
    if (sd.tick && (asked == ST_TICK || (scr.mode == MODE_CLOCK && !wind_busy(&wind)))) sound_at(SND_TICK, vol, at, 1, 0);
    if (sd.beep && (asked == ST_BEEP || scr.mode == MODE_DIGITAL)) beep(vol, at);
    if (sd.flips && asked == ST_FLIPS) card_falls(1, vol, at);
}

/* A card's leaf is let go now, and lands when it has turned over. */
void cards_turned(unsigned cells)
{
    if (!sd.flips) return;
    for (int i = 0; cells; i++, cells >>= 1)
        if (cells & 1) card_falls(i >= 4, own(), cycles() + (CARD_LANDS_MS + 24) * MS);
}

/* The hands were at one time and are at another, seconds Q8, wound by this
 * one or going back by themselves: the second hand ticks at each second it
 * goes by, the others strike each hour, and the hour hand midnight. Not
 * closer together than can be told apart. */
void hands_wound(long long before, long long after, int hand)
{
    static ms_t ticked, struck, rung;
    if (hand == WIND_SECOND) {
        if (before >> 8 == after >> 8 || in.now - ticked <= 45) return;
        ticked = in.now;
        sound_now(SND_TICK, own());
        return;
    }
    if (before / (3600 * 256) == after / (3600 * 256)) return;
    if (in.now - struck > 150) {
        struck = in.now;
        sound_now(SND_WOUND, own());
    }
    if (hand == WIND_HOUR && before / (86400 * 256) != after / (86400 * 256) && in.now - rung > 450) {
        rung = in.now;
        sound_at(SND_WOUND_DAY, own(), cycles() + SOUND_LAG, 3, 180);
    }
}

/* One to start, two to stop, three to wipe: what the phone's pushers do to
 * the hand. */
void click(int times) { sound_at(SND_TICK, own(), cycles() + SOUND_LAG, times, times == 2 ? 100 : 83); }

/* The crown has put something right: the bird comes out. */
void cuckoo(void) { sound_now(SND_CUCKOO, own()); }
void cheated(void) { sound_at(SND_CHEAT, own(), cycles() + SOUND_LAG, 2, 280); }

/* What a row of the settings is about, for whoever is choosing it. */
void chimes_example(int row)
{
    u32 at = cycles() + SOUND_LAG;
    sound_hush();
    switch (row) {
    case ST_CHIMES: case ST_BELL:
        /* Two o'clock; or what is struck at the half hour. */
        if (row == ST_BELL || sd.chimes == CHIME_HOURS) strike(CHIME_HOURS, 2, 0, LOUD, at);
        else strike(sd.chimes, 1, 30, LOUD, at);
        break;
    case ST_HUSH: strike(CHIME_HOURS, 2, 0, by_night(), at); break;
    case ST_FLIPS: if (sd.flips) card_falls(0, LOUD, at); break;
    }
}

void alarm_example(int sound)
{
    Ring r[RINGS];
    int again, n = bells_alarm(sound, r, &again);
    sound_hush();
    sound_ring(r, n, LOUD, cycles() + SOUND_LAG);
}
