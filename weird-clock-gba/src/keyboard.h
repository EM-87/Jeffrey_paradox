/* keyboard.h — a keyboard on screen, for names: the phone's four rows of
 * ten, and a fifth of the long keys.
 *
 *   1 2 3 4 5 6 7 8 9 0      the cross moves, A types,
 *   Q W E R T Y U I O P      B rubs out the last letter,
 *   A S D F G H J K L Ñ      L is shift, R a space,
 *   ^ Z X C V B N M . <-     START (or OK) keeps it.
 *   Á É Í Ó Ú [ space ] - OK
 *
 * It starts with a capital, and goes on in small letters, as a phone's. */
#ifndef KEYBOARD_H
#define KEYBOARD_H

#include "render.h"

typedef struct {
    char text[LABEL_LEN * 2 + 1];   /* UTF-8 */
    int len;                 /* in letters */
    int max;
    int row, col;
    int shift;               /* the next letter is a capital */
    unsigned dir;
    int held;
} Keyboard;

enum { KB_TYPING, KB_DONE };

#define KB_ROWS 5
#define KB_COLS 10

void kb_open(Keyboard *k, const char *text, int max);
int kb_step(Keyboard *k, unsigned held, unsigned hit);
/* The whole screen. */
void kb_draw(u16 *fb, const Keyboard *k, const char *title);

#endif
