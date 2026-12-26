/* keys.h — the buttons, as the GBA's KEYINPUT numbers them (pressed = 1
 * here; the register has them the other way round). */
#ifndef KEYS_H
#define KEYS_H

enum {
    K_A = 1, K_B = 2, K_SELECT = 4, K_START = 8,
    K_RIGHT = 16, K_LEFT = 32, K_UP = 64, K_DOWN = 128,
    K_R = 256, K_L = 512
};

#endif
