/* nextring.c — see nextring.h. */
#include "nextring.h"

/* Their hours are whole minutes: looked for from one before, what is due in
 * this one is found. When the clock jumps that may be seen a second or two
 * after, by a console that has just been woken up for it. */
#define A_MINUTE 60
#define AN_HOUR 3600u

/* From when to look: from now; or from what has rung, if the clock was put
 * back after that. */
static u32 since(const NextRing *n, u32 now)
{
    return n->rung_to > now && n->rung_to - now < 2 * AN_HOUR ? n->rung_to : now;
}

/* What comes first of these: by the wall, after `from`; or, of the hour that
 * was skipped, what is yet to ring, the wall being an hour behind for it. */
static u32 first(const NextRing *n, u32 after, u32 behind)
{
    return n->skip && behind < n->skip_end && behind + (u32)n->skip < after ? behind + (u32)n->skip : after;
}

static u32 alarm_from(const NextRing *n, const Alarm *a, u32 from, u32 now)
{
    if (!a->used || !a->enabled) return NEVER;
    return first(n, alarm_next(a, from), n->skip ? alarm_next(a, now - (u32)n->skip) : NEVER);
}

/* One that does not come again says when it was. */
static u32 ahead(const Reminder *r, u32 now)
{
    u32 at = rem_ring_at(r, now);
    return at > now ? at : NEVER;
}

static u32 rem_from(const NextRing *n, const Reminder *r, u32 from, u32 now)
{
    if (!r->used || !r->rings || !r->timed) return NEVER;
    return first(n, ahead(r, from), n->skip ? ahead(r, now - (u32)n->skip) : NEVER);
}

u32 next_of(const NextRing *n, const Alarm *a, u32 now) { return alarm_from(n, a, since(n, now), now); }

static void find_alarm(NextRing *n, const Alarms *l, u32 now)
{
    n->alarm = -1;
    n->alarm_at = NEVER;
    for (int i = 0; i < MAX_ALARMS; i++) {
        u32 at = next_of(n, &l->a[i], now);
        if (at < n->alarm_at) { n->alarm_at = at; n->alarm = i; }
    }
}

static void find_rem(NextRing *n, const Reminders *l, u32 now)
{
    n->rem = -1;
    n->rem_at = NEVER;
    for (int i = 0; i < MAX_REMINDERS; i++) {
        u32 at = rem_from(n, &l->r[i], since(n, now), now);
        if (at < n->rem_at) { n->rem_at = at; n->rem = i; }
    }
}

/* The one-shots' arming, and the reminders that are long over. */
static int tidy(NextRing *n, Alarms *l, Reminders *r, u32 now)
{
    if (n->skip && now >= n->skip_end + (u32)n->skip) n->skip = 0;
    int changed = rems_purge(r, now);
    for (int i = 0; i < MAX_ALARMS; i++)
        if (l->a[i].used) changed |= alarm_since_when(&l->a[i], n->skip ? now - (u32)n->skip : since(n, now));
    return changed;
}

void next_forget(NextRing *n) { n->rung_to = 0; n->skip = 0; }

int next_find(NextRing *n, Alarms *l, Reminders *r, u32 now)
{
    n->rung_to = 0;
    int changed = tidy(n, l, r, now);
    find_alarm(n, l, now);
    find_rem(n, r, now);
    return changed;
}

int next_rang(NextRing *n, Alarms *l, Reminders *r, u32 now, int rem)
{
    if (rem) {
        /* Those of the same minute ring one after another: each has a name. */
        u32 at = n->rem_at;
        n->rung_to = at;
        for (int i = n->rem + 1; i < MAX_REMINDERS; i++)
            if (rem_from(n, &r->r[i], at - A_MINUTE, at - A_MINUTE) == at) { n->rem = i; return 0; }
        find_rem(n, r, now);
        return 0;
    }
    /* Alarms ring together, as one: those that were to ring once have. Not
     * if there is an hour of theirs in the one that was skipped yet. */
    u32 at = n->alarm_at;
    n->rung_to = at;
    for (int i = 0; i < MAX_ALARMS; i++) {
        Alarm *a = &l->a[i];
        if (alarm_from(n, a, at - A_MINUTE, at - A_MINUTE) != at) continue;
        if (!n->skip || alarm_next(a, now - (u32)n->skip) >= n->skip_end) alarm_rang(a, now);
    }
    tidy(n, l, r, now);
    find_alarm(n, l, now);
    /* A reminder of this minute is yet to ring. */
    if (n->rem_at > now) find_rem(n, r, now);
    return 1;
}

int next_jumped(NextRing *n, Alarms *l, Reminders *r, u32 now, const Place *p, int zone, int by)
{
    long long utc = (long long)now - zone * 60;
    n->skip = 0;
    if (by > 0 && place_offset_utc(p, utc - by) != zone) {
        n->skip = by;
        n->skip_end = (u32)(place_next_change(p, utc - by, utc) + zone * 60);
    }
    now -= A_MINUTE;
    int changed = tidy(n, l, r, now);
    find_alarm(n, l, now);
    find_rem(n, r, now);
    return changed;
}

u32 next_in(const NextRing *n, const Alarm *a, u32 now, const Place *p, int zone)
{
    u32 at = next_of(n, a, now), in = at - now;
    if (at == NEVER) return NEVER;
    long long utc = (long long)now - zone * 60, jump = place_next_change(p, utc, utc + in);
    int by = (place_offset_utc(p, jump) - zone) * 60;
    u32 to_it = (u32)(jump - utc), skips = by > 0 ? (u32)by : 0;
    if (!by || in < to_it) return in;
    /* After it: or in the hour that it skips, and then as far as it seems,
     * if there is not another first. */
    u32 after = alarm_next(a, now + to_it + skips - A_MINUTE) - now - (u32)by;
    return in < to_it + skips && in < after ? in : after;
}
