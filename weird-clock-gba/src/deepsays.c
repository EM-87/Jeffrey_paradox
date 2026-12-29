/* deepsays.c — see deepsays.h. */
#include "deepsays.h"
#include "around.h"
#include "shape.h"
#include "text.h"
#include <string.h>

#define RIGHT 236                    /* where a line is to end, at the most */
#define FOOT 156                     /* the last baseline; */
#define TOP 13                       /* and the first */
#define GAP 7                        /* from the edge */
#define ABOUT (&F_SMALL)
#define LEADING 10

/* From a fiftieth of the way to the first stop until there is room for the
 * words, which is nearly half of it; and they come then. */
int deep_aside(int s) { return DEEP_ASIDE * deep_eased(((s < 0 ? -s : s) - 1311) * 149 >> 10) >> 13 << 1; }
int deep_beside(int s) { return deep_eased(((s < 0 ? -s : s) - 29491) >> 2); }

/* Where a line on that baseline begins: clear of the disc in all of its
 * rows. */
static int begins(const Font *f, int y)
{
    int above = y - f->cap - 1 - AROUND_Y, below = y + 1 - AROUND_Y;
    int near = above >= 0 ? above : below <= 0 ? -below : 0, left = AROUND_R * AROUND_R - near * near;
    return AROUND_X - DEEP_ASIDE + GAP + (left > 0 ? (int)isqrt((u32)left) : 0);
}

/* So much of a text, for the drawing to have an end to it. */
static const char *part(char *buf, const char *s, int n)
{
    for (int i = 0; i < n; i++) buf[i] = s[i];
    buf[n] = 0;
    return buf;
}

static void add(DeepSaid *to, const char *s, const char *end, int y, const Font *f, int credit)
{
    if (to->lines == DEEP_LINES) return;
    to->line[to->lines].s = s;
    to->line[to->lines].n = (u8)(end - s);
    to->line[to->lines].credit = (u8)credit;
    to->line[to->lines].x = (short)begins(f, y);
    to->line[to->lines++].y = (short)y;
}

/* In as many lines as it takes; the baseline of the next. */
static int wrapped(DeepSaid *to, const char *s, int y, const Font *f, int leading, int credit)
{
    while (s && *s) {
        const char *next, *end = text_break(f, s, RIGHT - begins(f, y), &next);
        add(to, s, end, y, f, credit);
        s = next;
        y += leading;
    }
    return y;
}

void deep_set(DeepSaid *to, int stop)
{
    const char *name = deep_name(stop), *whose = deep_credit(stop);
    char buf[80];
    to->stop = (signed char)stop;
    to->names = to->lines = 0;
    if (!name) return;
    int y = TOP, one = RIGHT - begins(&F_TEXT, TOP), two = RIGHT - begins(&F_TEXT, TOP + 11);
    if (text_px(&F_TEXT, name) <= one) { add(to, name, name + strlen(name), y, &F_TEXT, 0); y += 12; }
    else {
        /* In two, as even as they can be; or where it stops for breath. */
        const char *at = 0;
        int best = 999;
        for (const char *p = name; *p; p++) {
            if (*p != ' ') continue;
            int a = text_px(&F_TEXT, part(buf, name, (int)(p - name))), b = text_px(&F_TEXT, p + 1), off = a > b ? a - b : b - a;
            if (p[-1] == ':') off = 0;
            if (a <= one && b <= two && off < best) { best = off; at = p; }
        }
        if (at) {
            add(to, name, at, y, &F_TEXT, 0);
            add(to, at + 1, name + strlen(name), y + 11, &F_TEXT, 0);
            y += 23;
        } else y = wrapped(to, name, y, &F_TEXT, 11, 0) + 1;
    }
    to->names = to->lines;
    y = wrapped(to, deep_story(stop), y, ABOUT, LEADING, 0);
    if (whose) wrapped(to, whose, y + 1, &F_TINY, 9, 1);
}

Rect deep_line(u16 *fb, const DeepSaid *said, int line, int alpha)
{
    if (line >= said->lines) return (Rect){0, 0, 0, 0};
    const Font *f = line < said->names ? &F_TEXT : said->line[line].credit ? &F_TINY : ABOUT;
    int x = said->line[line].x, y = said->line[line].y;
    char buf[80];
    /* The marks over a capital go as far as what hangs from the line above,
     * and those are its own. */
    Rect r = {x - 2, y - f->cap - 1, SCR_W, y + 2 < SCR_H ? y + 2 : SCR_H};
    fill_rect(fb, r, PAGE_BG);
    if (alpha > 0) {
        r.y0 -= 2;
        text_put(fb, r, x * 256, y, part(buf, said->line[line].s, said->line[line].n), f,
                 line < said->names ? INK : said->line[line].credit ? INK_2 : blend(PAGE_BG, INK, 210), alpha);
    }
    return r;
}

/* With the figures of a power where they go. */
static void raised(u16 *fb, Rect clip, int x, int y, char *s, int alpha)
{
    char *power = s;
    while (*power && *power != '^') power++;
    if (!*power) { text_put(fb, clip, x * 256, y, s, &F_TINY, CYAN, alpha); return; }
    *power++ = 0;
    int at = text_put(fb, clip, x * 256, y, s, &F_TINY, CYAN, alpha);
    char *rest = power;
    while (*rest && *rest != ' ') rest++;
    char kept = *rest;
    *rest = 0;
    at = text_put(fb, clip, at + 64, y - 3, power, &F_TINY, CYAN, alpha);
    *rest = kept;
    text_put(fb, clip, at, y, rest, &F_TINY, CYAN, alpha);
}

int deep_counter(u16 *fb, int s, int alpha, char was[DEEP_WHEN], Rect took[2])
{
    char buf[DEEP_WHEN], *over = 0, *at = buf;
    *deep_when(buf + 1, s) = 0;
    /* With how much of it is to be seen: what is there already is not
     * written again. */
    buf[0] = (char)(1 + (alpha >> 2));
    if (!strcmp(buf, was)) return 0;
    strcpy(was, buf);
    at++;
    int x = begins(&F_TINY, FOOT), above = begins(&F_TINY, FOOT - 9);
    if (text_px(&F_TINY, at) > RIGHT - x) {
        /* In two: at the last of its spaces that leaves room for either. */
        const char *next, *end = text_break(&F_TINY, at, RIGHT - above, &next);
        while (next && end > at && text_px(&F_TINY, end + 1) < 56) do end--; while (end > at && *end != ' ');
        if (end > at && *end == ' ') { buf[end - buf] = 0; over = at; at = buf + (end - buf) + 1; }
    }
    took[0] = (Rect){above - 2, FOOT - 9 - 10, SCR_W, FOOT - 9 + 2};
    took[1] = (Rect){x - 2, FOOT - 7, SCR_W, SCR_H};
    fill_rect(fb, took[0], PAGE_BG);
    fill_rect(fb, took[1], PAGE_BG);
    if (alpha <= 0) return 1;
    if (over) raised(fb, took[0], above, FOOT - 9, over, alpha);
    took[1].y0 -= over ? 0 : 3;
    raised(fb, took[1], x, FOOT, at, alpha);
    return 1;
}
