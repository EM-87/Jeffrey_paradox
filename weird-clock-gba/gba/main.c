/* main.c — Weird Clock for GBA: the frame, how a card gives way to another,
 * and the hands of whichever has them (app.h).
 *
 * A frame starts at the vertical blank: what the last one composed goes to
 * the screen (stage.h), the buttons and the time are read, whatever is due
 * rings, the card takes its buttons and brings its picture up to date, and
 * the processor sleeps until the next. What moves is redrawn where it moves
 * and nowhere else. */
#include "app.h"
#include "frame.h"
#include "hw.h"
#include "sound.h"
#include "sprites.h"
#include "sram.h"
#include "../src/hemisphere.h"
#include "../src/settings.h"
#include "../src/text.h"

static const Rect ALL = {0, 0, SCR_W, SCR_H};

Pass in;
SaveData sd EWRAM_BSS;
Screen scr;
Wind wind;

/* ---- what is kept --------------------------------------------------------------- */

static u8 save_buf[SAVE_BYTES] EWRAM_BSS;
static Kept kept;
static int save_due;
static int first;                /* there was nothing: and until all is said, there is not to be */

void save_now(void) { save_due = 1; }
int first_start(void) { return first; }
void first_over(void) { first = 0; save_now(); }

/* At the end of the pass that asked for it: writing takes half a frame, and
 * what was pressed for is seen first. */
static void save_if_due(void)
{
    if (!save_due || first) return;
    save_due = 0;
    sd.rtc_offset = rtc_offset;
    watches_save();
    save_store(&kept, &sd, save_buf, sram_write);
}

/* What the notes say is apart from the rest, and is written at once: before
 * the note that says it. */
static void text_read(int text, char out[NOTE_BYTES])
{
    sram_read(NOTE_AT(text), (u8 *)out, NOTE_BYTES);
    out[NOTE_BYTES - 1] = 0;
}

static void text_write(int text, const char *s)
{
    char all[NOTE_BYTES] = {0};
    str_take(all, s);
    sram_write(NOTE_AT(text), (const u8 *)all, NOTE_BYTES);
}

static void load_save(void)
{
    note_fetch = text_read;
    note_store = text_write;
    first = !save_load(&kept, &sd, save_buf, sram_read);
    rtc_offset = sd.rtc_offset;
}

/* ---- the picture as a whole --------------------------------------------------------
 * Where the hardware has it: moved while a dial glides or a face stands
 * aside, turned while the glass is turned over. Changed at the vertical blank,
 * with the picture. */

typedef struct { int dx, dy; u16 turn; int turned; } Pose;
static Pose pose, posed;

static void pose_put(void)
{
    Pose p = pose;
    p.dx += aside_at();
    if (p.dx == posed.dx && p.dy == posed.dy && p.turn == posed.turn && p.turned == posed.turned) return;
    posed = p;
    if (p.turned) picture_turned(p.turn, SCR_W, SCR_H - 1);
    else picture_moved(p.dx, p.dy);
}

static void show(void)
{
    pose_put();
    sprites_present();
    present();
}

/* ---- the hands ------------------------------------------------------------------------ */

static const Card *card;

/* Switched on, a clock is at rest, its hands at twelve or its figures at
 * nought, and once it has been seen so it sets itself. */
static int at_rest = 1;
int starting(void) { return at_rest; }
static int from_another;
int arriving(void) { return from_another; }
static void start_tick(void)
{
    static ms_t seen;
    if (!at_rest || veil_busy()) return;
    if (!seen) seen = in.now;
    if (in.now - seen >= STARTING_MS) at_rest = 0;
}

static void hands_put(const u16 at[HANDS])
{
    /* Each hand that moved leaves the pixels where it was and where it is
     * now (render.h, Mask): the face is restored there from the cache, all
     * the hands are drawn again there and nowhere else, and only those rows
     * go to the screen. Wound, all of them move every frame and sweep most
     * of the dial between two: their rectangles would be the whole of it,
     * three times. */
    static Mask hands;
    Dial *d = &scr.dial;
    int moved = 0;
    for (int h = 0; h < HANDS; h++) moved |= dial_has_hand(d, h) && at[h] != d->ang[h];
    if (!moved) return;
    mask_clear(&hands);
    for (int h = 0; h < HANDS; h++) {
        if (!dial_has_hand(d, h) || at[h] == d->ang[h]) continue;
        /* A small move (the tick of the second hand) is cheaper as its
         * rectangle than worked out row by row: a hand's rows cost some
         * 8,000 cycles to find, and a pixel restored and copied 10. */
        Rect b = hand_box(d, h, at[h]), u = rect_union(d->box[h], b);
        if ((u.x1 - u.x0) * (u.y1 - u.y0) <= 1600) mask_add_rect(&hands, u);
        else {
            hand_mask(d, h, d->ang[h], &hands);
            hand_mask(d, h, at[h], &hands);
        }
        d->box[h] = b;
        d->ang[h] = at[h];
    }
    if (hands.y0 >= hands.y1) return;
    for (int y = hands.y0; y < hands.y1; y++) {
        int lo = hands.lo[y], hi = hands.hi[y];
        if (lo > hi) continue;
        dma_copy16(THERE(back) + y * SCR_W + lo, cache + y * SCR_W + lo, hi - lo + 1);
        if (lo < to_screen.lo[y]) to_screen.lo[y] = (short)lo;
        if (hi > to_screen.hi[y]) to_screen.hi[y] = (short)hi;
    }
    if (hands.y0 < to_screen.y0) to_screen.y0 = hands.y0;
    if (hands.y1 > to_screen.y1) to_screen.y1 = hands.y1;
    dial_draw_hands_masked(THERE(back), &hands, d, d->ang);
}

void hands_draw(const u16 at[HANDS])
{
    Dial *d = &scr.dial;
    for (int h = 0; h < HANDS; h++) {
        d->ang[h] = at[h];
        d->box[h] = hand_box(d, h, at[h]);
    }
    dial_draw_hands(THERE(back), ALL, d, d->ang);
}

void hands_over(Rect r)
{
    stage_copy(THERE(back), cache, r);
    dial_draw_hands(THERE(back), r, &scr.dial, scr.dial.ang);
    mark(r);
}

/* From one dial to the next: each hand by its shortest way, starting and
 * stopping gently, and the dial with them if it has to move. */
static struct { int on, dx, dy, ms, by; u16 from[HANDS]; ms_t t0; } travel;

int travelling(void) { return travel.on; }
int gliding(void) { return travel.on && (travel.dx || travel.dy); }

static void travel_end(void)
{
    int moved = gliding();
    travel.on = 0;
    if (!moved) return;
    scr.dial.cx += travel.dx - travel.by;
    scr.dial.cy += travel.dy;
    stage_by = travel.by;
    pose = (Pose){0};
    card->settle();
    mark_all();
}

static void travel_begin(const u16 from[HANDS], int dx, int dy)
{
    travel.on = 1;
    travel.dx = dx;
    travel.dy = dy;
    travel.ms = at_rest ? SETTING_MS : HAND_OVER_MS;
    travel.t0 = in.now;
    for (int h = 0; h < HANDS; h++) travel.from[h] = from[h];
    if (gliding()) {
        /* The new dial, bare, where the last one was; which is all there is
         * until it gets to its own place, that may be to one side. */
        travel.by = stage_by;
        stage_by = 0;
        scr.dial.cx += travel.by - dx;
        scr.dial.cy -= dy;
        stage_shift(cache, plain, travel.by - dx, -dy, PAGE_BG);
        stage_copy(back, cache, ALL);
        hands_draw(from);
    } else hands_put(from);
    mark_all();
}

void hands_move(const u16 at[HANDS])
{
    if (!travel.on) { hands_put(at); return; }
    if (at_rest) travel.t0 = in.now;
    ms_t t = in.now - travel.t0;
    if (t >= travel.ms) {
        hands_put(at);
        travel_end();
        return;
    }
    int f = (16384 - icos((u16)((int)t * 32768 / travel.ms))) / 2;        /* Q14 */
    u16 on[HANDS];
    for (int h = 0; h < HANDS; h++)
        on[h] = (u16)(travel.from[h] + ((short)(at[h] - travel.from[h]) * f >> 14));
    hands_put(on);
    pose.dx = (travel.dx * f + 8192) >> 14;
    pose.dy = (travel.dy * f + 8192) >> 14;
}

/* A form's: they glide to what is chosen, a third of the way each frame. */
void form_dial_draw(int minute)
{
    u16 at[HANDS] = {0};
    screen_prerender(cache, &scr);
    stage_copy(back, cache, ALL);
    dial_angles(&scr.dial, minute * 60, 0, 0, at);
    hands_draw(at);
}

void form_dial_move(int minute)
{
    u16 at[HANDS] = {0};
    dial_angles(&scr.dial, minute * 60, 0, 0, at);
    for (int h = 0; h < HANDS; h++) {
        int left = (short)(at[h] - scr.dial.ang[h]);
        for (int i = 0; i < in.frames; i++) left -= left / 3;
        if (left > 90 || left < -90) at[h] = (u16)(at[h] - left);
    }
    hands_put(at);
}

/* ---- from card to card ------------------------------------------------------------------ */

static const Card *const CARDS[] = {
    [MODE_CLOCK] = &CLOCK_CARD, [MODE_DIGITAL] = &DIGITAL_CARD, [MODE_SUNDIAL] = &SUNDIAL_CARD,
    [MODE_HEMI] = &HEMI_CARD, [MODE_MOON] = &MOON_CARD, [MODE_ORRERY] = &ORRERY_CARD, [MODE_SETTINGS] = &SETTINGS_CARD,
    [MODE_SET] = &SET_CARD, [MODE_STOPWATCH] = &STOPWATCH_CARD, [MODE_COUNTDOWN] = &COUNTDOWN_CARD,
    [MODE_HOURGLASS] = &HOURGLASS_CARD, [MODE_ALARMS] = &ALARMS_CARD, [MODE_ALARM_EDIT] = &ALARM_EDIT_CARD,
    [MODE_CALENDAR] = &CALENDAR_CARD, [MODE_DAY] = &DAY_CARD, [MODE_REM_EDIT] = &REM_EDIT_CARD,
    [MODE_RING] = &RING_CARD, [MODE_PLACES] = &PLACES_CARD, [MODE_SLEEP] = &SLEEP_CARD,
    [MODE_ASLEEP] = &ASLEEP_CARD, [MODE_DAWN] = &DAWN_CARD, [MODE_MISSION] = &MISSION_CARD, [MODE_HELLO] = &HELLO_CARD,
    [MODE_NOTE] = &NOTE_CARD,
};

static int on(const Card *c) { return c == &CALENDAR_CARD ? calendar_on() : c->on; }
static u16 page_of(const Card *c)
{
    return on(c) == ON_BLACK ? 0 : on(c) == ON_SKY ? EARTH_BG : on(c) == ON_DIGITS ? paint->digits : paint->page;
}
u16 card_page(void) { return page_of(card); }
void card_says(int how) { if (card->says) card->says(how); }

static int daylit(const Card *c) { return (on(c) == ON_PAPER || on(c) == ON_DIGITS) && look_daylit(); }

void look_at_clock(void)
{
    static u32 last = 0xFFFFFFFF;
    in.now = clock_ms();
    in.frac = clock_tick();
    in.second = now_secs != last;
    last = now_secs;
}

/* The calendar, the face and the alarms are in a row, as on Android, and left
 * and right go along it, with a stop on the way for those that make one
 * (aside.c); and under the face is its watch, which SELECT goes down to and up
 * from. A card comes in from where it is. */
static int home(int mode) { return IS_FACE(mode) || mode == MODE_CALENDAR || mode == MODE_ALARMS || IS_CHRONO(mode); }
static int has_dial(int mode) { return HAS_DIAL(mode) && !(IS_CHRONO(mode) && watch_charted()); }

void go(int mode, int how)
{
    if (gliding() && how != HAND_OVER) {
        /* Not there yet: it is, before anything else. */
        travel_end();
        frame_wait();
        show();
    }
    if (aside_moving()) {
        aside_end();
        frame_wait();
        show();
    }
    /* Where the hands are, for the next to take them from. */
    u16 from[HANDS];
    int x = scr.dial.cx + stage_by + pose.dx, y = scr.dial.cy + pose.dy, another = !card || mode != scr.mode;
    for (int h = 0; h < HANDS; h++) from[h] = card ? scr.dial.ang[h] : 0;
    if (!card) { x = 120; y = 80; }
    travel.on = 0;
    if (scr.mode == MODE_ASLEEP) stage_dark(0);
    card = CARDS[mode];
    paint_take(daylit(card));
    if (another) {
        if (scr.mode == MODE_ORRERY) planets_leave();
        hints_none();
        look_home();
        bubbles_leave();
        party_leave();
    }
    if (how == DISSOLVE) {
        stage_page(card_page());
        veil_drop();
    }
    screen_init(&scr, mode, theme_now());
    watches_card(mode);
    wind_reset(&wind);
    pose = (Pose){0};
    from_another = another;
    aside_open();
    int far = how == HAND_OVER && (scr.dial.cx + stage_by != x || scr.dial.cy != y);
    if (far) aside_later();
    card->draw();
    if (aside_side() && !far) card_says(SAYS_ALL);
    look_at_clock();
    if (at_rest && (mode == MODE_HELLO || (home(mode) && has_dial(mode)))) travel_begin(from, 0, 0);
    switch (how) {
    case HAND_OVER:
        travel_begin(from, scr.dial.cx + stage_by - x, scr.dial.cy - y);
        break;
    case CUT:
        mark_all();
        break;
    case DISSOLVE:
        veil_wait();
        mark_all();
        frame_wait();
        show();
        veil_lift();
        break;
    default:
        push(ALL, how);
    }
    stage_page(card_page());
    frames_forget();
    if (another) help_arrived();
}

void go_card(int mode, int how)
{
    if (mode == MODE_CALENDAR) calendar_today();
    /* The clock and the stopwatch are one dial. */
    if (has_dial(mode) && has_dial(scr.mode)) how = HAND_OVER;
    go(mode, how);
}

static void up_or_down(void)
{
    if (IS_FACE(scr.mode)) go_card(watch_mode(), FROM_BELOW);
    else if (IS_CHRONO(scr.mode)) go_card(face_mode(), FROM_ABOVE);
    else return;
    in.hit = in.released = 0;
}

/* ---- summer time ---------------------------------------------------------------------------
 * Once a minute: the clock is moved by an hour the minute its place changes,
 * as a phone's would be (place.h). Not while it is being set, nor before it
 * knows what time it is. */
long long utc_now(void)
{
    return (long long)now_secs - (sd.rtc_zone == ZONE_UNKNOWN ? 0 : sd.rtc_zone) * 60;
}

void time_shift(int by)
{
    clock_shift(by);
    snooze_shift(by);
    save_now();
    look_at_clock();
}

static void zone_tick(void)
{
    static u32 minute = 0xFFFFFFFF;
    if (!in.second || now_secs / 60 == minute || scr.mode == MODE_SET || sd.rtc_zone == ZONE_UNKNOWN) return;
    minute = now_secs / 60;
    int want, by = place_zone_fix(&PLACES[sd.place], now_secs, sd.rtc_zone, &want);
    if (!by) return;
    sd.rtc_zone = (short)want;
    time_shift(by * 60);
    rings_jumped(by * 60);
    minute = now_secs / 60;
    if (home(scr.mode)) go(scr.mode, CUT);
}

/* The sun comes up, or goes down: whatever card of those there is, in its
 * other colours. Of the rest, each has those it was opened in. */
static void daylight_tick(void)
{
    static u32 minute;
    if (!in.second || now_secs / 60 == minute) return;
    minute = now_secs / 60;
    if (daylit(card) != DAYLIT && !wind_busy(&wind) && !travel.on && home(scr.mode)) go(scr.mode, DISSOLVE);
}

/* By night, darker; but not for what rings, which is to be seen, nor for
 * the last of the year; and as it will be, while that is being chosen. */
static void night_tick(void)
{
    static int night;
    int asked = settings_asked() == ST_DIM;
    if (in.second || scr.mode == MODE_SETTINGS) night = settings_night(&sd, now_secs);
    dim_to(!ringing() && scr.mode != MODE_DAWN && !watches_sounding() && !party_near() && (asked || night) ? settings_dim(&sd) : 0);
}

/* ---- at rest -----------------------------------------------------------------------------
 * After a pass in which nothing has moved, and nothing is about to, the
 * processor stops until a button does or the second is about to change: to
 * look sixty times a second whether anything has happened, and find that it
 * has not, was most of what it did. */
static int resting(void)
{
    if (in.rest <= 0 || in.held || in.released || at_rest || travel.on || save_due || stage_waiting() || veil_busy() ||
        dim_moving() || !aside_still() || !party_still() || watches_ending() || !clock_exact()) return 0;
    int still = sprites_still();
    return still < in.rest ? still : in.rest;
}

static void rest(void)
{
    int most = resting();
    if (most <= 0) return;
    /* The cartridge is asked for its second some frames before it is due
     * (clock.c); and what is to be heard on it, before that. */
    if (sd.saver) sound_idle();
    u32 edge = clock_edge(), lead = chimes_lead(), from = frame_count();
    u32 until = CYCLES_PER_SECOND - (lead > 5 * CYCLES_PER_FRAME ? lead : 5 * CYCLES_PER_FRAME);
    int any = 0;
    while (!keys_new() && cycles() - edge < until && (int)(frame_count() - from) < most) {
        any = 1;
        frame_wait();
    }
    if (any) frames_rested();
}

/* ---- the measurements ------------------------------------------------------------------------
 * A and B held, SELECT: how much of the time the processor is awake, the
 * longest pass of the last second and what a reading of the cartridge's
 * clock takes, straight onto the screen, once a second. */
static int measuring;
static u32 busy, longest;

static void measure(void)
{
    static u32 frame;
    if (!measuring || frame_count() - frame < 60) return;
    u32 frames = frame_count() - frame;
    frame = frame_count();
    char buf[48], *p = w_str(buf, "CPU ");
    p = w_num(p, (int)(busy / (frames * (CYCLES_PER_FRAME / 100))));
    p = w_str(p, " %   ");
    p = w_num(p, (int)(longest / 1678));
    p = w_str(p, " dms   RTC ");
    p = w_num(p, (int)(rtc_cost / 17));
    *p = 0;
    busy = longest = 0;
    fill_rect(VRAM, (Rect){0, 0, 132, 11}, 0);
    text_left(VRAM, (Rect){0, 0, 132, 11}, 3, 9, buf, &F_TINY, HEX(0xFFD23F));
}

int main(void)
{
    stage_init(PAGE_BG);
    frame_init();
    sprites_init();
    sound_init();
    load_save();
    clock_init();
    look_at_clock();
    watches_init();
    apply_look();
    /* A save from before the summer time was kept: the clock is taken to be
     * right, in whatever offset its place is in now. */
    if (sd.rtc_zone == ZONE_UNKNOWN && source == SOURCE_RTC) place_changed();
    recompute_next();
    veil_set(0);
    /* A clock that does not know the time opens on the screen that sets it;
     * and one that knows nothing at all, on the one that asks. */
    int left = watches_left();
    if (first) go(MODE_HELLO, DISSOLVE);
    else if (source == SOURCE_RTC) go(left ? left : face_mode(), DISSOLVE);
    else {
        set_clock_first();
        go(MODE_SET, DISSOLVE);
    }
    notes_look();
    keys_forget();
    for (;;) {
        frame_wait();
        rest();
        u32 woke = cycles();
        show();
        measure();
        keys_read(&in.held, &in.hit, &in.released);
        in.frames = frames_gone();
        look_at_clock();
        start_tick();
        /* What the save has to make up for on its next reading. */
        if (rtc_offset != sd.rtc_offset) save_now();
        zone_tick();
        ring_tick();
        watches_tick();
        chimes_tick();
        night_tick();
        daylight_tick();
        notes_tick();
        sleep_tick();
        if (in.hit & K_SELECT) {
            if ((in.held & (K_A | K_B)) == (K_A | K_B)) { measuring = !measuring; go(scr.mode, CUT); in.hit = 0; }
            else up_or_down();
        }
        in.rest = 0;
        aside_tick();
        card->keys();
        card->update();
        aside_step();
        party_step();
        pose.turned = glass_angle(&pose.turn);
        save_if_due();
        u32 took = cycles() - woke;
        busy += took;
        if (took > longest) longest = took;
    }
}
