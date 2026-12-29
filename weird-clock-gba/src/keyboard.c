/* keyboard.c — see keyboard.h. */
#include "keyboard.h"
#include "form.h"
#include "shape.h"
#include "text.h"
#include "words.h"

/* The keys as they are typed, small and capital. The long ones by a byte
 * no letter has: the space bar takes three places. */
#define SHIFT "\001"
#define RUB "\002"
#define DONE "\003"
static const char *const SMALL[KB_ROWS][KB_COLS] = {
    {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
    {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
    {"a", "s", "d", "f", "g", "h", "j", "k", "l", "ñ"},
    {SHIFT, "z", "x", "c", "v", "b", "n", "m", ".", RUB},
    {"á", "é", "í", "ó", "ú", " ", " ", " ", "-", DONE},
};
static const char *const CAPITAL[KB_ROWS][KB_COLS] = {
    {"!", "¡", "?", "¿", "+", "/", "&", "(", ")", "'"},
    {"Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"},
    {"A", "S", "D", "F", "G", "H", "J", "K", "L", "Ñ"},
    {SHIFT, "Z", "X", "C", "V", "B", "N", "M", ",", RUB},
    {"Á", "É", "Í", "Ó", "Ú", " ", " ", " ", ":", DONE},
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
    while (text[i] && i < (int)sizeof k->text - 1) { k->text[i] = text[i]; i++; }
    k->text[i] = 0;
    for (int j = 0; j < i; j++) if ((text[j] & 0xC0) != 0x80) k->len++;
    k->shift = !k->len;
    k->row = 1;
}

static void rub_out(Keyboard *k)
{
    int n = bytes(k->text);
    if (!n) return;
    n--;
    while (n > 0 && (k->text[n] & 0xC0) == 0x80) n--;
    k->text[n] = 0;
    k->len--;
    if (!k->len) k->shift = 1;
}

static void type(Keyboard *k, const char *key)
{
    int n = bytes(k->text), m = bytes(key);
    if (k->len >= k->max || n + m >= (int)sizeof k->text) return;
    for (int i = 0; i <= m; i++) k->text[n + i] = key[i];
    k->len++;
    /* A capital at the start of each word, as names have; or in a note, of
     * each sentence. */
    k->shift = key[0] == ' ' && (k->max <= LABEL_LEN || (n && (k->text[n - 1] == '.' || k->text[n - 1] == '!' || k->text[n - 1] == '?')));
}

int kb_step(Keyboard *k, unsigned held, unsigned hit)
{
    if ((hit & K_START) || ((hit & K_B) && !k->len)) return KB_DONE;
    k->rub = hit & K_B ? 0 : k->rub + 1;
    if ((held & K_B) && key_repeat(k->rub)) rub_out(k);
    if (hit & (K_L | K_R)) k->shift = !k->shift;
    if (hit & K_SELECT) type(k, " ");
    unsigned dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
    if (dir != k->dir) { k->dir = dir; k->held = 0; }
    else if (dir) k->held++;
    if (dir && key_repeat(k->held)) {
        if (dir & K_UP) k->row = (k->row + KB_ROWS - 1) % KB_ROWS;
        if (dir & K_DOWN) k->row = (k->row + 1) % KB_ROWS;
        /* Along the space bar in one step. */
        const char *was = SMALL[k->row][k->col];
        int by = dir & K_LEFT ? KB_COLS - 1 : dir & K_RIGHT ? 1 : 0;
        if (by) do k->col = (k->col + by) % KB_COLS; while (*was == ' ' && *SMALL[k->row][k->col] == ' ');
    }
    if (hit & K_A) {
        const char *key = (k->shift ? CAPITAL : SMALL)[k->row][k->col];
        if (*key == *DONE) return KB_DONE;
        if (*key == *RUB) rub_out(k);
        else if (*key == *SHIFT) k->shift = !k->shift;
        else type(k, key);
    }
    return KB_TYPING;
}

void kb_draw(u16 *fb, const Keyboard *k, const char *title)
{
    Rect all = {0, 0, SCR_W, SCR_H};
    const char *keys = T(GB " borra   " GSELECT " espacio   " GL " mayús   " GSTART " listo",
                         GB " delete   " GSELECT " space   " GL " shift   " GSTART " done");
    if (form_page(fb, &all, 1, says(4, title))) {
        text_left(fb, all, 9, 13, title, &F_SMALL, INK_2);
        keys_put(fb, all, 120 - keys_wide(keys, &F_TINY) / 2, 156, keys, &F_TINY, INK_2, INK_2);
    }
    /* The text so far, where the next letter goes, and how many are left. A
     * note's has two lines, the last of all it says. */
    enum { ROOM = 196, LEADING = 13 };
    int two = k->max > LABEL_LEN, n = k->max - k->len;
    Rect box = {5, 18, 235, two ? 46 : 35};
    const int top = two ? 49 : 39, pitch = two ? 20 : 21;
    if (form_part(fb, box, says((u32)n, k->text))) {
        box_lined(fb, all, box, 5, 256, PRIMARY, CARD);
        const char *line = k->text, *before = 0, *next = line;
        while (next) {
            text_break(&F_TEXT, line, ROOM, &next);
            if (next) { before = line; line = next; }
        }
        int y = 31;
        if (before && two) {
            char part[NOTE_BYTES];
            int i = 0;
            for (; before + i < line; i++) part[i] = before[i];
            part[i] = 0;
            text_left(fb, all, 12, y, part, &F_TEXT, INK);
            y += LEADING;
        }
        int x = text_put(fb, all, 12 * 256, y, line, &F_TEXT, INK, 256);
        x = (x >> 8) + 1;
        if (n > 0) fill_rect(fb, (Rect){x, y - 10, x + 1, y + 1}, CYAN);
        char left[4] = {0};
        *w_num(left, n) = 0;
        text_right(fb, all, 229, box.y1 - 5, left, &F_TINY, INK_3);
    }

    for (int r = 0; r < KB_ROWS; r++)
        for (int c = 0; c < KB_COLS; c++) {
            const char *key = (k->shift ? CAPITAL : SMALL)[r][c];
            int wide = 1, at = c == k->col;
            if (*key == ' ') {
                if (c && *SMALL[r][c - 1] == ' ') continue;
                while (*SMALL[r][c + wide] == ' ') at |= c + wide++ == k->col;
            }
            int sel = r == k->row && at;
            Rect b = {5 + 23 * c, top + pitch * r, 5 + 23 * (c + wide) - 2, top + pitch * (r + 1) - 2};
            int special = *key < 9 && *key > 0;
            if (!form_part(fb, b, says((u32)(sel | (*key == *SHIFT && k->shift) << 1), key))) continue;
            box_round(fb, all, b, 4, sel ? PRIMARY : special ? QUIET_BOX : CARD_UP, 256);
            u16 ink = sel ? ON_PRIMARY : INK;
            int mx = (b.x0 + b.x1) / 2, my = (b.y0 + b.y1) / 2;
            if (*key == *SHIFT) icon_put(fb, all, mx, my, ICON_SHIFT, &F_ICON, k->shift && !sel ? CYAN : ink, 256);
            else if (*key == *RUB) icon_put(fb, all, mx, my, ICON_BACKSPACE, &F_ICON, ink, 256);
            else if (*key == *DONE) icon_put(fb, all, mx, my, ICON_CHECK, &F_ICON, ink, 256);
            else if (*key == ' ') fill_rect(fb, (Rect){mx - 16, my + 3, mx + 16, my + 4}, ink);
            else text_mid(fb, all, mx, my + 5, key, &F_TEXT, ink);
        }
}
