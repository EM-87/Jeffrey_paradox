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
                               ICON_LEFT, ICON_RIGHT, ICON_HOURGLASS, ICON_NOTE, ICON_CLOCK, ICON_TIMER};
    *f = code <= 10 ? &F_KEYS : &F_ICON;
    *glyph = code <= 10 ? 32 + code : ICONS[(code - 11) % (int)sizeof ICONS];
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
#ifndef __arm__
    if (x < clip.x0 || x + keys_wide(s, f) > clip.x1) text_cut(s);
#endif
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

/* ---- only what changes --------------------------------------------------------- */

#define PARTS 64
static u32 there[PARTS] EWRAM_BSS;             /* what each part says on the screen, */
static int known;                    /* of so many of them */
static int part;                     /* the next */
static int anew;                     /* all of it is being drawn */
static Rect changed[PARTS] EWRAM_BSS;
static int nchanged, given;

/* What there was is stirred first: a few flags and a small number would
 * otherwise come to the same as other flags and another number. */
u32 says_n(u32 before, int n)
{
    before = before * 16777619u + 2166136261u;
    for (int i = 0; i < 4; i++, n >>= 8) before = (before ^ (u32)(n & 255)) * 16777619u;
    return before;
}

u32 says(u32 before, const char *s)
{
    before = before * 16777619u + 2166136261u;
    while (*s) before = (before ^ (unsigned char)*s++) * 16777619u;
    return (before ^ 255u) * 16777619u;
}

static u16 under;                    /* what it is on, */
static int on_that;                  /* if that is not the page */

void form_forget(void) { known = on_that = 0; }

int form_page_on(u16 *fb, const Rect *areas, int n, u32 what, u16 page)
{
    part = 1;
    nchanged = given = 0;
    under = page;
    on_that = page != PAGE_BG;
    what = says_n(what, lang);
    anew = !known || there[0] != what;
    if (!anew) return 0;
    there[0] = what;
    known = 1;
    for (int i = 0; i < n; i++) fill_rect(fb, changed[nchanged++] = areas[i], page);
    return 1;
}

int form_page(u16 *fb, const Rect *areas, int n, u32 what) { return form_page_on(fb, areas, n, what, PAGE_BG); }

int form_part(u16 *fb, Rect r, u32 what)
{
    int k = part < PARTS - 1 ? part++ : part;
    what = says_n(says_n(what, r.x0 | r.y0 << 8), r.x1 | r.y1 << 8);
    if (k < known && there[k] == what) return 0;
    there[k] = what;
    if (known <= k) known = k + 1;
    if (anew) return 1;
    fill_rect(fb, r, on_that ? under : PAGE_BG);
    changed[nchanged < PARTS ? nchanged++ : PARTS - 1] = r;
    return 1;
}

int form_changed(Rect *r)
{
    if (given >= nchanged) return 0;
    *r = changed[given++];
    return 1;
}

/* ---- the time ------------------------------------------------------------------ */

static const Font *half_font(const Font *f) { return f == &F_BIG ? &F_MID : &F_SMALL; }

int hour_wide(int minute, const Font *f)
{
    char buf[8];
    *w_figures(buf, minute) = 0;
    return text_px(f, buf) + (hours12 ? f->cap / 5 + text_px(half_font(f), HALF_OF(minute)) : 0);
}

int hour_put(u16 *fb, Rect clip, int x, int y, int minute, const Font *f, u16 ink)
{
    char buf[8];
    *w_figures(buf, minute) = 0;
    x = (text_put(fb, clip, x * 256, y, buf, f, ink, 256) + 255) >> 8;
    if (hours12) x = (text_put(fb, clip, (x + f->cap / 5) * 256, y, HALF_OF(minute), half_font(f), ink, 256) + 255) >> 8;
    return x;
}

void hour_mid(u16 *fb, Rect clip, int x, int y, int minute, const Font *f, u16 ink)
{
    char buf[8];
    if (hours12) { hour_put(fb, clip, x - hour_wide(minute, f) / 2, y, minute, f, ink); return; }
    *w_figures(buf, minute) = 0;
    text_mid(fb, clip, x, y, buf, f, ink);
}

/* ---- lists ------------------------------------------------------------------- */

void form_title(u16 *fb, const char *s) { text_left(fb, SCREEN, 9, 15, s, &F_BOLD, INK); }

void form_new(u16 *fb, const char *also)
{
    Rect b = {213, 3, 234, 18};
    box_round(fb, SCREEN, b, 5, PRIMARY_BOX, 256);
    icon_put(fb, SCREEN, 223, 10, ICON_PLUS, &F_ICON, ON_BOX, 256);
    char buf[40];
    *w_str(w_str(buf, also), GSTART) = 0;
    keys_put(fb, SCREEN, 211 - keys_wide(buf, &F_TINY), 14, buf, &F_TINY, INK_2, INK_2);
}

Rect form_card_rect(int row)
{
    Rect r = {4, 22 + 45 * row, 236, 22 + 45 * row + 42};
    return r;
}

void form_card(u16 *fb, int row, int on)
{
    if (on) box_lit(fb, SCREEN, form_card_rect(row), 8, 320, PRIMARY, CARD_UP);
    else box_lined(fb, SCREEN, form_card_rect(row), 8, 256, CARD_LINE, CARD);
}

int form_card_hour(u16 *fb, int row, int x, int minute, u16 ink)
{
    int y = form_card_rect(row).y0 + 23;
    char buf[8];
    if (hours12) {
        text_right(fb, SCREEN, x, y, HALF_OF(minute), &F_TINY, ink);
        x -= text_px(&F_TINY, "pm") + 2;
    }
    *w_figures(buf, minute) = 0;
    text_right(fb, SCREEN, x, y, buf, &F_MID, ink);
    return x - text_px(&F_MID, buf);
}

void form_bar(u16 *fb, int y0, int y1, int top, int shown, int n)
{
    int over = n > shown, h = y1 - y0;
    if (!form_part(fb, (Rect){237, y0, 240, y1}, over ? (u32)(top << 8 | n) : 0) || !over) return;
    int len = h * shown / n;
    int at = y0 + (h - len) * top / (n - shown);
    fill_rect(fb, (Rect){238, y0, 239, y1}, CARD_LINE);
    fill_rect(fb, (Rect){237, at, 240, at + len}, INK_2);
}

void form_scroll(u16 *fb, int top, int n) { form_bar(fb, 24, 154, top, FORM_ROWS, n); }

void form_empty(u16 *fb, int icon, const char *line, const char *how)
{
    box_round(fb, SCREEN, (Rect){102, 46, 138, 82}, 18, CARD, 256);
    icon_put(fb, SCREEN, 120, 64, icon, &F_ICON_BIG, INK_2, 256);
    text_mid(fb, SCREEN, 120, 100, line, &F_TEXT, INK);
    keys_put(fb, SCREEN, 120 - keys_wide(how, &F_SMALL) / 2, 116, how, &F_SMALL, INK_2, INK_2);
}

/* ---- forms -------------------------------------------------------------------- */

void form_cursor(u16 *fb, Rect r) { box_lit(fb, SCREEN, r, 5, 256, PRIMARY, CARD_UP); }

void form_row(u16 *fb, Rect r, const char *name, const char *value, int on, int dim)
{
    u32 what = says((u32)(on | dim << 1), name);
    int is_switch = value == FORM_ON || value == FORM_OFF;
    if (!form_part(fb, r, is_switch ? what + 1 + (value == FORM_ON) : says(what, value))) return;
    if (on) form_cursor(fb, r);
    int y = (r.y0 + r.y1) / 2 + 4;
    int x = text_put(fb, SCREEN, (r.x0 + 6) * 256, y, name, &F_SMALL, dim ? INK_3 : on ? INK : INK_2, 256) >> 8;
    if (is_switch) {
        toggle_put(fb, SCREEN, r.x1 - 6 - TOGGLE_W, (r.y0 + r.y1 - TOGGLE_H) / 2, value == FORM_ON ? 256 : 0, dim);
        return;
    }
    /* The value on the right, or as much of it as there is room for. */
    int w = text_px(&F_SMALL, value), room = r.x1 - 6 - (x + 6);
    u16 c = dim ? INK_3 : on ? CYAN : INK;
    if (w <= room) text_right(fb, SCREEN, r.x1 - 6, y, value, &F_SMALL, c);
    else text_fit(fb, SCREEN, x + 6, y, value, &F_SMALL, c, room);
}

/* ---- beside a dial ------------------------------------------------------------- */

Rect form_line(int k)
{
    int y = COLUMN_TOP + FORM_ROW_H * k;
    Rect r = {COLUMN_LEFT, y, COLUMN_RIGHT, y + FORM_ROW_H};
    return r;
}

void form_beside(u16 *fb, const char *title)
{
    const Rect r[3] = {{0, 0, SCR_W, 20}, {COLUMN_LEFT - 2, 20, SCR_W, 138}, form_legend_rect()};
    if (form_page(fb, r, 3, says(3, title))) form_title(fb, title);
}

void form_delete(u16 *fb, Rect r, int on)
{
    if (!form_part(fb, r, (u32)on)) return;
    if (on) form_cursor(fb, r);
    text_left(fb, SCREEN, r.x0 + 6, (r.y0 + r.y1) / 2 + 4, T("Eliminar", "Delete"), &F_SMALL, on ? RED : INK_2);
}

/* One of the boxes, with two figures in it. */
static void figures(u16 *fb, Rect r, const char *s, int on, int dim)
{
    if (on) form_cursor(fb, r);
    else box_round(fb, SCREEN, r, 5, CARD, 256);
    text_mid(fb, SCREEN, (r.x0 + r.x1) / 2, r.y0 + 20, s, &F_MID, dim ? INK_3 : on ? CYAN : INK);
}

void form_hour(u16 *fb, int minute, int cursor, const char *which, int dim)
{
    enum { TOP = 20, FOOT = COLUMN_TOP - 2, WIDE = 37, GAP = 7 };
    const Rect hour = {COLUMN_LEFT, TOP, COLUMN_LEFT + WIDE, FOOT};
    const Rect min = {hour.x1 + GAP, TOP, hour.x1 + GAP + WIDE, FOOT}, more = {COLUMN_RIGHT - 22, TOP, COLUMN_RIGHT, FOOT};
    char buf[8], *p = buf;
    *w_figures(buf, minute) = 0;
    while (*p != ':') p++;
    *p++ = 0;
    if (form_part(fb, (Rect){hour.x0, TOP, min.x0, FOOT}, says((u32)((cursor == ON_HOUR) | dim << 1), buf))) {
        figures(fb, hour, buf, cursor == ON_HOUR, dim);
        text_mid(fb, SCREEN, hour.x1 + GAP / 2, TOP + 19, ":", &F_MID, dim ? INK_3 : INK_2);
    }
    if (form_part(fb, (Rect){min.x0, TOP, more.x0, FOOT}, says((u32)((cursor == ON_MINUTE) | dim << 1 | (minute < 720) << 2), p))) {
        figures(fb, min, p, cursor == ON_MINUTE, dim);
        if (hours12) text_left(fb, SCREEN, min.x1 + 2, TOP + 20, HALF_OF(minute), &F_SMALL, dim ? INK_3 : INK_2);
    }
    if (!form_part(fb, more, which ? says((u32)(cursor == ON_WHICH), which) : 0) || !which) return;
    if (cursor == ON_WHICH) form_cursor(fb, more);
    int x = (more.x0 + more.x1) / 2, y = (more.y0 + more.y1) / 2;
    if (*which) text_mid(fb, SCREEN, x, y + 4, which, &F_SMALL, cursor == ON_WHICH ? CYAN : INK);
    else icon_put(fb, SCREEN, x, y, ICON_PLUS, &F_ICON, cursor == ON_WHICH ? CYAN : INK_2, 256);
}

/* ---- the foot ------------------------------------------------------------------ */

Rect form_legend_rect(void) { Rect r = {0, 138, SCR_W, SCR_H}; return r; }

static void centred(u16 *fb, int y, const char *s, u16 c)
{
    keys_put(fb, form_legend_rect(), (SCR_W - keys_wide(s, &F_TINY)) / 2, y, s, &F_TINY, c, c);
}

void form_legend(u16 *fb, const char *here, const char *always)
{
    Rect r = form_legend_rect();
    if (always) r.y1 = 149;
    if (form_part(fb, r, says(1, here))) centred(fb, always ? 146 : 156, here, INK_2);
    if (!always) return;
    r = (Rect){0, 149, SCR_W, SCR_H};
    if (form_part(fb, r, says(2, always))) centred(fb, 157, always, INK_3);
}
