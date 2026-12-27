/* settings.c — see settings.h. */
#include "settings.h"
#include "form.h"
#include "keys.h"
#include "place.h"
#include "screens.h"
#include "setclock.h"
#include "shape.h"
#include "words.h"

static const char *const ROW_NAME[ST_ROWS] = {
    "Hora", "Lugar", "Tema", "Forma", "Horas", "Números", "Segundero", "Fecha", "Sol y luna"};
static const char *const THEME_NAME[] = {"Medianoche", "Marfil", "Neón", "Terminal", "Atardecer", "Día"};
static const char *const SHAPE_NAME[SHAPES] = {"Redonda", "Cuadrada", "Hexágono", "Octógono", "Dodecágono"};
static const u8 SIDES[SHAPES] = {0, 4, 6, 8, 12};
static const char *const NUMERAL_NAME[NUMERAL_STYLES] = {"Arábigos", "Romanos", "Ninguno"};
static const char *const MOTION_NAME[MOTIONS] = {"Cuarzo", "Mecánico", "Continuo"};
static const u8 NUMERALS[NUMERAL_STYLES] = {NUM_ARABIC, NUM_ROMAN, NUM_NONE};

int settings_sides(const SaveData *d) { return SIDES[d->shape % SHAPES]; }
int settings_hours(const SaveData *d) { return d->hours24 ? 24 : 12; }
int settings_numerals(const SaveData *d) { return NUMERALS[d->numerals % NUMERAL_STYLES]; }

void settings_open(SettingsUI *u)
{
    u->row = ST_TIME;
    u->top = 0;
    u->dir = 0;
    u->held = 0;
}

/* The list: seven rows of the nine. */
#define ROW_H 16
#define ROW_Y 23
#define SHOWN 7
#define LIST_X1 140

static int turn(int v, int n, int by) { return (v + by + n) % n; }

int settings_step(SettingsUI *u, unsigned held, unsigned hit, SaveData *d)
{
    if (hit & (K_B | K_START)) return SET_BACK;
    if ((hit & (K_A | K_LEFT | K_RIGHT)) && u->row == ST_PLACE) return SET_PLACE;
    if ((hit & K_A) && u->row == ST_TIME) return SET_CLOCK;
    unsigned dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
    if (dir != u->dir) { u->dir = dir; u->held = 0; }
    else if (dir) u->held++;
    int by = 0;
    if (hit & K_A) by = 1;
    else {
        if (!dir || !key_repeat(u->held)) return SET_NONE;
        if (dir == K_UP || dir == K_DOWN) {
            int r = u->row + (dir == K_DOWN ? 1 : -1);
            if (r < 0 || r >= ST_ROWS) return SET_NONE;
            u->row = r;
            /* A row in sight either side of it, while there is one. */
            if (r <= u->top) u->top = r > 0 ? r - 1 : 0;
            if (r >= u->top + SHOWN - 1) u->top = r + 2 > ST_ROWS ? ST_ROWS - SHOWN : r + 2 - SHOWN;
            return SET_MOVED;
        }
        by = dir == K_RIGHT ? 1 : dir == K_LEFT ? -1 : 0;
    }
    if (!by) return SET_NONE;
    switch (u->row) {
    case ST_THEME: d->theme = (u8)turn(d->theme, THEME_COUNT, by); return SET_LOOK;
    case ST_SHAPE: d->shape = (u8)turn(d->shape, SHAPES, by); return SET_LOOK;
    case ST_HOURS: d->hours24 = !d->hours24; return SET_LOOK;
    case ST_NUMERALS: d->numerals = (u8)turn(d->numerals, NUMERAL_STYLES, by); return SET_LOOK;
    case ST_SECONDS: d->motion = (u8)turn(d->motion, MOTIONS, by); return SET_LOOK;
    case ST_DATE: d->no_date = !d->no_date; return SET_LOOK;
    case ST_SKY: d->no_sky = !d->no_sky; return SET_LOOK;
    }
    return SET_NONE;
}

Rect settings_list_rect(void) { Rect r = {0, 0, LIST_X1 + 4, 138}; return r; }
Rect settings_note_rect(void) { Rect r = {LIST_X1 + 4, 124, SCR_W, 138}; return r; }

void settings_draw(u16 *fb, const SettingsUI *u, const SaveData *d, u32 now, int source)
{
    const Rect mine[3] = {settings_list_rect(), settings_note_rect(), form_legend_rect()}, n = mine[1];
    if (form_page(fb, mine, 3, says(3, "Ajustes"))) form_title(fb, "Ajustes");
    for (int k = 0; k < SHOWN; k++) {
        int i = u->top + k;
        char buf[24];
        const char *v = buf;
        switch (i) {
        case ST_TIME:
            *w_hhmm(buf, (int)(now % 86400 / 60)) = 0;
            break;
        case ST_PLACE: v = PLACES[d->place].name; break;
        case ST_THEME: v = THEME_NAME[d->theme % THEME_COUNT]; break;
        case ST_SHAPE: v = SHAPE_NAME[d->shape % SHAPES]; break;
        case ST_HOURS: v = d->hours24 ? "24" : "12"; break;
        case ST_NUMERALS: v = NUMERAL_NAME[d->numerals % NUMERAL_STYLES]; break;
        case ST_SECONDS: v = MOTION_NAME[d->motion % MOTIONS]; break;
        case ST_DATE: v = d->no_date ? FORM_OFF : FORM_ON; break;
        case ST_SKY: v = d->no_sky ? FORM_OFF : FORM_ON; break;
        }
        Rect row = {4, ROW_Y + k * ROW_H, LIST_X1, ROW_Y + k * ROW_H + ROW_H};
        form_row(fb, row, ROW_NAME[i], v, i == u->row, 0);
    }
    /* How far down it these are. */
    int y0 = ROW_Y + 2, h = SHOWN * ROW_H - 4, len = h * SHOWN / ST_ROWS;
    int at = y0 + (h - len) * u->top / (ST_ROWS - SHOWN);
    if (form_part(fb, (Rect){LIST_X1 + 2, y0, LIST_X1 + 3, y0 + h}, (u32)u->top))
        fill_rect(fb, (Rect){LIST_X1 + 2, at, LIST_X1 + 3, at + len}, INK_3);

    char note[32], *p = note;
    int lost = u->row == ST_TIME && source != SOURCE_RTC;
    if (lost) p = w_str(p, source == SOURCE_SOFT ? "Cartucho sin reloj" : "Perdió la hora");
    else if (u->row == ST_TIME) {
        DateTime t;
        civil_from_secs(now, &t);
        fmt_date(note, &t);
        while (*p) p++;
        *p++ = ' ';
        p = w_num(p, t.year);
    } else if (u->row == ST_PLACE) {
        place_fmt_lat(p, PLACES[d->place].lat);
        while (*p) p++;
        p = w_str(p, "  ");
        place_fmt_lon(p, PLACES[d->place].lon);
        while (*p) p++;
    }
    *p = 0;
    if (form_part(fb, n, says((u32)lost, note))) text_mid(fb, n, 191, 134, note, &F_TINY, lost ? RED : INK_2);
    form_legend(fb, u->row == ST_TIME ? GA " poner en hora   " GB " volver" :
                    u->row == ST_PLACE ? GA " elegir   " GB " volver" : GLR " cambiar   " GB " volver", 0);
}
