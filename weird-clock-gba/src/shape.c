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

/* How much of the line there is so far in from the edge, of 256, both Q8:
 * all of it, and then what it lets in, less and less. */
#define LET_IN 72
#define FADES (3 * 256)
static int let_in(int deep, int width)
{
    int in = deep + 128 - width;                 /* the pixel's own far side */
    if (in <= 0) return 256;
    int left = FADES + 128 - in, glow = left <= 0 ? 0 : LET_IN * left / FADES * left / FADES;
    return in >= 256 ? glow : 256 - in + (glow * in >> 8);
}

void box_lit(u16 *fb, Rect clip, Rect r, int rad, int width, u16 line, u16 fill)
{
    enum { DEEP = 5 };
    u16 at[DEEP];
    for (int k = 0; k < DEEP; k++) at[k] = blend(fill, line, let_in(k * 256 + 128, width));
    fill_rect(fb, rect_clip((Rect){r.x0 + rad, r.y0 + DEEP, r.x1 - rad, r.y1 - DEEP}, clip), fill);
    fill_rect(fb, rect_clip((Rect){r.x0 + DEEP, r.y0 + rad, r.x0 + rad, r.y1 - rad}, clip), fill);
    fill_rect(fb, rect_clip((Rect){r.x1 - rad, r.y0 + rad, r.x1 - DEEP, r.y1 - rad}, clip), fill);
    for (int k = 0; k < DEEP; k++) {
        span(fb, clip, r.x0 + rad, r.x1 - rad, r.y0 + k, at[k], 256);
        span(fb, clip, r.x0 + rad, r.x1 - rad, r.y1 - 1 - k, at[k], 256);
    }
    for (int y = r.y0 + rad; y < r.y1 - rad; y++)
        for (int k = 0; k < DEEP; k++) {
            if (y < clip.y0 || y >= clip.y1) break;
            if (r.x0 + k >= clip.x0 && r.x0 + k < clip.x1) fb[y * SCR_W + r.x0 + k] = at[k];
            if (r.x1 - 1 - k >= clip.x0 && r.x1 - 1 - k < clip.x1) fb[y * SCR_W + r.x1 - 1 - k] = at[k];
        }
    for (int j = 0; j < rad; j++)
        for (int i = 0; i < rad; i++) {
            int dx = (rad - i) * 256 - 128, dy = (rad - j) * 256 - 128;
            int deep = rad * 256 - (int)isqrt((u32)(dx * dx + dy * dy)), cov = clamp256(deep + 128);
            if (!cov) continue;
            u16 c = blend(fill, line, let_in(deep < 128 ? 128 : deep, width));
            const int xs[2] = {r.x0 + i, r.x1 - 1 - i}, ys[2] = {r.y0 + j, r.y1 - 1 - j};
            for (int k = 0; k < 4; k++) {
                int x = xs[k & 1], y = ys[k >> 1];
                if (x < clip.x0 || x >= clip.x1 || y < clip.y0 || y >= clip.y1) continue;
                fb[y * SCR_W + x] = blend(fb[y * SCR_W + x], c, cov);
            }
        }
}

void disc_put(u16 *fb, Rect clip, int cx, int cy, int r, u16 c, int alpha)
{
    ring_put(fb, clip, cx, cy, 0, r, c, alpha);
}

/* A band round a middle, from one distance to another (both Q8), and how
 * much of a pixel at each distance in it is covered, of 32: by the square
 * of the distance, in even steps, so that there is no root a pixel but one
 * a step. */
#define STEPS 64
typedef struct { u32 from, size; int shift, k; u8 share[STEPS + 1]; } Band;

HOT_NEAR static void band_make(Band *b, int from, int to, int inner, int outer, int most, int alpha)
{
    b->from = from > 0 ? (u32)from * (u32)from : 0;
    b->size = (u32)to * (u32)to - b->from;
    b->shift = 0;
    while (b->size >> b->shift >= 1024) b->shift++;
    b->k = STEPS * 1024 / (int)((b->size >> b->shift) + 1);
    u32 at = b->from + b->size / (2 * STEPS);
    for (int i = 0; i <= STEPS; i++, at += b->size / STEPS) {
        int d = (int)isqrt(at), cov = most, e = outer + 128 - d;
        if (e < cov) cov = e;
        if (inner >= 0 && (e = d - inner + 128) < cov) cov = e;
        b->share[i] = (u8)(cov <= 0 ? 0 : ((cov * alpha >> 8) + 4) >> 3);
    }
}

/* What a ring is drawn in, for the rest of these. */
typedef struct { u16 *fb; Rect box; int cx, cy; u16 c; u32 ink; } Put;

/* The pixels of a row from x0 to x1 that are in the band; dy2, how far up
 * or down the row is, squared. */
HOT_NEAR static void band_row(const Put *t, int y, int x0, int x1, u32 dy2, const Band *b)
{
    if (x0 < t->box.x0) x0 = t->box.x0;
    if (x1 > t->box.x1) x1 = t->box.x1;
    u16 *p = t->fb + y * SCR_W + x0, *end = p + (x1 - x0), c = t->c;
    u32 ink = t->ink, size = b->size;
    int dx = x0 * 256 + 128 - t->cx, shift = b->shift, k = b->k;
    /* (dx + 256)^2 - dx^2, and how that grows. */
    u32 d2 = (u32)(dx * dx) + dy2 - b->from, step = (u32)(512 * dx + 65536);
    for (; p < end; p++, d2 += step, step += 131072) {
        if (d2 >= size) continue;
        int share = b->share[(int)(d2 >> shift) * k >> 10];
        if (share >= 32) *p = c;
        else if (share) *p = blend_spread(*p, ink, share);
    }
}

/* A run of whole pixels. */
HOT_NEAR static void whole(const Put *t, int y, int x0, int x1, int share)
{
    if (x0 < t->box.x0) x0 = t->box.x0;
    if (x1 > t->box.x1) x1 = t->box.x1;
    if (share >= 32) { fill_rect(t->fb, (Rect){x0, y, x1, y + 1}, t->c); return; }
    for (u16 *p = t->fb + y * SCR_W + x0, *end = p + (x1 - x0); p < end; p++) *p = blend_spread(*p, t->ink, share);
}

/* A ring of a few pixels, or with a hole of a few: its edge is not
 * straight, and it is a root a pixel. */
HOT_NEAR static void small_ring(const Put *t, int inner, int outer, int most, int alpha)
{
    u32 out2 = (u32)(outer + 128) * (u32)(outer + 128);
    /* Well inside: a hole, or a whole disc. */
    int in = inner >= 0 ? inner - 129 : outer - 129;
    u32 in2 = in > 0 ? (u32)in * (u32)in : 0;
    for (int y = t->box.y0; y < t->box.y1; y++)
        for (int x = t->box.x0; x < t->box.x1; x++) {
            int dx = x * 256 + 128 - t->cx, dy = y * 256 + 128 - t->cy;
            u32 d2 = (u32)(dx * dx + dy * dy);
            if (d2 >= out2) continue;
            if (d2 < in2 && inner >= 0) continue;
            int d = d2 < in2 ? 0 : (int)isqrt(d2), cov = most, e = outer + 128 - d;
            if (e < cov) cov = e;
            if (inner >= 0 && (e = d - inner + 128) < cov) cov = e;
            if (cov <= 0) continue;
            int share = ((cov * alpha >> 8) + 4) >> 3;
            u16 *p = t->fb + y * SCR_W + x;
            *p = share >= 32 ? t->c : blend_spread(*p, t->ink, share);
        }
}

/* Row by row, only the line's own pixels: a ring the size of the screen is
 * two dozen thousand pixels of nothing round a few hundred of line. A thin
 * one is a band; a disc or a wide ring, a run of whole pixels with a band
 * at each edge. */
HOT void ring_put(u16 *fb, Rect clip, int cx, int cy, int r, int half, u16 c, int alpha)
{
    int outer = r + half, inner = r ? r - half : -1, out = outer + 128;
    Put t = {fb, rect_clip((Rect){(cx - out) >> 8, (cy - out) >> 8, ((cx + out) >> 8) + 1, ((cy + out) >> 8) + 1}, clip),
             cx, cy, c, spread(c)};
    if (rect_empty(t.box)) return;
    /* A line thinner than a pixel is a pixel wide and fainter. */
    int most = half * 2 < 256 ? half * 2 : 256;
    if (outer < 1024 || (r && inner < 1024)) { small_ring(&t, inner, outer, most, alpha); return; }
    Band edge[2];
    int thin = r && half <= 384, full = ((most * alpha >> 8) + 4) >> 3;
    if (thin) band_make(&edge[0], inner - 128, out, inner, outer, most, alpha);
    else {
        band_make(&edge[0], outer - 128, out, -1, outer, 256, alpha);
        if (r) band_make(&edge[1], inner - 128, inner + 128, inner, 1 << 20, 256, alpha);
    }
    /* Squared, where it starts, where it is whole, where it stops being and
     * where it ends. */
    u32 out2 = (u32)out * (u32)out, in2 = edge[r && !thin].from;
    u32 so2 = thin ? 0 : (u32)(outer - 128) * (u32)(outer - 128);
    u32 si2 = thin || !r ? 0 : (u32)(inner + 128) * (u32)(inner + 128);
    for (int y = t.box.y0; y < t.box.y1; y++) {
        int dy = y * 256 + 128 - cy;
        u32 dy2 = (u32)(dy * dy);
        if (dy2 >= out2) continue;
        int xo = (int)isqrt(out2 - dy2), mid = cx >> 8;
        int l0 = (cx - xo - 128) >> 8, l1 = mid, r0 = mid, r1 = ((cx + xo + 128) >> 8) + 1;
        if (dy2 < so2) {
            int xs = (int)isqrt(so2 - dy2), a = (cx - xs + 127) >> 8, b = ((cx + xs - 128) >> 8) + 1;
            if (a < b) { l1 = a; r0 = b; }
            if (dy2 < si2) {
                int xh = (int)isqrt(si2 - dy2), h0 = ((cx - xh - 128) >> 8) + 1, h1 = (cx + xh + 127) >> 8, i0 = mid, i1 = mid;
                if (dy2 < in2) {
                    int xi = (int)isqrt(in2 - dy2);
                    i0 = ((cx - xi + 128) >> 8) + 1;
                    i1 = (cx + xi - 128) >> 8;
                }
                whole(&t, y, a, h0, full);
                whole(&t, y, h1, b, full);
                band_row(&t, y, h0, i0, dy2, &edge[1]);
                band_row(&t, y, i1, h1, dy2, &edge[1]);
            } else whole(&t, y, a, b, full);
        } else if (dy2 < in2) {
            int xi = (int)isqrt(in2 - dy2);
            l1 = ((cx - xi + 128) >> 8) + 1;
            r0 = (cx + xi - 128) >> 8;
        }
        band_row(&t, y, l0, l1, dy2, &edge[0]);
        band_row(&t, y, r0, r1, dy2, &edge[0]);
    }
}

void toggle_put(u16 *fb, Rect clip, int x, int y, int at, int dim)
{
    /* The app's: a track, and a knob wider than it. */
    u16 track = mix(QUIET_BOX, PRIMARY_BOX, at), knob = mix(paint->knob, PRIMARY, at);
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
