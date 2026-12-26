/* keyboard.h — a short keyboard on screen, for labels (PLAN.md: "teclado
 * en pantalla corto"): seven keys by six in the left panel.
 *
 *   A B C D E F G        the cross moves, A types,
 *   H I J K L M N        B rubs out the last letter,
 *   Ñ O P Q R S T        START (or OK) keeps it.
 *   U V W X Y Z _        _ is a space, ← rubs out.
 *   0 1 2 3 4 5 6
 *   7 8 9 . - ← OK
 */
#ifndef KEYBOARD_H
#define KEYBOARD_H

#include "render.h"

typedef struct {
    char text[16];           /* UTF-8: Ñ is two bytes */
    int len;                 /* in letters */
    int max;
    int row, col;
    unsigned dir;
    int held;
} Keyboard;

enum { KB_TYPING, KB_DONE };

void kb_open(Keyboard *k, const char *text, int max);
int kb_step(Keyboard *k, unsigned held, unsigned hit);
void kb_draw(u16 *fb, const Keyboard *k, const char *title);

#endif
