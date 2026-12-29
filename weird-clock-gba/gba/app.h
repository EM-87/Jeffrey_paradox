/* app.h — what the cards of the console have in common (gba/): this
 * frame's buttons and time, what is saved, and how one card gives way to
 * another.
 *
 *   main.c      the frame, what rings, and which card the buttons are for
 *   faces.c     the clock's faces: hands, digits, sundial and moon; and its
 *               settings
 *   earth.c     another of them, the earth, and the turning of it
 *   planets.c   and the last, the planets, and what they sing
 *   beyond.c    and all the time there is past the ends of their calendar
 *   watches.c   the stopwatch, the countdown and the hourglass
 *   agenda.c    the alarms, the calendar and its days, their editors, and
 *               the notes on their day
 *   ringing.c   what rings, and when: the day that breaks before it, and the
 *               sum that stops it
 *   bubbles.c   the other cities' small dials, round the clock's
 *   aside.c     a face to one side of the screen, for there to be room on the
 *               other to say what there is to know
 *   help.c      what the hints say on each of them
 *   sleep.c     the console asleep, and when it goes to sleep by itself
 *   chimes.c    what the clock sounds like by itself
 *   party.c     the last night of a year
 *
 * A card is a few functions: draw it all, in `back` (stage.h) and whatever
 * else it keeps; bring it up to date; and take its buttons. One with a dial
 * that glides from another's place also puts itself together again once it
 * is there, from the bare dial it left in `plain`; and one that can stand
 * aside says what there is beside it. */
#ifndef APP_H
#define APP_H

#include "../src/daynight.h"
#include "../src/orrery.h"
#include "../src/screens.h"
#include "../src/save.h"
#include "../src/wind.h"
#include "../src/keys.h"
#include "../src/words.h"
#include "../src/place.h"
#include "../src/sun.h"
#include "clock.h"
#include "stage.h"

/* This frame. */
typedef struct {
    unsigned held, hit, released;    /* the buttons (keys.h) */
    int frac;                        /* of the second, Q16 */
    ms_t now;                        /* the chronographs' clock */
    int frames;                      /* how many since the last pass */
    u8 second;                       /* the clock shows another than it did */
    /* How many frames the card can do without another, which it says in each
     * pass, or none: with nothing else moving either, and until a button is
     * pressed or the second is about to change, the processor rests. */
    short rest;
} Pass;
#define AT_REST 64                   /* longer than there is to the next second */
#define FRAME_Q16 1097               /* a frame, of the 65536 of a second */
extern Pass in;

extern SaveData sd;
void save_now(void);
/* The first time there is, with nothing kept, it asks what it has to know
 * (faces.c); and until it is over nothing is, for it to ask again if it is
 * switched off half way. */
int first_start(void);
void first_over(void);

/* The card on the screen, and its dial. */
extern Screen scr;
extern Wind wind;

/* What a card is on, and so what it is painted in (render.h): paper, light
 * or dark by the look there is; the digits' own; or, whatever the look, the
 * night, the sky and nothing at all. */
enum { ON_PAPER, ON_DIGITS, ON_NIGHT, ON_SKY, ON_BLACK };
typedef struct {
    void (*draw)(void);
    void (*update)(void);
    void (*keys)(void);
    void (*settle)(void);
    u8 on;
    void (*says)(int how);
} Card;
extern const Card CLOCK_CARD, DIGITAL_CARD, SUNDIAL_CARD, HEMI_CARD, MOON_CARD, ORRERY_CARD, SETTINGS_CARD, SET_CARD;
extern const Card PLACES_CARD, HELLO_CARD;
extern const Card STOPWATCH_CARD, COUNTDOWN_CARD, HOURGLASS_CARD;
extern const Card ALARMS_CARD, ALARM_EDIT_CARD, CALENDAR_CARD, DAY_CARD, REM_EDIT_CARD, RING_CARD;
extern const Card SLEEP_CARD, ASLEEP_CARD, DAWN_CARD, MISSION_CARD, NOTE_CARD;

/* To another card, or to the same one drawn again. At once; dissolving into
 * the page and out of it; the hands travelling from one dial to the next's,
 * and the dial with them if its place is another (ClockView's hand-over);
 * or pushed out by it, from a side (stage.h, FROM_*). */
enum { CUT = -1, DISSOLVE = -2, HAND_OVER = -3 };
#define HAND_OVER_MS 700
void go(int mode, int how);
/* To one of those that are side by side: the calendar, the face and the
 * alarms, and the face's watches; if both have a dial, by handing it over. */
void go_card(int mode, int how);
#define IS_FACE(m) ((m) == MODE_CLOCK || (m) == MODE_DIGITAL || (m) == MODE_SUNDIAL || \
                    (m) == MODE_HEMI || (m) == MODE_MOON || (m) == MODE_ORRERY)
/* The buttons that do the same on all of them: whether it was one. */
int face_keys(void);
/* The planets' card is going: they are to be silent before another comes. */
void planets_leave(void);
/* The same card past either end of its calendar (beyond.c): whether it is;
 * out of it, on, 1, or back, -1, with the button held or not, and how much its
 * rings are lit yet; a pass of it, and whether it is there still; its
 * buttons; and it is gone. Come back, whether it was on its way to today, or
 * else which way the button that is held goes; and to which end. */
int beyond(void);
void beyond_go(int way, int running, const short rings[8], int sun);
void beyond_draw(void);              /* all of the card, wherever it has got to */
int beyond_update(void);
void beyond_keys(void);
void beyond_leave(void);
int beyond_home(int *way);
int beyond_side(void);
/* The planets as they are at that end of it, -1 or 1, at this time of the
 * day. */
void planets_at_end(int side, OrrerySky *s);
/* The mode of the clock's face, as saved; and the colour behind the card
 * there is. */
int face_mode(void);
u16 card_page(void);
/* This moment, as of now: something long may have gone by since the frame
 * began. */
void look_at_clock(void);

/* ---- the hands ------------------------------------------------------------------
 * Of any card with a dial: the card says where they should be, and these
 * put them there, over the cache, where they were and are. */
void hands_draw(const u16 at[HANDS]);         /* all of them, on a fresh dial */
void hands_move(const u16 at[HANDS]);         /* those that are not there */
/* Something of the dial redrawn in the cache, brought to the picture under
 * the hands. */
void hands_over(Rect r);
/* While they travel: whether they do, and whether the dial does with them,
 * which is then all there is on the card. */
int travelling(void), gliding(void);
/* The console has just been switched on: what there is to see is a clock at
 * rest, for so long, before it sets itself; its hands take so long. */
int starting(void);
/* And whether a card that is drawn is so for having come from another, and
 * not over itself. */
int arriving(void);
#define STARTING_MS 260
#define SETTING_MS 1000

/* A form's dial, drawn; and then, every frame, on its way to a minute of
 * the day. And all of a form but its dial, to the screen. */
void form_dial_draw(int minute);
void form_dial_move(int minute);
void form_marks(void);

/* ---- a face to one side (aside.c) -------------------------------------------------
 * The calendar, the face and the alarms are in a row, and before a face gives
 * way to either of the others it stands aside, with what there is to know
 * where it was: aside_go is a step along the row, to the left, -1, or to the
 * right, 1, and it says whether it was one of those, or else the next is the
 * card. Where it stands, ASIDE_* (../src/beside.h); and on its way, how many
 * pixels the picture is over from where it stands yet. */
int aside_go(int dir);
int aside_side(void), aside_at(void), aside_moving(void);
/* A card has come, that may be one of those, and it is about to be drawn; and
 * its dial is to glide there first, and until then it says nothing. It is
 * going while it moves: what there is on the screen, as it is seen. And each
 * pass, before the card and after it. */
void aside_open(void);
void aside_later(void);
void aside_end(void);
void aside_tick(void);
void aside_step(void);
int aside_still(void);
int aside_hush(void);                /* it makes way for what the buttons do: in so many frames */
/* A card says something round its face in the middle, or beside it to one
 * side: all of it, on a clean page, in the picture, and it is brought up from
 * there; or what is new, with the rectangles it draws marked, and that it does
 * by itself too when there is something, if it is not to be quiet. And it is
 * about to say nothing: what is on the screen of the face and leaves the disc
 * is to be put within it. */
enum { SAYS_NOTHING, SAYS_NEWS, SAYS_ALL };
void card_says(int how);
int aside_quiet(void);
void aside_mark(void);               /* what beside.h says it has drawn */
/* What there is to know of a day at an hour of it; and the time, and what
 * rings: of this place, with its sun or with something to say instead, if it is
 * not 0; or of somewhere else, with what there is to say of that. */
void aside_day(u32 secs, const DayNight *sun);
void aside_time(u32 secs, const char *where, int away, const char *about);

/* ---- the other cities' dials (bubbles.c) ----------------------------------------
 * The clock's card has come, or gone; it has been drawn again, with them on
 * it; a pass of them; and the ones at the foot are to make way for what is
 * said there: in how many frames they will have. */
void bubbles_leave(void);
void bubbles_off(void);              /* and what there is of them, too */
void bubbles_again(void);
void bubbles_step(void);
int bubbles_still(void);             /* they are all where they are to be, and as they are to be */
int bubbles_sink(void);

/* ---- what rings (ringing.c) ----------------------------------------------------- */
#define alarms (sd.alarms)
#define reminders (sd.reminders)
/* What rings next, worked out again: after any change in them; the time has
 * been set, or it is another place's; and the place's clocks have jumped by
 * so many seconds, and this one with them (src/nextring.h). */
void recompute_next(void);
void rings_anew(void);
void rings_jumped(int by);
/* In how long an alarm does, really, seconds. */
u32 rings_in(int alarm);
/* The next alarm, put off or not: local seconds, or NEVER. */
u32 next_ring(void);
/* What will sound next of all there is, the reminders and the countdown
 * too, what it is called and what it is, RINGS_* (../src/beside.h); and in how
 * long that really is, seconds. */
u32 ring_next(const char **what, int *kind);
u32 ring_wait(u32 at);
/* When there has to be somebody to see to it: then, or before, if the day
 * is to break for it. */
u32 ring_wake(const char **what);
/* When an alarm rings again without having been set to, for it was put off
 * or has a sum to be done; or 0. It is not to; none is; and the clock says
 * so many seconds more. */
u32 snooze_due(int alarm);
void snooze_drop(int alarm);
void snooze_forget(void);
void snooze_shift(int by);
/* Every frame: whatever is due rings, on whatever card. */
void ring_tick(void);
/* An alarm does now, and has not been stopped. */
int ringing(void);
/* An editor's, to see and to try. */
void dawn_try(const Alarm *a);
void mission_try(const Alarm *a);

/* ---- the console asleep (sleep.c) ----------------------------------------------- */
/* Every frame: whether nobody has touched it for long enough. */
void sleep_tick(void);
/* Nobody has touched it for a minute, nor is looking at it that we know. */
int left_alone(void);
/* An alarm rang over the dark and a button stopped it: the card there was,
 * and back to sleep in a minute. The countdown did, and is on the screen
 * itself: by a button as well; or it rang itself out, and it is dark again. */
void sleep_rung(void);
void sleep_heard(int by_hand);

/* ---- what is heard (chimes.c) ---------------------------------------------------- */
/* Every frame: the hours, the tick and the beep, each on its second; how
 * long before the next one it has to be asked for, cycles, or 0 if there is
 * nothing to be heard then; and when the hour is struck next, local seconds,
 * or NEVER. */
void chimes_tick(void);
u32 chimes_lead(void);
u32 chimes_next(void);
void cards_turned(unsigned cells);   /* the digits' that begin to, a bit each */
void hands_wound(long long before, long long after, int hand);     /* seconds Q8; WIND_* */
void click(int times);
void cuckoo(void);
int planets_loud(void);              /* of 256; or 0, they are not to be heard */
void cheated(void);
/* What the settings' row is about, and an alarm's sound, to choose by. */
void chimes_example(int row);
void alarm_example(int sound);

/* Universal time, seconds since 2000: what the clock says, by the offset it
 * is known to keep. */
long long utc_now(void);
/* The time the faces are to show, which is the clock's. */
static inline u32 face_secs(void) { return now_secs; }
static inline long long face_utc(void) { return utc_now(); }

/* ---- the last night of a year (party.c) ------------------------------------------
 * The time on the clock's dial, wound or not, and Q16 of its second. */
void clock_shows(u32 *secs, int *frac);
/* How long ago the year began, ms (src/newyear.h), with so much gone of the
 * second, Q16; and whether it is near: from thirteen minutes before, until
 * it is a day like any other. */
int party_since(int frac);
int party_near(void);
/* A card is going; the clock's dial has been drawn again
 * in the cache, bare, or only that much of it; and every frame, after the
 * card. */
void party_leave(void);
void party_dress(void);
void party_again(Rect r);
void party_step(void);
int party_still(void);               /* nothing of it moves, nor is about to */

/* ---- shared by the cards ------------------------------------------------------- */
/* The settings' row that is being asked about (ST_*), or -1. */
int settings_asked(void);
/* The dial everyone is to wear, from the save. */
void apply_look(void);
const Theme *theme_now(void);
/* Whether paper is light: as it was told; or while the sun is up where the
 * clock is. */
int look_daylit(void);
/* The place is another: the clock is taken to show its time. */
void place_changed(void);
/* The clock says so many seconds more, and it is the same instant: what was
 * put off is as far away as it was. */
void time_shift(int by);
/* The sun, which is one for everywhere (sun.h): of this hour, in which it
 * does not move a fiftieth of a degree. */
SunDay sun_now(void);
/* The place looked at on the faces with a sun, which may be another than the
 * clock's, only to look; the time there; the next one round the world, to the
 * east, 1, or to the west, -1; and the clock's again. */
int place_seen(void);
u32 time_seen(void);
void look_on(int dir);
void look_home(void);
/* The watches (watches.c): as the last save has them, and into the next one.
 * They go on with the console off. */
void watches_init(void);
void watches_save(void);
void watches_tick(void);             /* every frame, whatever the card: the countdown runs out */
u32 watches_due(void);               /* when it will, local seconds, or NEVER */
int watches_sounding(void);          /* it has, and beeps */
int watches_ending(void);            /* it is about to, within a second */
int watches_hush(void);              /* no more, for an alarm rings: whether it was over the dark */
int watches_missed(void);            /* the card to say so on, if it did unheard; or 0 */
/* The card is this one now; and the card to open on: a watch that was left
 * running on the screen, or the clock (0). */
void watches_card(int mode);
int watches_left(void);
/* The calendar, to open on this month. */
void calendar_today(void);
/* The notes of the day (agenda.c): there is somebody to see them; and every
 * frame, for them to come up over a face when there is. */
void notes_look(void);
void notes_tick(void);
/* The screen that sets the time, when there is none yet. */
void set_clock_first(void);
/* How far round the hourglass is, being turned over; or 0. */
int glass_angle(u16 *angle);
/* Whether the chronograph on the screen runs, or has nothing on it; and
 * whether there is nothing to bring back to the stopwatch's either. */
int watch_running(void), watch_at_zero(void), watch_new(void);
/* The one that goes with the face there is; and whether those of this face
 * are charts, and not dials with hands. */
int watch_mode(void), watch_charted(void);
/* What the buttons do on the card there is now, as it is now (help.c); and
 * that it has just come, that they do something else from now on, that a
 * button does nothing on it, that its hands have been taken hold of, that
 * it shows the sky of another city, or that it has stood aside. */
void help_arrived(void);
void help_changed(void);
void help_wanted(void);
void help_winding(void);
void help_away(void);
void help_beyond(void);
void help_aside(void);
int calendar_on_days(void), calendar_of_today(void);
/* The calendar is the face's: whether its pages are the Moon's, and not
 * months; what it is on, as a card's; and the colour its days are on. */
int calendar_lunar(void), calendar_on(void);
u16 calendar_card(void);

#endif
