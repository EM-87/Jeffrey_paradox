/* deeptime.c — see deeptime.h. */
#include "deeptime.h"
#include "turns.h"
#include "words.h"
#include <math.h>

#define Q(x) ((int)((x) * 65536.0))

/* ---- the stops -------------------------------------------------------------- */

enum { AFTER, AGO, AHEAD };
/* How long after the beginning, ago or from now: a figure and so many
 * noughts. And the way on from it: from how many years to how many, as powers
 * of ten Q20, for that is what goes evenly. */
#define LG(x) ((int)((x) * 1048576.0))
typedef struct { u16 figure; u8 noughts, counted, going; int from, to; } Stop;
static const Stop STOPS[DEEP_ROUND] = {
    {138, 8, AGO, AFTER, LG(-50.7695511), LG(5.5797836)},          /* from 1.7e-51 years, as small a time as there is */
    {380, 3, AFTER, AFTER, LG(5.5797836), LG(8.4471580)},
    {280, 6, AFTER, AGO, LG(10.1309767), LG(10)},                  /* 13,520 million ago */
    {10, 9, AGO, AGO, LG(10), LG(9.6599162)},
    {457, 7, AGO, AGO, LG(9.6599162), LG(9.6541765)},
    {451, 7, AGO, AGO, LG(9.6541765), LG(9.6532125)},
    {45, 8, AGO, AGO, LG(9.6532125), LG(9.6020600)},
    {40, 8, AGO, AGO, LG(9.6020600), LG(9.5910646)},
    {39, 8, AGO, AGO, LG(9.5910646), LG(9.5415792)},
    {348, 7, AGO, AGO, LG(9.5415792), LG(9.3802112)},
    {24, 8, AGO, AGO, LG(9.3802112), LG(9.3053514)},
    {202, 7, AGO, AGO, LG(9.3053514), LG(8.7315888)},
    {539, 6, AGO, AGO, LG(8.7315888), LG(8.6020600)},
    {40, 7, AGO, AGO, LG(8.6020600), LG(7.8195439)},
    {66, 6, AGO, AGO, LG(7.8195439), LG(5.4771213)},
    {30, 4, AGO, AGO, LG(5.4771213), LG(4.6989700)},
    {50, 3, AGO, AGO, LG(4.6989700), LG(4.0644580)},
    {116, 2, AGO, AGO, LG(4.0644580), LG(3.7781513)},              /* the calendar begins 6,000 back, */
    {0, 0, AGO, AHEAD, LG(3.8976271), LG(4.0791812)},              /* and ends 7,900 on, near enough */
    {12, 3, AHEAD, AHEAD, LG(4.0791812), LG(6.1105897)},
    {129, 4, AHEAD, AHEAD, LG(6.1105897), LG(7.4771213)},
    {30, 6, AHEAD, AHEAD, LG(7.4771213), LG(8.7781513)},
    {60, 7, AHEAD, AHEAD, LG(8.7781513), LG(9)},
    {10, 8, AHEAD, AHEAD, LG(9), LG(9.8802418)},
    {759, 7, AHEAD, AHEAD, LG(9.8802418), LG(9.8864907)},
    {77, 8, AHEAD, AHEAD, LG(9.8864907), LG(10)},
    {10, 9, AHEAD, AHEAD, LG(10), LG(14)},
    {10, 13, AHEAD, AHEAD, LG(14), LG(37)},
    {10, 36, AHEAD, AHEAD, LG(37), LG(100)},
    {10, 99, AHEAD, AHEAD, LG(100), LG(300)},
    {0, 0, AHEAD, AHEAD, 0, 0},                                    /* and there, there is no telling */
};

int deep_wrapped(int s)
{
    while (s < DEEP_BEGINNING * A_STOP) s += DEEP_ROUND * A_STOP;
    while (s >= (DEEP_BEGINNING + DEEP_ROUND) * A_STOP) s -= DEEP_ROUND * A_STOP;
    return s;
}

int deep_nearest(int s) { return deep_wrapped((s + A_STOP / 2) & -A_STOP) >> 16; }

/* From a to b, how much of it (0 before, 1 after); the reciprocal is worked
 * out by the compiler. */
static inline int over(int s, int a, int b, int by) { return s <= a ? 0 : s >= b ? ALL_OF : deep_eased((s - a) * by >> 16); }
#define OVER(s, a, b) over(s, Q(a), Q(b), (int)(4096.0 / ((b) - (a)) + 0.5))
#define SHARE(a, b) ((a) * (b) >> 12)
#define NOT(a) (ALL_OF - (a))
#define PART(x) ((int)((x) * 4096.0 + 0.5))

int deep_nearness(int s)
{
    int off = ((s + A_STOP / 2) & (A_STOP - 1)) - A_STOP / 2;
    return NOT(OVER(off < 0 ? -off : off, 0.12, 0.46));
}

u32 deep_angle(int s)
{
    s = deep_wrapped(s);
    /* Half a turn is eighteen stops and a half one way, twelve and a half the
     * other. */
    if (s > Q(DEEP_DARK + 0.5)) s -= DEEP_ROUND * A_STOP;
    return s <= 0 ? (u32)s * 1771u + (u32)(s * 249 / 1024) : (u32)s * 2621u + (u32)(s * 451 / 1024);
}

/* ---- in words --------------------------------------------------------------------- */

/* A figure with so many noughts, or so many of it after the point, and its
 * thousands apart. */
static char *w_figure(char *p, int figure, int noughts)
{
    while (noughts < 0 && figure % 10 == 0) { figure /= 10; noughts++; }
    while (noughts > 0) { figure *= 10; noughts--; }
    int unit = 1;
    for (int i = noughts; i < 0; i++) unit *= 10;
    int whole = figure / unit, left = figure % unit, big = 1;
    while (whole / big >= 1000) big *= 1000;
    p = w_num(p, whole / big);
    for (; big > 1; big /= 1000) {
        int three = whole / (big / 1000) % 1000;
        *p++ = T('.', ',');
        *p++ = (char)('0' + three / 100);
        p = w_2(p, three % 100);
    }
    if (left) {
        *p++ = T(',', '.');
        for (unit /= 10; unit; unit /= 10) *p++ = (char)('0' + left / unit % 10);
    }
    return p;
}

static char *w_power(char *p, int power, const char *of)
{
    p = w_str(p, "10^");
    if (power < 0) { p = w_str(p, "−"); power = -power; }
    return w_str(w_num(p, power), of);
}

static char *w_years(char *p, int figure, int noughts)
{
    int size = noughts + (figure >= 100 ? 2 : 1), unit = size >= 12 ? 12 : size >= 9 ? 9 : size >= 6 ? 6 : 0;
    static const char *const OF[LANGUAGES][4] = {{" años", " millones de años", " millones de años", " billones de años"},
                                                 {" years", " million years", " billion years", " trillion years"}};
    static const char *const ONE[LANGUAGES][4] = {{"un año", "un millón de años", "mil millones de años", "un billón de años"},
                                                  {"a year", "a million years", "a billion years", "a trillion years"}};
    if (size >= 15) return w_power(p, size, OF[lang][0]);
    if (size == unit && (figure == 10 || figure == 100)) return w_str(p, ONE[lang][unit / 3 - (unit > 0)]);
    /* A thousand million is so many thousand million in Spanish. */
    return w_str(w_figure(p, figure, noughts - (unit == 9 && lang == SPANISH ? 6 : unit)), OF[lang][unit / 3 - (unit > 0)]);
}

/* The time since the beginning when there was not a year of it yet; as a
 * power of ten of seconds. */
static char *w_seconds(char *p, float power)
{
    if (power < 0) return w_power(p, (int)floorf(power), T(" segundos", " seconds"));
    int n = (int)powf(10, power);
    if (n >= 2 * 86400) return w_str(w_figure(p, n / 86400, 0), T(" días", " days"));
    if (n >= 2 * 3600) return w_str(w_num(p, n / 3600), T(" horas", " hours"));
    if (n >= 2 * 60) return w_str(w_num(p, n / 60), T(" minutos", " minutes"));
    return n <= 1 ? w_str(p, T("un segundo", "a second")) : w_str(w_num(p, n), T(" segundos", " seconds"));
}

char *deep_when(char *p, int s)
{
    s = deep_wrapped(s);
    if (!s || s >= DEEP_DARK * A_STOP) return p;
    const Stop *t = &STOPS[(s >> 16) - DEEP_BEGINNING];
    int along = s & (A_STOP - 1), figure = t->figure, noughts = t->noughts, counted = t->counted;
    int power = 0;
    if (along) {
        counted = t->going;
        power = t->from + (int)((s64)(t->to - t->from) * along >> 16);
        noughts = (power >> 20) - 1;
        figure = (int)(powf(10, (float)(power & 0xFFFFF) * (1 / 1048576.0f) + 1) + 0.5f);
        if (figure >= 100) { figure = 10; noughts++; }
        if (noughts >= 14) { figure = 10; noughts = ((power + (1 << 19)) >> 20) - 1; }
    }
    if (counted == AGO) p = w_str(p, T("hace ", ""));
    if (counted == AHEAD) p = w_str(p, T("dentro de ", "in "));
    if (along && noughts < -1) p = w_seconds(p, (float)power * (1 / 1048576.0f) + 7.4991041f);
    else p = w_years(p, figure, noughts);
    if (counted == AGO) p = w_str(p, T("", " ago"));
    if (counted == AFTER) p = w_str(p, T(" después del principio", " after the beginning"));
    return p;
}

/* ---- what there is ------------------------------------------------------------------ */

/* When each of them was made, and when it is lost. */
static int there(int body, int s)
{
    int made = body == OR_JUPITER ? OVER(s, -13.98, -13.75) : body == OR_SATURN ? OVER(s, -13.85, -13.6) :
               body == OR_URANUS || body == OR_NEPTUNE ? OVER(s, -13.7, -13.4) : body == OR_MOON ? OVER(s, -13, -12.75) :
               OVER(s, -13.5, -13.15);
    int lost = body == OR_MERCURY ? OVER(s, 5.45, 5.55) : body == OR_VENUS ? OVER(s, 5.65, 5.75) :
               body == OR_EARTH || body == OR_MOON ? OVER(s, 5.88, 5.98) : OVER(s, 10, 10.12);
    return SHARE(made, NOT(lost));
}

void deep_look(DeepLook *to, int s)
{
    s = deep_wrapped(s);
    const int past_all = s > DEEP_DARK * A_STOP, way = past_all ? s - DEEP_ROUND * A_STOP : s, off = way < 0 ? -way : way;
    to->s = s;
    to->calendar = NOT(OVER(off, 0, 0.8));
    to->fog = past_all ? 0 : NOT(OVER(s, -17, -16.55));
    to->heat = s < 0 ? OVER(-s, 17, 17.9) : 0;
    to->begun = OVER(s, 12.35, 13);
    to->stars = SHARE(SHARE(OVER(s, -16.6, -15.4), NOT(OVER(s, 8.25, 9))), OVER(off, 0, 0.8));
    to->redness = OVER(s, 7.8, 8.7);
    to->galaxy = SHARE(OVER(s, -15.9, -15.2), NOT(OVER(s, -14.75, -14.3)));
    to->galaxy_near = OVER(s, -14.95, -14.3);
    to->disc = SHARE(OVER(s, -14.7, -14.05), NOT(OVER(s, -13.95, -12.9)));
    for (int b = 0; b < OR_BODIES; b++) to->there[b] = there(b, s);
    to->moon_out = PART(0.76) + SHARE(PART(0.24), OVER(s, -13, -5)) + SHARE(PART(0.16), OVER(s, 2, 5));
    to->rings = PART(0.32) + SHARE(PART(0.68), OVER(s, -5, -4.6));
    to->spread = ALL_OF + SHARE(PART(0.13), OVER(s, 5.6, 6.8));
    /* The Sun was larger when it was new, and a little smaller for long
     * after; and it is to be seven times as large, before it is hardly there. */
    int size = ALL_OF + SHARE(PART(0.7), NOT(OVER(s, -14.2, -13.2))) - SHARE(PART(0.1), NOT(OVER(s, -13, 0))) +
               SHARE(PART(5.9), OVER(s, 5.1, 6));
    to->sun_size = size + SHARE(PART(0.3) - size, OVER(s, 6.05, 6.45));
    to->sun = SHARE(OVER(s, -14.35, -14), ALL_OF - SHARE(PART(0.45), OVER(s, 7, 8)) - SHARE(PART(0.55), OVER(s, 8, 8.9)));
    int young = NOT(OVER(s, -14.1, -13.3)), old = SHARE(OVER(s, 5.1, 5.9), NOT(OVER(s, 6.05, 6.3)));
    to->sun_red = young > old ? young : old;
    to->sun_white = SHARE(OVER(s, 6.05, 6.35), ALL_OF - SHARE(PART(0.6), OVER(s, 7.5, 8.5)));
    to->veil = OVER(s, 6.05, 7.5);
    to->veil_shows = SHARE(OVER(s, 6.05, 6.35), NOT(OVER(s, 6.9, 7.5)));
    to->andromeda = SHARE(OVER(s, 7.2, 8), NOT(OVER(s, 8.1, 8.8)));
    to->adrift = OVER(s, 9.15, 9.8);
    to->last_star = SHARE(OVER(s, 8.5, 8.85), NOT(OVER(s, 9, 9.12)));
    to->hole = SHARE(OVER(s, 10.2, 10.7), NOT(OVER(s, 11, 11.08)));
    int gone = OVER(s, 10.5, 11);
    to->hole_size = ALL_OF - SHARE(PART(0.7), SHARE(gone, gone));
    to->flash = SHARE(OVER(s, 11, 11.05), NOT(OVER(s, 11.05, 11.4)));
    to->daylight = ALL_OF - SHARE(PART(0.6), OVER(s, 8, 8.9));
    to->molten = NOT(OVER(s, -12.95, -12));
    to->haze = NOT(OVER(s, -8.35, -7.75));
    to->steam = SHARE(OVER(s, 4.55, 5), NOT(OVER(s, 5.1, 5.4)));
    to->bare = OVER(s, 5.05, 5.4);
    int frozen = s + Q(6.17);
    int ice = SHARE(SHARE(PART(0.16), OVER(s, -8, -7)), NOT(OVER(s, 3.6, 4.4))) +
              SHARE(SHARE(PART(0.22), OVER(s, -3.6, -3)), NOT(OVER(s, -1.25, -0.95))) +
              SHARE(PART(0.84), NOT(OVER(frozen < 0 ? -frozen : frozen, 0.03, 0.1)));
    to->ice = ice > ALL_OF ? ALL_OF : ice;
    to->turns = (int)((s64)way * 83231 >> 16);                     /* 1.27 to a stop */
}

/* ---- the road ------------------------------------------------------------------------ */

static float wrapped(float at)
{
    while (at < DEEP_BEGINNING) at += DEEP_ROUND;
    while (at >= DEEP_BEGINNING + DEEP_ROUND) at -= DEEP_ROUND;
    return at;
}

static void set_off(DeepRoad *r, float to)
{
    float by = to - r->at, far = by < 0 ? -by : by, lasts = 900 + 600 * sqrtf(far);
    if (lasts > 3500) lasts = 3500;
    /* Going that way already, no slower than it was. */
    if (by * r->speed > 0) {
        float as_it_goes = 3000 * by / r->speed;
        if (as_it_goes < lasts) lasts = as_it_goes;
    }
    if (lasts < 1) lasts = 1;
    r->from = r->at;
    r->to = to;
    r->push = r->speed * lasts * 0.001f;
    r->lasts = (short)lasts;
    r->done = 0;
    r->way = 0;
    r->goes = 1;
}

void road_step_on(DeepRoad *r, int way)
{
    float aim = r->goes ? r->to : r->at, whole = floorf(aim);
    if (way < 0 && whole < aim) whole += 1;
    set_off(r, whole + (float)way);
}

void road_home(DeepRoad *r)
{
    r->at = wrapped(r->at);
    if (r->at != 0 || r->goes || r->way) set_off(r, 0);
}

void road_run(DeepRoad *r, int way)
{
    r->at = wrapped(r->at);
    r->goes = 0;
    r->way = (signed char)way;
    r->held = 0;
}

void road_let_go(DeepRoad *r)
{
    if (!r->way) return;
    float on = r->way, whole = floorf(r->at);
    if (r->way < 0 && whole < r->at) whole += 1;
    float past = r->at - whole;
    set_off(r, past < 0.2f && past > -0.2f ? whole : whole + on);
}

int road_step(DeepRoad *r, int ms)
{
    float was = r->at;
    if (r->goes) {
        r->done = (short)(r->done + ms);
        if (r->done >= r->lasts) {
            r->at = wrapped(r->to);
            r->speed = 0;
            r->goes = 0;
        } else {
            float t = (float)r->done / (float)r->lasts, by = r->to - r->from, left = 1 - t;
            r->at = r->from + by * t * t * (3 - 2 * t) + r->push * t * left * left;
            r->speed = (by * 6 * t * left + r->push * left * (1 - 3 * t)) * 1000 / (float)r->lasts;
        }
    } else if (r->way) {
        if (r->held < 30000) r->held = (short)(r->held + ms);
        /* The square of a sine, there and back between one stop and the next. */
        float in = r->at - floorf(r->at), wave = 4 * in * (1 - in), up = (float)(r->held + 150) * (1 / 650.0f);
        up = up >= 1 ? 1 : up * up * (3 - 2 * up);
        r->speed = (float)r->way * 2.1f * (0.32f + 0.68f * wave * wave) * up;
        float next = r->at + r->speed * (float)(ms > 120 ? 120 : ms) * 0.001f;
        if (r->at != 0 && r->at * next <= 0) { next = 0; r->way = 0; r->speed = 0; }
        r->at = wrapped(next);
    }
    return r->at != was;
}
