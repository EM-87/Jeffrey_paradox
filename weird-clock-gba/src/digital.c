/* digital.c — see digital.h. */
#include "digital.h"
#include "mechtab.h"

const char *const DS_NAME[DSTYLES] = {"SEGMENTOS", "IMPRENTA", "PALETAS", "RODILLOS", "LUMITIME"};

#define LIT       ACCENT
#define UNLIT     HEX(0x1C2230)
#define NEON      HEX(0xFF6A1E)                  /* DigitalClockView.NEON */
#define CARD_TOP  HEX(0x2E3446)
#define CARD_BOT  HEX(0x282D3D)
#define BAND      HEX(0x262B38)
#define WALL      HEX(0x07080C)
#define INK       TEXT_1

static const int CHANGE_MS[DSTYLES] = {0, 0, 640, 520, 540};

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* ---- the places --------------------------------------------------------- */

#define BIG_Y 16
#define BIG_H 64
#define SMALL_H 32

static const short CX[DCELLS] = {6, 48, 100, 142, 188, 210};

Rect digital_cell(int i)
{
    int big = i < 4, w = big ? 36 : 18, h = big ? BIG_H : SMALL_H;
    int y = BIG_Y + BIG_H - h;
    Rect r = {CX[i], y, CX[i] + w, y + h};
    return r;
}

Rect digital_star_rect(void) { Rect r = {190, 43, 227, 80}; return r; }
Rect digital_note_rect(void) { Rect r = {0, 122, SCR_W, 136}; return r; }

/* ---- the tables ---------------------------------------------------------- */

static int interp(const int *t, int at, int of)
{
    if (at <= 0) return t[0];
    if (at >= of) return t[MECH_STEPS];
    int u = (int)((long long)at * MECH_STEPS * 256 / of);
    int i = u >> 8, f = u & 255;
    return t[i] + ((t[i + 1] - t[i]) * f >> 8);
}

int digital_leaf_angle(int t, int of) { return interp(LEAF, t, of); }
int digital_drum_turn(int t, int of) { return interp(DRUM, t, of); }
int digital_sweep(int t, int of) { return interp(SWEEP, t, of); }

/* The angle round a big cell's middle of every pixel in it, clockwise from
 * twelve, 0..255: the shutter's edge passes them in this order. And for
 * the star's window, each pixel's angle and its distance from the middle. */
static u8 sweep_map[36 * BIG_H] EWRAM_BSS;
#define STAR_W 37
static u16 star_ang[STAR_W * STAR_W] EWRAM_BSS;
static u16 star_rad[STAR_W * STAR_W] EWRAM_BSS;     /* pixels, Q8 */

/* Rows of a drum: how far round the band each row of the window sees (Q8
 * pixels from the middle) and how lit it is there (0..256). */
static short drum_arc[2][BIG_H];
static short drum_lit[2][BIG_H];

static void star_init(void);

/* An angle from (x, y), 65536 a turn, counterclockwise from +x as usual.
 * Only for the tables: it divides. */
static u16 atan2_(int y, int x)
{
    if (!x && !y) return 0;
    int ax = x < 0 ? -x : x, ay = y < 0 ? -y : y;
    int t = ax >= ay ? (ay << 15) / ax : (ax << 15) / ay;         /* Q15, 0..1 */
    /* atan t ~ pi/4 t + 0.273 t (1 - t), in a turn of 65536 */
    int a = (8192 * t >> 15) + (int)((long long)2847 * t * (32768 - t) >> 30);
    if (ay > ax) a = 16384 - a;
    if (x < 0) a = 32768 - a;
    if (y < 0) a = -a;
    return (u16)a;
}

void digital_init(void)
{
    for (int y = 0; y < BIG_H; y++)
        for (int x = 0; x < 36; x++) {
            int dx = 2 * x + 1 - 36, dy = 2 * y + 1 - BIG_H;
            /* clockwise from twelve: atan2 of (x, -y) turned */
            u16 a = (u16)(16384 - atan2_(-dy, dx));
            sweep_map[y * 36 + x] = (u8)(a >> 8);
        }
    for (int y = 0; y < STAR_W; y++)
        for (int x = 0; x < STAR_W; x++) {
            int dx = 2 * x + 1 - STAR_W, dy = 2 * y + 1 - STAR_W;    /* half pixels */
            star_ang[y * STAR_W + x] = (u16)(16384 - atan2_(-dy, dx));
            star_rad[y * STAR_W + x] = (u16)(isqrt((u32)(dx * dx + dy * dy) << 14) >> 0);
        }
    /* isqrt of (2d)^2 << 14 is 2d << 7: d in Q8. */
    star_init();
    for (int k = 0; k < 2; k++) {
        int h = k ? SMALL_H : BIG_H;
        int R = h * 256 * 66 / 100;                       /* ROLLER_RADIUS, Q8 */
        for (int y = 0; y < h; y++) {
            int dy = (2 * y + 1 - h) * 128;                  /* Q8 */
            /* the angle whose sine is dy / R, found by halving */
            int lo = -16384, hi = 16384;
            while (hi - lo > 1) {
                int mid = (lo + hi) / 2;
                if ((long long)isin((u16)mid) * R >> 14 < dy) lo = mid; else hi = mid;
            }
            /* arc = R * angle (radians) */
            drum_arc[k][y] = (short)((long long)R * lo * 6283 / 65536 / 1000);
            int c = icos((u16)lo);                         /* Q14 */
            drum_lit[k][y] = (short)(90 + (166 * c >> 14));  /* DRUM_AMBIENT 0.35 */
        }
    }
}

/* ---- the numbers ---------------------------------------------------------- */

/* Seven bars, as draw_segments (render.c) has them. */
static const u8 SEG[10] = {0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F};

static void seven(u16 *fb, Rect c, int ch, int style)
{
    int h = c.y1 - c.y0;
    int w = c.x1 - c.x0;
    int hw = h * 256 / 18;
    int in = hw + 128;
    int X = c.x0 * 256, Y = c.y0 * 256, W = w * 256 - 256, H = h * 256 - 256, M = Y + H / 2;
    int xl = X + hw, xr = X + W - hw, yt = Y + hw, yb = Y + H - hw;
    int seg[7][4] = {
        {xl + in, yt, xr - in, yt}, {xr, yt + in, xr, M - in}, {xr, M + in, xr, yb - in},
        {xl + in, yb, xr - in, yb}, {xl, M + in, xl, yb - in}, {xl, yt + in, xl, M - in},
        {xl + in, M, xr - in, M},
    };
    int bits = ch >= '0' && ch <= '9' ? SEG[ch - '0'] : 0;
    if (style == DS_LUMITIME) {
        /* Neon behind smoked glass: the dark lamps faint, the lit ones
         * with a glow round them and a hotter middle. */
        for (int i = 0; i < 7; i++)
            if (!(bits >> i & 1))
                draw_stroke(fb, c, seg[i][0], seg[i][1], seg[i][2], seg[i][3], hw, 1, mix(PAGE_BG, NEON, 34));
        for (int i = 0; i < 7; i++)
            if (bits >> i & 1)
                draw_stroke(fb, c, seg[i][0], seg[i][1], seg[i][2], seg[i][3], hw * 2, 1, mix(PAGE_BG, NEON, 60));
        for (int i = 0; i < 7; i++)
            if (bits >> i & 1)
                draw_stroke(fb, c, seg[i][0], seg[i][1], seg[i][2], seg[i][3], hw, 1, NEON);
        for (int i = 0; i < 7; i++)
            if (bits >> i & 1)
                draw_stroke(fb, c, seg[i][0], seg[i][1], seg[i][2], seg[i][3], hw * 2 / 5, 1,
                            HEX(0xFFC8A0));
        return;
    }
    for (int i = 0; i < 7; i++)
        draw_stroke(fb, c, seg[i][0], seg[i][1], seg[i][2], seg[i][3], hw, 1, bits >> i & 1 ? LIT : UNLIT);
}

/* Type: each digit as strokes on a box ten wide and sixteen high, in
 * tenths. 'L' a line, 'A' an arc of an ellipse (centre, radii, from and to
 * in degrees, clockwise from three o'clock). */
typedef struct { char op; short a, b, c, d, e, f; } Stroke;
static const Stroke TYPE[10][5] = {
    {{'A', 50, 50, 40, 40, 180, 360}, {'L', 10, 50, 10, 110}, {'L', 90, 50, 90, 110},
     {'A', 50, 110, 40, 40, 0, 180}},
    {{'L', 55, 10, 55, 150}, {'L', 25, 38, 55, 10}},
    {{'A', 50, 48, 38, 38, 190, 380}, {'L', 86, 61, 12, 150}, {'L', 12, 150, 90, 150}},
    {{'A', 50, 42, 34, 32, 200, 450}, {'A', 50, 113, 38, 37, 270, 520}},
    {{'L', 68, 10, 10, 108}, {'L', 10, 108, 92, 108}, {'L', 68, 10, 68, 150}},
    {{'L', 86, 10, 24, 10}, {'L', 24, 10, 21, 74}, {'A', 50, 104, 40, 42, 225, 505}},
    {{'A', 50, 108, 40, 42, 0, 360}, {'L', 72, 10, 13, 96}},
    {{'L', 10, 10, 90, 10}, {'L', 90, 10, 38, 150}},
    {{'A', 50, 42, 34, 32, 0, 360}, {'A', 50, 113, 40, 37, 0, 360}},
    {{'A', 50, 52, 40, 42, 0, 360}, {'L', 87, 66, 28, 150}},
};

static void type(u16 *fb, Rect c, int ch, u16 ink)
{
    if (ch < '0' || ch > '9') return;
    int h = c.y1 - c.y0;
    int unit = h * 256 * 72 / 100 / 160;            /* a tenth, Q8 */
    int ox = (c.x0 + c.x1) * 128 - 50 * unit, oy = (c.y0 + c.y1) * 128 - 80 * unit;
    int hw = unit * 9;
#define PX(v) (ox + (v) * unit)
#define PY(v) (oy + (v) * unit)
    const Stroke *s = TYPE[ch - '0'];
    for (int i = 0; i < 5 && s[i].op; i++) {
        if (s[i].op == 'L') {
            draw_stroke(fb, c, PX(s[i].a), PY(s[i].b), PX(s[i].c), PY(s[i].d), hw, 1, ink);
            continue;
        }
        int n = (s[i].f - s[i].e) / 24 + 1;     /* a chord every 24 degrees: a quarter pixel off the curve */
        int px = 0, py = 0;
        for (int k = 0; k <= n; k++) {
            u16 a = (u16)((s[i].e + (s[i].f - s[i].e) * k / n) * 65536 / 360);
            int x = PX(s[i].a) + (int)((long long)s[i].c * unit * icos(a) >> 14);
            int y = PY(s[i].b) + (int)((long long)s[i].d * unit * isin(a) >> 14);
            if (k) draw_stroke(fb, c, px, py, x, y, hw, 1, ink);
            px = x; py = y;
        }
    }
#undef PX
#undef PY
}

/* A card: rounded, the top half a little lighter, the hinge across it. */
static void card(u16 *fb, Rect c, int ch)
{
    int h = c.y1 - c.y0, mid = c.y0 + h / 2, rad = h / 12;
    for (int y = c.y0; y < c.y1; y++) {
        int dy = y < c.y0 + rad ? c.y0 + rad - y : y >= c.y1 - rad ? y - (c.y1 - rad - 1) : 0;
        int in = dy ? rad - (int)isqrt((u32)(rad * rad - (dy - 1) * (dy - 1))) : 0;
        Rect row = {c.x0, y, c.x1, y + 1};
        fill_rect(fb, row, PAGE_BG);
        Rect body = {c.x0 + in, y, c.x1 - in, y + 1};
        fill_rect(fb, body, y < mid ? CARD_TOP : CARD_BOT);
    }
    type(fb, c, ch, INK);
    Rect hinge = {c.x0, mid, c.x1, mid + 1};
    fill_rect(fb, hinge, PAGE_BG);
}

/* A cell at rest, as `now` holds it. A drum's is its band, flat: the
 * curve is put on as it is copied out (roll). */
static void glyph(u16 *fb, int style, int i, int ch)
{
    Rect c = digital_cell(i);
    switch (style) {
    case DS_SEGMENT: case DS_LUMITIME:
        fill_rect(fb, c, PAGE_BG);
        seven(fb, c, ch, style);
        break;
    case DS_PLAIN:
        fill_rect(fb, c, PAGE_BG);
        type(fb, c, ch, LIT);
        break;
    case DS_CARD:
        card(fb, c, ch);
        break;
    case DS_ROLLER:
        fill_rect(fb, c, BAND);
        type(fb, c, ch, INK);
        break;
    }
}

/* ---- the moving ----------------------------------------------------------- */

/* A drum turned `turn` (x 256) of the way from `was` to `now`: the band
 * goes up, the new number coming from below, round a drum seen through
 * its window. */
HOT static void roll(u16 *out, const u16 *was, const u16 *now, Rect c, int turn)
{
    int h = c.y1 - c.y0, k = h == SMALL_H ? 1 : 0;
    int pitch = h * 256 * 122 / 100;                    /* BAND_SPACING */
    int cy = (c.y0 + c.y1) * 128;
    for (int y = c.y0; y < c.y1; y++) {
        int p = drum_arc[k][y - c.y0] + (int)((long long)turn * pitch >> 8);
        const u16 *src = was;
        if (p > pitch / 2) { src = now; p -= pitch; }
        int sy = (cy + p) >> 8;
        int lit = drum_lit[k][y - c.y0];
        u16 *o = out + y * SCR_W + c.x0;
        if (sy < c.y0 || sy >= c.y1) {
            u16 b = blend(0, BAND, lit);
            for (int x = c.x0; x < c.x1; x++) *o++ = b;
            continue;
        }
        const u16 *s = src + sy * SCR_W + c.x0;
        for (int x = c.x0; x < c.x1; x++) *o++ = blend(0, *s++, lit);
    }
}

/* A card's leaf at `deg` (x 256) over its hinge: the old top falling, then
 * the new bottom coming down, lit by how much it faces you. */
HOT static void flip(u16 *out, const u16 *was, const u16 *now, Rect c, int deg)
{
    int h = c.y1 - c.y0, mid = c.y0 + h / 2;
    int cs = icos((u16)((deg >> 8) * 65536 / 360));      /* Q14 */
    int a = cs < 0 ? -cs : cs;
    int shade = 115 + (141 * a >> 14);
    for (int y = c.y0; y < c.y1; y++) {
        const u16 *src;
        int sy = y, lit = 256;
        if (y < mid) {
            src = now;
            if (cs > 0) {
                int span = (mid - c.y0) * cs >> 14;
                if (y >= mid - span) {
                    src = was;
                    sy = mid - (int)((long long)(mid - y) * 16384 / cs);
                    lit = shade;
                }
            }
        } else {
            src = was;
            if (cs < 0) {
                int span = (c.y1 - mid) * a >> 14;
                if (y < mid + span) {
                    src = now;
                    sy = mid + (int)((long long)(y - mid) * 16384 / a);
                    lit = shade;
                }
            }
        }
        if (sy < c.y0) sy = c.y0;
        if (sy >= c.y1) sy = c.y1 - 1;
        const u16 *s = src + sy * SCR_W + c.x0;
        u16 *o = out + y * SCR_W + c.x0;
        if (lit >= 256) for (int x = c.x0; x < c.x1; x++) *o++ = *s++;
        else for (int x = c.x0; x < c.x1; x++) *o++ = blend(0, *s++, lit);
    }
}

/* The shutter: what its edge has passed, clockwise from twelve, is new. */
HOT static void sweep(u16 *out, const u16 *was, const u16 *now, Rect c, int share)
{
    int edge = share >> 8;                               /* 0..256 */
    for (int y = c.y0; y < c.y1; y++) {
        const u8 *m = sweep_map + (y - c.y0) * 36;
        const u16 *n = now + y * SCR_W + c.x0, *w = was + y * SCR_W + c.x0;
        u16 *o = out + y * SCR_W + c.x0;
        for (int x = 0; x < c.x1 - c.x0; x++) o[x] = m[x] < edge ? n[x] : w[x];
    }
}

static void copy_cell(u16 *dst, const u16 *src, Rect c)
{
    for (int y = c.y0; y < c.y1; y++)
        for (int x = c.x0; x < c.x1; x++) dst[y * SCR_W + x] = src[y * SCR_W + x];
}

/* ---- the star ------------------------------------------------------------- */

/* The plate does not move: what light it lets through each pixel is
 * worked out once. The disc turns, and what it lets through depends on a
 * pixel's angle against it and its distance from the middle: the tears'
 * widths at each distance, and how many pixels an angle is there, are
 * kept by the quarter pixel. A frame then has no division in it. */
static u8 star_plate[STAR_W * STAR_W] EWRAM_BSS;
#define RQ 112
static u16 half_long[RQ], half_short[RQ];  /* angle units each side; 0 none */
static int ppa[RQ];                         /* pixels per angle unit, Q16 */
#define STAR_R (STAR_W / 2)
#define RING_R (STAR_R * 256 * 89 / 100)    /* the holes' ring, Q8 px */
#define HOLE (STAR_R * 256 * 65 / 1000)     /* a hole's radius, Q8 px */

static int tear_half(int rad, int inner, int strip, int end, int round)
{
    const int R = STAR_R;
    int r = rad * 100 / R;
    if (r < inner * 256 || r > (end + round) * 256) return -1;
    if (r <= end * 256) {
        int t = (r - inner * 256) / (end - inner);
        return (strip * 256 + (round - strip) * t) * R / 100;
    }
    int along = (r - end * 256) * R / 100, rp = round * R * 256 / 100;
    int q = rp * rp - along * along;
    return q > 0 ? (int)isqrt((u32)q) : 0;
}

static void star_init(void)
{
    const int R = STAR_R;
    for (int q = 0; q < RQ; q++) {
        int rad = q * 64 + 32;
        ppa[q] = (int)((long long)rad * 256 / 10430);
        int hl = tear_half(rad, 4, 1, 62, 3), hs = tear_half(rad, 24, 1, 45, 3);
        half_long[q] = (u16)(hl < 0 ? 0 : hl * 10430 / rad + 1);
        half_short[q] = (u16)(hs < 0 ? 0 : hs * 10430 / rad + 1);
    }
    for (int i = 0; i < STAR_W * STAR_W; i++) {
        int rad = star_rad[i];
        u16 a = star_ang[i];
        int j = (int)(((u32)a * 14 + 32768) >> 16) % 14;
        int poff = (int)a - (int)((u32)j * 65536 / 14);
        if (poff > 32768) poff -= 65536;
        if (poff < 0) poff = -poff;
        int h = j & 1 ? tear_half(rad, 24, 1, 45, 2) : tear_half(rad, 4, 1, 62, 3);
        int across = (int)((long long)poff * rad / 10430);
        int pl = h < 0 ? 0 : h - across + 128;
        /* and the plate's hole at each hour */
        int hp = (int)(((u32)a * 12 + 32768) >> 16) % 12;
        int ho = (short)(u16)(a - (u16)(hp * 65536 / 12));
        int ap = (int)((long long)(ho < 0 ? -ho : ho) * rad / 10430), dr = rad - RING_R;
        int ep = HOLE - (int)isqrt((u32)(ap * ap + dr * dr)) + 128;
        if (ep > pl) pl = ep;
        if (rad < R * 256 * 6 / 100) pl = 256;              /* the lit hub */
        star_plate[i] = (u8)(pl < 0 ? 0 : pl > 255 ? 255 : pl);
    }
}

HOT static void star(u16 *fb, int ms)
{
    Rect w = digital_star_rect();
    const int R = STAR_R;
    /* The disc a turn in eight minutes, from a long slot at twelve. */
    u16 disc = (u16)((long long)(ms % 480000) * 65536 / 480000);
    const u16 *ang = star_ang, *rr = star_rad;
    const u8 *plate = star_plate;
    for (int y = 0; y < STAR_W; y++) {
        u16 *p = fb + (w.y0 + y) * SCR_W + w.x0;
        for (int x = 0; x < STAR_W; x++, p++, ang++, rr++, plate++) {
            int rad = *rr;
            if (rad > R * 256 + 128) { *p = PAGE_BG; continue; }
            int q = rad >> 6;
            u16 rel = (u16)(*ang - disc);
            int k = (rel + 2048) >> 12;
            int off = (short)(u16)(rel - (k << 12));
            if (off < 0) off = -off;
            int h = k & 1 ? half_short[q] : half_long[q];
            int d = h ? ((h - off) * ppa[q] >> 8) + 128 : 0;
            int dr = rad - RING_R;
            if (dr > -HOLE * 2 && dr < HOLE * 2) {
                /* the disc's forty holes */
                int hd = (int)(((u32)rel * 40 + 32768) >> 16);
                int hdo = (int)rel - (int)((u32)hd * 65536 / 40);
                if (hdo < 0) hdo = -hdo;
                int ap = hdo * ppa[q] >> 8, ar = dr < 0 ? -dr : dr;
                int dist = ap > ar ? ap + (ar >> 1) - (ar >> 3) : ar + (ap >> 1) - (ap >> 3);
                int ed = HOLE - dist + 128;
                if (ed > d) d = ed;
            }
            d = d < 0 ? 0 : d > 256 ? 256 : d;
            int pl = *plate;
            int lit = d < pl ? d : pl;
            if (pl == 255 && rad < R * 256 * 6 / 100) lit = 256;
            int glow = d * 40 >> 8;               /* the disc, faintly, through the glass */
            if (glow > lit) lit = glow;
            u16 c = blend(HEX(0x140C0A), NEON, lit);
            int edge = R * 256 + 128 - rad;
            *p = edge >= 256 ? c : blend(PAGE_BG, c, edge);
        }
    }
}

/* ---- the face --------------------------------------------------------------- */

static void colon(u16 *fb, int style, int x, int y, int h, u16 c)
{
    int hw = h * 256 / 18;
    if (style == DS_CARD || style == DS_ROLLER || style == DS_PLAIN) hw = h * 256 * 72 / 100 / 160 * 9;
    int cx = x * 256;
    draw_stroke(fb, SCREEN, cx, (y * 256) + h * 256 * 3 / 10, cx, (y * 256) + h * 256 * 3 / 10, hw, 1, c);
    draw_stroke(fb, SCREEN, cx, (y * 256) + h * 256 * 7 / 10, cx, (y * 256) + h * 256 * 7 / 10, hw, 1, c);
}

void digital_draw_note(u16 *now, u16 *out, const char *note)
{
    Rect r = digital_note_rect();
    fill_rect(now, r, PAGE_BG);
    draw_text(now, r, 120 - text_width(note, FONT_5X7) / 2, r.y0 + 3, note, FONT_5X7, TEXT_2);
    copy_cell(out, now, r);
}

void digital_open(Digital *d, int style, const char *hhmmss, const char *date,
                  const char *note, u16 *now, u16 *out)
{
    d->style = style;
    d->star_ms = -1;
    fill_rect(now, SCREEN, PAGE_BG);
    u16 punct = style == DS_LUMITIME ? NEON : style == DS_SEGMENT || style == DS_PLAIN ? LIT : TEXT_2;
    colon(now, style, 92, BIG_Y, BIG_H, punct);
    if (style != DS_LUMITIME) colon(now, style, 183, BIG_Y + BIG_H - SMALL_H, SMALL_H, punct);
    if (style == DS_ROLLER)
        for (int i = 0; i < DCELLS; i++) {
            /* the window's walls round each drum */
            Rect c = digital_cell(i);
            Rect wall = {c.x0 - 2, c.y0 - 2, c.x1 + 2, c.y1 + 2};
            fill_rect(now, wall, WALL);
        }
    for (int i = 0; i < DCELLS; i++) {
        d->shown[i] = d->from[i] = hhmmss[i];
        d->t0[i] = -1;
        if (style == DS_LUMITIME && i >= 4) continue;
        glyph(now, style, i, hhmmss[i]);
    }
    draw_text_turned(now, SCREEN, 120, 104, date, 2, 0, TEXT_1, 256, FONT_5X7);
    Rect r = digital_note_rect();
    draw_text(now, r, 120 - text_width(note, FONT_5X7) / 2, r.y0 + 3, note, FONT_5X7, TEXT_2);
    char foot[24], *p = foot;
    const char *s = "↑↓ ";
    while (*s) *p++ = *s++;
    s = DS_NAME[style];
    while (*s) *p++ = *s++;
    *p = 0;
    draw_text(now, SCREEN, 6, 148, foot, FONT_5X7, TEXT_2);
    /* Clear of the map of the cards in the corner (main.c). */
    draw_text(now, SCREEN, SCR_W - 20 - text_width("L R  ESFERA", FONT_5X7), 148, "L R  ESFERA",
              FONT_5X7, TEXT_2);
    for (int i = 0; i < SCR_W * SCR_H; i++) out[i] = now[i];
    if (style == DS_ROLLER)
        for (int i = 0; i < DCELLS; i++) roll(out, now, now, digital_cell(i), 256);
    if (style == DS_LUMITIME) star(out, 0);
}

int digital_step(Digital *d, const char *hhmmss, int ms, int star_ms,
                 u16 *now, u16 *was, u16 *out, Rect *dirty)
{
    int n = 0, style = d->style, of = CHANGE_MS[style];
    for (int i = 0; i < DCELLS; i++) {
        if (style == DS_LUMITIME && i >= 4) continue;
        Rect c = digital_cell(i);
        if (hhmmss[i] != d->shown[i]) {
            /* A change: the cell as it is now kept as it was, the new
             * number drawn as it is to be. */
            if (of) copy_cell(was, now, c);
            d->from[i] = d->shown[i];
            d->shown[i] = hhmmss[i];
            glyph(now, style, i, hhmmss[i]);
            d->t0[i] = ms;
        }
        if (d->t0[i] < 0) continue;
        int t = ms - d->t0[i];
        if (t >= of) {
            d->t0[i] = -1;
            if (style == DS_ROLLER) roll(out, now, now, c, 256);
            else copy_cell(out, now, c);
        } else if (style == DS_CARD) flip(out, was, now, c, digital_leaf_angle(t, of));
        else if (style == DS_ROLLER) roll(out, was, now, c, digital_drum_turn(t, of));
        else sweep(out, was, now, c, digital_sweep(t, of));
        dirty[n++] = c;
    }
    if (style == DS_LUMITIME && (d->star_ms < 0 || star_ms - d->star_ms >= 100 || star_ms < d->star_ms)) {
        d->star_ms = star_ms;
        star(out, star_ms);
        dirty[n++] = digital_star_rect();
    }
    return n;
}
