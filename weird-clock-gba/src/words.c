/* words.c — see words.h. */
#include "words.h"

const char *const DAY_3[7] = {"dom", "lun", "mar", "mié", "jue", "vie", "sáb"};
const char *const DAY_NAMES[7] = {"domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"};
const char *const MONTH_3[12] = {"ene", "feb", "mar", "abr", "may", "jun",
                                 "jul", "ago", "sep", "oct", "nov", "dic"};
const char *const MONTH_NAMES[12] = {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
                                     "agosto", "septiembre", "octubre", "noviembre", "diciembre"};
const char *const DAY_LETTER[7] = {"L", "M", "X", "J", "V", "S", "D"};

char *w_str(char *p, const char *s) { while (*s) *p++ = *s++; return p; }

char *w_num(char *p, int v)
{
    char t[12];
    int n = 0;
    unsigned u = v < 0 ? 0u - (unsigned)v : (unsigned)v;
    if (v < 0) p = w_str(p, "−");
    do { t[n++] = (char)('0' + u % 10); u /= 10; } while (u);
    while (n) *p++ = t[--n];
    return p;
}

char *w_2(char *p, int v) { *p++ = (char)('0' + v / 10 % 10); *p++ = (char)('0' + v % 10); return p; }
char *w_hhmm(char *p, int m) { p = w_2(p, m / 60); *p++ = ':'; return w_2(p, m % 60); }

void fmt_hhmm(char *buf, int hour, int min) { *w_hhmm(buf, hour * 60 + min) = 0; }

void fmt_day(char *buf, int y, int m, int d, int weekday)
{
    char *p = buf;
    if (weekday) { p = w_str(p, DAY_3[civil_weekday(civil_days(y, m, d))]); *p++ = ' '; }
    p = w_num(p, d);
    *p++ = ' ';
    p = w_str(p, MONTH_3[m - 1]);
    *p = 0;
}

void fmt_date(char *buf, const DateTime *t) { fmt_day(buf, t->year, t->month, t->day, 1); }

char *w_in(char *p, u32 secs)
{
    u32 m = (secs + 59) / 60;
    if (m == 0) return w_str(p, "ahora");
    p = w_str(p, "dentro de ");
    if (m >= 2 * 1440) { p = w_num(p, (int)(m / 1440)); return w_str(p, " días"); }
    if (m >= 60) {
        p = w_num(p, (int)(m / 60));
        p = w_str(p, " h");
        if (m % 60) { *p++ = ' '; p = w_num(p, (int)(m % 60)); p = w_str(p, " min"); }
        return p;
    }
    p = w_num(p, (int)m);
    return w_str(p, " min");
}

int str_same(const char *a, const char *b)
{
    while (*a && *a == *b) { a++; b++; }
    return *a == *b;
}

int str_take(char *a, const char *b)
{
    int changed = !str_same(a, b);
    while ((*a++ = *b++) != 0) {}
    return changed;
}
