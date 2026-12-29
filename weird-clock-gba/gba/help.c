/* help.c — what the hints say: a card shows an instrument and nothing else,
 * and what the buttons do on it comes up beside it for a few seconds
 * (sprites.h), the first times it is opened, and whenever a button is
 * pressed that does nothing there. The lists and the forms have it written
 * on them, and need none. */
#include "app.h"
#include "sprites.h"
#include "../src/beside.h"
#include "../src/digital.h"
#include "../src/form.h"
#include "../src/hemisphere.h"
#include "../src/shape.h"
#include "../src/world.h"

/* From the left; ending at: in Spanish and in English. */
#define L(x, y, es, en) {x, y, 0, {es, en}}
#define R(x, y, es, en) {x, y, 1, {es, en}}
/* What all the faces with a dial have: the two corners the dial leaves at the
 * foot, and the two cards at the sides. */
#define ROUND(under) L(4, 143, GL GR " cara", GL GR " face"), L(4, 155, GSTART " ajustes", GSTART " settings"), \
                     R(237, 155, GSELECT " " under, GSELECT " " under), \
                     L(3, 84, IFROM ICALENDAR, IFROM ICALENDAR), R(238, 84, IALARM ITO, IALARM ITO)

static const Hint CLOCK[] = {L(4, 131, GUD " cuerda", GUD " wind"), ROUND(IWATCH)};
static const Hint WINDING[] = {
    L(4, 143, GA " el minutero", GA " minutes"), L(4, 155, GB " las horas", GB " hours")};
static const Hint AWAY[] = {
    L(4, 143, GUD " otra ciudad", GUD " another city"), L(4, 155, GB " volver", GB " back")};
static const Hint SUN_AWAY[] = {
    L(4, 143, GA GUD " ciudad", GA GUD " city"), L(4, 155, GB " volver", GB " back")};
/* To one side, the card that is next on it. */
static const Hint TO_CALENDAR[] = {L(4, 155, IFROM ICALENDAR, IFROM ICALENDAR)}, TO_ALARMS[] = {R(237, 155, IALARM ITO, IALARM ITO)};
/* The digits' leave it none: two lines at the foot. Those that are type may
 * be lighter or heavier. */
#define BARS_SAY(x, y) L(x, y, GUD " mecanismo   " GA " color", GUD " mechanism   " GA " colour")
#define TYPE_SAYS(x, y) L(x, y, GUD " mecanismo   " GA " color   " GB " letra", GUD " mechanism   " GA " colour   " GB " type")
#define DIGITS_SAY(x, y) L(x, y, GL GR " cara   " GSTART " ajustes   " GSELECT " " IWATCH, GL GR " face   " GSTART " settings   " GSELECT " " IWATCH)
static const Hint BARS[] = {BARS_SAY(5, 147), DIGITS_SAY(5, 158)}, TYPE[] = {TYPE_SAYS(5, 147), DIGITS_SAY(5, 158)};
/* With the other cities at the foot, in the middle of where they are. */
static const Hint BARS_OVER[] = {BARS_SAY(27, 142), DIGITS_SAY(27, 153)}, TYPE_OVER[] = {TYPE_SAYS(27, 142), DIGITS_SAY(27, 153)};
static const Hint SUN[] = {
    L(4, 107, GUD " el día", GUD " the day"), L(4, 119, GA " oficial", GA " official"),
    L(4, 131, GA GUD " ciudad", GA GUD " city"), ROUND(IGLASS)};
#define EARTH_SAYS L(4, 107, GA " vista", GA " view"), L(4, 119, GUD " ciudad", GUD " city"), \
                   L(4, 131, GA GCROSS " girar", GA GCROSS " turn"), ROUND(IWATCH)
static const Hint EARTH[] = {EARTH_SAYS};
static const Hint POLE[] = {L(4, 95, GB " horas", GB " hours"), EARTH_SAYS};
static const Hint TRIP[] = {
    L(4, 107, GA " hoy", GA " today"), L(4, 119, GUD " viajar", GUD " travel"), L(4, 131, GB " acorde", GB " chord"), ROUND(IWATCH)};
/* Past the ends of the calendar, beside the disc: in the middle, where there
 * is nothing said until it gets somewhere. */
static const Hint BEYOND[] = {
    R(237, 68, GUD " viajar", GUD " travel"), R(237, 80, GA " a hoy", GA " to today"), R(237, 92, GB " otra vez", GB " again")};
static const Hint MOON[] = {
    L(4, 107, GA " hoy", GA " today"), L(4, 119, GUD " viajar", GUD " travel"), L(4, 131, GB " eclipse", GB " eclipse"), ROUND(IWATCH)};
/* The watches: the other one, where it is, and the face over them. */
static const Hint WATCH[] = {
    R(237, 13, ITIMER ITO, ITIMER ITO), R(237, 119, GUD " cuerda", GUD " wind"), R(237, 131, GA " " IPLAY, GA " " IPLAY),
    R(237, 143, GB " " IFLAG " " IRESET, GB " " IFLAG " " IRESET), R(237, 155, GSELECT " " ICLOCK, GSELECT " " ICLOCK)};
static const Hint TIMER[] = {
    L(3, 13, IFROM IWATCH, IFROM IWATCH), R(237, 131, GA " " IPLAY, GA " " IPLAY),
    R(237, 143, GB " " IRESET, GB " " IRESET), R(237, 155, GSELECT " " ICLOCK, GSELECT " " ICLOCK)};
/* As charts, the buttons beside their signs, and B if it has one. */
#define SIGN_A R(134, 157, GA, GA)
#define SIGN_B L(25, 157, GB, GB)
#define WATCH_CHART R(237, 13, ITIMER ITO, ITIMER ITO), R(237, 143, GUD " cuerda", GUD " wind"), \
                    R(237, 155, GSELECT " " ICLOCK, GSELECT " " ICLOCK), SIGN_A
static const Hint CHART_NEW[] = {WATCH_CHART}, CHART_USED[] = {WATCH_CHART, SIGN_B};
static const Hint TIMER_CHART[] = {L(3, 13, IFROM IWATCH, IFROM IWATCH), SIGN_A, SIGN_B, R(237, 155, GSELECT " " ICLOCK, GSELECT " " ICLOCK)};
static const Hint GLASS[] = {
    R(237, 131, GA " " IPLAY, GA " " IPLAY), R(237, 143, GB " " IRESET, GB " " IRESET),
    R(237, 155, GSELECT " " ICLOCK, GSELECT " " ICLOCK), L(4, 143, GUD " duración", GUD " length"),
    L(4, 155, GCROSS " la vuelta", GCROSS " turn it over")};
/* Under the months, short of the days there can be there: a note for today, or
 * back to it. */
static const Hint MONTHS[] = {R(230, 152, GUD " mes   " GA " día   " GSTART " nota", GUD " month   " GA " day   " GSTART " note")};
static const Hint OTHERS[] = {R(230, 152, GUD " mes   " GA " día   " GSELECT " hoy", GUD " month   " GA " day   " GSELECT " today")};
static const Hint DAYS[] = {R(230, 152, GA " abrir   " GB " meses   " GSTART " nota", GA " open   " GB " months   " GSTART " note")};
static const Hint OTHERS_DAYS[] = {R(230, 152, GA " abrir   " GB " meses   " GSELECT " hoy", GA " open   " GB " months   " GSELECT " today")};
/* And under what is said beside the wreath. */
#define MOONS_SAY R(237, 131, GUD " luna", GUD " moon"), R(237, 143, GA " día", GA " day")
#define NIGHTS_SAY R(237, 131, GA " abrir", GA " open"), R(237, 143, GB " lunas", GB " moons")
static const Hint MOONS[] = {MOONS_SAY, R(237, 155, GSTART " nota", GSTART " note")};
static const Hint OTHER_MOONS[] = {MOONS_SAY, R(237, 155, GSELECT " hoy", GSELECT " today")};
static const Hint NIGHTS[] = {NIGHTS_SAY, R(237, 155, GSTART " nota", GSTART " note")};
static const Hint OTHERS_NIGHTS[] = {NIGHTS_SAY, R(237, 155, GSELECT " hoy", GSELECT " today")};

#define SAY(h) hints_say(h, (int)(sizeof h / sizeof *h), page, over)

static u8 seen[MODE_HOURGLASS + 2];      /* the last is the calendar's days' */
#define TIMES 3                          /* that it is shown by itself */

static void say(void)
{
    u16 page = card_page();
    /* What is said in the corner at the foot, on the right: its last line
     * goes while they are there. */
    Rect over = {0, 0, 0, 0};
    if (scr.mode >= MODE_SUNDIAL && scr.mode <= MODE_ORRERY) over = (Rect){172, 146, SCR_W, SCR_H};
    switch (scr.mode) {
    case MODE_CLOCK: SAY(CLOCK); break;
    case MODE_DIGITAL:
        if (world_any(&sd) && !party_near()) {
            over = (Rect){0, 128, SCR_W, SCR_H};
            if (sd.digital_style == DS_SEGMENT) SAY(BARS_OVER); else SAY(TYPE_OVER);
        } else if (sd.digital_style == DS_SEGMENT) SAY(BARS);
        else SAY(TYPE);
        break;
    case MODE_SUNDIAL: SAY(SUN); break;
    case MODE_HEMI: if (sd.hemi_view <= HEMI_SOUTH) SAY(POLE); else SAY(EARTH); break;
    case MODE_MOON: SAY(MOON); break;
    case MODE_ORRERY: if (beyond()) { over = (Rect){0, 0, 0, 0}; SAY(BEYOND); } else SAY(TRIP); break;
    case MODE_STOPWATCH:
        if (!watch_charted()) SAY(WATCH);
        else if (watch_new()) SAY(CHART_NEW);
        else SAY(CHART_USED);
        break;
    case MODE_COUNTDOWN: if (watch_charted()) SAY(TIMER_CHART); else SAY(TIMER); break;
    case MODE_HOURGLASS: SAY(GLASS); break;
    case MODE_CALENDAR:
        page = calendar_card();
        if (calendar_lunar()) {
            if (calendar_on_days()) { if (calendar_of_today()) SAY(NIGHTS); else SAY(OTHERS_NIGHTS); }
            else if (calendar_of_today()) SAY(MOONS);
            else SAY(OTHER_MOONS);
        } else if (calendar_on_days()) { if (calendar_of_today()) SAY(DAYS); else SAY(OTHERS_DAYS); }
        else if (calendar_of_today()) SAY(MONTHS);
        else SAY(OTHERS);
        break;
    default: hints_say(0, 0, page, over); break;
    }
}

/* Where a city's dial stands, once it has sunk (bubbles.c). */
static void show(void)
{
    if (scr.mode == MODE_CLOCK) hints_after(bubbles_sink());
    hints_show();
}

void help_arrived(void)
{
    int k = scr.mode == MODE_CALENDAR && calendar_on_days() ? MODE_HOURGLASS + 1 : scr.mode;
    say();
    if (seen[k] >= TIMES) return;
    seen[k]++;
    show();
}

void help_changed(void) { if (hints_there()) say(); }

void help_wanted(void)
{
    say();
    show();
}

/* The hands have been taken hold of: what else winds them, the first times. */
void help_winding(void)
{
    static u8 times;
    if (times >= TIMES) return;
    times++;
    u16 page = PAGE_BG;
    Rect over = {0, 0, 0, 0};
    SAY(WINDING);
    show();
}

/* Somewhere else is being looked at: and the way back. */
void help_away(void)
{
    static u8 times;
    if (times >= TIMES) return;
    times++;
    u16 page = card_page();
    Rect over = {0, 0, 0, 0};
    if (scr.mode == MODE_SUNDIAL) SAY(SUN_AWAY); else SAY(AWAY);
    show();
}

/* It has made room: on to the card next door, from the corner it leaves. */
void help_aside(void)
{
    static u8 times;
    if (times >= TIMES) return;
    times++;
    u16 page = card_page();
    Rect over = {0, 0, 0, 0};
    if (aside_side() == ASIDE_DAY) SAY(TO_CALENDAR); else SAY(TO_ALARMS);
    show();
}

/* The calendar has been left behind. */
void help_beyond(void)
{
    static u8 times;
    if (times >= TIMES) return;
    times++;
    help_wanted();
}
