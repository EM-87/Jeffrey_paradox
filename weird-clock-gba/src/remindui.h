/* remindui.h — a day of the calendar opened, its notes' editor, and a note
 * by itself, on its paper.
 *
 * The day: its notes, a card each, and what there is in the sky that night,
 * if anything (skyevents.h).
 *   UP / DOWN    the note
 *   A            edit it
 *   START        a new one
 *   B            the month
 * A day that has gone by is only to be read, as on the phone (ReminderSheet,
 * isPastDay): A reads the note, where it can be done away with, and there
 * are no new ones.
 *
 * The editor. What it says comes first, and for a new one that is what is
 * asked for before anything else: it opens on the keyboard. Then, a field at
 * a time, UP / DOWN which and LEFT / RIGHT what it says (keys.h):
 *   text         A: the keyboard
 *   day          never one that has gone by
 *   repeat       once, every week, month, year
 *   hour         none, unless it is given one: A, which takes it away too;
 *                and then its minutes, and A from one to the other
 *   rings        no, on the dot, or 5', 10', 15', 30', 1 h, 2 h, a day, a
 *                week before: it needs an hour, and gets it
 *   delete       A (not on a new one)
 *   START keeps it, B leaves it.
 */
#ifndef REMINDUI_H
#define REMINDUI_H

#include "keyboard.h"
#include "keys.h"
#include "reminder.h"
#include "render.h"

#define DAY_MAX 12

typedef struct {
    int y, m, d;
    int past;                /* it has gone by */
    int sel, top;
    unsigned dir;
    int held;
} DayList;

enum { DAY_NONE, DAY_MOVED, DAY_EDIT, DAY_READ, DAY_NEW, DAY_BACK };

/* Days are since 2000-01-01 where they are one number (civil.h). */
void day_open(DayList *l, int y, int m, int d, int today);
int day_step(DayList *l, const Reminders *rs, unsigned held, unsigned hit, int *slot);
int day_selected(const DayList *l, const Reminders *rs);
void day_draw(u16 *fb, const DayList *l, const Reminders *rs);

enum { R_TEXT, R_DAY, R_REPEAT, R_HOUR, R_MINUTE, R_RINGS, R_DELETE };

typedef struct {
    Reminder w;
    char text[NOTE_BYTES];   /* what it says */
    int slot;                /* where it lives, or -1 when new */
    int first;               /* the first day it can be for */
    Fields f;                /* the field, R_* */
    int typing;
    Keyboard kb;
} RemEdit;

/* minute: the hour it gets, if it is given one. */
void rem_edit_open(RemEdit *e, const Reminders *rs, int slot, u16 id, int y, int m, int d, int today, int minute);
/* AE_EDITING, AE_SAVE, AE_CANCEL or AE_DELETE (alarmui.h). */
int rem_edit_step(RemEdit *e, unsigned held, unsigned hit);
void rem_edit_draw(u16 *fb, const RemEdit *e);

/* A note on its paper, the whole screen: for its day, when it comes up by
 * itself over whatever there is; or to be read again. */
typedef struct {
    const Reminder *r;
    const char *text;
    int day;                 /* the day it is there for */
    int minute;              /* what time it is, on its day; or -1, it is being read again */
    int k, n;                /* which of how many of that day, from 0 */
    int sure;                /* it is asked whether it is to be deleted */
} NoteLook;
void note_draw(u16 *fb, const NoteLook *l);
/* One that rings: its hour at the left, under the bell, which is the
 * platform's (alarmui_draw_ring); and its paper. early: so many minutes
 * before its hour, which it says. */
#define NOTE_BELL_X 42
#define NOTE_BELL_Y 32
void note_draw_rung(u16 *fb, const Reminder *r, const char *text, int early);
/* Its paper alone, in a rectangle: what it says, as large as there is room
 * for, and under it what else there is to it, or 0. */
void note_paper(u16 *fb, Rect r, const char *text, const char *under);
/* What it says besides its text: its hour, that it rings and when, and how
 * often. buf: 64. */
void note_about(char *buf, const Reminder *r);

#endif
