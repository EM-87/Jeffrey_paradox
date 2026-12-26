/* save.c — see save.h. */
#include "save.h"
#include "place.h"

static const u8 MAGIC[4] = {'W', 'C', 'L', 'K'};

static u8 *put8(u8 *p, u32 v) { *p++ = (u8)v; return p; }
static u8 *put16(u8 *p, u32 v) { p = put8(p, v); return put8(p, v >> 8); }
static u8 *put32(u8 *p, u32 v) { p = put16(p, v); return put16(p, v >> 16); }
static const u8 *get8(const u8 *p, u32 *v) { *v = *p++; return p; }
static const u8 *get16(const u8 *p, u32 *v) { *v = (u32)p[0] | (u32)p[1] << 8; return p + 2; }
static const u8 *get32(const u8 *p, u32 *v)
{
    u32 lo, hi;
    p = get16(p, &lo);
    p = get16(p, &hi);
    *v = lo | hi << 16;
    return p;
}

static u32 checksum(const u8 *b, int n)
{
    u32 s = 0x5A5A;
    for (int i = 0; i < n; i++) s = (s * 31 + b[i]) & 0xFFFF;
    return s;
}

void save_defaults(SaveData *d)
{
    d->rtc_offset = 0;
    d->countdown_ms = 5 * 60000;
    for (int i = 0; i < MAX_ALARMS; i++) d->alarms.a[i].used = 0;
    for (int i = 0; i < MAX_REMINDERS; i++) d->reminders.r[i].used = 0;
    d->face = 0;
    d->digital_style = 0;
    d->place = PLACE_HOME;
    d->sun_civil = 0;
    d->hemi_view = 0;
    d->rtc_zone = ZONE_UNKNOWN;
    d->theme = d->shape = d->hours24 = d->numerals = 0;
}

#define LABEL_BYTES (LABEL_LEN * 2 + 1)

static u8 *put_label(u8 *p, const char *s)
{
    int i = 0;
    for (; i < LABEL_BYTES - 1 && s[i]; i++) *p++ = (u8)s[i];
    for (; i < LABEL_BYTES; i++) *p++ = 0;
    return p;
}

static const u8 *get_label(const u8 *p, char *s)
{
    for (int i = 0; i < LABEL_BYTES; i++) s[i] = (char)p[i];
    s[LABEL_BYTES - 1] = 0;
    return p + LABEL_BYTES;
}

int save_pack(const SaveData *d, u8 *buf)
{
    u8 *p = buf;
    for (int i = 0; i < 4; i++) p = put8(p, MAGIC[i]);
    p = put8(p, SAVE_VERSION);
    p = put32(p, (u32)d->rtc_offset);
    p = put32(p, d->countdown_ms);
    for (int i = 0; i < MAX_ALARMS; i++) {
        const Alarm *a = &d->alarms.a[i];
        p = put8(p, a->used);
        p = put8(p, a->enabled);
        p = put8(p, a->days);
        p = put8(p, a->ntimes);
        for (int k = 0; k < MAX_TIMES; k++) p = put16(p, a->times[k]);
        p = put8(p, a->snooze);
        p = put8(p, a->snooze_limit);
        p = put16(p, a->id);
        p = put32(p, a->skipped);
        p = put32(p, a->armed);
        p = put_label(p, a->label);
    }
    for (int i = 0; i < MAX_REMINDERS; i++) {
        const Reminder *r = &d->reminders.r[i];
        p = put8(p, r->used);
        p = put8(p, r->rings);
        p = put8(p, r->repeat);
        p = put8(p, r->month);
        p = put8(p, r->day);
        p = put16(p, r->year);
        p = put16(p, r->minute);
        p = put16(p, r->lead);
        p = put16(p, r->id);
        p = put_label(p, r->label);
    }
    p = put8(p, d->face);
    p = put8(p, d->digital_style);
    p = put8(p, d->place);
    p = put8(p, d->sun_civil);
    p = put8(p, d->hemi_view);
    p = put16(p, (u16)d->rtc_zone);
    p = put8(p, d->theme);
    p = put8(p, d->shape);
    p = put8(p, d->hours24);
    p = put8(p, d->numerals);
    int n = (int)(p - buf);
    p = put16(p, checksum(buf, n));
    return n + 2;
}

int save_unpack(SaveData *d, const u8 *buf)
{
    save_defaults(d);
    const u8 *p = buf;
    for (int i = 0; i < 4; i++) if (*p++ != MAGIC[i]) return 0;
    int version = *p++;
    if (version < 1 || version > SAVE_VERSION) return 0;
    static SaveData t;
    save_defaults(&t);
    u32 v;
    p = get32(p, &v); t.rtc_offset = (int)v;
    p = get32(p, &v); t.countdown_ms = v;
    for (int i = 0; i < MAX_ALARMS; i++) {
        Alarm *a = &t.alarms.a[i];
        p = get8(p, &v); a->used = (u8)v;
        p = get8(p, &v); a->enabled = (u8)v;
        p = get8(p, &v); a->days = (u8)(v & ALL_DAYS);
        p = get8(p, &v); a->ntimes = (u8)(v < 1 ? 1 : v > MAX_TIMES ? MAX_TIMES : v);
        for (int k = 0; k < MAX_TIMES; k++) { p = get16(p, &v); a->times[k] = (u16)(v % 1440); }
        p = get8(p, &v); a->snooze = (u8)v;
        p = get8(p, &v); a->snooze_limit = (u8)v;
        p = get16(p, &v); a->id = (u16)v;
        p = get32(p, &a->skipped);
        p = get32(p, &a->armed);
        if (version >= 2) p = get_label(p, a->label);
        else a->label[0] = 0;
    }
    if (version >= 2)
        for (int i = 0; i < MAX_REMINDERS; i++) {
            Reminder *r = &t.reminders.r[i];
            p = get8(p, &v); r->used = (u8)v;
            p = get8(p, &v); r->rings = (u8)v;
            p = get8(p, &v); r->repeat = (u8)(v < REPEATS ? v : REPEAT_NEVER);
            p = get8(p, &v); r->month = (u8)(v >= 1 && v <= 12 ? v : 1);
            p = get8(p, &v); r->day = (u8)(v >= 1 && v <= 31 ? v : 1);
            p = get16(p, &v); r->year = (u16)(v >= CIVIL_MIN_YEAR && v <= CIVIL_MAX_YEAR ? v : CIVIL_MIN_YEAR);
            p = get16(p, &v); r->minute = (u16)(v % 1440);
            p = get16(p, &v); r->lead = (u16)v;
            p = get16(p, &v); r->id = (u16)v;
            p = get_label(p, r->label);
        }
    if (version >= 3) {
        p = get8(p, &v); t.face = (u8)(v < FACES ? v : 0);
        p = get8(p, &v); t.digital_style = (u8)(v < 16 ? v : 0);
    }
    if (version >= 4) {
        p = get8(p, &v); t.place = (u8)(v < (u32)PLACE_COUNT ? v : PLACE_HOME);
        p = get8(p, &v); t.sun_civil = (u8)(v ? 1 : 0);
    }
    if (version >= 5) {
        p = get8(p, &v); t.hemi_view = (u8)(v < 3 ? v : 0);
    }
    if (version >= 6) {
        p = get16(p, &v); t.rtc_zone = (short)(u16)v;
        if (t.rtc_zone != ZONE_UNKNOWN && (t.rtc_zone < -840 || t.rtc_zone > 840)) t.rtc_zone = ZONE_UNKNOWN;
    }
    if (version >= 7) {
        p = get8(p, &v); t.theme = (u8)(v < 6 ? v : 0);
        p = get8(p, &v); t.shape = (u8)(v < 5 ? v : 0);
        p = get8(p, &v); t.hours24 = (u8)(v ? 1 : 0);
        p = get8(p, &v); t.numerals = (u8)(v < 3 ? v : 0);
    }
    int n = (int)(p - buf);
    p = get16(p, &v);
    if (v != checksum(buf, n)) return 0;
    *d = t;
    return 1;
}
