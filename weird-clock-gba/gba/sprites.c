/* sprites.c — see sprites.h.
 *
 * A bitmap mode leaves the sprites sixteen kilobytes of tiles, 256 of eight
 * by eight at a byte a pixel, and they are given out for good:
 *
 *   0 .. 63     the bell, one of 64 by 64
 *   64 .. 191   the hints: pieces of 16 by 16, or of two of those side by
 *               side, up to 32 of them
 *   192 .. 223  what is said in gold: eight more
 *   224 .. 255  the last night of a year (party.c), of half a byte a pixel
 *
 * A byte is a colour of the sprites' palette, which is ramps of sixteen
 * from what is behind to what is drawn: that is their antialiasing. What the
 * hints are said over goes from the screen while they are there: as many
 * copies as it takes of a piece that is all of the page's colour. */
#include "sprites.h"
#include "frame.h"
#include "hw.h"
#include "../src/form.h"
#include "../src/shape.h"

enum { RAMP_TEXT, RAMP_KEY, RAMP_GOLD = 15 };
#define BELL_COLOURS 96                  /* where the bell's own start, over the night's and the gold */

#define PIECE 16                         /* a side */
#define PIECE_TILES 4
#define PIECES 32
#define GOLDS 8
#define PIECES_AT 64

/* ---- what is on ----------------------------------------------------------------- */

#define COME 15                          /* frames */
#define HINTS_STAY 250
#define GO 28

/* What is said, cut up: a sprite is of one piece, or of two. */
typedef struct { u8 x, y, first, two; } Cut;
typedef struct { Cut cut[PIECES / 2 + HINTS_MAX]; int n, pieces; } Said;
static Said hints_cut EWRAM_BSS, gold_cut EWRAM_BSS;     /* the gold's pieces after the hints' */
static u32 hints_at;                     /* the frame they were last shown at */
static u32 hints_late;                   /* and how much later than asked the next will be */
static int hints_on;
static Hint said[HINTS_MAX];
static int nsaid;
static u16 said_page;
static int said_lang;
static Rect said_over;
static int over_with;                    /* pieces of the page's colour */
#define PAGE_INDEX 16                    /* the page itself, where a ramp has nothing */

static int bell_on, bell_x, bell_y;
static u32 bell_at;
static int glowing;
static u32 glow_at;
static int on_screen;                    /* how many sprites there are */

/* What is no longer on is taken off the screen now. */
void sprites_off(void)
{
    if (!on_screen) return;
    frame_wait();
    sprites_present();
}

static void ramp(int k, u16 from, u16 to)
{
    for (int i = 1; i < 16; i++) OBJ_PALETTE[16 * k + i] = blend(from, to, i * 256 / 15);
}

void sprites_init(void)
{
    for (int i = 0; i < 128; i++) OAM[4 * i] = 0x0200;        /* off */
}

/* A pixel of a tile: video memory takes no single bytes. */
static void put(int tile, int x, int y, int c)
{
    u16 *p = OBJ_TILES + tile * 32 + (y & 7) * 4 + ((x & 7) >> 1);
    *p = (u16)(x & 1 ? (*p & 0x00FF) | c << 8 : (*p & 0xFF00) | c);
}

/* ---- the hints -------------------------------------------------------------------- */

typedef struct { int x0, y0, first, n, ramp; } Line;       /* so many pieces, from the first */

static void line_plot(void *to, int x, int y, int a)
{
    const Line *l = to;
    x -= l->x0; y -= l->y0;
    if (x < 0 || y < 0 || y >= PIECE || x >= l->n * PIECE) return;
    /* A sprite's tiles go row by row: four of them to a row in one of two
     * pieces, and in one of one, which can only be the last, two. */
    int k = x / PIECE & ~1, row = k + 1 < l->n ? 4 : 2;
    put(PIECES_AT + (l->first + k) * PIECE_TILES + (y >> 3) * row + ((x - k * PIECE) >> 3), x, y, 16 * l->ramp + a);
}

static void key_plot(void *to, int x, int y, int a)
{
    Line l = *(const Line *)to;
    l.ramp = RAMP_KEY;
    line_plot(&l, x, y, a);
}

/* A line, from x and on its baseline, in as many pieces as it takes, a row
 * of them over another if it is tall, and up to the last there is. */
static void line_put(Said *to, int last, int x, int y, int w, const char *say, const Font *f, int ramp_)
{
    for (int top = y - (f->cap > 11 ? f->cap : 11); top < y; top += PIECE) {
        Line l = {x, top, to->pieces, w / PIECE + 1, ramp_};
        if (l.n > last - l.first) l.n = last - l.first;
        for (int k = 0; k < l.n; k += 2)
            to->cut[to->n++] = (Cut){(u8)(x + k * PIECE), (u8)top, (u8)(l.first + k), (u8)(k + 1 < l.n)};
        keys_plot(line_plot, key_plot, &l, x, y, say, f);
        to->pieces += l.n;
    }
}

static int same(const Hint *h, int n, u16 page, Rect over)
{
    if (n != nsaid || page != said_page || lang != said_lang) return 0;
    if (over.x0 != said_over.x0 || over.y0 != said_over.y0 || over.x1 != said_over.x1 || over.y1 != said_over.y1) return 0;
    for (int i = 0; i < n; i++)
        if (h[i].x != said[i].x || h[i].y != said[i].y || h[i].right != said[i].right || h[i].say[lang] != said[i].say[lang]) return 0;
    return 1;
}

void hints_say(const Hint *h, int n, u16 page, Rect over)
{
    if (same(h, n, page, over)) return;
    /* They are drawn where the last ones may still be on the screen. */
    int shown = hints_on;
    if (shown) hints_none();
    said_page = page;
    said_lang = lang;
    said_over = over;
    OBJ_PALETTE[PAGE_INDEX] = page;
    nsaid = n;
    ramp(RAMP_TEXT, page, INK_2);
    ramp(RAMP_KEY, page, INK_2);
    dma_fill16(OBJ_TILES + PIECES_AT * 32, 0, PIECES * PIECE_TILES * 32);
    hints_cut.n = hints_cut.pieces = 0;
    for (int i = 0; i < n; i++) {
        said[i] = h[i];
        const char *say = h[i].say[lang];
        int w = keys_wide(say, &F_TINY);
        line_put(&hints_cut, PIECES, h[i].right ? h[i].x - w : h[i].x, h[i].y, w, say, &F_TINY, RAMP_TEXT);
    }
    /* And one, or two if there are, all of the page. */
    over_with = PIECES - hints_cut.pieces;
    if (over_with > 2) over_with = 2;
    dma_fill16(OBJ_TILES + (PIECES_AT + hints_cut.pieces * PIECE_TILES) * 32, PAGE_INDEX * 0x0101, over_with * PIECE_TILES * 32);
    if (shown) hints_show();
}

void hints_show(void)
{
    u32 now = frame_count(), t = now - hints_at;
    if (hints_on && t < COME + HINTS_STAY) {
        if (t > COME) hints_at += t - COME;                   /* there: for as long again */
        return;
    }
    hints_at = now + hints_late;
    hints_late = 0;
    hints_on = nsaid > 0;
}

void hints_after(int frames) { hints_late = (u32)frames; }

int sprites_busy(void) { return hints_on; }
int hints_there(void) { return hints_on && frame_count() - hints_at < 0x80000000u; }

/* What was shown t frames ago has yet to come, comes, stays or goes. */
static int stays(int on, u32 t, int stay)
{
    if (!on) return 1000;
    if (t > 0x80000000u) return (int)-t - 1;
    return t >= COME && t < (u32)(COME + stay) ? (int)(COME + stay - t) - 1 : 0;
}

int sprites_still(void)
{
    if (bell_on || glowing) return 0;
    return stays(hints_on, frame_count() - hints_at, HINTS_STAY);
}

void hints_none(void)
{
    if (!hints_on) return;
    hints_on = 0;
    sprites_off();
}

/* ---- in gold ----------------------------------------------------------------------- */

static u16 gold_page, gold_ink;
static u8 gold_on;

void gold_say(const Gold *g, int n, u16 page, u16 ink)
{
    gold_page = page;
    gold_ink = ink;
    gold_cut.n = 0;
    gold_cut.pieces = PIECES;
    dma_fill16(OBJ_TILES + (PIECES_AT + PIECES * PIECE_TILES) * 32, 0, GOLDS * PIECE_TILES * 32);
    for (int i = 0; i < n; i++) {
        int w = text_px(g[i].f, g[i].say);
        line_put(&gold_cut, PIECES + GOLDS, g[i].x - w * g[i].at / 2, g[i].y, w, g[i].say, g[i].f, RAMP_GOLD);
    }
    gold_on = 0;
}

/* By its colours, which are its own: what mixes is the hints'. */
void gold_seen(int level)
{
    gold_on = level > 0;
    if (gold_on) ramp(RAMP_GOLD, gold_page, blend(gold_page, gold_ink, level * 16));
}

/* ---- the bell ---------------------------------------------------------------------- */

void bell_take(const u16 *fb, u16 page)
{
    dma_fill16(OBJ_TILES, 0, 64 * 32);
    int n = 0, off = (64 - BELL_SIZE) / 2;
    for (int y = 0; y < BELL_SIZE; y++)
        for (int x = 0; x < BELL_SIZE; x++) {
            u16 c = fb[y * SCR_W + x];
            if (c == page) continue;
            int k = 0;
            while (k < n && OBJ_PALETTE[BELL_COLOURS + k] != c) k++;
            if (k == n) {
                if (n == 256 - BELL_COLOURS) k = n - 1;       /* more than there are: the last */
                else OBJ_PALETTE[BELL_COLOURS + n++] = c;
            }
            int px = x + off, py = y + off;
            put((py >> 3) * 8 + (px >> 3), px, py, BELL_COLOURS + k);
        }
}

void bell_swing(int x, int y)
{
    bell_x = x;
    bell_y = y;
    bell_at = frame_count();
    bell_on = 1;
}

void bell_none(void)
{
    if (!bell_on) return;
    bell_on = 0;
    sprites_off();
}

void glow_begin(void) { glowing = 1; glow_at = frame_count(); }

void glow_end(void)
{
    glowing = 0;
    BLDY = 0;
}

/* ---- each frame -------------------------------------------------------------------- */

/* How strongly something shown t frames ago is there, of 16. */
static int strength(u32 t, int stay)
{
    if (t > 0x80000000u) return 0;                            /* not yet */
    if (t < COME) return (int)(t + 1) * 16 / COME;
    if (t < (u32)(COME + stay)) return 16;
    if (t < (u32)(COME + stay + GO)) return 16 - (int)(t - COME - stay + 1) * 16 / GO;
    return 0;
}

static void obj(int i, int x, int y, int shape, int size, int tile, int mixed)
{
    OAM[4 * i] = (u16)((y & 255) | (mixed ? 0x0400 : 0) | 0x2000 | shape << 14);
    OAM[4 * i + 1] = (u16)((x & 511) | size << 14);
    OAM[4 * i + 2] = (u16)(512 + 2 * tile);
}

static int cuts_put(int n, const Said *s, int mixed)
{
    for (const Cut *c = s->cut; c < s->cut + s->n; c++)
        obj(n++, c->x, c->y, c->two, c->two ? 2 : 1, PIECES_AT + c->first * PIECE_TILES, mixed);
    return n;
}

void sprites_present(void)
{
    u32 now = frame_count();
    int n = 0, hints = hints_on ? strength(now - hints_at, HINTS_STAY) : 0;
    if (!hints && now - hints_at < 0x80000000u) hints_on = 0;
    /* While the card itself dissolves the blending unit is its own. */
    if (veil_busy()) hints = 0;
    if (glowing && !veil_busy()) {
        /* The bitmap and the sprites towards white, a third of the way at
         * the most, up and down once a second. */
        hints = 0;
        int s = isin((u16)((now - glow_at) % 60 * 32768 / 60));
        BLDCNT = 0x0094;
        BLDY = (u16)((s * s >> 14) * 5 >> 14);
    } else if (!veil_busy()) {
        /* What mixes is let off the darkening the rest is under by night:
         * it is made up for in its share. */
        int a = hints, dim = dim_now();
        BLDCNT = dim ? 0x04D4 : 0x0400;
        BLDALPHA = (u16)(a * (16 - dim) / 16 | (16 - a) << 8);
        BLDY = (u16)dim;
    }
    if (hints) {
        n = cuts_put(n, &hints_cut, hints < 16);
        for (int y = said_over.y0; y < said_over.y1 && over_with; y += PIECE)
            for (int x = said_over.x0; x < said_over.x1; x += over_with * PIECE)
                obj(n++, x, y, over_with - 1, over_with, PIECES_AT + hints_cut.pieces * PIECE_TILES, hints < 16);
    }
    if (gold_on) n = cuts_put(n, &gold_cut, 0);
    n = party_sprites(n);
    if (bell_on) {
        /* Hung from its top, and shaken by the beeps: four times in the
         * half second they last (sound.c), and it settles in the next. */
        u32 ms = (now - bell_at) * 16743 / 1000 % 1000;
        int far = ms < 500 ? 2366 : ms < 850 ? (int)(850 - ms) * 2366 / 350 : 0;      /* 13 degrees */
        int ang = isin((u16)(ms * 262)) * far >> 14;
        int s = isin((u16)ang), c = icos((u16)ang), arm = BELL_SIZE / 2 - 3;
        int x = bell_x - (arm * s >> 14), y = bell_y - arm + (arm * c >> 14);
        OAM[3] = (u16)(c >> 6); OAM[7] = (u16)(s >> 6);
        OAM[11] = (u16)-(s >> 6); OAM[15] = (u16)(c >> 6);
        OAM[4 * n] = (u16)(((y - 64) & 255) | 0x0300 | 0x2000);          /* turned, in twice the room */
        OAM[4 * n + 1] = (u16)(((x - 64) & 511) | 3 << 14);
        OAM[4 * n + 2] = 512;
        n++;
    }
    for (int i = n; i < on_screen; i++) OAM[4 * i] = 0x0200;
    on_screen = n;
}
