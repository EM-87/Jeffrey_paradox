/* mksav.c — a save for the bench to start with (sav=), as the program would
 * have left it with these things set:
 *
 *   mksav OUT NAME=VALUE...
 *
 * place= and city= (up to four) take a place by its name in Spanish, as it is
 * written in the program, and there as in a label a _ is a space; the numbers
 * are save.h's. alarm=HHMM is one more alarm, of every day, and what follows
 * is that one's: label= days= dawn= mission= snooze= sound=; and
 * rem=YYYYMMDDHHMM one more reminder, with its label=. */
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "../../src/place.h"
#include "../../src/save.h"

#define OF(name) {#name, offsetof(SaveData, name)}
static const struct { const char *name; size_t at; } BYTES[] = {
    OF(face), OF(digital_style), OF(sun_civil), OF(hemi_view), OF(theme), OF(shape), OF(hours24), OF(numerals),
    OF(motion), OF(no_date), OF(no_sky), OF(nap), OF(dim), OF(night_from), OF(night_to), OF(chimes), OF(bell),
    OF(hush), OF(tick), OF(beep), OF(flips), OF(no_party), OF(no_rise), OF(lang), OF(hours12),
};
#define THE(name) {#name, offsetof(Alarm, name)}
static const struct { const char *name; size_t at; } ALARM[] = {THE(days), THE(dawn), THE(mission), THE(snooze), THE(sound)};

static u16 place_named(const char *name)
{
    for (int i = 0; i < PLACE_COUNT; i++) if (!strcmp(PLACES[i].names[SPANISH], name)) return (u16)i;
    fprintf(stderr, "no place is called %s\n", name);
    exit(1);
}

int main(int argc, char **argv)
{
    static u8 buf[32768];
    static SaveData d;
    int cities = 0, alarms = 0, rems = 0;
    char *label = 0;
    save_defaults(&d);
    for (int i = 2; i < argc; i++) {
        char *v = strchr(argv[i], '=');
        int known = 0;
        if (v) *v++ = 0;
        for (char *p = v; p && *p; p++) if (*p == '_') *p = ' ';
        if (v && !strcmp(argv[i], "place")) { d.place = place_named(v); continue; }
        if (v && !strcmp(argv[i], "city") && cities < CITIES) { d.city[cities++] = place_named(v); continue; }
        if (v && !strcmp(argv[i], "alarm") && alarms < MAX_ALARMS) {
            int at = atoi(v);
            alarm_new(&d.alarms.a[alarms], (u16)(alarms + 1), at / 100 * 60 + at % 100);
            d.alarms.a[alarms].days = 127;
            label = d.alarms.a[alarms++].label;
            continue;
        }
        if (v && !strcmp(argv[i], "rem") && rems < MAX_REMINDERS) {
            long long at = atoll(v);
            Reminder *r = &d.reminders.r[rems++];
            rem_new(r, (u16)rems, (int)(at / 100000000), (int)(at / 1000000 % 100), (int)(at / 10000 % 100), (int)(at / 100 % 100 * 60 + at % 100));
            label = r->label;
            continue;
        }
        for (unsigned k = 0; v && k < sizeof BYTES / sizeof *BYTES; k++)
            if (!strcmp(argv[i], BYTES[k].name)) { *((u8 *)&d + BYTES[k].at) = (u8)atoi(v); known = 1; }
        for (unsigned k = 0; v && alarms && k < sizeof ALARM / sizeof *ALARM; k++)
            if (!strcmp(argv[i], ALARM[k].name)) { *((u8 *)&d.alarms.a[alarms - 1] + ALARM[k].at) = (u8)atoi(v); known = 1; }
        if (v && label && !strcmp(argv[i], "label") && strlen(v) <= LABEL_LEN) {
            strcpy(label, v);
            known = 1;
        }
        if (!known) { fprintf(stderr, "what is %s?\n", argv[i]); return 1; }
    }
    if (argc < 2) return 2;
    memset(buf, 0xFF, sizeof buf);
    save_pack(&d, buf);
    FILE *f = fopen(argv[1], "wb");
    if (!f || fwrite(buf, 1, sizeof buf, f) != sizeof buf || fclose(f)) { perror(argv[1]); return 1; }
    return 0;
}
