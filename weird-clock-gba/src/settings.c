/* settings.c — see settings.h. */
#include "settings.h"
#include "form.h"
#include "keys.h"
#include "place.h"
#include "screens.h"
#include "setclock.h"
#include "shape.h"
#include "words.h"
#include "world.h"

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

static const char *const TAB_NAME[LANGUAGES][TABS] = {
    {"Reloj", "Esfera", "Sonido", "Noche", "Batería"}, {"Clock", "Dial", "Sound", "Night", "Battery"}};
static const u8 FIRST[TABS + 1] = {ST_TIME, ST_THEME, ST_CHIMES, ST_LOOK, ST_SLEEP, ST_ROWS};
static const char *const ROW_NAME[LANGUAGES][ST_ROWS] = {
    {"Hora", "Lugar", "Ciudad 1", "Ciudad 2", "Ciudad 3", "Ciudad 4", "Idioma",
     "Tema", "Forma", "Horas", "Números", "Segundero", "Fecha", "Sol y luna",
     "Campanadas", "Campana", "Tictac", "Bip", "Tarjetas", "Planetas", "Alarmas",
     "Aspecto", "Atenuar", "Sonidos", "Desde las", "Hasta las",
     "Dormir ahora", "Dormir sola", "Ahorro"},
    {"Time", "Place", "City 1", "City 2", "City 3", "City 4", "Language",
     "Theme", "Shape", "Hours", "Numerals", "Second hand", "Date", "Sun and moon",
     "Hourly bells", "Bell style", "Tick", "Beep", "Flip cards", "Planets", "Alarms",
     "Look", "Dim", "Sounds", "From", "Until",
     "Sleep now", "Auto sleep", "Battery saver"}};

static const char *const LANG_NAME[LANGUAGES] = {"Español", "English"};
static const char *const THEME_NAME[LANGUAGES][6] = {
    {"Medianoche", "Marfil", "Neón", "Terminal", "Atardecer", "Día"},
    {"Midnight", "Ivory", "Neon", "Terminal", "Sunset", "Daylight"}};
static const char *const SHAPE_NAME[LANGUAGES][SHAPES] = {
    {"Redonda", "Cuadrada", "Hexágono", "Octógono", "Dodecágono"},
    {"Round", "Square", "Hexagon", "Octagon", "Dodecagon"}};
static const u8 SIDES[SHAPES] = {0, 4, 6, 8, 12};
static const char *const NUMERAL_NAME[LANGUAGES][NUMERAL_STYLES] = {
    {"Arábigos", "Romanos", "Ninguno"}, {"Arabic", "Roman", "None"}};
static const u8 NUMERALS[NUMERAL_STYLES] = {NUM_ARABIC, NUM_ROMAN, NUM_NONE};
static const char *const MOTION_NAME[LANGUAGES][MOTIONS] = {
    {"Cuarzo", "Mecánico", "Continuo"}, {"Quartz", "Mechanical", "Smooth"}};
static const char *const CHIME_NAME[LANGUAGES][CHIMES] = {
    {"No", "La hora", "Y la media", "Y los cuartos"}, {"Off", "The hour", "And half past", "And quarters"}};
static const char *const CHIME_SAYS[LANGUAGES][CHIMES] = {
    {"", "a la hora en punto", "cada media hora", "cada cuarto de hora"},
    {"", "on the hour", "every half hour", "every quarter hour"}};
static const char *const BELL_NAME[LANGUAGES][BELLS] = {
    {"De pared", "De barco", "Gong", "Pitidos", "Cuerno"},
    {"Grandfather", "Ship's bell", "Gong", "Beeps", "Horn"}};
static const char *const BELL_SAYS[LANGUAGES][BELLS] = {
    {"una por hora", "guardias de 4 horas", "un golpe", "uno por hora", "y el último, largo"},
    {"it counts the hour", "watches of 4 hours", "a single strike", "they count the hour", "and the last one, long"}};
#define BEEPS 3
static const char *const BEEP_NAME[LANGUAGES][BEEPS] = {{"No", "Uno", "Doble"}, {"Off", "One", "Double"}};
static const char *const RISE_NAME[LANGUAGES][2] = {{"Crecientes", "De golpe"}, {"Rising", "At once"}};
static const char *const LOOK_NAME[LANGUAGES][LOOKS] = {{"Según el sol", "Oscuro", "Claro"}, {"By the sun", "Dark", "Light"}};
#define HUSHES 3
static const char *const HUSH_NAME[LANGUAGES][HUSHES] = {{"Igual", "Bajos", "Ninguno"}, {"As by day", "Low", "None"}};
static const char *const NAP_NAME[LANGUAGES][NAPS] = {
    {"Nunca", "1 min", "5 min", "15 min", "1 hora"}, {"Never", "1 min", "5 min", "15 min", "1 hour"}};
static const u8 NAP_MIN[NAPS] = {0, 1, 5, 15, 60};
#define DIMS 3
static const char *const DIM_NAME[LANGUAGES][DIMS] = {{"No", "Un poco", "Mucho"}, {"Off", "A little", "A lot"}};
static const u8 DIM_BY[DIMS] = {0, 6, 10};

int settings_sides(const SaveData *d) { return SIDES[d->shape % SHAPES]; }
int settings_hours(const SaveData *d) { return d->hours24 ? 24 : 12; }
int settings_numerals(const SaveData *d) { return NUMERALS[d->numerals % NUMERAL_STYLES]; }
int settings_dim(const SaveData *d) { return DIM_BY[d->dim % DIMS]; }
int settings_nap(const SaveData *d) { return NAP_MIN[d->nap % NAPS]; }

int settings_night(const SaveData *d, u32 now)
{
    int h = (int)(now % 86400u / 3600), from = d->night_from, to = d->night_to;
    return from < to ? h >= from && h < to : from > to && (h >= from || h < to);
}

int settings_tab(int row)
{
    int t = 0;
    while (row >= FIRST[t + 1]) t++;
    return t;
}

void settings_open(SettingsUI *u)
{
    u->row = ST_TIME;
    for (int t = 0; t < TABS; t++) u->at[t] = FIRST[t];
    for (int k = 0; k < CITIES; k++) u->gone[k] = NO_CITY;
    u->dir = 0;
    u->held = 0;
}

static u8 turn(int v, int n, int by) { return (u8)((v + by + n) % n); }

/* Which of the other cities a row is, or -1. */
static int city_row(int row) { return row >= ST_CITY && row < ST_CITY + CITIES ? row - ST_CITY : -1; }

/* A row's value, the next or the one before. */
static int change(SettingsUI *u, SaveData *d, int by)
{
    int row = u->row, k = city_row(row);
    if (k >= 0) {
        /* Taken away; or put back, or the first one there is to offer. */
        if (d->city[k] < PLACE_COUNT) { u->gone[k] = d->city[k]; d->city[k] = NO_CITY; }
        else world_put(d, k, u->gone[k] < PLACE_COUNT ? u->gone[k] : world_offer(d));
        return SET_KEPT;
    }
    switch (row) {
    case ST_TIME: d->hours12 = !d->hours12; return SET_LOOK;
    case ST_LANG: d->lang = turn(d->lang, LANGUAGES, by); return SET_LOOK;
    case ST_THEME: d->theme = turn(d->theme, THEME_COUNT, by); return SET_LOOK;
    case ST_SHAPE: d->shape = turn(d->shape, SHAPES, by); return SET_LOOK;
    case ST_HOURS: d->hours24 = !d->hours24; return SET_LOOK;
    case ST_NUMERALS: d->numerals = turn(d->numerals, NUMERAL_STYLES, by); return SET_LOOK;
    case ST_SECONDS: d->motion = turn(d->motion, MOTIONS, by); return SET_LOOK;
    case ST_DATE: d->no_date = !d->no_date; return SET_LOOK;
    case ST_SKY: d->no_sky = !d->no_sky; return SET_LOOK;
    case ST_CHIMES: d->chimes = turn(d->chimes, CHIMES, by); return SET_HEARD;
    case ST_BELL: d->bell = turn(d->bell, BELLS, by); return SET_HEARD;
    case ST_TICK: d->tick = !d->tick; return SET_KEPT;
    case ST_BEEP: d->beep = turn(d->beep, BEEPS, by); return SET_KEPT;
    case ST_FLIPS: d->flips = !d->flips; return SET_HEARD;
    case ST_SONG: d->song = !d->song; return SET_HEARD;
    case ST_RISE: d->no_rise = !d->no_rise; return SET_KEPT;
    case ST_HUSH: d->hush = turn(d->hush, HUSHES, by); return SET_HEARD;
    case ST_NAP: d->nap = turn(d->nap, NAPS, by); return SET_KEPT;
    case ST_LOOK: d->look = turn(d->look, LOOKS, by); return SET_PAINT;
    case ST_DIM: d->dim = turn(d->dim, DIMS, by); return SET_KEPT;
    case ST_FROM: d->night_from = turn(d->night_from, 24, by); return SET_KEPT;
    case ST_TO: d->night_to = turn(d->night_to, 24, by); return SET_KEPT;
    case ST_SAVER: d->saver = !d->saver; return SET_LOOK;
    }
    return SET_NONE;
}

/* What A opens on it, if it does; or just sounds. */
static int opens(int row)
{
    switch (row) {
    case ST_TIME: return SET_CLOCK;
    case ST_PLACE: return SET_PLACE;
    case ST_CITY: case ST_CITY_2: case ST_CITY_3: case ST_CITY_4: return SET_CITY;
    case ST_SLEEP: return SET_SLEEP;
    case ST_CHIMES: case ST_BELL: case ST_HUSH: return SET_HEAR;
    }
    return SET_NONE;
}

int settings_step(SettingsUI *u, unsigned held, unsigned hit, SaveData *d)
{
    if (hit & (K_B | K_START)) return SET_BACK;
    if (hit & K_SELECT) return SET_SLEEP;
    int t = settings_tab(u->row);
    if (hit & (K_L | K_R)) {
        u->at[t] = (u8)u->row;
        t = turn(t, TABS, (hit & K_R) ? 1 : -1);
        u->row = u->at[t];
        return SET_MOVED;
    }
    if (hit & K_A) return opens(u->row) ? opens(u->row) : change(u, d, 1);
    unsigned dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
    if (dir != u->dir) { u->dir = dir; u->held = 0; }
    else if (dir) u->held++;
    if (!dir || !key_repeat(u->held)) return SET_NONE;
    if (dir == K_UP || dir == K_DOWN) {
        int r = u->row + (dir == K_DOWN ? 1 : -1);
        if (r < FIRST[t] || r >= FIRST[t + 1]) return SET_NONE;
        u->row = r;
        return SET_MOVED;
    }
    return dir == K_RIGHT ? change(u, d, 1) : dir == K_LEFT ? change(u, d, -1) : SET_NONE;
}

/* ---- drawing ---------------------------------------------------------------- */

#define TABS_H 20
#define ROW_H 16
#define ROW_Y 24
#define SHOWN 7
#define LIST_X1 140

Rect settings_list_rect(void) { Rect r = {0, TABS_H, LIST_X1 + 4, 138}; return r; }
Rect settings_note_rect(void) { Rect r = {LIST_X1 + 4, 124, SCR_W, 138}; return r; }

/* The pages' names, the one there is with a line under it, and the buttons
 * that change it at both ends. */
static void draw_tabs(u16 *fb, int on)
{
    static const Rect ALL = {0, 0, SCR_W, TABS_H};
    if (!form_part(fb, ALL, (u32)on)) return;
    const char *const *name = TAB_NAME[lang];
    /* The buttons at the sides, and the names as far apart as there is room. */
    int wide = 0, x;
    for (int t = 0; t < TABS; t++) wide += text_px(&F_TEXT, name[t]);
    int gap = (SCR_W - 2 * 21 - wide) / (TABS - 1);
    if (gap > 17) gap = 17;
    wide += gap * (TABS - 1);
    x = (SCR_W - wide) / 2;
    icon_put(fb, SCREEN, 10, 10, KEY_L, &F_KEYS, INK_2, 256);
    icon_put(fb, SCREEN, SCR_W - 10, 10, KEY_R, &F_KEYS, INK_2, 256);
    for (int t = 0; t < TABS; t++) {
        int w = text_px(&F_TEXT, name[t]);
        text_left(fb, SCREEN, x, 14, name[t], &F_TEXT, t == on ? INK : INK_3);
        if (t == on) box_round(fb, SCREEN, (Rect){x - 2, 17, x + w + 2, 19}, 1, PRIMARY, 256);
        x += w + gap;
    }
}

static const char *value(const SaveData *d, int row, u32 now, char *buf)
{
    int k = city_row(row);
    if (k >= 0) return d->city[k] < PLACE_COUNT ? place_name(&PLACES[d->city[k]]) : T("No", "None");
    switch (row) {
    case ST_TIME: *w_hour(buf, (int)(now % 86400 / 60)) = 0; return buf;
    case ST_PLACE: return place_name(&PLACES[d->place]);
    case ST_LANG: return LANG_NAME[d->lang % LANGUAGES];
    case ST_THEME: return THEME_NAME[lang][d->theme % THEME_COUNT];
    case ST_SHAPE: return SHAPE_NAME[lang][d->shape % SHAPES];
    case ST_HOURS: return d->hours24 ? "24" : "12";
    case ST_NUMERALS: return NUMERAL_NAME[lang][d->numerals % NUMERAL_STYLES];
    case ST_SECONDS: return MOTION_NAME[lang][d->motion % MOTIONS];
    case ST_DATE: return d->no_date ? FORM_OFF : FORM_ON;
    case ST_SKY: return d->no_sky ? FORM_OFF : FORM_ON;
    case ST_CHIMES: return CHIME_NAME[lang][d->chimes % CHIMES];
    case ST_BELL: return BELL_NAME[lang][d->bell % BELLS];
    case ST_TICK: return d->tick ? FORM_ON : FORM_OFF;
    case ST_BEEP: return BEEP_NAME[lang][d->beep % BEEPS];
    case ST_FLIPS: return d->flips ? FORM_ON : FORM_OFF;
    case ST_SONG: return d->song ? FORM_ON : FORM_OFF;
    case ST_RISE: return RISE_NAME[lang][d->no_rise & 1];
    case ST_HUSH: return HUSH_NAME[lang][d->hush % HUSHES];
    case ST_NAP: return NAP_NAME[lang][d->nap % NAPS];
    case ST_LOOK: return LOOK_NAME[lang][d->look % LOOKS];
    case ST_DIM: return DIM_NAME[lang][d->dim % DIMS];
    case ST_FROM: *w_hour(buf, d->night_from * 60) = 0; return buf;
    case ST_TO: *w_hour(buf, d->night_to * 60) = 0; return buf;
    case ST_SAVER: return d->saver ? FORM_ON : FORM_OFF;
    }
    return "";
}

/* It does not count, as things are. */
static int idle(const SaveData *d, int row)
{
    int k = city_row(row);
    if (k >= 0) return d->city[k] >= PLACE_COUNT;
    return row == ST_BELL ? !d->chimes : (row == ST_FROM || row == ST_TO) && !d->dim && !d->hush;
}

/* What there is to say of a row; and whether it is something wrong. */
static int note(const SaveData *d, int row, u32 now, int source, char *p)
{
    *p = 0;
    int k = city_row(row);
    if (k >= 0) {
        /* "06:14 mañana, +8 h" */
        if (d->city[k] >= PLACE_COUNT) return 0;
        long long utc = place_to_utc(&PLACES[d->place], now);
        int off = place_offset_utc(&PLACES[d->city[k]], utc), by = off - (int)((long long)now - utc) / 60;
        long long there = utc + off * 60 + 86400;
        int days = (int)(there / 86400) - 1 - (int)(now / 86400u);
        p = w_hour(p, (int)(there % 86400 / 60));
        if (days) p = w_str(w_str(p, " "), world_day(days, civil_weekday((int)(there / 86400) - 1)));
        p = w_str(p, ", ");
        *(by ? world_ahead(p, by) : w_str(p, T("como aquí", "as here"))) = 0;
        return 0;
    }
    switch (row) {
    case ST_TIME:
        if (source != SOURCE_RTC) {
            *w_str(p, source == SOURCE_SOFT ? T("Cartucho sin reloj", "No clock in cartridge") :
                                              T("Perdió la hora", "It lost the time")) = 0;
            return 1;
        }
        DateTime t;
        civil_from_secs(now, &t);
        fmt_date(p, &t);
        while (*p) p++;
        *p++ = ' ';
        *w_num(p, t.year) = 0;
        break;
    case ST_PLACE:
        place_fmt_lat(p, PLACES[d->place].lat);
        while (*p) p++;
        p = w_str(p, "  ");
        place_fmt_lon(p, PLACES[d->place].lon);
        break;
    case ST_LANG: *w_str(p, T("also in English", "también en español")) = 0; break;    /* to who does not read this one */
    case ST_CHIMES: *w_str(p, CHIME_SAYS[lang][d->chimes % CHIMES]) = 0; break;
    case ST_BELL: *w_str(p, BELL_SAYS[lang][d->bell % BELLS]) = 0; break;
    case ST_TICK: *w_str(p, T("con las agujas", "with the hands")) = 0; break;
    case ST_BEEP: *w_str(p, T("con los dígitos", "with the digits")) = 0; break;
    case ST_FLIPS: *w_str(p, T("de los dígitos", "of the digits")) = 0; break;
    case ST_SONG: *w_str(p, T("cantan al girarlos", "they sing as they turn")) = 0; break;
    case ST_RISE: *w_str(p, d->no_rise ? T("fuertes desde ya", "loud from the start") :
                                         T("suben en un minuto", "louder over a minute")) = 0; break;
    case ST_SAVER: *w_str(p, T("solo suenan las alarmas", "only the alarms sound")) = 0; break;
    case ST_SLEEP: *w_str(p, T("casi no gasta", "uses next to nothing")) = 0; break;
    case ST_NAP: *w_str(p, T("si nadie la toca", "if nobody touches it")) = 0; break;
    case ST_LOOK: *w_str(p, d->look == LOOK_AUTO ? T("claro de día", "light by day") : "") = 0; break;
    case ST_DIM: *w_str(p, T("por la noche", "at night")) = 0; break;
    case ST_HUSH: *w_str(p, T("del reloj, de noche", "the clock's, at night")) = 0; break;
    case ST_FROM: case ST_TO: {
        int hours = (d->night_to - d->night_from + 24) % 24;
        if (!hours) *w_str(p, T("sin noche", "no night")) = 0;
        else *w_str(w_num(p, hours), hours == 1 ? T(" hora de noche", " hour of night") : T(" horas de noche", " hours of night")) = 0;
        break;
    }
    }
    return 0;
}

void settings_draw(u16 *fb, const SettingsUI *u, const SaveData *d, u32 now, int source)
{
    const Rect mine[4] = {{0, 0, SCR_W, TABS_H}, settings_list_rect(), settings_note_rect(), form_legend_rect()};
    int t = settings_tab(u->row);
    form_page(fb, mine, 4, 3);
    draw_tabs(fb, t);
    for (int k = 0; k < SHOWN; k++) {
        int i = FIRST[t] + k;
        char buf[24];
        Rect row = {4, ROW_Y + k * ROW_H, LIST_X1, ROW_Y + k * ROW_H + ROW_H};
        if (i < FIRST[t + 1]) form_row(fb, row, ROW_NAME[lang][i], value(d, i, now, buf), i == u->row, idle(d, i));
        else form_part(fb, row, 0);
    }
    char say[40];
    int wrong = note(d, u->row, now, source, say);
    Rect n = settings_note_rect();
    if (form_part(fb, n, says((u32)wrong, say))) text_mid(fb, n, 191, 134, say, &F_TINY, wrong ? RED : INK_2);
    int o = opens(u->row);
    const char *does =
        u->row == ST_TIME ? T(GLR " 12 o 24 h   " GA " poner en hora   " GB " volver", GLR " 12 or 24 h   " GA " set it   " GB " back") :
        o == SET_PLACE ? T(GA " elegir   " GSELECT " dormir   " GB " volver", GA " choose   " GSELECT " sleep   " GB " back") :
        o == SET_CITY ? T(GLR " poner o quitar   " GA " elegir   " GB " volver", GLR " add or remove   " GA " choose   " GB " back") :
        o == SET_SLEEP ? T(GA " dormir   " GB " volver", GA " sleep   " GB " back") :
        o == SET_HEAR ? T(GLR " cambiar   " GA " oír   " GSELECT " dormir   " GB " volver",
                          GLR " change   " GA " hear   " GSELECT " sleep   " GB " back") :
        T(GLR " cambiar   " GSELECT " dormir   " GB " volver", GLR " change   " GSELECT " sleep   " GB " back");
    form_legend(fb, does, 0);
}
