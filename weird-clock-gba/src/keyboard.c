/* keyboard.c — see keyboard.h. */
#include "keyboard.h"
#include "keys.h"
#include "setclock.h"

/* The keys, as strings; "\x08" rubs out, "\x0D" is OK. */
static const char *const KEYS[6][7] = {
    {"A", "B", "C", "D", "E", "F", "G"},
    {"H", "I", "J", "K", "L", "M", "N"},
    {"Ñ", "O", "P", "Q", "R", "S", "T"},
    {"U", "V", "W", "X", "Y", "Z", " "},
    {"0", "1", "2", "3", "4", "5", "6"},
    {"7", "8", "9", ".", "-", "\x08", "\x0D"},
};

static int bytes(const char *s)
{
    int n = 0;
    while (s[n]) n++;
    return n;
}

void kb_open(Keyboard *k, const char *text, int max)
{
    Keyboard z = {0};
    *k = z;
    k->max = max;
    int i = 0;
    while (text[i] && i < 15) { k->text[i] = text[i]; i++; }
    k->text[i] = 0;
    for (int j = 0; j < i; j++) if ((text[j] & 0xC0) != 0x80) k->len++;
}

static void rub_out(Keyboard *k)
{
    int n = bytes(k->text);
    if (!n) return;
    n--;
    while (n > 0 && (k->text[n] & 0xC0) == 0x80) n--;
    k->text[n] = 0;
    k->len--;
}

int kb_step(Keyboard *k, unsigned held, unsigned hit)
{
    if (hit & K_START) return KB_DONE;
    if (hit & K_B) rub_out(k);
    unsigned dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
    if (dir != k->dir) { k->dir = dir; k->held = 0; }
    else if (dir) k->held++;
    if (dir && key_repeat(k->held)) {
        if (dir & K_UP) k->row = (k->row + 5) % 6;
        if (dir & K_DOWN) k->row = (k->row + 1) % 6;
        if (dir & K_LEFT) k->col = (k->col + 6) % 7;
        if (dir & K_RIGHT) k->col = (k->col + 1) % 7;
    }
    if (hit & K_A) {
        const char *key = KEYS[k->row][k->col];
        if (key[0] == 0x0D) return KB_DONE;
        if (key[0] == 0x08) rub_out(k);
        else if (k->len < k->max) {
            int n = bytes(k->text), m = bytes(key);
            if (n + m < 16) {
                for (int i = 0; i <= m; i++) k->text[n + i] = key[i];
                k->len++;
            }
        }
    }
    return KB_TYPING;
}

void kb_draw(u16 *fb, const Keyboard *k, const char *title)
{
    Rect r = {0, 0, 86, 152};
    fill_rect(fb, r, PAGE_BG);
    draw_text(fb, r, 6, 6, title, FONT_5X7, ACCENT);
    /* The text so far, and where the next letter goes. */
    Rect box = {2, 16, 84, 28};
    fill_rect(fb, box, HEX(0x1E2436));
    draw_text(fb, r, 5, 19, k->text, FONT_5X7, TEXT_1);
    int cx = 5 + text_width(k->text, FONT_5X7) + (k->len ? 1 : 0);
    Rect caret = {cx, 26, cx + 5, 27};
    fill_rect(fb, caret, k->len < k->max ? ACCENT : TEXT_2);
    for (int y = 0; y < 6; y++)
        for (int x = 0; x < 7; x++) {
            int px = 1 + 12 * x, py = 34 + 12 * y;
            const char *key = KEYS[y][x];
            int sel = y == k->row && x == k->col;
            if (sel) { Rect s = {px, py, px + 12, py + 12}; fill_rect(fb, s, ACCENT); }
            u16 c = sel ? PAGE_BG : TEXT_1;
            if (key[0] == ' ') { Rect u = {px + 3, py + 8, px + 9, py + 9}; fill_rect(fb, u, c); }
            else if (key[0] == 0x08) draw_text(fb, r, px + 3, py + 3, "←", FONT_5X7, c);
            else if (key[0] == 0x0D) draw_text(fb, r, px, py + 3, "OK", FONT_5X7, c);
            else draw_text(fb, r, px + 3, py + 3, key, FONT_5X7, c);
        }
    draw_text(fb, r, 6, 112, "A  ESCRIBE", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 122, "B  BORRA", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 132, "START  VALE", FONT_5X7, TEXT_2);
}
