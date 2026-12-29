/* keyboard.h — a keyboard on screen, for names and notes: the phone's four
 * rows of ten, and a fifth of the long keys.
 *
 *   1 2 3 4 5 6 7 8 9 0      the cross moves, A types,
 *   Q W E R T Y U I O P      B rubs out the last letter, and held goes on,
 *   A S D F G H J K L Ñ      SELECT is a space,
 *   ^ Z X C V B N M . <-     L is shift, and R, as there are two on any;
 *   Á É Í Ó Ú [ space ] - OK START (or OK) keeps it, or B with nothing left.
 *
 * It starts with a capital, and goes on in small letters, as a phone's. */
#ifndef KEYBOARD_H
#define KEYBOARD_H

#include "keys.h"
#include "reminder.h"
#include "render.h"

typedef struct {
    char text[NOTE_BYTES];   /* UTF-8 */
    int len;                 /* in letters */
    int max;
    int row, col;
    int shift;               /* the next letter is a capital */
    unsigned dir;
    int held;
    int rub;                 /* how many frames B has been held */
} Keyboard;

enum { KB_TYPING, KB_DONE };

#define KB_ROWS 5
#define KB_COLS 10

void kb_open(Keyboard *k, const char *text, int max);
int kb_step(Keyboard *k, unsigned held, unsigned hit);
/* The whole screen. */
void kb_draw(u16 *fb, const Keyboard *k, const char *title);

#endif
