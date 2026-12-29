/* setclock.c — see setclock.h. */
#include "setclock.h"
#include "form.h"
#include "screens.h"
#include "shape.h"
#include "words.h"

void setclock_open(SetClock *s, u32 now)
{
    s->secs = now - now % 60;
    s->f = (Fields){0};
}

/* How many minutes the hand goes at a time, held so long: one, and once it
 * has been spinning a while, five, so that half a day round is a few seconds
 * and not twelve. */
static int minute_step(int held) { return held >= 90 ? 5 : 1; }

static u32 add(u32 secs, long long delta)
{
    long long v = (long long)secs + delta;
    if (v < (long long)SETCLOCK_MIN) v = SETCLOCK_MIN;
    if (v > (long long)SETCLOCK_MAX) v = SETCLOCK_MAX;
    return (u32)v;
}

int setclock_step(SetClock *s, unsigned held, unsigned hit)
{
    if (hit & K_START) {
        s->secs -= s->secs % 60;
        return SC_SAVE;
    }
    if (hit & K_B) return SC_CANCEL;
    int by = fields_step(&s->f, SC_FIELDS, held);
    if ((hit & K_A) && s->f.at < SC_FIELDS - 1) s->f.at++;
    if (!by) return SC_EDITING;
    switch (s->f.at) {
    case SC_HOUR: s->secs = add(s->secs, by * 3600); break;
    case SC_MINUTE: s->secs = add(s->secs, by * 60 * minute_step(s->f.held)); break;
    case SC_DAY: s->secs = add(s->secs, by * 86400); break;
    case SC_MONTH: s->secs = civil_add_months(s->secs, by); break;
    case SC_YEAR: s->secs = civil_add_months(s->secs, 12 * by); break;
    }
    return SC_EDITING;
}

void setclock_draw(u16 *fb, const SetClock *s, int source)
{
    DateTime t;
    char buf[24];
    civil_from_secs(s->secs, &t);
    form_beside(fb, T("Poner en hora", "Set the time"));
    form_hour(fb, t.hour * 60 + t.min, s->f.at == SC_HOUR ? ON_HOUR : s->f.at == SC_MINUTE ? ON_MINUTE : 0, 0, 0);
    *w_num(w_str(w_str(buf, DAY_NAMES[lang][t.wday]), " "), t.day) = 0;
    form_row(fb, form_line(0), T("Día", "Day"), buf, s->f.at == SC_DAY, 0);
    form_row(fb, form_line(1), T("Mes", "Month"), MONTH_NAMES[lang][t.month - 1], s->f.at == SC_MONTH, 0);
    *w_num(buf, t.year) = 0;
    form_row(fb, form_line(2), T("Año", "Year"), buf, s->f.at == SC_YEAR, 0);
    if (source != SOURCE_RTC) {
        Rect r = {COLUMN_LEFT, 98, SCR_W, 138};
        int soft = source == SOURCE_SOFT;
        if (form_part(fb, r, (u32)soft)) {
            const char *one = soft ? T("Este cartucho no", "This cartridge has") : T("Al cartucho se le fue", "The cartridge lost");
            const char *two = soft ? T("tiene reloj", "no clock in it") : T("la hora: ponla otra vez", "the time: set it again");
            text_left(fb, r, COLUMN_LEFT + 6, 114, one, &F_SMALL, RED);
            text_left(fb, r, COLUMN_LEFT + 6, 126, two, &F_SMALL, RED);
        }
    }
    static const char *const WHAT[SC_FIELDS][LANGUAGES] = {
        {GLR " la hora", GLR " the hour"}, {GLR " los minutos", GLR " the minutes"}, {GLR " el día", GLR " the day"},
        {GLR " el mes", GLR " the month"}, {GLR " el año", GLR " the year"}};
    form_legend(fb, WHAT[s->f.at][lang], FORM_KEYS);
}
