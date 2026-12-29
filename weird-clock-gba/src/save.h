/* save.h — what the cartridge keeps with the power off, packed byte by
 * byte (the SRAM is eight bits wide) behind a magic and a checksum, so a
 * blank or foreign save reads as nothing rather than as nonsense.
 *
 * Saved when something changes, never every second (PLAN.md, "Guardado").
 */
#ifndef SAVE_H
#define SAVE_H

#include "alarm.h"
#include "chrono.h"
#include "reminder.h"

/* 1: the alarms without labels. 2: labels, and the reminders. 3: which
 * face the clock card wears, and the digital one's mechanism. 4: the place
 * (place.h), and whether the sundial casts the official hour's shadow. 5:
 * the hemisphere's view. 6: the offset the RTC's local time is in. 7: the
 * dial's theme, shape, hours and numerals (settings.h). 8: how its second
 * hand goes, and whether it has the date and the sky's glyph. 9: the
 * stopwatch and the countdown, which go on with the console off, the place
 * as one of more than 256, and the other cities. 10: what it does by night,
 * when it sleeps by itself, all that sounds, and what each alarm sounds
 * like. 11: each alarm's dawn and mission, and whether they are loud from
 * the start. 12: the language, and the hours out of twelve. 13: the battery
 * saver, the light and dark looks, the digits' colour and weight, what the
 * planets sing, the earth without its hours and where a face stands; and the
 * reminders are notes, whose texts are elsewhere, that may have no hour and
 * have been read or not. A save of an older version is read, and written
 * back as the new one. */
#define SAVE_VERSION 13
#define FACES 6
#define ZONE_UNKNOWN (-32768)
/* A jump on the second, as quartz; eight beats a second, as a mechanical
 * calibre's 28,800 an hour; or gliding (ClockView.SecondMotion). */
enum { MOTION_TICK, MOTION_CALIBRE, MOTION_SMOOTH, MOTIONS };
#define SAVE_BYTES 3072
enum { CHIME_NONE, CHIME_HOURS, CHIME_HALVES, CHIME_QUARTERS, CHIMES };
enum { BELL_COUNT, BELL_SHIP, BELL_GONG, BELL_BEEP, BELL_HORN, BELLS };
#define NAPS 5
enum { LOOK_AUTO, LOOK_DARK, LOOK_LIGHT, LOOKS };
#define INKS 5
/* The cities whose time is shown beside this one's (WorldClocks). */
#define CITIES 4
#define NO_CITY 0xFFFF

typedef struct {
    int rtc_offset;          /* seconds the chip is off by, if it could not be written */
    u32 countdown_ms;        /* the countdown's last length chosen */
    Alarms alarms;
    Reminders reminders;
    u8 face;                 /* 0 the hands, 1 digital, 2 the sundial, 3 the earth, 4 the orrery, 5 the Moon */
    u8 digital_style;        /* DS_* (digital.h) */
    u16 place;               /* PLACES[] (place.h) */
    u16 city[CITIES];        /* and other cities, from the first; or NO_CITY */
    u8 sun_civil;            /* the sundial's blue shadow */
    u8 hemi_view;            /* HEMI_* (hemisphere.h) */
    short rtc_zone;          /* minutes east of UTC the RTC keeps; ZONE_UNKNOWN */
    u8 theme, shape, hours24, numerals;   /* the dial (settings.h) */
    u8 motion;               /* how its second hand goes: MOTION_* */
    u8 no_date, no_sky;      /* without the date; without the sun and the moon */
    u8 nap;                  /* asleep by itself, after settings_nap(); 0 never */
    u8 dim;                  /* by night: 0 as by day, or darker, or darker yet */
    u8 night_from, night_to; /* the night's hours; none, if they are the same */
    u8 chimes, bell;         /* what is struck of the hour, CHIME_*; and how, BELL_* */
    u8 hush;                 /* and by night: the same, softer, or not at all */
    u8 tick, beep, flips;    /* the tick, a digital beep (or two), the cards' clack */
    u8 song;                 /* what the planets sing, wound */
    u8 no_rise;              /* the alarms as loud as they go from the start */
    u8 lang;                 /* which language it speaks (words.h) */
    u8 hours12;              /* the hours out of twelve, and which half of the day */
    u8 saver;                /* no seconds and no sounds but what rings */
    u8 look;                 /* LOOK_*: by the sun, or always one of the two */
    u8 ink, weight;          /* the digits' colour, and how heavy their type is (digital.h) */
    u8 no_ring;              /* the earth from over a pole without its hours, and larger */
    u8 aside;                /* the faces that can, to one side: 1 with the day beside them, 2 the time */
    u8 on_watch;             /* the card it was on: 1 the stopwatch, 2 the countdown, 3 the glass */
    Watches watches;         /* and what those had (chrono.h) */
} SaveData;

void save_defaults(SaveData *d);
/* Into buf (SAVE_BYTES); returns the length used. */
int save_pack(const SaveData *d, u8 *buf);
/* From buf: 1 if it was a save of ours, else d gets the defaults. */
int save_unpack(SaveData *d, const u8 *buf);

/* On the cartridge there are two of them, written by turns, and after each a
 * number that goes up by one: so that if the console is switched off while
 * one is being written there is the other, which is as things were before.
 * The first is where the only one was. */
#define SAVE_SLOT 0x1000
typedef struct { u8 slot, number; } Kept;    /* where the last one went */
/* The last there is, or the defaults: whether there was any. buf:
 * SAVE_BYTES, to work in. */
#define NOTES_AT 0x2000              /* and after them, what the notes say (reminder.h) */
#define NOTE_AT(text) (NOTES_AT + ((unsigned)(text) - 1) * NOTE_BYTES)
int save_load(Kept *k, SaveData *d, u8 *buf, void (*read)(unsigned at, u8 *buf, int n));
void save_store(Kept *k, const SaveData *d, u8 *buf, void (*write)(unsigned at, const u8 *buf, int n));

#endif
