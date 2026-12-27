/* around.c — see around.h. */
#include "around.h"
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
    Rect r = around_room(corner, y0, y1);
    fill_rect(fb, r, page);
    if (corner == TOP_LEFT) text_left(fb, r, EDGE, y, s, f, c);
    else text_right(fb, r, SCR_W - EDGE, y, s, f, c);
    return r;
}

Rect around_name(u16 *fb, const char *s, u16 c, u16 page)
{
    return around_line(fb, TOP_LEFT, 3, 17, 14, s, &F_TEXT, c, page);
}

Rect around_about(u16 *fb, int n, const char *s, u16 page)
{
    return around_line(fb, TOP_LEFT, 18 + 9 * n, 27 + 9 * n, 25 + 9 * n, s, &F_TINY, INK_2, page);
}

Rect around_time(u16 *fb, const char *s, u16 page)
{
    return around_line(fb, TOP_RIGHT, 3, 21, 20, s, &F_MID, INK, page);
}

Rect around_which(u16 *fb, const char *s, u16 page)
{
    return around_line(fb, TOP_RIGHT, 22, 31, 29, s, &F_TINY, INK_2, page);
}

Rect around_low(u16 *fb, int n, const char *s, u16 c, u16 page)
{
    return around_line(fb, LOW_RIGHT, 145 - 11 * n, 156 - 11 * n, 154 - 11 * n, s, &F_SMALL, c, page);
}
