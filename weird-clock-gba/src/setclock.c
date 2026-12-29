/* setclock.c — see setclock.h. */
#include "setclock.h"
#include "alarmui.h"
#include "form.h"
#include "keys.h"
#include "screens.h"
#include "shape.h"
#include "words.h"

void setclock_open(SetClock *s, u32 now)
{
    s->secs = now - now % 60;
    s->field = SC_TIME;
    s->dir = 0;
    s->held = 0;
}

/* Whether a direction held for this many frames fires this frame: on the
 * press, then after a pause, then ever faster. At 60 frames a second. */
int key_repeat(int held)
{
    if (held == 0) return 1;
    if (held < 24) return 0;
    if (held < 60) return (held - 24) % 6 == 0;
    if (held < 120) return held % 3 == 0;
    return 1;
}

/* Minutes go five at a time once the hand has been spinning a while, so
 * that half a day round is a few seconds and not twelve. */
static int minute_step(int held) { return held >= 240 ? 5 : 1; }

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
    if (hit & (K_L | K_LEFT) && s->field > 0) s->field--;
    if (hit & (K_R | K_RIGHT) && s->field < SC_FIELDS - 1) s->field++;

    unsigned dir = held & K_UP ? K_UP : held & K_DOWN ? K_DOWN : 0;
    if (!dir) { s->dir = 0; s->held = 0; return SC_EDITING; }
    if (s->field == SC_TIME) dir |= held & K_A;
    if (dir != s->dir) { s->dir = dir; s->held = 0; }
    else s->held++;
    if (!key_repeat(s->held)) return SC_EDITING;

    int by = dir & K_UP ? 1 : -1;
    switch (s->field) {
    case SC_TIME: s->secs = add(s->secs, by * (dir & K_A ? 3600 : 60 * minute_step(s->held))); break;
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
    /* Beside "12:34 pm" there is room for three letters of the day. */
    form_hour(fb, t.hour * 60 + t.min, (hours12 ? DAY_3 : DAY_NAMES)[lang][t.wday], s->field == SC_TIME);
    *w_num(buf, t.day) = 0;
    form_row(fb, form_line(0), T("Día", "Day"), buf, s->field == SC_DAY, 0);
    form_row(fb, form_line(1), T("Mes", "Month"), MONTH_NAMES[lang][t.month - 1], s->field == SC_MONTH, 0);
    *w_num(buf, t.year) = 0;
    form_row(fb, form_line(2), T("Año", "Year"), buf, s->field == SC_YEAR, 0);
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
    form_legend(fb, s->field == SC_TIME ? T(GUD " minuto   " GA GUD " hora", GUD " minute   " GA GUD " hour") :
                                          T(GUD " cambiar", GUD " change"),
                T(GL GR " campo   " GSTART " guardar   " GB " salir", GL GR " field   " GSTART " save   " GB " leave"));
}
