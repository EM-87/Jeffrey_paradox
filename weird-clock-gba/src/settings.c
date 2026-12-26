/* settings.c — see settings.h. */
#include "settings.h"
#include "keys.h"
#include "place.h"
#include "setclock.h"

static const char *const ROW_NAME[ST_ROWS] = {"HORA", "LUGAR", "TEMA", "FORMA", "HORAS", "NÚMEROS"};
static const char *const THEME_NAME[] = {"MEDIANOCHE", "MARFIL", "NEÓN", "TERMINAL", "ATARDECER", "DÍA"};
static const char *const SHAPE_NAME[SHAPES] = {"REDONDA", "CUADRADA", "HEXÁGONO", "OCTÓGONO", "DODECÁGONO"};
static const u8 SIDES[SHAPES] = {0, 4, 6, 8, 12};
static const char *const NUMERAL_NAME[NUMERAL_STYLES] = {"ARÁBIGOS", "ROMANOS", "NINGUNO"};
static const u8 NUMERALS[NUMERAL_STYLES] = {NUM_ARABIC, NUM_ROMAN, NUM_NONE};

int settings_sides(const SaveData *d) { return SIDES[d->shape % SHAPES]; }
int settings_hours(const SaveData *d) { return d->hours24 ? 24 : 12; }
int settings_numerals(const SaveData *d) { return NUMERALS[d->numerals % NUMERAL_STYLES]; }

void settings_open(SettingsUI *u)
{
    u->row = ST_TIME;
    u->dir = 0;
    u->held = 0;
}

static int turn(int v, int n, int by) { return (v + by + n) % n; }

int settings_step(SettingsUI *u, unsigned held, unsigned hit, SaveData *d)
{
    if (hit & (K_B | K_START)) return SET_BACK;
    if ((hit & K_A) && u->row == ST_TIME) return SET_CLOCK;
    unsigned dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
    if (dir != u->dir) { u->dir = dir; u->held = 0; }
    else if (dir) u->held++;
    if (!dir || !key_repeat(u->held)) return SET_NONE;
    if (dir == K_UP || dir == K_DOWN) {
        int r = u->row + (dir == K_DOWN ? 1 : -1);
        if (r < 0 || r >= ST_ROWS) return SET_NONE;
        u->row = r;
        return SET_MOVED;
    }
    int by = dir == K_RIGHT ? 1 : dir == K_LEFT ? -1 : 0;
    if (!by) return SET_NONE;
    switch (u->row) {
    case ST_PLACE: d->place = (u8)turn(d->place, PLACE_COUNT, by); return SET_PLACE;
    case ST_THEME: d->theme = (u8)turn(d->theme, THEME_COUNT, by); return SET_LOOK;
    case ST_SHAPE: d->shape = (u8)turn(d->shape, SHAPES, by); return SET_LOOK;
    case ST_HOURS: d->hours24 = !d->hours24; return SET_LOOK;
    case ST_NUMERALS: d->numerals = (u8)turn(d->numerals, NUMERAL_STYLES, by); return SET_LOOK;
    }
    return SET_NONE;
}

Rect settings_panel(void) { Rect r = {0, 0, 86, 152}; return r; }

void settings_draw(u16 *fb, const SettingsUI *u, const SaveData *d)
{
    Rect r = settings_panel();
    fill_rect(fb, r, PAGE_BG);
    draw_text(fb, r, 6, 8, "AJUSTES", FONT_5X7, TEXT_2);
    for (int i = 0; i < ST_ROWS; i++) {
        int y = 22 + i * 18;
        const char *v = "";
        char hours[8] = "12 H";
        switch (i) {
        case ST_TIME: v = "PONER EN HORA"; break;
        case ST_PLACE: v = PLACES[d->place].name; break;
        case ST_THEME: v = THEME_NAME[d->theme % THEME_COUNT]; break;
        case ST_SHAPE: v = SHAPE_NAME[d->shape % SHAPES]; break;
        case ST_HOURS: if (d->hours24) hours[0] = '2', hours[1] = '4'; v = hours; break;
        case ST_NUMERALS: v = NUMERAL_NAME[d->numerals % NUMERAL_STYLES]; break;
        }
        int on = i == u->row;
        if (on) fill_rect(fb, (Rect){0, y - 2, 3, y + 16}, ACCENT);
        draw_text(fb, r, 6, y, ROW_NAME[i], FONT_5X7, TEXT_2);
        draw_text(fb, r, 6, y + 9, v, FONT_5X7, on ? ACCENT : TEXT_1);
    }
    draw_text(fb, r, 6, 134, u->row == ST_TIME ? "A  PONER" : "←→  CAMBIA", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 144, "B  SALE", FONT_5X7, TEXT_2);
}
