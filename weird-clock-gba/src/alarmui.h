/* alarmui.h — the alarms' card, their editor and the screen that rings,
 * as buttons in and a picture out. No platform: tests/ drives it.
 *
 * The card (PLAN.md, "Navegación": lists go up and down without a cursor):
 *   UP / DOWN    the alarm
 *   A            edit it
 *   R            a new one, at the next whole hour
 *   L            on / off. A repeating alarm just switched off offers,
 *                for a few seconds, to come back on with only the next
 *                occurrence let off: L again takes it (on Android, the
 *                bubble after the switch). On one that has been put off,
 *                first that is called off, and nothing else.
 *
 * The editor, a field at a time (the editor of the time works the same):
 *   L / R        the field
 *   time         UP / DOWN the minute, A + UP / DOWN the hour; LEFT /
 *                RIGHT which of its hours, or a new one at the end; A alone
 *                adds that one, or takes away the one shown (not the first)
 *   days         LEFT / RIGHT the day, A puts it in or out; UP / DOWN every
 *                day, weekdays, weekends, once
 *   name         A: the keyboard (keyboard.h)
 *   sound        UP / DOWN which, and A again
 *   dawn         UP / DOWN: none, 1, 3, 5 or 10 minutes; A to see it
 *   snooze       UP / DOWN: none, 5 or 10 minutes
 *   limit        UP / DOWN: as often as liked, or 1, 2, 3, 5, 10 times
 *   mission      UP / DOWN: none, or how hard; A to try it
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
    int knob;                /* frames the switch's knob has left to cross */
    int again;               /* the one that rings again without having been set to, or -1 */
    u32 again_at;            /* and when */
} AlarmList;
#define KNOB_FRAMES 8

enum { LIST_NONE, LIST_CHANGED, LIST_EDIT, LIST_NEW, LIST_MOVED };

void list_open(AlarmList *l);
/* `slot` gets the alarm to edit (its index in the Alarms), on LIST_EDIT. */
int list_step(AlarmList *l, Alarms *as, unsigned held, unsigned hit, u32 now, int *slot);
/* Which alarm is selected, or -1. */
int list_selected(const AlarmList *l, const Alarms *as);
#define OFFER_FRAMES (60 * 4)

/* ---- the editor -------------------------------------------------------- */

enum { F_TIME, F_DAYS, F_LABEL, F_SOUND, F_DAWN, F_SNOOZE, F_LIMIT, F_MISSION, F_DELETE };
/* AE_HEAR: still editing, and its sound is to be heard; AE_SEE, its dawn to
 * be seen; AE_TRY, its sum to be tried. */
enum { AE_EDITING, AE_SAVE, AE_CANCEL, AE_DELETE, AE_HEAR, AE_SEE, AE_TRY };

typedef struct {
    Alarm w;                 /* the alarm being edited */
    int slot;                /* where it lives in the Alarms, or -1 when new */
    int field;
    int top;                 /* the first in sight of the rows under the days */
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

/* ---- drawing ------------------------------------------------------------- */

/* The list: a card each, three in sight, each with its hour on a dial the
 * size of a coin, as on the phone. Like every list and form, only what of it
 * is another is drawn (form.h, form_forget). */
void alarmui_draw_list(u16 *fb, const Alarms *as, const AlarmList *l, u32 now);
/* The selected one's switch alone, for the frames its knob takes to cross. */
Rect alarmui_switch_rect(const AlarmList *l, const Alarms *as);
void alarmui_draw_switch(u16 *fb, const Alarms *as, const AlarmList *l);

/* The editor: all of it but the dial, which is on the left and keeps to its
 * own rectangle (screens.h). */
void alarmui_draw_edit(u16 *fb, const AlarmEdit *e);
/* The column of a form beside the dial, and the box of the hour at its top,
 * which the reminders' has too. */
#define COLUMN_LEFT 118
#define COLUMN_RIGHT 236
#define COLUMN_TOP 48
Rect form_line(int k);
/* All of such a form but its dial: form_page's, and its title. */
void form_beside(u16 *fb, const char *title);
void form_hour(u16 *fb, int minute, const char *aside, int on);
void form_delete(u16 *fb, Rect r, int on);

/* Ringing: the hour, what it is for, how many times it was put off, and
 * what the shoulders do. The bell over it is the platform's, which swings
 * it; bell says whether to draw one here, still. */
typedef struct {
    const char *label;
    int minute;              /* of the day */
    int snoozes;             /* the times it has been put off */
    int snooze_min;          /* and for how long it can be again, or 0 */
    int mission;             /* it takes a sum to stop it */
    int day;                 /* the day has broken for it: dawn.h's sky */
    int bell;
} RingLook;
void alarmui_draw_ring(u16 *fb, const RingLook *r);
/* And before it, the day as it breaks: how light it is (dawn.h), the time,
 * and what it is for. */
void alarmui_draw_dawn(u16 *fb, int light, int minute, const char *label, int rings_at);

/* What an alarm says of itself: "dentro de 7 h 40 min", "se salta la
 * próxima", "apagada". */
void alarm_label(char *buf, const Alarm *a, u32 now);
/* "07:30", when the next of all of them rings, if it is within a day: the
 * digital face's. Whether there is one. */
int alarm_note(char *buf, const Alarms *as, u32 now);

#endif
