/* form.c — see form.h. */
#include "form.h"
#include "shape.h"

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* ---- buttons in a text ----------------------------------------------------- */

/* The stretch of a text up to its next button, or its end. */
static const char *stretch(const char *s, char *out, int room)
{
    int n = 0;
    while (*(const unsigned char *)s >= 32 && n < room - 1) out[n++] = *s++;
    out[n] = 0;
    return s;
}

/* A button or an icon: which face has it, which of its glyphs, and how wide
 * it is with the gap after it. */
static int sign(int code, const Font **f, int *glyph)
{
    static const u8 ICONS[] = {ICON_PLAYPAUSE, ICON_FLAG, 0, ICON_RESET, ICON_CALENDAR, ICON_ALARM, ICON_STOPWATCH,
                               ICON_LEFT, ICON_RIGHT};
    *f = code <= 9 ? &F_KEYS : &F_ICON;
    *glyph = code <= 9 ? 32 + code : ICONS[(code - 11) % (int)sizeof ICONS];
    char ch[2] = {(char)*glyph, 0};
    return text_px(*f, ch) + 1;
}

int keys_wide(const char *s, const Font *f)
{
    char part[48];
    int w = 0, g;
    const Font *kf;
    while (*s) {
        if (*(const unsigned char *)s < 32) { w += sign(*s++, &kf, &g); continue; }
        s = stretch(s, part, sizeof part);
        w += text_px(f, part);
    }
    return w;
}

int keys_put(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 ink, u16 key)
{
    char part[48];
    const Font *kf;
    int g;
    while (*s) {
        if (*(const unsigned char *)s < 32) {
            int w = sign(*s++, &kf, &g);
            icon_put(fb, clip, x + (w - 1) / 2, y - f->cap / 2, g, kf, key, 256);
            x += w;
            continue;
        }
        s = stretch(s, part, sizeof part);
        x = (text_put(fb, clip, x * 256, y, part, f, ink, 256) + 255) >> 8;
    }
    return x;
}

int keys_plot(TextPlot text, TextPlot keys, void *to, int x, int y, const char *s, const Font *f)
{
    char part[48];
    const Font *kf;
    int g;
    while (*s) {
        if (*(const unsigned char *)s < 32) {
            int w = sign(*s++, &kf, &g);
            icon_plot(keys, to, x + (w - 1) / 2, y - f->cap / 2, g, kf);
            x += w;
            continue;
        }
        s = stretch(s, part, sizeof part);
        x = (text_plot(text, to, x * 256, y, part, f) + 255) >> 8;
    }
    return x;
}

/* ---- lists ------------------------------------------------------------------- */

void form_title(u16 *fb, const char *s) { text_left(fb, SCREEN, 9, 15, s, &F_BOLD, INK); }

void form_new(u16 *fb)
{
    Rect b = {212, 3, 233, 18};
    box_round(fb, SCREEN, b, 5, PRIMARY_BOX, 256);
    icon_put(fb, SCREEN, 222, 10, ICON_PLUS, &F_ICON, ON_BOX, 256);
    icon_put(fb, SCREEN, 203, 10, KEY_R, &F_KEYS, INK_2, 256);
}

Rect form_card_rect(int row)
{
    Rect r = {4, 22 + 45 * row, 236, 22 + 45 * row + 42};
    return r;
}

void form_card(u16 *fb, int row, int on)
{
    box_lined(fb, SCREEN, form_card_rect(row), 8, on ? 320 : 256, on ? PRIMARY : CARD_LINE, on ? CARD_UP : CARD);
}

void form_scroll(u16 *fb, int top, int n)
{
    if (n <= FORM_ROWS) return;
    int y0 = 24, h = 130, len = h * FORM_ROWS / n;
    int at = y0 + (h - len) * top / (n - FORM_ROWS);
    fill_rect(fb, (Rect){238, y0, 239, y0 + h}, CARD_LINE);
    fill_rect(fb, (Rect){237, at, 240, at + len}, INK_2);
}

void form_empty(u16 *fb, int icon, const char *line, const char *how)
{
    box_round(fb, SCREEN, (Rect){102, 46, 138, 82}, 18, CARD, 256);
    icon_put(fb, SCREEN, 120, 64, icon, &F_ICON_BIG, INK_2, 256);
    text_mid(fb, SCREEN, 120, 100, line, &F_TEXT, INK);
    keys_put(fb, SCREEN, 120 - keys_wide(how, &F_SMALL) / 2, 116, how, &F_SMALL, INK_2, INK_2);
}

/* ---- forms -------------------------------------------------------------------- */

void form_cursor(u16 *fb, Rect r) { box_lined(fb, SCREEN, r, 5, 256, PRIMARY, CARD_UP); }

void form_row(u16 *fb, Rect r, const char *name, const char *value, int on, int dim)
{
    if (on) form_cursor(fb, r);
    int y = (r.y0 + r.y1) / 2 + 4;
    int x = text_put(fb, SCREEN, (r.x0 + 6) * 256, y, name, &F_SMALL, dim ? INK_3 : on ? INK : INK_2, 256) >> 8;
    if (value == FORM_ON || value == FORM_OFF) {
        toggle_put(fb, SCREEN, r.x1 - 6 - TOGGLE_W, (r.y0 + r.y1 - TOGGLE_H) / 2, value == FORM_ON ? 256 : 0, dim);
        return;
    }
    /* The value on the right, or as much of it as there is room for. */
    int w = text_px(&F_SMALL, value), room = r.x1 - 6 - (x + 6);
    u16 c = dim ? INK_3 : on ? CYAN : INK;
    if (w <= room) text_right(fb, SCREEN, r.x1 - 6, y, value, &F_SMALL, c);
    else text_fit(fb, SCREEN, x + 6, y, value, &F_SMALL, c, room);
}

/* ---- the foot ------------------------------------------------------------------ */

Rect form_legend_rect(void) { Rect r = {0, 138, SCR_W, SCR_H}; return r; }

static void centred(u16 *fb, int y, const char *s, u16 c)
{
    keys_put(fb, form_legend_rect(), (SCR_W - keys_wide(s, &F_TINY)) / 2, y, s, &F_TINY, c, c);
}

void form_legend(u16 *fb, const char *here, const char *always)
{
    fill_rect(fb, form_legend_rect(), PAGE_BG);
    centred(fb, always ? 146 : 156, here, INK_2);
    if (always) centred(fb, 157, always, INK_3);
}
