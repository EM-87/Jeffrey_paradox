/* Written by tools/gen_fonts.py: do not edit. */
#ifndef ICONTAB_H
#define ICONTAB_H
enum { ICON_CALENDAR = 33,
       ICON_CLOCK = 34,
       ICON_ALARM = 35,
       ICON_HOURGLASS = 36,
       ICON_STOPWATCH = 37,
       ICON_TIMER = 38,
       ICON_SETTINGS = 39,
       ICON_DIGITAL = 40,
       ICON_SUNDIAL = 41,
       ICON_GLOBE = 42,
       ICON_ORRERY = 43,
       ICON_SNOOZE = 44,
       ICON_BELL = 45,
       ICON_PLAYPAUSE = 46,
       ICON_FLAG = 47,
       ICON_RESET = 48,
       ICON_LEFT = 49,
       ICON_RIGHT = 50,
       ICON_PLUS = 51,
       ICON_CHECK = 52,
       ICON_TRASH = 53,
       ICON_BACKSPACE = 54,
       ICON_SHIFT = 55,
       ICON_SUN = 56,
       ICON_MOON = 57,
       ICON_SUNRISE = 58,
       ICON_SIGMA = 59,
       ICON_NOTE = 60,
       ICON_PENCIL = 61,
       ICON_PLAY = 62,
       ICON_PAUSE = 63,
       ICON_RESTORE = 64 };
enum { KEY_A = 33,
       KEY_B = 34,
       KEY_L = 35,
       KEY_R = 36,
       KEY_START = 37,
       KEY_SELECT = 38,
       KEY_CROSS = 39,
       KEY_UPDOWN = 40,
       KEY_SIDES = 41,
       KEY_RIGHT = 42 };
enum { BELL_BODY = 33,
       BELL_BAND = 34,
       BELL_GLOW = 35,
       BELL_CLAPPER = 36 };
/* The mottoes are F_MOTTO's 1 to this, for a dial of this radius. */
#define MOTTOES 12
#define MOTTO_R 73
#define RING_TURNS 64
/* F_MOON's: the whole moon, and from there what is lit of it by its age. */
enum { MOON_WHOLE = 1, MOON_NEW, MOON_AGES = 64 };
enum { ENGRAVED_NORTH = 1, ENGRAVED_SOUTH, ENGRAVED_CHEATER, ENGRAVED_CHEATER_EN, ENGRAVED_NAME,
       ENGRAVED_CHEATER_S, ENGRAVED_CHEATER_S_EN };
#endif
