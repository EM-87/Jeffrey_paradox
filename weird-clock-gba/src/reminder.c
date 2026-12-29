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

/* Those of the whole day go before those with an hour. */
static int order_of(const Reminder *r) { return r->timed ? r->minute : -1; }

int rems_on_day(const Reminders *l, int y, int m, int d, int *out, int max)
{
    int n = 0;
    for (int i = 0; i < MAX_REMINDERS && n < max; i++) {
        const Reminder *r = &l->r[i];
        if (!r->used || !rem_occurs_on(r, y, m, d)) continue;
        int j = n;
        while (j > 0) {
            const Reminder *p = &l->r[out[j - 1]];
            if (order_of(p) < order_of(r) || (order_of(p) == order_of(r) && p->id < r->id)) break;
            out[j] = out[j - 1];
            j--;
        }
        out[j] = i;
        n++;
    }
    return n;
}

void rems_days(const Reminders *l, int first, int n, u32 *morning, u32 *evening, u32 *whole)
{
    *morning = *evening = *whole = 0;
    for (int k = 0; k < n; k++) {
        int y, m, d;
        civil_from_days(first + k, &y, &m, &d);
        for (int i = 0; i < MAX_REMINDERS; i++) {
            const Reminder *r = &l->r[i];
            if (r->used && rem_occurs_on(r, y, m, d)) *(!r->timed ? whole : r->minute < 720 ? morning : evening) |= 1u << k;
        }
    }
}

int rems_rings_between(const Reminders *l, u32 from, u32 span, u32 *out, int max)
{
    int n = 0;
    for (int i = 0; i < MAX_REMINDERS && n < max; i++) {
        const Reminder *r = &l->r[i];
        if (!r->used || !r->rings || !r->timed) continue;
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

/* ---- what they say --------------------------------------------------------- */

static void nothing(int text, char out[NOTE_BYTES]) { (void)text; out[0] = 0; }
static void nowhere(int text, const char *s) { (void)text; (void)s; }
void (*note_fetch)(int text, char out[NOTE_BYTES]) = nothing;
void (*note_store)(int text, const char *s) = nowhere;

void note_text(const Reminder *r, char out[NOTE_BYTES])
{
    out[0] = 0;
    if (r->text && r->text <= NOTE_TEXTS) note_fetch(r->text, out);
    out[NOTE_BYTES - 1] = 0;
}

int rems_free_text(const Reminders *l)
{
    for (int k = 1; k <= NOTE_TEXTS; k++) {
        int i = 0;
        while (i < MAX_REMINDERS && !(l->r[i].used && l->r[i].text == k)) i++;
        if (i == MAX_REMINDERS) return k;
    }
    return 0;                        /* there is always one */
}

int rems_unread(const Reminders *l, int y, int m, int d)
{
    int idx[MAX_REMINDERS], n = rems_on_day(l, y, m, d, idx, MAX_REMINDERS), day = civil_days(y, m, d) + 1;
    for (int i = 0; i < n; i++) if (l->r[idx[i]].read != day) return idx[i];
    return -1;
}

void rem_put_away(Reminder *r, int y, int m, int d) { r->read = (u16)(civil_days(y, m, d) + 1); }
