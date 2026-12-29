/* alarm.c — see alarm.h. */
#include "alarm.h"
#include "civil.h"

#define DAY 86400u

void alarm_none(Alarm *a)
{
    static const Alarm z;
    *a = z;
}

void alarm_new(Alarm *a, u16 id, int minute_of_day)
{
    alarm_none(a);
    a->used = 1;
    a->enabled = 1;
    a->days = ALL_DAYS;
    a->ntimes = 1;
    a->times[0] = (u16)minute_of_day;
    a->snooze = 5;
    a->id = id;
}

int alarm_once(const Alarm *a) { return a->days == 0; }

int alarm_rings_on(const Alarm *a, int wday)
{
    return alarm_once(a) || (a->days >> wday & 1);
}

int alarm_all_times(const Alarm *a, u16 out[MAX_TIMES])
{
    int n = 0;
    for (int i = 0; i < a->ntimes && i < MAX_TIMES; i++) {
        u16 t = a->times[i];
        int j = n;
        int dup = 0;
        for (int k = 0; k < n; k++) dup |= out[k] == t;
        if (dup) continue;
        while (j > 0 && out[j - 1] > t) { out[j] = out[j - 1]; j--; }
        out[j] = t;
        n++;
    }
    return n;
}

u32 alarm_next_of(const Alarm *a, int m, u32 now)
{
    u32 at = now - now % DAY + (u32)m * 60;
    if (at <= now + 1) at += DAY;
    for (int guard = 0; guard < 8 && !alarm_rings_on(a, civil_weekday((int)(at / DAY))); guard++)
        at += DAY;
    return at;
}

static u32 soonest(const Alarm *a, u32 now)
{
    u16 t[MAX_TIMES];
    int n = alarm_all_times(a, t);
    u32 best = NEVER;
    for (int i = 0; i < n; i++) {
        u32 at = alarm_next_of(a, t[i], now);
        if (at < best) best = at;
    }
    return best;
}

u32 alarm_next(const Alarm *a, u32 now)
{
    u32 s = soonest(a, now);
    if (s != a->skipped) return s;
    /* Let off: asked again from a moment after it. */
    return soonest(a, s + 1);
}

int alarm_left(const Alarm *a, u32 now, u32 out[MAX_TIMES])
{
    u16 t[MAX_TIMES];
    int n = alarm_all_times(a, t), k = 0;
    for (int i = 0; i < n; i++) {
        u32 at = alarm_next_of(a, t[i], a->armed);
        if (at > now + 1) out[k++] = at;
    }
    return k;
}

#define MISSED 600u

int alarm_since_when(Alarm *a, u32 now)
{
    u32 left[MAX_TIMES], since;
    if (!alarm_once(a) || !a->enabled) since = 0;
    else if (alarm_left(a, now - MISSED, left) == 0) since = now;
    else if (a->armed > now) since = now;      /* the clock was put back */
    else since = a->armed;
    if (since == a->armed) return 0;
    a->armed = since;
    return 1;
}

void alarm_rang(Alarm *a, u32 now)
{
    u32 left[MAX_TIMES];
    if (!alarm_once(a) || !a->enabled) return;
    if (alarm_left(a, now, left)) return;
    a->enabled = 0;
    a->armed = 0;
}

void alarm_switch(Alarm *a, int on, u32 now)
{
    a->enabled = (u8)on;
    a->skipped = 0;
    a->armed = 0;
    if (on) alarm_since_when(a, now);
}

void alarm_skip_next(Alarm *a, u32 now)
{
    alarm_switch(a, 1, now);
    a->skipped = alarm_next(a, now);
}

int alarm_skipping(const Alarm *a, u32 now) { return a->skipped > now; }

/* ---- the list ---------------------------------------------------------- */

static int first_minute(const Alarm *a)
{
    u16 t[MAX_TIMES];
    alarm_all_times(a, t);
    return t[0];
}

int alarms_sorted(const Alarms *l, int order[MAX_ALARMS])
{
    int n = 0;
    for (int i = 0; i < MAX_ALARMS; i++) {
        if (!l->a[i].used) continue;
        const Alarm *x = &l->a[i];
        int j = n;
        while (j > 0) {
            const Alarm *y = &l->a[order[j - 1]];
            int fx = first_minute(x), fy = first_minute(y);
            if (fy < fx || (fy == fx && y->id < x->id)) break;
            order[j] = order[j - 1];
            j--;
        }
        order[j] = i;
        n++;
    }
    return n;
}

int alarms_rings_between(const Alarms *l, u32 from, u32 span, u32 now, u32 *out, int max)
{
    int k = 0;
    for (int i = 0; i < MAX_ALARMS; i++) {
        const Alarm *a = &l->a[i];
        if (!a->used || !a->enabled) continue;
        u32 r[MAX_TIMES];
        int n;
        if (alarm_once(a)) n = alarm_left(a, now, r);
        else {
            u16 t[MAX_TIMES];
            n = alarm_all_times(a, t);
            int m = 0;
            for (int j = 0; j < n; j++) {
                u32 at = alarm_next_of(a, t[j], from);
                if (at != a->skipped) r[m++] = at;
            }
            n = m;
        }
        for (int j = 0; j < n && k < max; j++)
            if (r[j] > from && r[j] <= from + span) out[k++] = r[j];
    }
    return k;
}

u16 alarms_next_id(const Alarms *l)
{
    u16 m = 0;
    for (int i = 0; i < MAX_ALARMS; i++)
        if (l->a[i].used && l->a[i].id > m) m = l->a[i].id;
    return (u16)(m + 1);
}

void alarm_examples(Alarms *l, int language)
{
    static const struct {
        const char *label[2];
        u16 minute;
        u8 days, snooze, limit, sound, dawn, mission;
    } EXAMPLES[] = {
        {{"Despertar", "Wake up"}, 9 * 60 + 30, WEEKDAYS, 5, 5, SOUND_DIGITAL, 2, 1},
        {{"Finde", "Weekend"}, 10 * 60, WEEKENDS, 15, 1, SOUND_BELLS, 4, 0},
        {{"Gimnasio", "Gym"}, 17 * 60, WEEKDAYS, 0, 0, SOUND_DIGITAL, 0, 0},
        {{"Evento único", "One time"}, 18 * 60, 0, 5, 0, SOUND_BELLS, 0, 0},
        {{"Basura", "Trash"}, 21 * 60, 1 << 2 | 1 << 5, 0, 0, SOUND_DIGITAL, 0, 0},
    };
    for (int k = 0, i = 0; k < (int)(sizeof EXAMPLES / sizeof *EXAMPLES); k++) {
        while (i < MAX_ALARMS && l->a[i].used) i++;
        if (i == MAX_ALARMS) return;
        Alarm *a = &l->a[i];
        alarm_new(a, alarms_next_id(l), EXAMPLES[k].minute);
        a->enabled = 0;
        a->days = EXAMPLES[k].days;
        a->snooze = EXAMPLES[k].snooze;
        a->snooze_limit = EXAMPLES[k].limit;
        a->sound = EXAMPLES[k].sound;
        a->dawn = EXAMPLES[k].dawn;
        a->mission = EXAMPLES[k].mission;
        const char *s = EXAMPLES[k].label[language != 0];
        for (int n = 0; (a->label[n] = s[n]) != 0; n++) {}
    }
}
