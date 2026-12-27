/* form.h — what the lists and the forms are made of: a title, cards, rows
 * with a name and a value, and the line at the foot that says what the
 * buttons do there. */
#ifndef FORM_H
#define FORM_H

#include "render.h"
#include "text.h"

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
/* And some of the app's icons, the same way. */
#define IPLAY "\013"
#define IFLAG "\014"
#define IRESET "\016"
#define ICALENDAR "\017"
#define IALARM "\020"
#define IWATCH "\021"
#define IFROM "\022"                  /* an arrow to the left, and to the right */
#define ITO "\023"

/* Such a text: how wide, in pixels; drawn with its left end at x and its
 * baseline at y, and where it ends; and the same handed out pixel by pixel,
 * the letters to one place and the buttons to another. */
int keys_wide(const char *s, const Font *f);
int keys_put(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 ink, u16 key);
int keys_plot(TextPlot text, TextPlot keys, void *to, int x, int y, const char *s, const Font *f);

/* The title of a screen, top left. */
void form_title(u16 *fb, const char *s);
/* And across from it what R does in a list: a new one (the app's round
 * button with a plus). */
void form_new(u16 *fb);

/* A list is three cards of these, and how far down it they are. */
#define FORM_ROWS 3
Rect form_card_rect(int row);
void form_card(u16 *fb, int row, int on);
void form_scroll(u16 *fb, int top, int n);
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

/* The foot: what the buttons do where the cursor is, and under it what they
 * do anywhere in the form; centred, over what it said before. One line for
 * a form that needs no more. */
Rect form_legend_rect(void);
void form_legend(u16 *fb, const char *here, const char *always);

#endif
