/* shape.c — see shape.h. */
#include "shape.h"
#include "text.h"

static inline int clamp256(int v) { return v < 0 ? 0 : v > 256 ? 256 : v; }

static void span(u16 *fb, Rect clip, int x0, int x1, int y, u16 c, int alpha)
{
    if (y < clip.y0 || y >= clip.y1) return;
    if (x0 < clip.x0) x0 = clip.x0;
    if (x1 > clip.x1) x1 = clip.x1;
    if (x0 >= x1) return;
    if (alpha >= 256) { fill_rect(fb, (Rect){x0, y, x1, y + 1}, c); return; }
    u16 *p = fb + y * SCR_W;
    for (int x = x0; x < x1; x++) p[x] = blend(p[x], c, alpha);
}

void box_round(u16 *fb, Rect clip, Rect r, int rad, u16 c, int alpha)
{
    if (rect_empty(r)) return;
    int w = r.x1 - r.x0, h = r.y1 - r.y0;
    if (rad * 2 > w) rad = w / 2;
    if (rad * 2 > h) rad = h / 2;
    if (alpha >= 256) fill_rect(fb, rect_clip((Rect){r.x0, r.y0 + rad, r.x1, r.y1 - rad}, clip), c);
    else for (int y = r.y0 + rad; y < r.y1 - rad; y++) span(fb, clip, r.x0, r.x1, y, c, alpha);
    for (int j = 0; j < rad; j++) {
        /* A row of the corners, from the top and from the bottom at once:
         * how much of each pixel the round corner leaves, from the edge in
         * until it is all of it. */
        int dy = (rad - j) * 256 - 128, i;
        for (i = 0; i < rad; i++) {
            int dx = (rad - i) * 256 - 128;
            int cov = clamp256(rad * 256 + 128 - (int)isqrt((u32)(dx * dx + dy * dy)));
            if (cov >= 256) break;
            if (!cov) continue;
            int a = cov * alpha >> 8;
            const int xs[2] = {r.x0 + i, r.x1 - 1 - i}, ys[2] = {r.y0 + j, r.y1 - 1 - j};
            for (int k = 0; k < 4; k++) {
                int x = xs[k & 1], y = ys[k >> 1];
                if (x < clip.x0 || x >= clip.x1 || y < clip.y0 || y >= clip.y1) continue;
                u16 *p = &fb[y * SCR_W + x];
                *p = blend(*p, c, a);
            }
        }
        span(fb, clip, r.x0 + i, r.x1 - i, r.y0 + j, c, alpha);
        span(fb, clip, r.x0 + i, r.x1 - i, r.y1 - 1 - j, c, alpha);
    }
}

void box_lined(u16 *fb, Rect clip, Rect r, int rad, int width, u16 line, u16 fill)
{
    box_round(fb, clip, r, rad, line, 256);
    /* A line of a pixel and a half is one whole and the next half. */
    int whole = width >> 8, part = width & 255;
    if (part) {
        Rect in = {r.x0 + whole, r.y0 + whole, r.x1 - whole, r.y1 - whole};
        box_round(fb, clip, in, rad - whole, fill, 256 - part);
        whole++;
    }
    Rect in = {r.x0 + whole, r.y0 + whole, r.x1 - whole, r.y1 - whole};
    box_round(fb, clip, in, rad - whole > 0 ? rad - whole : 0, fill, 256);
}

void disc_put(u16 *fb, Rect clip, int cx, int cy, int r, u16 c, int alpha)
{
    ring_put(fb, clip, cx, cy, 0, r, c, alpha);
}

/* Row by row, only the line's own pixels: a ring the size of the screen is
 * two dozen thousand pixels of nothing round a few hundred of line. */
HOT void ring_put(u16 *fb, Rect clip, int cx, int cy, int r, int half, u16 c, int alpha)
{
    int out = r + half + 128, in = r - half - 128;
    int y0 = (cy - out) >> 8, y1 = ((cy + out) >> 8) + 1, split = cx >> 8;
    if (y0 < clip.y0) y0 = clip.y0;
    if (y1 > clip.y1) y1 = clip.y1;
    /* A line thinner than a pixel is a pixel wide and fainter. */
    int most = half * 2 < 256 ? half * 2 : 256;
    u32 out2 = (u32)out * (u32)out, in2 = in > 0 ? (u32)in * (u32)in : 0;
    u32 whole2 = !r && half > 128 ? (u32)(half - 128) * (u32)(half - 128) : 0;    /* inside a disc */
    for (int y = y0; y < y1; y++) {
        int dy = y * 256 + 128 - cy;
        u32 dy2 = (u32)(dy * dy);
        if (dy2 >= out2) continue;
        int xo = (int)isqrt(out2 - dy2), xi = dy2 < in2 ? (int)isqrt(in2 - dy2) : 0;
        u16 *p = fb + y * SCR_W;
        for (int side = 0; side < 2; side++) {
            int x0 = side ? (cx + xi - 128) >> 8 : (cx - xo - 128) >> 8;
            int x1 = side ? ((cx + xo + 128) >> 8) + 1 : ((cx - xi + 128) >> 8) + 1;
            if (side && x0 < split) x0 = split;
            if (!side && x1 > split) x1 = split;
            if (x0 < clip.x0) x0 = clip.x0;
            if (x1 > clip.x1) x1 = clip.x1;
            for (int x = x0; x < x1; x++) {
                int dx = x * 256 + 128 - cx;
                u32 d2 = (u32)(dx * dx) + dy2;
                int cov = most;
                if (d2 > whole2 || !whole2) {
                    if (d2 >= out2 || d2 < in2) continue;
                    int d = (int)isqrt(d2) - r;
                    int e = half + 128 - (d < 0 ? -d : d);
                    if (e < cov) cov = e;
                }
                if (cov > 0) p[x] = blend(p[x], c, cov * alpha >> 8);
            }
        }
    }
}

void toggle_put(u16 *fb, Rect clip, int x, int y, int at, int dim)
{
    /* The app's: a track, and a knob wider than it. */
    u16 track = mix(QUIET_BOX, PRIMARY_BOX, at), knob = mix(HEX(0xB9C0CC), PRIMARY, at);
    if (dim) { track = mix(CARD, track, 128); knob = mix(CARD, knob, 128); }
    box_round(fb, clip, (Rect){x + 1, y + 2, x + TOGGLE_W - 1, y + TOGGLE_H - 2}, 4, track, 256);
    int r = TOGGLE_H * 128 - 64;
    disc_put(fb, clip, x * 256 + TOGGLE_H * 128 + (TOGGLE_W - TOGGLE_H) * at, y * 256 + TOGGLE_H * 128, r, knob, 256);
}

u16 bell_colour(int part, int row)
{
    if (part == BELL_CLAPPER) return HEX(0xE68A00);
    if (part == BELL_GLOW) return HEX(0xFFF3B8);
    if (part == BELL_BAND) return HEX(0xFFA41C);
    return mix(HEX(0xFFE14D), HEX(0xFFB422), clampi(row * 256 / 34, 0, 256));
}

void bell_put(u16 *fb, int cx, int cy)
{
    static const u8 PART[] = {BELL_CLAPPER, BELL_BODY, BELL_GLOW, BELL_BAND};
    int top = cy - BELL_SIZE / 2;
    for (unsigned k = 0; k < sizeof PART; k++)
        for (int y = 0; y < BELL_SIZE; y++)
            icon_put(fb, (Rect){0, top + y, SCR_W, top + y + 1}, cx, cy, PART[k], &F_BELL,
                     bell_colour(PART[k], y), PART[k] == BELL_GLOW ? 200 : 256);
}
