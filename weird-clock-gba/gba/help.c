/* help.c — what the hints say: a card shows an instrument and nothing else,
 * and what the buttons do on it comes up beside it for a few seconds
 * (sprites.h), the first times it is opened, and whenever a button is
 * pressed that does nothing there. The lists and the forms have it written
 * on them, and need none. */
#include "app.h"
#include "sprites.h"
#include "../src/form.h"
#include "../src/world.h"

/* From the left; ending at: in Spanish and in English. */
#define L(x, y, es, en) {x, y, 0, {es, en}}
#define R(x, y, es, en) {x, y, 1, {es, en}}
/* What all the faces with a dial have: the corner the dial leaves at the
 * foot, and the two cards at the sides. */
#define AHEAD L(4, 143, GL GR " cara", GL GR " face"), L(4, 155, GSTART " ajustes", GSTART " settings"), \
              L(3, 84, IFROM ICALENDAR, IFROM ICALENDAR), R(238, 84, IALARM ITO, IALARM ITO)

static const Hint CLOCK[] = {
    L(4, 131, GUD " cuerda", GUD " wind"), AHEAD, R(237, 155, GSELECT " " IWATCH, GSELECT " " IWATCH)};
static const Hint WINDING[] = {
    L(4, 143, GA " el minutero", GA " minutes"), L(4, 155, GB " las horas", GB " hours")};
static const Hint WINDING_WATCH[] = {
    R(237, 143, GA " el minutero", GA " minutes"), R(237, 155, GB " las horas", GB " hours")};
static const Hint AWAY[] = {
    L(4, 143, GUD " otra ciudad", GUD " another city"), L(4, 155, GB " volver", GB " back")};
#define DIGITS_SAY GUD " mecanismo   " GL GR " cara   " GSTART " ajustes", \
                   GUD " mechanism   " GL GR " face   " GSTART " settings"
static const Hint DIGITS[] = {{5, 157, 0, {DIGITS_SAY}}};
/* With the other cities at the foot, in the middle of where they are. */
static const Hint DIGITS_OVER[] = {{27, 148, 0, {DIGITS_SAY}}};
/* While the last night of a year is rehearsed. */
static const Hint REHEARSAL[] = {
    L(4, 143, GL GR " cara", GL GR " face"), L(4, 155, GB " terminar", GB " end it")};
static const Hint REHEARSAL_LINE[] = {L(5, 157, GL GR " cara   " GB " terminar", GL GR " face   " GB " end it")};
static const Hint SUN[] = {
    L(4, 119, GA " oficial", GA " official"), L(4, 131, GUD " ciudad", GUD " city"), AHEAD};
static const Hint EARTH[] = {L(4, 119, GA " vista", GA " view"), L(4, 131, GUD " ciudad", GUD " city"), AHEAD};
static const Hint TRIP[] = {L(4, 119, GA " hoy", GA " today"), L(4, 131, GUD " viajar", GUD " travel"), AHEAD};
static const Hint MOON[] = {
    L(4, 107, GA " hoy", GA " today"), L(4, 119, GUD " viajar", GUD " travel"), L(4, 131, GB " eclipse", GB " eclipse"), AHEAD};
static const Hint WATCH[] = {
    L(4, 13, GL " " IFLAG, GL " " IFLAG), L(4, 25, GL " " IRESET, GL " " IRESET),
    L(136, 13, GR " " IPLAY, GR " " IPLAY), R(237, 155, GUD " dar cuerda", GUD " wind it"),
    R(237, 143, GB " corona", GB " crown")};
static const Hint TIMER[] = {
    L(4, 13, GL " " IRESET, GL " " IRESET), L(136, 13, GR " " IPLAY, GR " " IPLAY),
    R(237, 131, GUD " segundos", GUD " seconds"), R(237, 143, GA GUD " minutos", GA GUD " minutes"),
    R(237, 155, GB GUD " horas", GB GUD " hours")};
static const Hint GLASS[] = {
    L(4, 13, GL " " IRESET, GL " " IRESET), R(237, 13, GR " " IPLAY, GR " " IPLAY),
    L(4, 143, GA " duración", GA " length"), L(4, 155, GUD " la vuelta", GUD " turn it over")};
static const Hint MONTHS[] = {
    R(230, 152, GUD " mes   " GA " día   " GSTART " hoy", GUD " month   " GA " day   " GSTART " today")};
static const Hint DAYS[] = {
    R(230, 152, GA " abrir   " GB " meses   " GSTART " hoy", GA " open   " GB " months   " GSTART " today")};

#define SAY(h) hints_say(h, (int)(sizeof h / sizeof *h), page, over)

static u8 seen[MODE_HOURGLASS + 2];      /* the last is the calendar's days' */
#define TIMES 3                          /* that it is shown by itself */

static void say(void)
{
    u16 page = card_page();
    Rect over = {0, 0, 0, 0};
    if (party_rehearsing()) {
        if (scr.mode == MODE_DIGITAL) SAY(REHEARSAL_LINE);
        else SAY(REHEARSAL);
        return;
    }
    switch (scr.mode) {
    case MODE_CLOCK: SAY(CLOCK); break;
    case MODE_DIGITAL:
        if (world_any(&sd) && !party_near()) { over = (Rect){0, 128, SCR_W, SCR_H}; SAY(DIGITS_OVER); }
        else SAY(DIGITS);
        break;
    case MODE_SUNDIAL: SAY(SUN); break;
    case MODE_HEMI: SAY(EARTH); break;
    case MODE_MOON: SAY(MOON); break;
    case MODE_ORRERY: SAY(TRIP); break;
    case MODE_STOPWATCH: SAY(WATCH); break;
    case MODE_COUNTDOWN: SAY(TIMER); break;
    case MODE_HOURGLASS: SAY(GLASS); break;
    case MODE_CALENDAR: page = HEX(0x1B1E28); if (calendar_on_days()) SAY(DAYS); else SAY(MONTHS); break;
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
    if (scr.mode == MODE_STOPWATCH) SAY(WINDING_WATCH);
    else SAY(WINDING);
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
    SAY(AWAY);
    show();
}
