/* civil.c — see civil.h. */
#include "civil.h"

int civil_is_leap(int y) { return (y % 4 == 0 && y % 100 != 0) || y % 400 == 0; }

int civil_days_in_month(int y, int m)
{
    static const unsigned char D[12] = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
    return m == 2 && civil_is_leap(y) ? 29 : D[m - 1];
}

/* Howard Hinnant's days_from_civil, shifted so day 0 is 2000-01-01 (which
 * is day 10957 of the Unix epoch). Valid for years 0 onwards. */
int civil_days(int y, int m, int d)
{
    y -= m <= 2;
    int era = y / 400;
    int yoe = y - era * 400;
    int doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
    int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    return era * 146097 + doe - 719468 - 10957;
}

void civil_from_days(int z, int *y, int *m, int *d)
{
    z += 719468 + 10957;
    int era = z / 146097;
    int doe = z - era * 146097;
    int yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
    int doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    int mp = (5 * doy + 2) / 153;
    *d = doy - (153 * mp + 2) / 5 + 1;
    *m = mp < 10 ? mp + 3 : mp - 9;
    *y = yoe + era * 400 + (*m <= 2);
}

void history_from_days(int days, int *y, int *m, int *d)
{
    if (days >= -152384) { civil_from_days(days, y, m, d); return; }
    /* The same with a leap year every four, whose first of March of the year
     * nought was two days before the other's; from far enough back. */
    int z = days + 719468 + 10957 + 2 + 1461 * 5000;
    int era = z / 1461, doe = z - era * 1461;
    int yoe = (doe - doe / 1460) / 365;
    int doy = doe - 365 * yoe;
    int mp = (5 * doy + 2) / 153;
    *d = doy - (153 * mp + 2) / 5 + 1;
    *m = mp < 10 ? mp + 3 : mp - 9;
    *y = yoe + (era - 5000) * 4 + (*m <= 2);
}

/* 2000-01-01 was a Saturday. */
int civil_weekday(int days) { return (days % 7 + 7 + 6) % 7; }

u32 civil_to_secs(const DateTime *t)
{
    u32 days = (u32)civil_days(t->year, t->month, t->day);
    return days * 86400u + (u32)(t->hour * 3600 + t->min * 60 + t->sec);
}

void civil_from_secs(u32 s, DateTime *t)
{
    int days = (int)(s / 86400u);
    int sod = (int)(s % 86400u);
    civil_from_days(days, &t->year, &t->month, &t->day);
    t->hour = sod / 3600;
    t->min = sod / 60 % 60;
    t->sec = sod % 60;
    t->wday = civil_weekday(days);
}

int civil_valid(const DateTime *t)
{
    return t->year >= CIVIL_MIN_YEAR && t->year <= CIVIL_MAX_YEAR &&
           t->month >= 1 && t->month <= 12 &&
           t->day >= 1 && t->day <= civil_days_in_month(t->year, t->month) &&
           t->hour >= 0 && t->hour < 24 && t->min >= 0 && t->min < 60 &&
           t->sec >= 0 && t->sec < 60;
}

u32 civil_add_months(u32 secs, int months)
{
    DateTime t;
    civil_from_secs(secs, &t);
    int m = t.year * 12 + (t.month - 1) + months;
    if (m < CIVIL_MIN_YEAR * 12 || m > CIVIL_MAX_YEAR * 12 + 11) return secs;
    t.year = m / 12;
    t.month = m % 12 + 1;
    int dim = civil_days_in_month(t.year, t.month);
    if (t.day > dim) t.day = dim;
    return civil_to_secs(&t);
}

int civil_from_bcd(int b) { return (b >> 4) * 10 + (b & 15); }
int civil_to_bcd(int v) { return (v / 10) << 4 | v % 10; }
