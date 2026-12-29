/* mission.c — see mission.h. */
#include "mission.h"
#include "form.h"
#include "keys.h"
#include "setclock.h"
#include "shape.h"
#include "text.h"
#include "words.h"

/* From one to just under the other. */
static int from_to(u32 *seed, int lo, int hi)
{
    *seed = *seed * 1664525u + 1013904223u;
    return lo + (int)((*seed >> 16) * (u32)(hi - lo) >> 16);
}

static void sum(Problem *p, int a, const char *sign, int b, int answer)
{
    *w_num(w_str(w_num(p->text, a), sign), b) = 0;
    p->answer = answer;
}

void mission_problem(Problem *p, int level, u32 *seed)
{
    static const Problem NOTHING = {.ask = "="};
    int a, b, x;
    *p = NOTHING;
    switch (level) {
    /* Barely awake: a figure each, and one the answer. */
    case 1: a = from_to(seed, 2, 8); b = from_to(seed, 2, 10 - a); sum(p, a, " + ", b, a + b); break;
    /* Two, and one to carry. */
    case 2: a = from_to(seed, 13, 49); b = from_to(seed, 13, 49); sum(p, a, " + ", b, a + b); break;
    /* Past the tables most have by heart. */
    default: a = from_to(seed, 3, 10); b = from_to(seed, 12, 20); sum(p, a, " × ", b, a * b); break;
    case 4: a = from_to(seed, 12, 20); b = from_to(seed, 12, 20); sum(p, a, " × ", b, a * b); break;
    /* A root, or an unknown: whole, both. */
    case 5:
        if (from_to(seed, 0, 2)) {
            a = from_to(seed, 11, 32);
            *w_num(w_str(p->text, "√"), a * a) = 0;
            p->answer = a;
        } else {
            x = from_to(seed, 3, 20); a = from_to(seed, 2, 10); b = from_to(seed, 2, 30);
            *w_num(w_str(w_num(p->text, a), "x + "), b) = 0;
            *w_num(w_str(p->more, "= "), a * x + b) = 0;
            *w_str(p->ask, "x =") = 0;
            p->answer = x;
        }
    }
}

/* ---- the buttons ------------------------------------------------------------- */

#define COLS 3
#define KEYS 12
enum { AT_RUB = 9, AT_NOUGHT = 10, AT_DONE = 11 };

static void another(Mission *m)
{
    mission_problem(&m->p, m->level, &m->seed);
    m->typed[0] = 0;
}

void mission_open(Mission *m, int level, u32 seed)
{
    static const Mission NONE;
    *m = NONE;
    m->level = level;
    m->seed = seed;
    m->key = 4;                      /* the five: the middle */
    another(m);
}

static int figures(const Mission *m)
{
    int n = 0;
    while (m->typed[n]) n++;
    return n;
}

static int answered(Mission *m)
{
    int v = -1;
    for (const char *c = m->typed; *c; c++) v = (v < 0 ? 0 : v) * 10 + *c - '0';
    if (v == m->p.answer) { m->yes = 1; return MS_RIGHT; }
    m->no = NO_FRAMES;
    return MS_WRONG;
}

static int rubbed(Mission *m)
{
    int n = figures(m);
    if (!n) return MS_NONE;
    m->typed[n - 1] = 0;
    return MS_MOVED;
}

int mission_step(Mission *m, unsigned held, unsigned hit)
{
    unsigned dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
    if (dir != m->dir) { m->dir = dir; m->held = 0; }
    else if (dir) m->held++;
    /* While it says yes or no there is nothing to press. */
    if (m->yes || m->no) return MS_NONE;
    if (hit & K_START) return answered(m);
    if (hit & K_B) return figures(m) ? rubbed(m) : MS_LEFT;
    if (hit & K_A) {
        if (m->key == AT_DONE) return answered(m);
        if (m->key == AT_RUB) return rubbed(m);
        int n = figures(m);
        if (n >= FIGURES) return MS_NONE;
        m->typed[n] = (char)(m->key == AT_NOUGHT ? '0' : '1' + m->key);
        m->typed[n + 1] = 0;
        return MS_MOVED;
    }
    if (!dir || !key_repeat(m->held)) return MS_NONE;
    int col = m->key % COLS, row = m->key / COLS;
    if (dir & K_LEFT) col = (col + COLS - 1) % COLS;
    if (dir & K_RIGHT) col = (col + 1) % COLS;
    if (dir & K_UP) row = (row + KEYS / COLS - 1) % (KEYS / COLS);
    if (dir & K_DOWN) row = (row + 1) % (KEYS / COLS);
    m->key = row * COLS + col;
    return MS_MOVED;
}

int mission_pass(Mission *m, int frames)
{
    if (m->yes) { m->yes += frames; return 0; }
    if (!m->no) return 0;
    m->no -= frames;
    if (m->no <= 0) { m->no = 0; another(m); }
    return 1;
}

/* ---- the picture ----------------------------------------------------------------- */

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* The pad on the right, and what is asked in the middle of what is left. */
#define PAD_X 132
#define PAD_Y 8
#define KEY_W 32
#define KEY_H 29
#define GAP 3
#define MIDDLE 65

/* How far to one side a head goes that says no, that long before the end. */
static int shaken(int left)
{
    int gone = NO_FRAMES - left;
    return gone >= 24 ? 0 : isin((u16)(gone * 65536 / 9)) * (24 - gone) / 24 * 5 >> 14;
}

void mission_draw(u16 *fb, const Mission *m, const char *say)
{
    const char *feet = T(GB " borrar   " GSTART " listo", GB " delete   " GSTART " done");
    static const Rect LEFT = {0, 0, PAD_X, SCR_H}, RIGHT = {PAD_X, 0, SCR_W, SCR_H};
    static const Rect WORDS = {4, 8, PAD_X - 4, 22};
    const Problem *p = &m->p;
    /* Another sum is another page: they are not all as tall. */
    if (form_page(fb, &SCREEN, 1, says(says(says(6, say), p->text), p->more))) {
        text_fit(fb, SCREEN, text_px(&F_SMALL, say) < 120 ? MIDDLE - text_px(&F_SMALL, say) / 2 : 5, WORDS.y1 - 4, say, &F_SMALL, INK_2, 120);
        keys_put(fb, LEFT, MIDDLE - keys_wide(feet, &F_TINY) / 2, 152, feet, &F_TINY, INK_3, INK_3);
    }
    int lines = p->more[0] ? 3 : 2, y = 86 - (lines * 27 - 27) / 2;
    if (form_part(fb, (Rect){0, y - 20, PAD_X, y + 27 * (lines - 1) - 19}, says(says(1, p->text), p->more))) {
        text_mid(fb, LEFT, MIDDLE, y, p->text, &F_MID, INK);
        if (lines == 3) text_mid(fb, LEFT, MIDDLE, y + 27, p->more, &F_MID, INK);
    }
    /* What it comes to, with where the next figure goes. */
    y += 27 * (lines - 1);
    Rect line = {0, y - 19, PAD_X, y + 8};
    int dx = m->no ? shaken(m->no) : 0, full = figures(m) == FIGURES;
    if (form_part(fb, line, says(says_n((u32)(2 | (m->no > 0) << 2 | (m->yes > 0) << 3), dx), m->typed))) {
        u16 ink = m->yes ? MORNING : m->no ? RED : CYAN;
        char buf[16];
        *w_str(w_str(buf, p->ask), " ") = 0;
        int ask = text_px(&F_MID, buf), w = text_px(&F_MID, m->typed), x = MIDDLE - (ask + (w > 24 ? w : 24)) / 2 + dx;
        text_left(fb, LEFT, x, y, buf, &F_MID, m->yes ? MORNING : INK_2);
        text_left(fb, LEFT, x + ask, y, m->typed, &F_MID, ink);
        if (!m->yes && !m->no && !full) fill_rect(fb, (Rect){x + ask + w + 1, y - 15, x + ask + w + 3, y + 1}, CYAN);
    }
    for (int k = 0; k < KEYS; k++) {
        int x = PAD_X + (k % COLS) * (KEY_W + GAP), yy = PAD_Y + (k / COLS) * (KEY_H + GAP) + GAP, on = k == m->key && !m->yes;
        Rect r = {x, yy, x + KEY_W, yy + KEY_H};
        if (!form_part(fb, r, (u32)(k << 1 | on))) continue;
        int special = k == AT_RUB || k == AT_DONE;
        u16 ink = on ? ON_PRIMARY : INK;
        box_round(fb, RIGHT, r, 7, on ? PRIMARY : special ? QUIET_BOX : CARD_UP, 256);
        if (special) icon_put(fb, RIGHT, x + KEY_W / 2, yy + KEY_H / 2, k == AT_RUB ? ICON_BACKSPACE : ICON_CHECK, &F_ICON_BIG, ink, 256);
        else {
            char one[2] = {(char)(k == AT_NOUGHT ? '0' : '1' + k), 0};
            text_mid(fb, RIGHT, x + KEY_W / 2, yy + KEY_H / 2 + 7, one, &F_MID, ink);
        }
    }
}
