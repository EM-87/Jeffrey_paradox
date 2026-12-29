/* keys.h — the buttons, as the GBA's KEYINPUT numbers them (pressed = 1
 * here; the register has them the other way round), and how every list and
 * form is moved through with them: the cross and A for what is done all the
 * time, B to go back, START and SELECT for the rest. The shoulders, which
 * are out of the way, only turn a page: the clock's face, the settings' tab,
 * a month. */
#ifndef KEYS_H
#define KEYS_H

enum {
    K_A = 1, K_B = 2, K_SELECT = 4, K_START = 8,
    K_RIGHT = 16, K_LEFT = 32, K_UP = 64, K_DOWN = 128,
    K_R = 256, K_L = 512
};
#define K_CROSS (K_UP | K_DOWN | K_LEFT | K_RIGHT)

/* Whether a direction held for this many frames fires this frame: on the
 * press, then after 0.4 s, then ever faster. Every held button that steps
 * something uses it. */
int key_repeat(int held);

/* The fields of a form: up and down the one before and after, and left and
 * right what it says, one less or one more. */
typedef struct {
    short at;                /* the field */
    short held;              /* how many frames the direction has been */
    unsigned dir;
} Fields;
/* One frame, of a form with n: -1 or 1 if what the field says is to go one
 * less or one more, or 0. From the last to the first it goes only when it is
 * pressed for that, not when it gets there held. */
int fields_step(Fields *f, int n, unsigned held);

#endif
