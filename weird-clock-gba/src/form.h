/* form.h — what the lists and the forms are made of: a title, cards, rows
 * with a name and a value, and the line at the foot that says what the
 * buttons do there. */
#ifndef FORM_H
#define FORM_H

#include "render.h"
#include "text.h"
#include "words.h"

/* The console's buttons in the middle of a text: a byte each, drawn as the
 * button is (text.h, F_KEYS). */
#define GA "\001"
#define GB "\002"
#define GL "\003"
#define GR "\004"
#define GSTART "\005"
#define GSELECT "\006"
#define GCROSS "\007"
#define GUD "\010"
#define GLR "\011"
#define GRIGHT "\012"
/* And some of the app's icons, the same way. */
#define IPLAY "\013"
#define IFLAG "\014"
#define IRESET "\016"
#define ICALENDAR "\017"
#define IALARM "\020"
#define IWATCH "\021"
#define IFROM "\022"                  /* an arrow to the left, and to the right */
#define ITO "\023"
#define IGLASS "\024"
#define INOTE "\025"
#define ICLOCK "\026"
#define ITIMER "\027"

/* Such a text: how wide, in pixels; drawn with its left end at x and its
 * baseline at y, and where it ends; and the same handed out pixel by pixel,
 * the letters to one place and the buttons to another. */
int keys_wide(const char *s, const Font *f);
int keys_put(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 ink, u16 key);
int keys_plot(TextPlot text, TextPlot keys, void *to, int x, int y, const char *s, const Font *f);

/* ---- only what changes --------------------------------------------------------
 * A list or a form says all of itself every time anything in it changes, and
 * is drawn only where it says something else than what is on the screen. It
 * is made of parts, always the same and in the same order, each with its
 * rectangle and a number that stands for everything it says.
 *
 * form_page comes first: what of the screen is the form's, and what it says
 * that never changes; true when that is to be drawn, and then all the rest is
 * too. form_part: true when the part is, its rectangle cleared to the page.
 * form_changed: what the last drawing changed, one rectangle at a time.
 * form_forget: none of it is on the screen, whatever it was. */
void form_forget(void);
int form_page(u16 *fb, const Rect *areas, int n, u32 says);
int form_page_on(u16 *fb, const Rect *areas, int n, u32 says, u16 page);       /* the same, over another colour */
int form_part(u16 *fb, Rect r, u32 says);
int form_changed(Rect *r);
/* What something says: that, after what was said before. */
u32 says(u32 before, const char *s);
u32 says_n(u32 before, int n);

/* A time of day in one of the large faces; and, if the hours are out of
 * twelve, which half of it, in a small one after the figures: how wide it
 * all is; drawn with its left end at x, and where it ends; and with x in the
 * middle of it. */
int hour_wide(int minute, const Font *f);
int hour_put(u16 *fb, Rect clip, int x, int y, int minute, const Font *f, u16 ink);
void hour_mid(u16 *fb, Rect clip, int x, int y, int minute, const Font *f, u16 ink);

/* The title of a screen, top left. */
void form_title(u16 *fb, const char *s);
/* And across from it what START does in a list, as it is everywhere: a new
 * one (the app's round button with a plus); and before it, what else there
 * is to be said, or "". */
void form_new(u16 *fb, const char *also);

/* A list is three cards of these, and how far down it they are. */
#define FORM_ROWS 3
Rect form_card_rect(int row);
void form_card(u16 *fb, int row, int on);
/* Its hour, in large, to its right end at x, with which half of the day it
 * is in, small, if the hours are out of twelve: and where it starts. */
int form_card_hour(u16 *fb, int row, int x, int minute, u16 ink);
void form_scroll(u16 *fb, int top, int n);
/* The same for the rows of a form, so many in sight from a height to
 * another. */
void form_bar(u16 *fb, int y0, int y1, int top, int shown, int n);
/* Nothing in it: an icon and a line in the middle. */
void form_empty(u16 *fb, int icon, const char *line, const char *how);

/* A row of a form: what it is and what it says; the one with the cursor in
 * a box; dim, it does not count for now. FORM_SWITCH draws a switch in
 * place of a value. */
#define FORM_OFF ((const char *)0)
#define FORM_ON ((const char *)1)
#define FORM_ROW_H 15
void form_row(u16 *fb, Rect r, const char *name, const char *value, int on, int dim);
/* The box the cursor puts behind anything. */
void form_cursor(u16 *fb, Rect r);

/* A form beside a dial: its column, and the lines of it under the time; all
 * of such a form but the dial, form_page's, and its title; the line that
 * does away with what is being edited. */
#define COLUMN_LEFT 118
#define COLUMN_RIGHT 236
#define COLUMN_TOP 48
Rect form_line(int k);
void form_beside(u16 *fb, const char *title);
void form_delete(u16 *fb, Rect r, int on);
/* The time over it, the hour and the minutes in a box each and what comes
 * after them in a third: "" is a plus, for one more; 0, there is none. Which
 * of them the cursor is on; dim, it is not one of its times yet. */
enum { ON_HOUR = 1, ON_MINUTE, ON_WHICH };
void form_hour(u16 *fb, int minute, int cursor, const char *which, int dim);

/* The foot: what the buttons do where the cursor is, and under it what they
 * do anywhere in the form; centred, over what it said before. One line for
 * a form that needs no more. */
#define FORM_KEYS T(GUD " campo   " GLR " cambiar   " GSTART " guardar   " GB " salir", \
                    GUD " field   " GLR " change   " GSTART " save   " GB " leave")
Rect form_legend_rect(void);
void form_legend(u16 *fb, const char *here, const char *always);

#endif
