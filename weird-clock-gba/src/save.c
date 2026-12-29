/* save.c — see save.h. */
#include "save.h"
#include "dawn.h"
#include "mission.h"
#include "place.h"
#include "words.h"

static const u8 MAGIC[4] = {'W', 'C', 'L', 'K'};

static u8 *put8(u8 *p, u32 v) { *p++ = (u8)v; return p; }
static u8 *put16(u8 *p, u32 v) { p = put8(p, v); return put8(p, v >> 8); }
static u8 *put32(u8 *p, u32 v) { p = put16(p, v); return put16(p, v >> 16); }
static u8 *put48(u8 *p, ms_t v) { p = put32(p, (u32)v); return put16(p, (u32)(v >> 32)); }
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

/* A time: never below nothing. */
static const u8 *get48(const u8 *p, ms_t *v)
{
    u32 lo, hi;
    p = get32(p, &lo);
    p = get16(p, &hi);
    *v = (ms_t)lo | (ms_t)hi << 32;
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
    for (int i = 0; i < MAX_ALARMS; i++) alarm_none(&d->alarms.a[i]);
    for (int i = 0; i < MAX_REMINDERS; i++) rem_none(&d->reminders.r[i]);
    d->face = 0;
    d->digital_style = 0;
    d->place = PLACE_HOME;
    for (int i = 0; i < CITIES; i++) d->city[i] = NO_CITY;
    d->sun_civil = 0;
    d->hemi_view = 3;                              /* HEMI_HERE */
    d->rtc_zone = ZONE_UNKNOWN;
    d->theme = d->shape = d->hours24 = d->numerals = 0;
    d->motion = d->no_date = d->no_sky = 0;
    d->nap = d->dim = 0;
    d->night_from = 22;
    d->night_to = 7;
    d->chimes = d->bell = 0;
    d->hush = 1;
    d->tick = d->beep = d->flips = d->song = 1;
    d->no_rise = 0;
    d->lang = SPANISH;
    d->hours12 = 0;
    d->saver = d->look = d->ink = d->weight = d->no_ring = d->aside = 0;
    d->on_watch = 0;
    watches_clear(&d->watches);
}

#define LABEL_BYTES (LABEL_LEN * 2 + 1)

static u8 *put_label(u8 *p, const char *s)
{
    int i = 0;
    for (; i < LABEL_BYTES - 1 && s[i]; i++) *p++ = (u8)s[i];
    for (; i < LABEL_BYTES; i++) *p++ = 0;
    return p;
}

/* Where a reminder was in the older saves, and in it, its label. */
#define OLD_REMINDERS (4 + 1 + 4 + 4 + MAX_ALARMS * (4 + 2 * MAX_TIMES + 2 + 2 + 4 + 4 + LABEL_BYTES))
#define OLD_LABEL (5 + 4 * 2)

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
        p = put8(p, r->text);
        p = put8(p, r->timed);
        p = put16(p, r->read);
    }
    p = put8(p, d->face);
    p = put8(p, d->digital_style);
    p = put8(p, d->place < 256 ? d->place : PLACE_HOME);      /* where it was */
    p = put8(p, d->sun_civil);
    p = put8(p, d->hemi_view);
    p = put16(p, (u16)d->rtc_zone);
    p = put8(p, d->theme);
    p = put8(p, d->shape);
    p = put8(p, d->hours24);
    p = put8(p, d->numerals);
    p = put8(p, d->motion);
    p = put8(p, d->no_date);
    p = put8(p, d->no_sky);
    const Watches *w = &d->watches;
    p = put8(p, d->on_watch);
    p = put48(p, w->at);
    p = put8(p, (u32)(w->sw_running | w->cd_running << 1));
    p = put48(p, w->sw_ms);
    p = put48(p, w->sw_last);
    p = put32(p, (u32)w->cd_ms);
    p = put32(p, (u32)w->cd_total);
    p = put32(p, (u32)w->cheater_ms);
    p = put8(p, (u32)w->cheater_fade);
    p = put8(p, (u32)w->nlaps);
    for (int i = 0; i < w->nlaps; i++) {
        p = put48(p, w->laps[i].ms);
        p = put8(p, (u32)w->laps[i].fake);
        for (int h = 0; h < 3; h++) p = put16(p, w->laps[i].ang[h]);
    }
    p = put16(p, d->place);
    for (int i = 0; i < CITIES; i++) p = put16(p, d->city[i]);
    p = put8(p, d->nap);
    p = put8(p, d->dim);
    p = put8(p, d->night_from);
    p = put8(p, d->night_to);
    p = put8(p, d->chimes);
    p = put8(p, d->bell);
    p = put8(p, d->hush);
    p = put8(p, d->tick);
    p = put8(p, d->beep);
    p = put8(p, d->flips);
    p = put8(p, 0);                  /* there was a time when the last night of a year could be done without */
    for (int i = 0; i < MAX_ALARMS; i++) p = put8(p, d->alarms.a[i].sound);
    p = put8(p, d->no_rise);
    for (int i = 0; i < MAX_ALARMS; i++) p = put8(p, (u32)(d->alarms.a[i].dawn | d->alarms.a[i].mission << 4));
    p = put8(p, d->lang);
    p = put8(p, d->hours12);
    p = put8(p, d->saver);
    p = put8(p, d->look);
    p = put8(p, d->ink);
    p = put8(p, d->weight);
    p = put8(p, d->song);
    p = put8(p, d->no_ring);
    p = put8(p, d->aside);
    int n = (int)(p - buf);
    p = put16(p, checksum(buf, n));
    return n + 2;
}

/* Over the defaults, which is what an older version has of what it did not
 * know. */
static int unpack(SaveData *d, const u8 *buf)
{
    const u8 *p = buf;
    for (int i = 0; i < 4; i++) if (*p++ != MAGIC[i]) return 0;
    int version = *p++;
    if (version < 1 || version > SAVE_VERSION) return 0;
    u32 v;
    p = get32(p, &v); d->rtc_offset = (int)v;
    p = get32(p, &v); d->countdown_ms = v;
    for (int i = 0; i < MAX_ALARMS; i++) {
        Alarm *a = &d->alarms.a[i];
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
            Reminder *r = &d->reminders.r[i];
            p = get8(p, &v); r->used = (u8)v;
            p = get8(p, &v); r->rings = (u8)v;
            p = get8(p, &v); r->repeat = (u8)(v < REPEATS ? v : REPEAT_NEVER);
            p = get8(p, &v); r->month = (u8)(v >= 1 && v <= 12 ? v : 1);
            p = get8(p, &v); r->day = (u8)(v >= 1 && v <= 31 ? v : 1);
            p = get16(p, &v); r->year = (u16)(v >= CIVIL_MIN_YEAR && v <= CIVIL_MAX_YEAR ? v : CIVIL_MIN_YEAR);
            p = get16(p, &v); r->minute = (u16)(v % 1440);
            p = get16(p, &v); r->lead = (u16)v;
            p = get16(p, &v); r->id = (u16)v;
            r->timed = 1;
            if (version < 13) { p += LABEL_BYTES; continue; }
            p = get8(p, &v); r->text = (u8)(v <= NOTE_TEXTS ? v : 0);
            p = get8(p, &v); r->timed = v != 0;
            p = get16(p, &v); r->read = (u16)v;
        }
    if (version >= 3) {
        p = get8(p, &v); d->face = (u8)(v < FACES ? v : 0);
        p = get8(p, &v); d->digital_style = (u8)(v < 5 ? v : 0);
    }
    if (version >= 4) {
        p = get8(p, &v); d->place = (u16)(v < (u32)PLACE_COUNT ? v : PLACE_HOME);
        p = get8(p, &v); d->sun_civil = (u8)(v ? 1 : 0);
    }
    if (version >= 5) {
        p = get8(p, &v); d->hemi_view = (u8)(v < 4 ? v : 0);
    }
    if (version >= 6) {
        p = get16(p, &v); d->rtc_zone = (short)(u16)v;
        if (d->rtc_zone != ZONE_UNKNOWN && (d->rtc_zone < -840 || d->rtc_zone > 840)) d->rtc_zone = ZONE_UNKNOWN;
    }
    if (version >= 7) {
        p = get8(p, &v); d->theme = (u8)(v < 6 ? v : 0);
        p = get8(p, &v); d->shape = (u8)(v < 5 ? v : 0);
        p = get8(p, &v); d->hours24 = (u8)(v ? 1 : 0);
        p = get8(p, &v); d->numerals = (u8)(v < 3 ? v : 0);
    }
    if (version >= 8) {
        p = get8(p, &v); d->motion = (u8)(v < MOTIONS ? v : 0);
        p = get8(p, &v); d->no_date = (u8)(v ? 1 : 0);
        p = get8(p, &v); d->no_sky = (u8)(v ? 1 : 0);
    }
    if (version >= 9) {
        Watches *w = &d->watches;
        p = get8(p, &v); d->on_watch = (u8)(v < 4 ? v : 0);
        p = get48(p, &w->at);
        p = get8(p, &v); w->sw_running = (u8)(v & 1); w->cd_running = (u8)(v >> 1 & 1);
        p = get48(p, &w->sw_ms);
        p = get48(p, &w->sw_last);
        p = get32(p, &v); w->cd_ms = v <= A_DAY_MS ? v : 0;
        p = get32(p, &v); w->cd_total = v >= 1000 && v <= A_DAY_MS ? v : 1000;
        if (w->cd_total < w->cd_ms) w->cd_total = w->cd_ms;
        p = get32(p, &v); w->cheater_ms = v <= CHEATER_MS ? v : 0;
        p = get8(p, &v); w->cheater_fade = (int)(v <= 10 ? v : 0);
        p = get8(p, &v); w->nlaps = (int)(v <= MAX_LAPS ? v : 0);
        for (int i = 0; i < w->nlaps; i++) {
            p = get48(p, &w->laps[i].ms);
            p = get8(p, &v); w->laps[i].fake = v != 0;
            for (int h = 0; h < 3; h++) { p = get16(p, &v); w->laps[i].ang[h] = (u16)v; }
        }
        p = get16(p, &v); d->place = (u16)(v < (u32)PLACE_COUNT ? v : PLACE_HOME);
        int k = 0;
        for (int i = 0; i < CITIES; i++) { p = get16(p, &v); if (v < (u32)PLACE_COUNT) d->city[k++] = (u16)v; }
    }
    if (version >= 10) {
        p = get8(p, &v); d->nap = (u8)(v < NAPS ? v : 0);
        p = get8(p, &v); d->dim = (u8)(v < 3 ? v : 0);
        p = get8(p, &v); d->night_from = (u8)(v < 24 ? v : 22);
        p = get8(p, &v); d->night_to = (u8)(v < 24 ? v : 7);
        p = get8(p, &v); d->chimes = (u8)(v < CHIMES ? v : 0);
        p = get8(p, &v); d->bell = (u8)(v < BELLS ? v : 0);
        p = get8(p, &v); d->hush = (u8)(v < 3 ? v : 1);
        p = get8(p, &v); d->tick = (u8)(v ? 1 : 0);
        p = get8(p, &v); d->beep = (u8)(v < 3 ? v : 0);
        p = get8(p, &v); d->flips = (u8)(v ? 1 : 0);
        p = get8(p, &v);
        for (int i = 0; i < MAX_ALARMS; i++) {
            p = get8(p, &v);
            d->alarms.a[i].sound = (u8)(v < ALARM_SOUNDS ? v : 0);
        }
    }
    if (version >= 11) {
        p = get8(p, &v); d->no_rise = (u8)(v ? 1 : 0);
        for (int i = 0; i < MAX_ALARMS; i++) {
            p = get8(p, &v);
            d->alarms.a[i].dawn = (u8)((v & 15) < DAWNS ? v & 15 : 0);
            d->alarms.a[i].mission = (u8)(v >> 4 <= MISSION_LEVELS ? v >> 4 : 0);
        }
    }
    if (version >= 12) {
        p = get8(p, &v); d->lang = (u8)(v < LANGUAGES ? v : SPANISH);
        p = get8(p, &v); d->hours12 = (u8)(v ? 1 : 0);
    }
    if (version >= 13) {
        p = get8(p, &v); d->saver = (u8)(v ? 1 : 0);
        p = get8(p, &v); d->look = (u8)(v < LOOKS ? v : 0);
        p = get8(p, &v); d->ink = (u8)(v < INKS ? v : 0);
        p = get8(p, &v); d->weight = (u8)(v < 3 ? v : 0);
        p = get8(p, &v); d->song = (u8)(v ? 1 : 0);
        p = get8(p, &v); d->no_ring = (u8)(v ? 1 : 0);
        p = get8(p, &v); d->aside = (u8)(v < 3 ? v : 0);
    } else {
        /* It came silent, all of it, and now it does not: whoever had never
         * touched them has them as they come. */
        if (!d->tick && !d->beep && !d->flips) d->tick = d->beep = d->flips = 1;
        /* The Lumitime was an orange lamp; the lamp is an ink now. */
        if (d->digital_style == 4) d->ink = INKS - 1;
        /* And there were no alarms to begin with. */
        alarm_examples(&d->alarms, d->lang);
    }
    if (d->digital_style == 4) d->digital_style = 0;
    int n = (int)(p - buf);
    p = get16(p, &v);
    return v == checksum(buf, n);
}

int save_unpack(SaveData *d, const u8 *buf)
{
    save_defaults(d);
    if (!unpack(d, buf)) { save_defaults(d); return 0; }
    /* What the reminders were called goes to where the notes' texts are. */
    if (buf[4] >= 2 && buf[4] < 13)
        for (int i = 0; i < MAX_REMINDERS; i++) {
            char label[LABEL_BYTES];
            get_label(buf + OLD_REMINDERS + i * (OLD_LABEL + LABEL_BYTES) + OLD_LABEL, label);
            if (!d->reminders.r[i].used || !label[0]) continue;
            d->reminders.r[i].text = (u8)(i + 1);
            note_store(i + 1, label);
        }
    return 1;
}

int save_load(Kept *k, SaveData *d, u8 *buf, void (*read)(unsigned at, u8 *buf, int n))
{
    u8 number[2];
    for (unsigned i = 0; i < 2; i++) read(i * SAVE_SLOT + SAVE_BYTES, &number[i], 1);
    unsigned last = (s8)(number[1] - number[0]) > 0;
    for (unsigned i = 0; i < 2; i++) {
        unsigned slot = last ^ i;
        read(slot * SAVE_SLOT, buf, SAVE_BYTES);
        *k = (Kept){(u8)slot, number[slot]};
        if (save_unpack(d, buf)) return 1;
    }
    *k = (Kept){1, 0};
    return 0;
}

void save_store(Kept *k, const SaveData *d, u8 *buf, void (*write)(unsigned at, const u8 *buf, int n))
{
    static const u8 NONE = 0;
    *k = (Kept){!k->slot, (u8)(k->number + 1)};
    unsigned at = k->slot * SAVE_SLOT;
    int n = save_pack(d, buf);
    /* It is not one until all of it is there, nor the last until it is one. */
    write(at, &NONE, 1);
    write(at + 1, buf + 1, n - 1);
    write(at, buf, 1);
    write(at + SAVE_BYTES, &k->number, 1);
}
