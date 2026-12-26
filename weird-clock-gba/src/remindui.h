/* remindui.h — a day of the calendar opened, and the reminder editor.
 *
 * The day: its reminders by the hour, on the left; the dial has a dot for
 * each and the hands at the one selected.
 *   UP / DOWN    the reminder;  A  edit it;  R  a new one;  B  the month.
 * The editor, a field at a time, as the alarms':
 *   L / R        the field
 *   time         UP / DOWN the minute, A + UP / DOWN the hour
 *   date         UP / DOWN the day, A + UP / DOWN the month
 *   name         A: the keyboard
 *   rings        UP / DOWN or A: rings, or only marks the calendar and dial
 *   warning      UP / DOWN: on the dot, or 5', 10', 15', 30', 1 h, 2 h,
 *                a day, a week before
 *   repeat       UP / DOWN: once, every week, month, year
 *   delete       A (not on a new one)
 *   START keeps it, B leaves it.
 */
#ifndef REMINDUI_H
#define REMINDUI_H

#include "reminder.h"
#include "render.h"
#include "keyboard.h"

#define DAY_MAX 12

typedef struct {
    int y, m, d;
    int sel, top;
    unsigned dir;
    int held;
} DayList;

enum { DAY_NONE, DAY_MOVED, DAY_EDIT, DAY_NEW, DAY_BACK };

void day_open(DayList *l, int y, int m, int d);
int day_step(DayList *l, const Reminders *rs, unsigned held, unsigned hit, int *slot);
int day_selected(const DayList *l, const Reminders *rs);
void day_draw(u16 *fb, const DayList *l, const Reminders *rs);

enum { R_TIME, R_DATE, R_LABEL, R_RINGS, R_LEAD, R_REPEAT, R_DELETE };

typedef struct {
    Reminder w;
    int slot;                /* where it lives, or -1 when new */
    int field;
    unsigned dir;
    int held;
    int a_alone;
    int typing;
    Keyboard kb;
} RemEdit;

void rem_edit_open(RemEdit *e, const Reminders *rs, int slot, u16 id, int y, int m, int d, int minute);
/* AE_EDITING, AE_SAVE, AE_CANCEL or AE_DELETE (alarmui.h). */
int rem_edit_step(RemEdit *e, unsigned held, unsigned hit, unsigned released);
void rem_edit_draw(u16 *fb, const RemEdit *e);

/* "26 DIC", "SÁB 26 DIC". */
void fmt_day(char *buf, int y, int m, int d, int weekday);

#endif
