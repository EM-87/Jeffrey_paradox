/* placeui.c — see placeui.h. */
#include "placeui.h"
#include "form.h"
#include "keys.h"
#include "setclock.h"
#include "shape.h"
#include "words.h"
#include "world.h"

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

#define ROWS (u->first ? 3 : 4)           /* and a line for what the buttons do */
#define ROW_H 13
#define ROW_Y 107
#define LETTERS_Y 96                      /* to ROW_Y */

int placeui_place(const PlaceUI *u) { return PLACE_ORDER[lang][u->row]; }

/* The row in sight, with one more either side of it while there is one. */
static void look(PlaceUI *u)
{
    if (u->row <= u->top) u->top = u->row - 1;
    if (u->row >= u->top + ROWS - 1) u->top = u->row + 2 - ROWS;
    if (u->top > PLACE_COUNT - ROWS) u->top = PLACE_COUNT - ROWS;
    if (u->top < 0) u->top = 0;
}

void placeui_open(PlaceUI *u, const SaveData *d, int slot)
{
    int place = slot < 0 ? d->place : d->city[slot] < PLACE_COUNT ? d->city[slot] : world_offer(d);
    u->slot = slot;
    u->first = 0;
    for (int i = 0; i < CITIES; i++) u->city[i] = d->city[i];
    u->row = place_rank(place);
    u->top = u->row - 1;
    u->asking = u->right = 0;
    u->dir = 0;
    u->held = 0;
    look(u);
}

void placeui_open_first(PlaceUI *u, const SaveData *d)
{
    placeui_open(u, d, -1);
    u->first = 1;
    look(u);
}

/* Which letter a row is under. */
static int letter_of(int row)
{
    int k = 0;
    while (PLACE_LETTERS[lang][k + 1] && PLACE_AT[lang][k + 1] <= row) k++;
    return k;
}

static int step_question(PlaceUI *u, unsigned hit)
{
    if (hit & (K_B | K_START)) { u->asking = 0; return PU_MOVED; }
    if (hit & K_A) return u->right ? PU_CHOSEN : PU_TRAVELLED;
    if (!(hit & (K_LEFT | K_RIGHT | K_UP | K_DOWN | K_L | K_R))) return PU_NONE;
    u->right = !u->right;
    return PU_MOVED;
}

int placeui_step(PlaceUI *u, unsigned held, unsigned hit, int home, long long utc)
{
    if (u->asking) return step_question(u, hit);
    if (hit & (K_B | K_START)) return PU_BACK;
    if (hit & K_A) {
        int to = placeui_place(u);
        if (u->slot >= 0 || u->first) return PU_CHOSEN;
        if (place_offset_utc(&PLACES[to], utc) == place_offset_utc(&PLACES[home], utc)) return PU_CHOSEN;
        u->asking = 1;
        u->right = 0;
        return PU_MOVED;
    }
    unsigned dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT | K_L | K_R);
    if (dir != u->dir) { u->dir = dir; u->held = 0; }
    else if (dir) u->held++;
    if (!dir || !key_repeat(u->held)) return PU_NONE;
    const u16 *at = PLACE_AT[lang];
    int was = u->row, k = letter_of(was), n = PLACE_COUNT;
    int letters = letter_of(n - 1) + 1;
    /* Held long enough, two at a time, and three. */
    int by = u->held > 150 ? 3 : u->held > 90 ? 2 : 1;
    switch (dir) {
    case K_UP: u->row -= by; break;
    case K_DOWN: u->row += by; break;
    case K_LEFT: u->row -= ROWS; break;
    case K_RIGHT: u->row += ROWS; break;
    /* Back to where the letter starts first, as a player goes back to the
     * start of a song. */
    case K_L: u->row = at[was > at[k] ? k : (k + letters - 1) % letters]; break;
    case K_R: u->row = at[(k + 1) % letters]; break;
    default: return PU_NONE;
    }
    if (u->row < 0) u->row = 0;
    if (u->row > n - 1) u->row = n - 1;
    if (u->row == was) return PU_NONE;
    /* A letter begins at the top of the list. */
    if (dir == K_L || dir == K_R) u->top = u->row;
    look(u);
    return PU_MOVED;
}

/* ---- the list ------------------------------------------------------------------- */

static void letters_put(u16 *fb, int at)
{
    Rect r = {0, LETTERS_Y, SCR_W, ROW_Y};
    if (!form_part(fb, r, (u32)at + 1)) return;
    const char *letters = PLACE_LETTERS[lang];
    int n = 0;
    while (letters[n]) n++;
    for (int i = 0; i < n; i++) {
        char s[2] = {letters[i], 0};
        int x = 9 + i * (SCR_W - 18) / (n - 1);
        if (i == at) box_round(fb, SCREEN, (Rect){x - 5, LETTERS_Y, x + 5, LETTERS_Y + 10}, 4, PRIMARY_BOX, 256);
        text_mid(fb, SCREEN, x, LETTERS_Y + 8, s, &F_TINY, i == at ? ON_BOX : INK_3);
    }
}

/* The first time: only where they are. */
static void row_first(u16 *fb, Rect r, int place, int on)
{
    if (!form_part(fb, r, (u32)(place << 1 | on) + 1)) return;
    if (on) form_cursor(fb, r);
    const Place *p = &PLACES[place];
    const char *name = place_name(p), *land = place_land(p);
    text_left(fb, SCREEN, r.x0 + 6, r.y0 + 10, name, &F_SMALL, INK);
    if (!str_same(land, name)) text_right(fb, SCREEN, r.x1 - 6, r.y0 + 10, land, &F_TINY, on ? CYAN : INK_3);
}

static void row_put(u16 *fb, int k, const PlaceUI *u, int home, long long utc, u32 now)
{
    Rect r = {3, ROW_Y + k * ROW_H, SCR_W - 3, ROW_Y + (k + 1) * ROW_H};
    int at = u->top + k, on = at == u->row, y = r.y0 + 10;
    if (at >= PLACE_COUNT) { form_part(fb, r, 0); return; }
    int place = PLACE_ORDER[lang][at];
    if (u->first) { row_first(fb, r, place, on); return; }
    const Place *p = &PLACES[place];
    int off = place_offset_utc(p, utc);
    long long there = utc + off * 60;
    int minute = (int)((there % 86400 + 86400) % 86400 / 60);
    int days = (int)((there + 86400) / 86400) - (int)(((long long)now + 86400) / 86400);
    u32 what = says_n(says_n((u32)(place << 1 | on), minute), (days + 1) << 1 | (place == home));
    if (!form_part(fb, r, what)) return;
    if (on) form_cursor(fb, r);
    const char *name = place_name(p);
    char buf[24], *q = buf;
    *w_hour(buf, minute) = 0;
    int right = r.x1 - 6 - text_px(&F_SMALL, hours12 ? "00:00 pm" : "00:00");
    if (hours12) text_right(fb, SCREEN, r.x1 - 6, y, buf, &F_SMALL, on ? CYAN : INK);
    else text_left(fb, SCREEN, right, y, buf, &F_SMALL, on ? CYAN : INK);
    if (place == home) q = w_str(q, T("aquí", "here"));
    else {
        if (days) q = w_str(w_str(q, world_day(days, civil_weekday((int)(there / 86400)))), "  ");
        int by = off - (int)((long long)now - utc) / 60;
        if (by) q = world_ahead(q, by);
    }
    *q = 0;
    right -= 7;
    text_right(fb, SCREEN, right, y, buf, &F_TINY, on ? INK_2 : INK_3);
    right -= text_px(&F_TINY, buf) + 6;
    int x = r.x0 + 6, room = right - x, w = text_px(&F_SMALL, name);
    text_fit(fb, SCREEN, x, y, name, &F_SMALL, INK, room);
    /* The country, if there is room for enough of it, and it is not the
     * same word again. */
    x += w + 6;
    for (int i = 0; i < CITIES; i++) {
        if (u->city[i] != place) continue;
        disc_put(fb, SCREEN, x * 256 + 512, (r.y0 + r.y1) * 128, 600, world_colour(i), 256);
        x += 10;
        break;
    }
    room = right - x;
    const char *land = place_land(p);
    if (room >= 24 && !str_same(land, name)) text_fit(fb, SCREEN, x, y, land, &F_TINY, on ? INK_2 : INK_3, room);
}

/* ---- the question ---------------------------------------------------------------- */

static void answer(u16 *fb, Rect r, u32 secs, u32 now, const char *how, int on)
{
    if (!form_part(fb, r, says_n(says(on, how), (int)(secs / 60)))) return;
    if (on) box_lit(fb, SCREEN, r, 6, 320, PRIMARY, CARD_UP);
    else box_lined(fb, SCREEN, r, 6, 256, CARD_LINE, CARD);
    int minute = (int)(secs % 86400u / 60);
    int days = (int)(secs / 86400u) - (int)(now / 86400u), mid = (r.x0 + r.x1) / 2;
    /* The time, and if it is another day there, which, beside it. */
    const char *day = world_day(days, civil_weekday((int)(secs / 86400u)));
    int w = hour_wide(minute, &F_MID), all = days ? w + 5 + text_px(&F_TINY, day) : w;
    hour_put(fb, SCREEN, mid - all / 2, r.y0 + 19, minute, &F_MID, on ? CYAN : INK);
    text_left(fb, SCREEN, mid - all / 2 + w + 5, r.y0 + 19, day, &F_TINY, INK_2);
    text_mid(fb, SCREEN, mid, r.y0 + 30, how, &F_TINY, on ? INK : INK_2);
}

static void question(u16 *fb, const PlaceUI *u, long long utc, u32 now)
{
    const Place *p = &PLACES[placeui_place(u)];
    char buf[48], *q = w_str(buf, T("¿Qué hora es en ", "What time is it in "));
    q = w_str(w_str(q, place_name(p)), "?");
    *q = 0;
    Rect t = {0, LETTERS_Y, SCR_W, LETTERS_Y + 15};
    if (form_part(fb, t, says(1, buf))) text_mid(fb, SCREEN, SCR_W / 2, LETTERS_Y + 11, buf, &F_SMALL, INK);
    answer(fb, (Rect){6, 112, 117, 146}, (u32)(utc + place_offset_utc(p, utc) * 60), now,
           T("cambia con el lugar", "it changes with the place"), !u->right);
    answer(fb, (Rect){123, 112, 234, 146}, now, now, T("ya estaba en hora", "it was right already"), u->right);
    if (form_part(fb, (Rect){0, 147, SCR_W, SCR_H}, 1)) {
        const char *s = T(GLR " elegir   " GA " aceptar   " GB " volver", GLR " choose   " GA " accept   " GB " back");
        keys_put(fb, SCREEN, (SCR_W - keys_wide(s, &F_TINY)) / 2, 156, s, &F_TINY, INK_2, INK_2);
    }
}

/* In the south of the Atlantic, where there is hardly anybody. */
void placeui_ask(u16 *fb)
{
    const char *s = T("¿Dónde estás?", "Where are you?");
    int w = text_px(&F_TEXT, s);
    box_round(fb, SCREEN, (Rect){(SCR_W - w) / 2 - 9, PU_MAP_H - 19, (SCR_W + w) / 2 + 9, PU_MAP_H - 3}, 8, HEX(0x05070D), 190);
    text_mid(fb, SCREEN, SCR_W / 2, PU_MAP_H - 7, s, &F_TEXT, LIGHT_INK);
}

void placeui_draw(u16 *fb, const PlaceUI *u, int home, u32 now)
{
    Rect mine = {0, PU_MAP_H, SCR_W, SCR_H};
    long long utc = place_to_utc(&PLACES[home], now);
    form_page(fb, &mine, 1, (u32)(u->asking + 1 + 2 * u->first));
    if (u->asking) { question(fb, u, utc, now); return; }
    letters_put(fb, letter_of(u->row));
    for (int k = 0; k < ROWS; k++) row_put(fb, k, u, home, utc, now);
    if (!u->first || !form_part(fb, (Rect){0, 147, SCR_W, SCR_H}, 1)) return;
    const char *s = T(GUD " lugar   " GL GR " letra   " GA " aquí   " GB " volver",
                      GUD " place   " GL GR " letter   " GA " here   " GB " back");
    keys_put(fb, SCREEN, (SCR_W - keys_wide(s, &F_TINY)) / 2, 156, s, &F_TINY, INK_2, INK_2);
}
