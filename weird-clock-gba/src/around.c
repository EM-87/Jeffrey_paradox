/* around.c — see around.h. */
#include "around.h"
#include "place.h"
#include "shape.h"

#define EDGE 6                             /* from the screen's edge */

Rect around_room(int corner, int y0, int y1)
{
    /* The disc is widest at the row of these nearest its middle. */
    int near = y1 <= AROUND_Y ? AROUND_Y - y1 : y0 >= AROUND_Y ? y0 - AROUND_Y : 0;
    int half = near >= AROUND_R ? 0 : (int)isqrt((u32)(AROUND_R * AROUND_R - near * near)) + 1;
    if (corner == TOP_LEFT) return (Rect){0, y0, AROUND_X - half, y1};
    return (Rect){AROUND_X + half, y0, SCR_W, y1};
}

Rect around_line(u16 *fb, int corner, int y0, int y1, int y, const char *s, const Font *f, u16 c, u16 page)
{
    /* Each row is cleared as far as the disc lets it. What is written there
     * has the room there is at the row of its capitals nearest the disc: up
     * to a margin, or if it needs it to the screen's edge. */
    for (int k = y0; k < y1; k++) fill_rect(fb, around_room(corner, k, k + 1), page);
    Rect r = around_room(corner, corner == LOW_RIGHT ? y1 - 1 : y0, corner == LOW_RIGHT ? y1 : y0 + 1);
    Rect at = corner == LOW_RIGHT ? around_room(corner, y - f->cap, y - f->cap + 1) : around_room(corner, y - 1, y);
    r.y0 = y0;
    r.y1 = y1;
    int w = text_px(f, s), wide = at.x1 - at.x0 - EDGE;
    if (corner == TOP_LEFT) text_fit(fb, r, EDGE, y, s, f, c, wide);
    else if (w > wide) text_fit(fb, r, at.x0, y, s, f, c, wide + EDGE - 1);
    else text_right(fb, r, SCR_W - EDGE, y, s, f, c);
    return r;
}

Rect around_name(u16 *fb, const char *s, u16 c, u16 page)
{
    return around_line(fb, TOP_LEFT, 3, 17, 14, s, &F_TEXT, c, page);
}

const char *broken(const char *s, char *first, int one, int two, const Font *f)
{
    int best = 0, least = 1000;
    for (int i = 0; s[i] && i < 31; i++) {
        first[i] = s[i];
        if (s[i] != ' ' && s[i] != '-') continue;
        first[i + (s[i] == '-')] = 0;
        int a = text_px(f, first), b = text_px(f, s + i + 1), worst = a > b ? a : b;
        first[i] = s[i];
        if (a <= one && b <= two && worst < least) { least = worst; best = i + 1; }
    }
    if (!best) return 0;
    first[best - (s[best - 1] == ' ')] = 0;
    return s + best;
}

void around_under(u16 *fb, const char *one, const char *two, u16 page, Rect dirty[2])
{
    char s[64];
    Rect a = around_room(TOP_RIGHT, 21, 30), b = around_room(TOP_RIGHT, 30, 40);
    if (!*two && text_px(&F_TINY, one) > a.x1 - a.x0 - EDGE) {
        const char *rest = broken(one, s, a.x1 - a.x0 - EDGE, b.x1 - b.x0 - EDGE, &F_TINY);
        if (rest) { two = rest; one = s; }
    }
    dirty[0] = around_line(fb, TOP_RIGHT, 21, 30, 28, one, &F_TINY, INK_2, page);
    dirty[1] = around_line(fb, TOP_RIGHT, 30, 40, 37, two, &F_TINY, INK_2, page);
}

int around_title(u16 *fb, const char *name, const char *first, const char *second, u16 c, u16 page, Rect *dirty)
{
    char s[64];
    int y, fits = 1;
    /* All the room there is, row by row: a line in it is as wide as its
     * narrowest row lets it, and the next may be shorter. */
    for (int i = 0; i < AROUND_PLACE; i++) {
        int y0 = 3 + 8 * i, y1 = i == AROUND_PLACE - 1 ? 44 : y0 + 8;
        dirty[i] = around_room(TOP_LEFT, y0, y0 + 1);
        dirty[i].y1 = y1;
        for (int k = y0; k < y1; k++) fill_rect(fb, around_room(TOP_LEFT, k, k + 1), page);
    }
    Rect line = around_room(TOP_LEFT, 3, 17), small = around_room(TOP_LEFT, 3, 15);
    Rect one = around_room(TOP_LEFT, 3, 14), two = around_room(TOP_LEFT, 13, 24);
    const char *rest;
    if (text_px(&F_TEXT, name) <= line.x1 - EDGE) text_left(fb, line, EDGE, y = 14, name, &F_TEXT, c);
    else if (text_px(&F_SMALL, name) <= small.x1 - EDGE) text_left(fb, small, EDGE, y = 12, name, &F_SMALL, c);
    else if ((rest = broken(name, s, one.x1 - EDGE, two.x1 - EDGE, &F_SMALL)) != 0) {
        text_left(fb, one, EDGE, 11, s, &F_SMALL, c);
        text_left(fb, two, EDGE, y = 21, rest, &F_SMALL, c);
    } else {
        text_fit(fb, small, EDGE, y = 12, name, &F_SMALL, c, small.x1 - EDGE);
        fits = 0;
    }
    text_left(fb, around_room(TOP_LEFT, y + 3, y + 13), EDGE, y + 11, first, &F_TINY, INK_2);
    text_left(fb, around_room(TOP_LEFT, y + 13, y + 22), EDGE, y + 20, second, &F_TINY, INK_2);
    return fits;
}

int around_place(u16 *fb, const char *name, int lat, int lon, u16 c, u16 page, Rect *dirty)
{
    char where[2][16];
    place_fmt_lat(where[0], lat);
    place_fmt_lon(where[1], lon);
    return around_title(fb, name, where[0], where[1], c, page, dirty);
}

static u8 alone;
void around_alone(int yes) { alone = (u8)yes; }

Rect around_row(int y, int x0, int x1)
{
    if (alone) {
        x0 = around_room(TOP_LEFT, y, y + 1).x1;
        x1 = around_room(TOP_RIGHT, y, y + 1).x0;
    } else if (y >= 3 && y < 46) {
        x0 = around_room(TOP_LEFT, y, y + 1).x1;
        x1 = around_room(TOP_RIGHT, y, y + 1).x0;
    } else if (y >= 130 && y < 157) x1 = around_room(LOW_RIGHT, y, y + 1).x0;
    return (Rect){x0, y, x1, y + 1};
}

void around_restore(u16 *fb, const u16 *still, int x0, int x1)
{
    int top = alone ? SCR_H : 46, foot = alone ? SCR_H : 130;
    for (int y = 0; y < top; y++) copy_rect(fb, still, around_row(y, x0, x1));
    copy_rect(fb, still, (Rect){x0, top, x1, foot});
    for (int y = foot; y < SCR_H; y++) copy_rect(fb, still, around_row(y, x0, x1));
}

void around_show(u16 *fb, const u16 *from, Rect r)
{
    for (int y = r.y0; y < r.y1; y++) {
        Rect in = around_row(y, 0, SCR_W);
        if (in.x0 > r.x0) copy_rect(fb, from, (Rect){r.x0, y, in.x0 < r.x1 ? in.x0 : r.x1, y + 1});
        if (in.x1 < r.x1) copy_rect(fb, from, (Rect){in.x1 > r.x0 ? in.x1 : r.x0, y, r.x1, y + 1});
    }
}

Rect around_about(u16 *fb, int n, const char *s, u16 page)
{
    return around_line(fb, TOP_LEFT, 18 + 9 * n, 27 + 9 * n, 25 + 9 * n, s, &F_TINY, INK_2, page);
}

static Rect low(u16 *fb, int n, const char *s, const Font *f, u16 c, u16 page)
{
    const int y0 = 145 - 11 * n, y1 = y0 + 11;
    return around_line(fb, LOW_RIGHT, y0, y1, y1 - 2, s, f, c, page);
}

Rect around_low(u16 *fb, int n, const char *s, u16 c, u16 page) { return low(fb, n, s, &F_SMALL, c, page); }
Rect around_when(u16 *fb, int n, const char *s, u16 c, u16 page) { return low(fb, n, s, hours12 ? &F_TINY : &F_SMALL, c, page); }
