/* newyear.c — see newyear.h. */
#define NIGHT_DATA
#include "newyear.h"
#include "civil.h"
#include "mix.h"
#include "nighttab.h"
#include "shape.h"
#include "text.h"
#include "words.h"

#define DAY 86400
#define COMES 700                    /* a grape, and the ball */
#define EATEN 260
#define FIRST_GRAPE (-STROKES * 60000)
#define BALL_UP (-60000)
#define BALL_STAYS 4000
#define SAYS 500                     /* to be read, or gone */
#define FLURRY 7000
#define COUNTED 10000                /* in another language: from so long before */

int newyear_rings(void) { return lang == SPANISH; }

int newyear_since(u32 secs, int ms, int *year)
{
    static u32 first, days_end;      /* the day it was last asked about, from and to */
    static int kind, which;          /* the last of a year, -1; the first, 1; neither, 0 */
    if (secs < first || secs >= days_end) {
        DateTime t;
        first = secs - secs % DAY;
        days_end = first + DAY;
        civil_from_secs(secs, &t);
        kind = t.month == 12 && t.day == 31 ? -1 : t.month == 1 && t.day == 1;
        which = t.year + (kind < 0);
    }
    if (!kind) return NIGHT_FAR;
    int s = (int)(secs - first);
    if (kind > 0 && s * 1000 >= NIGHT_OVER) return NIGHT_FAR;
    *year = which;
    return (kind < 0 ? s - DAY : s) * 1000 + ms;
}

/* How much of so long has gone by, of n. */
static int share(int ms, int of, int n) { return ms <= 0 ? 0 : ms >= of ? n : ms * n / of; }
static int least(int a, int b) { return a < b ? a : b; }

int newyear_grape(int k, int since)
{
    if (since == NIGHT_FAR || !newyear_rings()) return 0;
    return least(share(since - (FIRST_GRAPE + (k - 1) * 60000), COMES, 256),
                 256 - share(since - (k - 1) * STROKE_EVERY, EATEN, 256));
}

int newyear_ball(int since)
{
    if (since == NIGHT_FAR || !newyear_rings()) return 0;
    return least(share(since - BALL_UP, COMES, 256), 256 - share(since - LAST_STROKE - BALL_STAYS, COMES, 256));
}

int newyear_fall(int since) { return share(since - BALL_LETS_GO, BALL_LANDS - BALL_LETS_GO, 4096); }

int newyear_said(int since, int *seen)
{
    static const int FROM[] = {0, -15790, LAST_STROKE + 1200}, TO[] = {0, -400, NIGHT_OVER};
    if (!newyear_rings()) {
        *seen = 0;
        if (since < -COUNTED || since >= NIGHT_OVER) return SAID_NOTHING;
        if (since >= 0) { *seen = least(share(since, SAYS, 16), share(NIGHT_OVER - since, SAYS, 16)); return SAID_HAPPY; }
        /* Each is there at once, and has nearly gone when the next comes. */
        int left = -since % 1000;
        *seen = left < 320 && left ? 4 + share(left, 320, 12) : 16;
        return SAID_COUNT + (-since + 999) / 1000;
    }
    for (int i = SAID_QUARTERS; i <= SAID_HAPPY; i++) {
        if (since <= FROM[i] || since >= TO[i]) continue;
        *seen = least(share(since - FROM[i], SAYS, 16), share(TO[i] - since, SAYS, 16));
        return i;
    }
    *seen = 0;
    return SAID_NOTHING;
}

void newyear_words(char *buf, int said, int year)
{
    *buf = 0;
    if (said == SAID_QUARTERS) *w_str(buf, T("Los cuartos: ¡todavía no!", "The quarters: not yet!")) = 0;
    else if (said == SAID_HAPPY) *w_str(w_num(w_str(buf, T("¡Feliz ", "Happy ")), year), "!") = 0;
    else if (said > SAID_COUNT) *w_num(buf, said - SAID_COUNT) = 0;
}

char *said_split(char *words)
{
    while (*words && *words != ':') words++;
    if (!*words) return 0;
    *++words = 0;
    return words + 1;
}

int newyear_air(int since)
{
    if (since == NIGHT_FAR || since >= NIGHT_OVER) return AIR_CLEAR;
    return since < (newyear_rings() ? LAST_STROKE + EATEN : 0) ? AIR_SNOW : AIR_PAPER;
}

int newyear_snows(int since)
{
    return newyear_air(since) == AIR_SNOW && (since > FIRST_GRAPE - 60000 || (since + DAY * 1000) % 60000 < FLURRY);
}

int newyear_lying(int since)
{
    if (newyear_air(since) != AIR_SNOW) return 0;
    return since >= 0 ? 4096 : (since / 1000 + DAY) * 128 / (DAY / 32);
}

/* The roll ends with the ball: it begins its turns before, which are a
 * hair shorter here than on the square. */
#define ROLL_MS (ROLL_TURNS * BALL_TURN_BLOCKS * SOUND_BLOCK * 125 / (MIX_RATE / 8))

Stroke newyear_bell(int i)
{
    static const short QUARTER[8] = {-15590, -14530, -11840, -10900, -8320, -7420, -4890, -3960};
    if (i == 0) return (Stroke){BALL_LANDS - ROLL_MS, SND_BALL};
    if (i <= 8) return (Stroke){QUARTER[i - 1], i & 1 ? SND_HIGH : SND_LOW};
    return (Stroke){(i - 9) * STROKE_EVERY, SND_HOUR};
}

/* ---- on a dial ----------------------------------------------------------------- */

int face_pale(const Theme *t) { return (t->face >> 5 & 31) > (t->numeral >> 5 & 31); }

int grape_step(int seen) { return (seen * GRAPE_STEPS + 255) >> 8; }

static Rect picture(const Dial *d, int k)
{
    int x, y;
    dial_twelfth(d, k, &x, &y);
    x = ((x + 128) >> 8) - GRAPE_SIZE / 2;
    y = ((y + 128) >> 8) - GRAPE_SIZE / 2;
    return (Rect){x, y, x + GRAPE_SIZE, y + GRAPE_SIZE};
}

Rect grape_rect(const Dial *d, int k)
{
    Rect n = dial_numeral_rect(d, k), g = picture(d, k);
    return rect_empty(n) ? g : rect_union(n, g);
}

void grape_draw(u16 *fb, const Dial *d, int k, int step)
{
    if (step <= 0) return;
    Rect n = dial_numeral_rect(d, k), r = picture(d, k);
    /* There is nothing there but the face and it: towards the face. The
     * marks round the edge are not to be touched. */
    int out = dial_marks_from(d), most = out * (out >> 8), gone = step * 256 / GRAPE_STEPS;
    for (int y = n.y0; y < n.y1; y++)
        for (int x = n.x0; x < n.x1; x++) {
            int dx = 2 * (x - d->cx) + 1, dy = 2 * (y - d->cy) + 1;
            if ((dx * dx + dy * dy) * 64 > most) continue;
            u16 *p = fb + y * SCR_W + x;
            *p = blend(*p, d->theme->face, gone);
        }
    const u8 *g = GRAPES + ((k % STROKES) * GRAPE_STEPS + step - 1) * GRAPE_SIZE * GRAPE_SIZE;
    for (int y = r.y0; y < r.y1; y++)
        for (int x = r.x0; x < r.x1; x++, g++) {
            if (!*g) continue;
            u16 *p = fb + y * SCR_W + x;
            *p = blend(*p, GRAPE_COLOURS[*g >> 4], (*g & 15) * 273 >> 4);
        }
}

/* The second hand's length, and where the case ends (render.c). */
int lying_depth(const Dial *d, int lying) { return dial_apothem(d) * 17 / 100 * lying >> 12; }

void lying_draw(u16 *fb, const Dial *d, int depth)
{
    static const u16 DARK[3] = {HEX(0xFFFFFF), HEX(0xE4ECF7), HEX(0xAFC0D8)},
                     PALE[3] = {HEX(0xE3EBF4), HEX(0xC3D1E1), HEX(0xA6B8CD)};
    const u16 *of = face_pale(d->theme) ? PALE : DARK;
    u16 shade[16];
    if (depth <= 0) return;
    for (int i = 0; i < 16; i++) shade[i] = i < 6 ? mix(of[0], of[1], i * 256 / 6) : mix(of[1], of[2], (i - 6) * 256 / 9);
    dial_draw_lying(fb, d, depth, shade, BUMP);
}

/* Under the middle, below the hands' tails: nothing else is there at
 * midnight but the second hand going by. */
Rect said_rect(const Dial *d, int said)
{
    int half = said == SAID_QUARTERS ? 25 : 35;
    /* The seconds to go, large: over the moon, which is there. */
    if (said > SAID_COUNT) return (Rect){d->cx - 20, d->cy + 14, d->cx + 20, d->cy + 44};
    return (Rect){d->cx - half, d->cy + 10, d->cx + half, d->cy + 26};
}

void said_draw(u16 *fb, const Dial *d, int said, int year, int seen)
{
    char buf[48], *line[2] = {buf, 0};
    if (!said || !seen) return;
    const Font *f = said == SAID_HAPPY ? &F_BOLD : said > SAID_COUNT ? &F_BIG : &F_TINY;
    newyear_words(buf, said, year);
    if (said > SAID_COUNT) {
        Rect r = said_rect(d, said);
        disc_put(fb, r, d->cx * 256, (d->cy + 29) * 256, 13 * 256, d->theme->face, 256);
        text_put(fb, r, d->cx * 256 - text_wide(f, buf) / 2, d->cy + 40, buf, f, face_pale(d->theme) ? GOLD_DARK : GOLD, seen * 16);
        return;
    }
    /* The quarters' takes two lines: from one side of the dial to the other
     * there are hours. */
    if (said == SAID_QUARTERS) line[1] = said_split(buf);
    for (int i = 0; i < 2 && line[i]; i++)
        text_put(fb, said_rect(d, said), d->cx * 256 - text_wide(f, line[i]) / 2, d->cy + (line[1] ? 17 + 8 * i : 22), line[i], f,
                 face_pale(d->theme) ? GOLD_DARK : GOLD, seen * 16);
}
