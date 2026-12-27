/* help.c — what the hints say: a card shows an instrument and nothing else,
 * and what the buttons do on it comes up beside it for a few seconds
 * (sprites.h), the first times it is opened, and whenever a button is
 * pressed that does nothing there. The lists and the forms have it written
 * on them, and need none. */
#include "app.h"
#include "sprites.h"
#include "../src/form.h"
#include "../src/world.h"

/* From the left; ending at. */
#define L(x, y, s) {x, y, 0, s}
#define R(x, y, s) {x, y, 1, s}
/* What all the faces with a dial have: the corner the dial leaves at the
 * foot, and the two cards at the sides. */
#define FACE(up, a) L(4, 119, a), L(4, 131, up), L(4, 143, GL GR " cara"), L(4, 155, GSTART " ajustes"), \
                    L(3, 84, IFROM ICALENDAR), R(238, 84, IALARM ITO)

static const Hint CLOCK[] = {
    L(4, 131, GUD " cuerda"), L(4, 143, GL GR " cara"), L(4, 155, GSTART " ajustes"),
    L(3, 84, IFROM ICALENDAR), R(238, 84, IALARM ITO), R(237, 155, GSELECT " " IWATCH)};
static const Hint WINDING[] = {L(4, 143, GA " el minutero"), L(4, 155, GB " las horas")};
static const Hint WINDING_WATCH[] = {R(237, 143, GA " el minutero"), R(237, 155, GB " las horas")};
static const Hint AWAY[] = {L(4, 143, GUD " otra ciudad"), L(4, 155, GB " volver")};
static const Hint DIGITS[] = {L(5, 157, GUD " mecanismo   " GL GR " cara   " GSTART " ajustes")};
/* With the other cities at the foot, in the middle of where they are. */
static const Hint DIGITS_OVER[] = {L(27, 148, GUD " mecanismo   " GL GR " cara   " GSTART " ajustes")};
/* While the last night of a year is rehearsed. */
static const Hint REHEARSAL[] = {L(4, 143, GL GR " cara"), L(4, 155, GB " terminar")};
static const Hint REHEARSAL_LINE[] = {L(5, 157, GL GR " cara   " GB " terminar")};
static const Hint SUN[] = {FACE(GUD " ciudad", GA " oficial")};
static const Hint EARTH[] = {FACE(GUD " ciudad", GA " vista")};
static const Hint TRIP[] = {FACE(GUD " viajar", GA " hoy")};
static const Hint WATCH[] = {
    L(4, 13, GL " " IFLAG), L(4, 25, GL " " IRESET), L(136, 13, GR " " IPLAY), R(237, 155, GUD " dar cuerda"),
    R(237, 143, GB " corona")};
static const Hint TIMER[] = {
    L(4, 13, GL " " IRESET), L(136, 13, GR " " IPLAY), R(237, 131, GUD " segundos"), R(237, 143, GA GUD " minutos"),
    R(237, 155, GB GUD " horas")};
static const Hint GLASS[] = {
    L(4, 13, GL " " IRESET), R(237, 13, GR " " IPLAY), L(4, 143, GA " duración"), L(4, 155, GUD " la vuelta")};
static const Hint MONTHS[] = {R(230, 152, GUD " mes   " GA " día   " GSTART " hoy")};
static const Hint DAYS[] = {R(230, 152, GA " abrir   " GB " meses   " GSTART " hoy")};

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
    case MODE_MOON: case MODE_ORRERY: SAY(TRIP); break;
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
