/* words.c — see words.h. */
#include "words.h"

int lang, hours12;

const char *const DAY_3[LANGUAGES][7] = {
    {"dom", "lun", "mar", "mié", "jue", "vie", "sáb"}, {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"}};
const char *const DAY_NAMES[LANGUAGES][7] = {
    {"domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"},
    {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"}};
const char *const MONTH_3[LANGUAGES][12] = {
    {"ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"},
    {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"}};
const char *const MONTH_NAMES[LANGUAGES][12] = {
    {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
     "agosto", "septiembre", "octubre", "noviembre", "diciembre"},
    {"January", "February", "March", "April", "May", "June", "July",
     "August", "September", "October", "November", "December"}};
const char *const DAY_LETTER[LANGUAGES][7] = {
    {"L", "M", "X", "J", "V", "S", "D"}, {"M", "T", "W", "T", "F", "S", "S"}};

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

char *w_figures(char *p, int m)
{
    p = hours12 ? w_num(p, (m / 60 + 11) % 12 + 1) : w_2(p, m / 60);
    *p++ = ':';
    return w_2(p, m % 60);
}

char *w_hour(char *p, int m)
{
    p = w_figures(p, m);
    return hours12 ? w_str(w_str(p, " "), HALF_OF(m)) : p;
}

char *w_date(char *p, int wday, int m, int d)
{
    if (wday >= 0) { p = w_str(p, DAY_3[lang][wday]); *p++ = ' '; }
    p = w_num(p, d);
    *p++ = ' ';
    return w_str(p, MONTH_3[lang][m - 1]);
}

char *w_year(char *p, int y)
{
    return y > 0 ? w_num(p, y) : w_str(w_num(p, 1 - y), T(" a. C.", " BC"));
}

void fmt_day(char *buf, int y, int m, int d, int weekday)
{
    *w_date(buf, weekday ? civil_weekday(civil_days(y, m, d)) : -1, m, d) = 0;
}

void fmt_date(char *buf, const DateTime *t) { fmt_day(buf, t->year, t->month, t->day, 1); }

char *w_in(char *p, u32 secs, int brief)
{
    u32 m = (secs + 59) / 60;
    if (m == 0) return w_str(p, T("ahora", "now"));
    p = w_str(p, brief ? T("en ", "in ") : T("dentro de ", "in "));
    if (m >= 2 * 1440) { p = w_num(p, (int)(m / 1440)); return w_str(p, T(" días", " days")); }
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
