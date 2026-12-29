/* sleep.c — the console asleep: the card that asks for it, the dark, and
 * when it goes by itself (app.h).
 *
 * Asleep it is stopped (power.h) and everything here starts again from the
 * cartridge's clock when it wakes: the time, the watches, what rings. With
 * something to ring, or an hour to strike, and a cartridge that can call, it
 * is called a minute before, waits for it in the dark, and stops again when
 * it is over. With one that cannot, or with no clock in it, there is also to
 * be only dark: the processor at rest, and it rings all the same. That is
 * what it does when it goes by itself and there is something to ring.
 *
 * A button brings back the card there was. What rings does so over the
 * dark and goes back to it when it is put off or rings itself out. */
#include "app.h"
#include "frame.h"
#include "power.h"
#include "sound.h"
#include "../src/napui.h"
#include "../src/settings.h"

#define SOON 62                      /* seconds: what is due within them is waited for awake, */
#define EARLY 60                     /* and it is called so long before */
#define A_MINUTE 60000

static int wakes = -1;               /* WAKE_*, once it has been asked */
static Nap nap;
static u32 minute_shown;
static int back_to;                  /* the card a button brings back */
static ms_t touched;                 /* when a button last was, or what counts as one */
static ms_t pressed;                 /* and when it was a button: the time stopped is not in either */
static int unseen;                   /* the cartridge brought it back, and there has been none since */
static int dozing;                   /* it was woken to ring: it goes back after a minute */
static int deep;                     /* stopped, or only dark */
static int still;                    /* frames with nothing down */
static int failed, wait;             /* times it came back at once; frames to the next try */

static int can_wake(void)
{
    if (source != SOURCE_RTC) return WAKE_NO;
    if (wakes < 0) wakes = power_wakes();
    return wakes;
}

/* What there is to know, of now. */
static void look(void)
{
    nap.clock = source == SOURCE_RTC;
    nap.wakes = can_wake() != WAKE_NO;
    int kind;
    nap.at = ring_next(&nap.what, &kind);
}

static void sleep_now(int deeply, int then)
{
    deep = deeply;
    back_to = then;
    still = failed = wait = dozing = 0;
    go(MODE_ASLEEP, DISSOLVE);
}

/* ---- the card ------------------------------------------------------------------- */

static void sleep_put(void)
{
    minute_shown = now_secs / 60;
    nap_draw(back, &nap, now_secs);
}

static void sleep_draw(void)
{
    look();
    nap_open(&nap);
    sleep_put();
}

static void sleep_update(void)
{
    if (now_secs / 60 == minute_shown) { in.rest = AT_REST; return; }
    look();
    sleep_put();
    mark_all();
}

static void sleep_keys(void)
{
    switch (nap_step(&nap, in.hit)) {
    case NAP_GO: sleep_now(nap.deep, face_mode()); break;
    case NAP_BACK: go(MODE_SETTINGS, DISSOLVE); break;
    case NAP_MOVED: sleep_put(); mark_all(); break;
    }
}

const Card SLEEP_CARD = {sleep_draw, sleep_update, sleep_keys, 0, ON_PAPER};

/* ---- the dark ---------------------------------------------------------------------- */

static void asleep_draw(void)
{
    fill_rect(back, (Rect){0, 0, SCR_W, SCR_H}, 0);
    still = 0;
    save_now();                      /* it may well be switched off now */
}

/* The minute of the day of the cartridge's clock to be called at: the one
 * before, if that is yet to come. It calls at that minute every day: when
 * that is not today, on the way there too, and if it is this very minute, at
 * the one before, or it would now. */
static int calling_minute(u32 at)
{
    u32 there = (at - EARLY - (u32)rtc_offset) / 60, now = (now_secs - (u32)rtc_offset) / 60;
    if (there <= now) there = (at - (u32)rtc_offset) / 60;
    return (int)((there % 1440 == now % 1440 ? there + 1439 : there) % 1440);
}

/* The card that is brought back: the one there was, or what was missed. */
static int card_back(void)
{
    int watch = watches_missed();
    return watch ? watch : back_to;
}

static void wake(void)
{
    dozing = 0;
    touched = in.now;
    notes_look();
    go(card_back(), DISSOLVE);
    keys_swallow();
    in.held = in.hit = in.released = 0;
}

/* When it has to be awake next, if the cartridge can see to it: for what
 * rings, or to strike the hour. */
static u32 next_due(void)
{
    const char *what;
    if (can_wake() == WAKE_NO) return NEVER;
    u32 at = ring_wake(&what), bells = chimes_next();
    if (bells < at) at = bells;
    if (at == NEVER || (int)(at - now_secs) <= 0) return at;
    /* The clock has to be moved to summer time on the way, or what rings
     * after would ring an hour off. */
    long long utc = utc_now(), change = place_next_change(&PLACES[sd.place], utc, utc + 370 * 86400LL) - utc;
    return change < (long long)(at - now_secs) ? now_secs + (u32)change : at;
}

static void asleep_update(void)
{
    /* Black already, there is nothing to be read for it. */
    if (!veil_busy() && !stage_waiting()) stage_dark(1);
    if (!deep || failed >= 8) { in.rest = AT_REST; return; }
    still = in.held ? 0 : still + in.frames;
    if (wait > 0) { wait -= in.frames; return; }
    if (still < 12 || veil_busy() || sound_busy() || !clock_settled()) return;
    u32 at = next_due(), before;
    if (at != NEVER && (int)(at - now_secs) < SOON) { in.rest = AT_REST; return; }
    watches_save();
    sound_off();                         /* until it is up for good: it may click */
    unsigned keys;
    do {
        before = now_secs;
        keys = at == NEVER ? power_stop() : power_stop_until(wakes, calling_minute(at));
        clock_woke();
        look_at_clock();
        if (!keys && now_secs > before + 2) unseen = 1;
        /* Called on the way there, it goes straight back. */
    } while (!keys && at != NEVER && now_secs > before + 2 && now_secs + SOON <= at);
    sound_on();
    watches_init();
    frames_forget();
    if (keys) { wake(); return; }
    /* It came back by itself at once: it does not know how to stop. It is
     * tried a few times, and then it is just dark. */
    if (now_secs > before + 2) failed = 0;
    else { failed++; wait = 120; }
}

static void asleep_keys(void)
{
    if (in.hit) wake();
}

const Card ASLEEP_CARD = {asleep_draw, asleep_update, asleep_keys, 0, ON_BLACK};

void sleep_rung(void)
{
    notes_look();
    go(card_back(), DISSOLVE);
    dozing = 1;
}

void sleep_heard(int by_hand)
{
    if (by_hand) dozing = 1;
    else go(MODE_ASLEEP, DISSOLVE);
}

/* ---- by itself ------------------------------------------------------------------------ */

/* Somebody may be looking at a watch that runs. */
static int watched(void)
{
    return (scr.mode == MODE_STOPWATCH || scr.mode == MODE_COUNTDOWN || scr.mode == MODE_HOURGLASS) && watch_running();
}

int left_alone(void) { return unseen || (pressed && in.now - pressed > A_MINUTE && !watched()); }

void sleep_tick(void)
{
    if (in.held || !pressed) { pressed = in.now; unseen = 0; }
    if (scr.mode == MODE_ASLEEP || scr.mode == MODE_DAWN || ringing() || watches_sounding()) { touched = in.now; return; }
    /* Nobody touches it while they eat their grapes. */
    if (IS_FACE(scr.mode) && party_near()) { touched = in.now; return; }
    if (in.hit) dozing = 0;
    if (in.held || in.hit) touched = in.now;
    int after = dozing ? A_MINUTE : settings_nap(&sd) * A_MINUTE;
    if (!after || in.now - touched < after) return;
    if (watched()) return;
    /* By itself it is not to lose anything: asleep, unless something is to
     * ring that would not. */
    look();
    sleep_now(nap_safe(&nap), scr.mode == MODE_SLEEP ? face_mode() : scr.mode);
}
