/* save.c — see save.h. */
#include "save.h"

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
    }
    int n = (int)(p - buf);
    p = put16(p, checksum(buf, n));
    return n + 2;
}

int save_unpack(SaveData *d, const u8 *buf)
{
    save_defaults(d);
    const u8 *p = buf;
    for (int i = 0; i < 4; i++) if (*p++ != MAGIC[i]) return 0;
    if (*p++ != SAVE_VERSION) return 0;
    SaveData t;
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
    }
    int n = (int)(p - buf);
    p = get16(p, &v);
    if (v != checksum(buf, n)) return 0;
    *d = t;
    return 1;
}
