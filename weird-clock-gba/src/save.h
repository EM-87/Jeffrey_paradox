/* save.h — what the cartridge keeps with the power off, packed byte by
 * byte (the SRAM is eight bits wide) behind a magic and a checksum, so a
 * blank or foreign save reads as nothing rather than as nonsense.
 *
 * Saved when something changes, never every second (PLAN.md, "Guardado").
 */
#ifndef SAVE_H
#define SAVE_H

#include "alarm.h"
#include "reminder.h"

/* 1: the alarms without labels. 2: labels, and the reminders. 3: which
 * face the clock card wears, and the digital one's mechanism. 4: the place
 * (place.h), and whether the sundial casts the official hour's shadow. 5:
 * the hemisphere's view. 6: the offset the RTC's local time is in. 7: the
 * dial's theme, shape, hours and numerals (settings.h). A
 * save of an older version is read, and written back as the new one. */
#define SAVE_VERSION 7
#define FACES 5
#define ZONE_UNKNOWN (-32768)
#define SAVE_BYTES 2560

typedef struct {
    int rtc_offset;          /* seconds the chip is off by, if it could not be written */
    u32 countdown_ms;        /* the countdown's last length chosen */
    Alarms alarms;
    Reminders reminders;
    u8 face;                 /* 0 the hands, 1 digital, 2 the sundial, 3 the earth, 4 the orrery */
    u8 digital_style;        /* DS_* (digital.h) */
    u8 place;                /* PLACES[] (place.h) */
    u8 sun_civil;            /* the sundial's blue shadow */
    u8 hemi_view;            /* HEMI_* (hemisphere.h) */
    short rtc_zone;          /* minutes east of UTC the RTC keeps; ZONE_UNKNOWN */
    u8 theme, shape, hours24, numerals;   /* the dial (settings.h) */
} SaveData;

void save_defaults(SaveData *d);
/* Into buf (SAVE_BYTES); returns the length used. */
int save_pack(const SaveData *d, u8 *buf);
/* From buf: 1 if it was a save of ours, else d gets the defaults. */
int save_unpack(SaveData *d, const u8 *buf);

#endif
