/* alarmui.h — the alarms' card, their editor and the screen that rings,
 * as buttons in and a panel out. No platform: tests/ drives it.
 *
 * The card (PLAN.md, "Navegación": lists go up and down without a cursor):
 *   UP / DOWN    the alarm
 *   A            edit it
 *   R            a new one, at the next whole hour
 *   L            on / off. A repeating alarm just switched off offers,
 *                for a few seconds, to come back on with only the next
 *                occurrence let off: L again takes it (on Android, the
 *                bubble after the switch).
 *
 * The editor, a field at a time (the editor of the time works the same):
 *   L / R        the field
 *   time         UP / DOWN the minute, A + UP / DOWN the hour; LEFT /
 *                RIGHT which of its hours, or a new one at the end; A alone
 *                adds that one, or takes away the one shown (not the first)
 *   days         LEFT / RIGHT the day, A puts it in or out; UP / DOWN every
 *                day, weekdays, weekends, once
 *   name         A: the keyboard (keyboard.h)
 *   snooze       UP / DOWN: none, 5 or 10 minutes
 *   limit        UP / DOWN: as often as liked, or 1, 2, 3, 5, 10 times
 *   delete       A (not on a new one)
 *   START keeps it, B leaves it as it was.
 */
#ifndef ALARMUI_H
#define ALARMUI_H

#include "alarm.h"
#include "render.h"
#include "keyboard.h"

/* ---- the card ---------------------------------------------------------- */

typedef struct {
    int sel, top;            /* in the list as sorted */
    int offer;               /* frames the offer stays up; 0 none */
    int offer_id;            /* for which alarm */
    unsigned dir;
    int held;
} AlarmList;

enum { LIST_NONE, LIST_CHANGED, LIST_EDIT, LIST_NEW, LIST_MOVED };

void list_open(AlarmList *l);
/* `slot` gets the alarm to edit (its index in the Alarms), on LIST_EDIT. */
int list_step(AlarmList *l, Alarms *as, unsigned held, unsigned hit, u32 now, int *slot);
/* Which alarm is selected, or -1. */
int list_selected(const AlarmList *l, const Alarms *as);
#define OFFER_FRAMES (60 * 4)

/* ---- the editor -------------------------------------------------------- */

enum { F_TIME, F_DAYS, F_LABEL, F_SNOOZE, F_LIMIT, F_DELETE };
enum { AE_EDITING, AE_SAVE, AE_CANCEL, AE_DELETE };

typedef struct {
    Alarm w;                 /* the alarm being edited */
    int slot;                /* where it lives in the Alarms, or -1 when new */
    int field;
    int t;                   /* which of its hours; w.ntimes is "a new one" */
    int day;                 /* 0 Monday .. 6 Sunday */
    unsigned dir;
    int held;
    int a_alone;             /* A down, and no direction with it yet */
    int typing;              /* the keyboard is up, for the label */
    Keyboard kb;
} AlarmEdit;

void edit_open(AlarmEdit *e, const Alarms *as, int slot, u16 id, int minute_of_day);
int edit_step(AlarmEdit *e, unsigned held, unsigned hit, unsigned released);
/* The minute of the day shown: the hour being edited, or the last one. */
int edit_minute(const AlarmEdit *e);

/* ---- drawing: the left panel, 86 wide -------------------------------------- */

Rect alarmui_panel(void);
void alarmui_draw_list(u16 *fb, const Alarms *as, const AlarmList *l, u32 now);
void alarmui_draw_edit(u16 *fb, const AlarmEdit *e);
/* Ringing: the alarm's hour, how many times it was put off, and whether it
 * may be put off again. */
void alarmui_draw_ring(u16 *fb, const char *title, const char *label, int minute_of_day,
                       int snoozes, int snooze_min, int can_snooze);

/* The date window's text for an alarm: when it rings from now, "EN 7H12",
 * "EN 3 DÍAS", "APAGADA". */
void alarm_label(char *buf, const Alarm *a, u32 now);
/* "JUE 07:30": when the next of all of them rings, for the clock's panel;
 * "NINGUNA" when none. */
void alarm_note(char *buf, const Alarms *as, u32 now);

#endif
