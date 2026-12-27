/* reminder.c — see reminder.h. */
#include "reminder.h"

#define DAY 86400u

void rem_none(Reminder *r)
{
    static const Reminder z;
    *r = z;
}

void rem_new(Reminder *r, u16 id, int year, int month, int day, int minute)
{
    rem_none(r);
    r->used = 1;
    r->rings = 1;
    r->year = (u16)year;
    r->month = (u8)month;
    r->day = (u8)day;
    r->minute = (u16)minute;
    r->id = id;
}

static u32 at(int y, int m, int d, int minute)
{
    return (u32)civil_days(y, m, d) * DAY + (u32)minute * 60;
}

u32 rem_first(const Reminder *r) { return at(r->year, r->month, r->day, r->minute); }

int rem_occurs_on(const Reminder *r, int y, int m, int d)
{
    switch (r->repeat) {
    case REPEAT_YEARLY: return m == r->month && d == r->day && y >= r->year;
    case REPEAT_MONTHLY: return d == r->day && (y > r->year || (y == r->year && m >= r->month));
    case REPEAT_WEEKLY: {
        int days = civil_days(y, m, d) - civil_days(r->year, r->month, r->day);
        return days >= 0 && days % 7 == 0;
    }
    default: return y == r->year && m == r->month && d == r->day;
    }
}

u32 rem_next(const Reminder *r, u32 now)
{
    u32 first = rem_first(r);
    if (r->repeat == REPEAT_NEVER || first > now) return first;
    if (r->repeat == REPEAT_WEEKLY) {
        u32 weeks = (now - first) / (7 * DAY) + 1;
        return first + weeks * 7 * DAY;
    }
    for (int step = 1; step < 500; step++) {
        int y, m;
        if (r->repeat == REPEAT_YEARLY) { y = r->year + step; m = r->month; }
        else { int months = r->month - 1 + step; y = r->year + months / 12; m = months % 12 + 1; }
        if (y > CIVIL_MAX_YEAR) break;
        if (civil_days_in_month(y, m) < r->day) continue;
        u32 t = at(y, m, r->day, r->minute);
        if (t > now) return t;
    }
    return first;
}

u32 rem_ring_at(const Reminder *r, u32 now)
{
    u32 lead = (u32)r->lead * 60;
    return rem_next(r, now + lead) - lead;
}

int rems_next_ring(const Reminders *l, u32 now, u32 *when)
{
    int best = -1;
    u32 w = 0xFFFFFFFFu;
    for (int i = 0; i < MAX_REMINDERS; i++) {
        const Reminder *r = &l->r[i];
        if (!r->used || !r->rings) continue;
        u32 t = rem_ring_at(r, now);
        if (t > now && t < w) { w = t; best = i; }
    }
    if (when) *when = w;
    return best;
}

int rems_on_day(const Reminders *l, int y, int m, int d, int *out, int max)
{
    int n = 0;
    for (int i = 0; i < MAX_REMINDERS && n < max; i++) {
        const Reminder *r = &l->r[i];
        if (!r->used || !rem_occurs_on(r, y, m, d)) continue;
        int j = n;
        while (j > 0) {
            const Reminder *p = &l->r[out[j - 1]];
            if (p->minute < r->minute || (p->minute == r->minute && p->id < r->id)) break;
            out[j] = out[j - 1];
            j--;
        }
        out[j] = i;
        n++;
    }
    return n;
}

void rems_month(const Reminders *l, int y, int m, u32 *morning, u32 *evening)
{
    *morning = *evening = 0;
    int days = civil_days_in_month(y, m);
    for (int i = 0; i < MAX_REMINDERS; i++) {
        const Reminder *r = &l->r[i];
        if (!r->used) continue;
        for (int d = 1; d <= days; d++)
            if (rem_occurs_on(r, y, m, d)) {
                if (r->minute < 720) *morning |= 1u << (d - 1);
                else *evening |= 1u << (d - 1);
            }
    }
}

int rems_rings_between(const Reminders *l, u32 from, u32 span, u32 *out, int max)
{
    int n = 0;
    for (int i = 0; i < MAX_REMINDERS && n < max; i++) {
        const Reminder *r = &l->r[i];
        if (!r->used || !r->rings) continue;
        u32 t = rem_ring_at(r, from);
        if (t > from && t <= from + span) out[n++] = t;
    }
    return n;
}

int rems_purge(Reminders *l, u32 now)
{
    int any = 0;
    for (int i = 0; i < MAX_REMINDERS; i++) {
        Reminder *r = &l->r[i];
        if (r->used && r->repeat == REPEAT_NEVER && rem_first(r) + 366 * DAY < now) {
            r->used = 0;
            any = 1;
        }
    }
    return any;
}

u16 rems_next_id(const Reminders *l)
{
    u16 m = 0;
    for (int i = 0; i < MAX_REMINDERS; i++)
        if (l->r[i].used && l->r[i].id > m) m = l->r[i].id;
    return (u16)(m + 1);
}
