/* aside.c — a face makes room (app.h, ../src/beside.h).
 *
 * The calendar, the face and the alarms are in a row, and left and right go
 * along it (main.c). On the way from the one in the middle to either of the
 * others there is a place to stop: the face stands to one side, and what
 * there was no room for comes up on the other. The first press takes it
 * there, the second goes on to the card, and the other button brings it
 * back. There it stays, whatever is done meanwhile, until it is told
 * otherwise; but if the second came before there was anything to read, it was
 * only passing by.
 *
 * On its way it is the screen that moves, which costs nothing, so the card
 * goes on as if it did not know; and once it is there, the picture is moved
 * under it, between two frames, and it stands there from then on (stage.h).
 * What is said round it goes first, and what is to be said comes up when it
 * has arrived, from the top down: neither moves, they are only more there or
 * less. */
#include <stdint.h>
#include "app.h"
#include "hw.h"
#include "sprites.h"
#include "../src/around.h"
#include "../src/beside.h"
#include "../src/moonsky.h"
#include "../src/skyevents.h"

#define GLIDE_MS 420
#define GO_MS 110                    /* what is said goes in, */
#define COME_MS 190                  /* and a row of what is to be said comes in, */
#define NEXT_ROW 13                  /* so many eighths of one after the row over it */
#define ALL_COME (SCR_H * NEXT_ROW / 8 + COME_MS)

static signed char side;             /* where the card there is stands, ASIDE_*; */
static signed char goal;             /* where it is going, */
static signed char was;              /* and where it was when it was asked to */
static u8 on_its_way;
static ms_t glides, goes, comes;     /* since when; and since when the words go, or come */
static short from, at;               /* how many pixels over the screen was, and is */
static u8 going;                     /* the words are */
static u8 to_keep;                   /* it is to be saved, once they are there */
/* What is said beside it: all of it there; or gone for a while; or to be there
 * once a dial that is on its way from another card is, or next; or it is
 * coming. */
static enum { WHOLE, HUSHED, LATER, NEXT, SOON, COMES } words;
static short seen;                   /* for how long it had been when it began to go, ms */

static int stands(int mode) { return mode == MODE_CLOCK || mode == MODE_SUNDIAL || mode == MODE_MOON || mode == MODE_HEMI; }

static int kept(void) { return sd.aside == 1 ? ASIDE_DAY : sd.aside == 2 ? ASIDE_TIME : ASIDE_NOT; }
static void keep(int where) { sd.aside = (u8)(where == ASIDE_DAY ? 1 : where == ASIDE_TIME ? 2 : 0); }

static const Dial *dial(void) { return scr.mode == MODE_CLOCK ? &scr.dial : 0; }
static int pixels(int where) { return where * (dial() ? aside_by(scr.dial.sides) : ASIDE_DISC); }

int aside_side(void) { return side; }
int aside_at(void) { return at; }
int aside_quiet(void) { return on_its_way || words != WHOLE; }
int aside_still(void) { return !on_its_way && !going && words <= HUSHED && (words == WHOLE || sprites_busy()); }

/* There is nothing round a disc but itself, or there may be. */
static void alone(void) { around_alone(side != ASIDE_NOT || aside_quiet()); }

static void stand(int where)
{
    side = (signed char)where;
    beside_open(side, dial(), scr.mode == MODE_SUNDIAL, card_page());
}

void aside_open(void)
{
    int where = stands(scr.mode) && !party_near() ? kept() : ASIDE_NOT;
    on_its_way = going = to_keep = 0;
    at = 0;
    goal = was = side = (signed char)where;
    stage_by = pixels(where);
    if (stands(scr.mode)) stand(where);
    words = WHOLE;
    alone();
}

void aside_later(void) { if (side) words = LATER; }

/* ---- the words ---------------------------------------------------------------------- */

/* Of so many pixels, those that are not the page's, so much of the way to
 * what they are, of 32. Most of them are the page's: they are looked at two at
 * a time. */
typedef u32 __attribute__((may_alias)) pair;
HOT_IN(PART_ASIDE) static void fade(u16 *to, const u16 *what, int n, u16 page, int share)
{
    const u32 both = page | (u32)page << 16;
    #define SOME(k) if (what[k] != page) to[k] = blend_spread(page, spread(what[k]), share)
    if (n > 0 && ((uintptr_t)what & 2)) { SOME(0); to++; what++; n--; }
    for (; n >= 4; n -= 4, to += 4, what += 4) {
        const pair *p = (const pair *)what;
        if (p[0] != both) { SOME(0); SOME(1); }
        if (p[1] != both) { SOME(2); SOME(3); }
    }
    for (; n > 0; n--, to++, what++) SOME(0);
    #undef SOME
}

/* What there is round the face in a row, so much of it. */
static void row_show(int y, int share)
{
    Rect f = beside_face(y);
    int k = y * SCR_W;
    if (!share) {
        dma_fill16(VRAM + k, card_page(), f.x0);
        dma_fill16(VRAM + k + f.x1, card_page(), SCR_W - f.x1);
        return;
    }
    if (side != ASIDE_DAY) fade(VRAM + k, back + k, f.x0, card_page(), share);
    if (side != ASIDE_TIME) fade(VRAM + k + f.x1, back + k + f.x1, SCR_W - f.x1, card_page(), share);
}

/* How much there is of a row, so long after they began to come. */
static int come(int y, int ms)
{
    int t = ms - y * NEXT_ROW / 8;
    if (t <= 0) return 0;
    if (t >= COME_MS) return 32;
    t = t * 32 / COME_MS;
    return t * t * (96 - 2 * t) >> 10;
}

static void words_there(void)
{
    words = WHOLE;
    alone();
    card_says(SAYS_NEWS);            /* what has changed meanwhile */
    if (to_keep) { to_keep = 0; save_now(); }
    if (side) help_aside();
}

static void words_come(void)
{
    int ms = (int)(in.now - comes), before = seen;
    if (ms < 0) ms = 0;
    if (ms > ALL_COME) ms = ALL_COME;
    NEEDS(PART_ASIDE);
    for (int y = 0; y < SCR_H; y++) {
        int share = come(y, ms);
        if (share != come(y, before)) row_show(y, share);
    }
    seen = (short)ms;
    if (ms == ALL_COME) words_there();
}

/* The other cities' dials come nearer the clock's than anything beside it is
 * let to. */
static void gone(void)
{
    going = 0;
    if (scr.mode == MODE_CLOCK && !side) bubbles_off();
}

/* All of them at once, from as much as there was; every other row at a time,
 * for them to go as smoothly as what they go from. */
static void words_go(void)
{
    static u8 turn;
    int left = 32 - (int)(in.now - goes) * 32 / GO_MS;
    if (left < 0) left = 0;
    turn ^= 1;
    NEEDS(PART_ASIDE);
    for (int y = left ? turn : 0; y < SCR_H; y += left ? 2 : 1) {
        int share = come(y, seen);
        if (share) row_show(y, share < left ? share : left);
    }
    if (!left) gone();
}

/* What the buttons do is to be said in their place (help.c): they go, in so
 * many frames, and once that has gone they come again. */
int aside_hush(void)
{
    if (!side || on_its_way || words > HUSHED) return 0;
    if (words == WHOLE) {
        going = 1;
        goes = in.now;
        seen = ALL_COME;
        words = HUSHED;
    }
    return going ? GO_MS / 16 + 1 : 0;
}

/* ---- the way ------------------------------------------------------------------------- */

static void set_off(int where)
{
    hints_none();
    if (!on_its_way && (words == WHOLE || words == COMES)) {
        going = 1;
        goes = in.now;
        if (words == WHOLE) seen = ALL_COME;
    }
    if (!on_its_way && !side) {
        /* From now on there is only the face. */
        on_its_way = 1;
        alone();
        card_says(SAYS_NOTHING);
    }
    goal = (signed char)where;
    from = at;
    glides = in.now;
    on_its_way = 1;
    alone();
}

int aside_go(int dir)
{
    if (!stands(scr.mode) || party_near()) return 0;
    if (kept() == dir) {
        if (on_its_way || words > HUSHED) { keep(was); to_keep = 0; }
        return 0;
    }
    was = (signed char)kept();
    keep(was + dir);
    to_keep = 1;
    if (!gliding()) set_off(kept());
    return 1;
}

/* From now on it stands there, with nothing round it. */
static void arrive(void)
{
    if (going) gone();
    on_its_way = 0;
    at = 0;
    stage_stand(pixels(goal), beside_face, card_page());
    stand(goal);
    words = NEXT;
    alone();
}

/* The card is going, or is to be drawn again: it is where it has got to. */
void aside_end(void)
{
    stage_stand(stage_by + at, beside_face, card_page());
    on_its_way = going = 0;
    at = 0;
}

int aside_moving(void) { return on_its_way; }

void aside_tick(void)
{
    /* The last night of a year wants all of the screen, and then gives it
     * back. */
    int where = !stands(scr.mode) || party_near() ? ASIDE_NOT : kept();
    if (goal != where && !gliding()) set_off(where);
    if (!on_its_way) return;
    int ms = (int)(in.now - glides), to = pixels(goal) - stage_by;
    if (ms >= GLIDE_MS) {
        if (at == to) arrive();
        else at = (short)to;
        return;
    }
    int f = (16384 - icos((u16)(ms * 32768 / GLIDE_MS))) / 2;                /* Q14 */
    at = (short)(from + (((to - from) * f + 8192) >> 14));
}

void aside_step(void)
{
    if (going) words_go();
    if (on_its_way) return;
    switch (words) {
    case HUSHED: if (!going && !sprites_busy()) words = SOON; break;
    case LATER: if (!gliding()) words = NEXT; break;
    case NEXT:
        /* Beside a dial in the middle there is nothing but the other cities',
         * which come by themselves (bubbles.c). */
        if (scr.mode == MODE_CLOCK && !side) words_there();
        else words = SOON;           /* where it is has yet to go to the screen */
        break;
    case SOON:
        card_says(SAYS_ALL);
        comes = clock_ms();
        seen = 0;
        words = COMES;
        break;
    case COMES: words_come(); break;
    case WHOLE: break;
    }
}

/* ---- what there is to say --------------------------------------------------------------- */

void aside_mark(void)
{
    Rect r;
    while (beside_changed(&r)) if (!aside_quiet()) mark_beside(r);
}

/* What there is next to be seen in the sky from a day on: until then it is
 * the same one. */
static int next_event(int day)
{
    static int from_day = 1, found;
    if (day < from_day || day > found) found = sky_next(from_day = day);
    return found;
}

/* The first note that a day has yet to come, "20:00 Cena"; and how many. */
static int note_of(const DateTime *t, char *text)
{
    int of[MAX_REMINDERS], n = rems_on_day(&reminders, t->year, t->month, t->day, of, MAX_REMINDERS), first = -1, left = 0;
    for (int i = 0; i < n; i++) {
        const Reminder *r = &reminders.r[of[i]];
        if (r->timed && r->minute < t->hour * 60 + t->min) continue;
        if (first < 0) first = of[i];
        left++;
    }
    if (first < 0) return 0;
    const Reminder *r = &reminders.r[first];
    if (r->timed) text = w_str(w_hour(text, r->minute), " ");
    note_text(r, text);
    if (!*text) *w_str(text, T("Nota", "Note")) = 0;
    return left;
}

void aside_day(u32 secs, const DayNight *sun)
{
    char text[NOTE_BYTES + 16], sky[32] = "", when[32] = "";
    BesideDay d = {.sun = sun, .sky = sky, .when = when};
    civil_from_secs(secs, &d.t);
    d.phase = moon_phase(place_to_utc(&PLACES[sd.place], secs));
    d.lit = ((16384 - icos(d.phase)) * 100 + 16384) >> 15;
    d.notes = note_of(&d.t, text);
    if (d.notes) d.note = text;
    int day = (int)(secs / 86400u), next = next_event(day);
    d.tonight = next == day;
    if (next >= 0) fmt_sky_two(sky, when, next, d.tonight);
    beside_day(back, &d);
    aside_mark();
}

void aside_time(u32 secs, const char *where, int away, const char *about)
{
    static City city[CITIES] EWRAM_BSS;
    static int cities;
    static u32 minute;
    static DayNight today EWRAM_BSS, tomorrow EWRAM_BSS;
    BesideTime b = {.place = where, .away = away, .about = about, .city = city, .sun = &today, .again = -1};
    if (!about) {
        daynight_of(&today, sd.place, secs);
        /* What it does tomorrow, once it has gone down; and to work it out
         * would be seen, while it is wound. */
        if (secs == face_secs() && today.turns && (int)(secs % 86400u / 60) >= today.set) {
            daynight_of(&tomorrow, sd.place, secs + 86400u);
            if (tomorrow.turns) b.again = tomorrow.rise;
        }
    }
    if (!aside_still() || face_secs() / 60 != minute) {
        minute = face_secs() / 60;
        cities = world_any(&sd) ? world_cities(&sd, face_utc(), face_secs(), sun_now(), city) : 0;
    }
    b.cities = cities;
    civil_from_secs(secs, &b.t);
    b.at = ring_next(&b.what, &b.rings);
    b.in = ring_wait(b.at);
    beside_time(back, &b);
    aside_mark();
}
