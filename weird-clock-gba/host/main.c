/* host/main.c — every screen, drawn by the same code the ROM runs, to PPM:
 * the pictures are what the GBA draws, pixel for pixel.
 *
 *   ./weirdclock_host OUTDIR
 *
 * From before there was a bench. `make shots` photographs the ROM itself, and
 * that is what is looked at; this is kept as it was (make host).
 */
#include <stdio.h>
#include <string.h>
#include "../src/alarmui.h"
#include "../src/calendar.h"
#include "../src/daynight.h"
#include "../src/digital.h"
#include "../src/form.h"
#include "../src/hemisphere.h"
#include "../src/orrery.h"
#include "../src/placeui.h"
#include "../src/remindui.h"
#include "../src/sand.h"
#include "../src/screens.h"
#include "../src/setclock.h"
#include "../src/settings.h"
#include "../src/napui.h"
#include "../src/around.h"
#include "../src/sundial.h"
#include "../src/worldmap.h"

static u16 fb[SCR_W * SCR_H], still[SCR_W * SCR_H], scratch[SCR_W * SCR_H];
static const Rect ALL = {0, 0, SCR_W, SCR_H};
static const char *dir;

/* 5 bits to 8 the way the console's own picture spreads them. */
static unsigned char wide(int v) { return (unsigned char)(v << 3 | v >> 2); }

static void save(const char *name)
{
    form_forget();
    char path[512];
    snprintf(path, sizeof path, "%s/%s.ppm", dir, name);
    FILE *f = fopen(path, "wb");
    if (!f) { perror(path); return; }
    fprintf(f, "P6\n%d %d\n255\n", SCR_W, SCR_H);
    for (int i = 0; i < SCR_W * SCR_H; i++) {
        unsigned char rgb[3] = {wide(fb[i] & 31), wide(fb[i] >> 5 & 31), wide(fb[i] >> 10 & 31)};
        fwrite(rgb, 1, 3, f);
    }
    fclose(f);
    printf("%s\n", path);
}

static u32 at(int y, int mo, int d, int h, int mi, int s)
{
    DateTime t = {y, mo, d, h, mi, s, 0};
    return civil_to_secs(&t);
}

/* The time everything is at. */
#define NOW at(2026, 12, 26, 22, 14, 37)

static Screen scr;

static void dial(int mode, u32 secs)
{
    DateTime t;
    civil_from_secs(secs, &t);
    if (scr.dial.label) screen_set_label(&scr, &t);
    screen_prerender(fb, &scr);
    dial_angles(&scr.dial, (int)(secs % 86400u), 0, 0, scr.dial.ang);
    dial_draw_hands(fb, ALL, &scr.dial, scr.dial.ang);
    (void)mode;
}

/* ---- the clock's faces ----------------------------------------------------- */

static void clocks(void)
{
    static const struct { const char *name; int sides, hours, numerals, theme; } LOOK[] = {
        {"reloj", 0, 12, NUM_ARABIC, 0}, {"reloj_24", 0, 24, NUM_ARABIC, 0},
        {"reloj_dodecagono", 12, 12, NUM_ROMAN, 1}, {"reloj_octogono", 8, 12, NUM_NONE, 2},
    };
    for (unsigned i = 0; i < sizeof LOOK / sizeof *LOOK; i++) {
        screen_look(LOOK[i].sides, LOOK[i].hours, LOOK[i].numerals, 1, 1);
        screen_init(&scr, MODE_CLOCK, &THEMES[LOOK[i].theme % THEME_COUNT]);
        static DayNight sky;
        daynight_of(&sky, PLACE_HOME, NOW);
        scr.dial.sky = daynight_sky(&sky, NOW);
        /* Half past seven, ten in the evening, and a reminder at one. */
        int turn = LOOK[i].hours * 60;
        scr.nmarks = 3;
        scr.rem_from = 2;
        scr.late = 2;
        scr.marks[0] = (u16)((7 * 60 + 30) % turn * 65536 / turn);
        scr.marks[1] = (u16)(22 * 60 % turn * 65536 / turn);
        scr.marks[2] = (u16)(13 * 60 % turn * 65536 / turn);
        dial(MODE_CLOCK, NOW);
        save(LOOK[i].name);
    }
    screen_look(0, 12, NUM_ARABIC, 1, 1);
}

static void digits(void)
{
    static const char *const NAME[DSTYLES] = {
        "digital_segmentos", "digital_liso", "digital_paletas", "digital_rodillos"};
    static Digital d;
    Rect dirty[DCELLS];
    for (int k = 0; k < DSTYLES; k++) {
        digital_open(&d, k, 0, 0, "221436", 0, fb);
        digital_draw_note(fb, &d, "sáb 26 dic", 7 * 60 + 30, 22 * 60 + 14);
        /* And the last figure on its way to the next. */
        for (int ms = 0; ms <= 208; ms += 16) digital_step(&d, "221437", ms, fb, dirty);
        save(NAME[k]);
    }
}

static void skies(void)
{
    static const struct { const char *name; int h, mi, civil; } SUN[] = {
        {"sol_dia", 14, 30, 0}, {"sol_oficial", 11, 5, 1}, {"sol_noche", 22, 14, 0}, {"sol_ocaso", 18, 20, 0}};
    static const char *const EARTH[HEMI_VIEWS] = {"hemisferio_norte", "hemisferio_sur", "hemisferio_globo", "hemisferio_aqui"};
    const Place *p = &PLACES[PLACE_HOME];
    Rect dirty[16];
    for (int i = 0; i < 4; i++) {
        u32 t = at(2026, 12, 26, SUN[i].h, SUN[i].mi, 0);
        SunSky k;
        SunNote note, was = {0};
        sundial_sky(p, t, sun_at(place_to_utc(p, t)), SUN[i].civil, &k, &note);
        fill_rect(fb, ALL, PAGE_BG);
        sundial_draw_day(still, &k);
        sundial_draw_night(scratch, &k);
        around_restore(fb, still, sundial_plate_rect().x0, sundial_plate_rect().x1);
        SunRun run = {0};
        Mask new;
        mask_clear(&new);
        sundial_draw_plate(fb, &run, still, scratch, &k, 0, &new);
        sundial_write(fb, &was, &note, dirty);
        save(SUN[i].name);
    }
    for (int v = 0; v < HEMI_VIEWS; v++) {
        Earth e;
        EarthNote note, was = {0};
        hemi_sky(p, NOW, sun_at(place_to_utc(p, NOW)), &e, &note);
        Look k = hemi_look(&e, v, 1);
        u32 lon;
        int lat;
        hemi_over(&e, k, &lon, &lat);
        Ball b = hemi_ball(&e, lon, lat, hemi_radius(k));
        hemi_draw_round(still, k, 0);
        ball_draw(still, &b, 0, SCR_H);
        memcpy(fb, still, sizeof fb);
        hemi_dress(fb, still, &e, &b, k, 0, 0);
        hemi_write(fb, &was, &note, dirty);
        save(EARTH[v]);
    }
    OrrerySky s;
    OrreryDate d = {.year = 2026, .month = 12, .day = 26, .wday = 6}, was = {0};
    orrery_sky(place_to_utc(p, NOW), &s);
    d.aligned = s.aligned;
    orrery_draw_still(still);
    memcpy(fb, still, sizeof fb);
    Rect where[ORRERY_PARTS];
    orrery_draw(fb, &s, where);
    orrery_write(fb, &was, &d, dirty);
    save("orrery");
}

/* ---- the watches ------------------------------------------------------------- */

static void watch(const char *name, int mode, ms_t v, const Stopwatch *w, const char *under)
{
    char was[READING_LEN] = {0}, now[READING_LEN];
    screen_init(&scr, mode, &THEMES[0]);
    screen_prerender(fb, &scr);
    if (w) screen_draw_ghosts(fb, &scr, w, 100000);
    dial_draw_pusher(fb, &scr.dial, 1);
    chrono_angles(&scr.dial, v, scr.dial.ang);
    dial_draw_hands(fb, ALL, &scr.dial, scr.dial.ang);
    fmt_duration(now, v);
    screen_draw_reading(fb, was, now, 0);
    if (w) screen_draw_laps(fb, &scr, w);
    else screen_draw_under(fb, under);
    save(name);
}

static void watches(void)
{
    static Stopwatch w;
    static Sand sand;
    stopwatch_init(&w);
    screen_init(&scr, MODE_STOPWATCH, &THEMES[0]);
    stopwatch_start_stop(&w, 0);
    for (int i = 1; i <= 5; i++) {
        u16 a[HANDS];
        ms_t t = i * 17320 + i * i * 410;
        chrono_angles(&scr.dial, t, a);
        stopwatch_lap_or_reset(&w, t, i == 3 ? t + 60000 : t, a);
    }
    watch("cronometro", MODE_STOPWATCH, 98765, &w, 0);
    watch("cuenta_atras", MODE_COUNTDOWN, 754320, 0, "02':25\":68");
    screen_init(&scr, MODE_HOURGLASS, &THEMES[0]);
    screen_prerender(fb, &scr);
    sand_fill(&sand, 300000, 300000);
    for (ms_t left = 300000; left > 190000; left -= 100) sand_fall(&sand, left, 6);
    static Mask rows;
    mask_clear(&rows);
    memcpy(still, fb, sizeof fb);
    sand_draw(fb, still, &sand, &rows);
    char was[READING_LEN] = {0}, now[READING_LEN];
    fmt_glass(now, 190000);
    screen_draw_reading(fb, was, now, 1);
    screen_draw_lengths(fb, 300000, 1);
    save("reloj_de_arena");
}

/* ---- the lists and the forms --------------------------------------------------- */

static void form(int mode, int minute)
{
    screen_init(&scr, mode, &THEMES[0]);
    dial(mode, at(2026, 12, 26, 0, 0, 0) + (u32)minute * 60);
}

static char texts[NOTE_TEXTS + 1][NOTE_BYTES];
static void text_fetch(int text, char out[NOTE_BYTES]) { strcpy(out, texts[text]); }
static void text_store(int text, const char *s) { strcpy(texts[text], s); }

static void agenda(void)
{
    note_fetch = text_fetch;
    note_store = text_store;
    static Alarms as, none;
    static AlarmList l;
    static AlarmEdit e;
    static Keyboard kb;
    Alarm *a = &as.a[0];
    alarm_new(a, 1, 7 * 60 + 30);
    a->days = WEEKDAYS;
    strcpy(a->label, "Trabajo");
    alarm_new(++a, 2, 9 * 60 + 15);
    a->days = WEEKENDS;
    a->enabled = 0;
    alarm_new(++a, 3, 8 * 60);
    a->days = ALL_DAYS;
    a->ntimes = 2;
    a->times[1] = 22 * 60 + 5;
    strcpy(a->label, "Medicinas");
    list_open(&l);
    alarmui_draw_list(fb, &as, &l, NOW);
    save("alarmas");
    alarmui_draw_list(fb, &none, &l, NOW);
    save("alarmas_ninguna");
    edit_open(&e, &as, 2, 0, 0);
    e.f.at = F_DAYS;
    form(MODE_ALARM_EDIT, edit_minute(&e));
    alarmui_draw_edit(fb, &e);
    save("alarma_editor");
    kb_open(&kb, "Medicinas", LABEL_LEN);
    kb_draw(fb, &kb, "Nombre de la alarma");
    save("teclado");
    RingLook ring = {"Trabajo", 7 * 60 + 30, 1, 5, 0, 0, 1};
    alarmui_draw_ring(fb, &ring);
    save("sonando");

    Month m = {.year = 2026, .month = 12, .today = 26, .past = 25, .morning = 1u << 14 | 1u << 28, .evening = 1u << 20 | 1u << 14, .whole = 1u << 25};
    cal_draw(fb, &m);
    save("calendario");
    static Reminders rs;
    static DayList dl;
    static RemEdit re;
    Reminder *r = &rs.r[0];
    rem_new(r, 1, 2026, 12, 26, 17 * 60);
    r->lead = 30;
    r->timed = r->rings = r->text = 1;
    text_store(1, "Dentista");
    rem_new(++r, 2, 2026, 12, 26, 9 * 60);
    r->repeat = REPEAT_YEARLY;
    r->text = 2;
    text_store(2, "Llamar a Ana, que es su cumpleaños");
    const int today = civil_days(2026, 12, 26);
    day_open(&dl, 2026, 12, 26, today);
    day_draw(fb, &dl, &rs);
    save("dia");
    day_open(&dl, 2026, 12, 14, today);
    day_draw(fb, &dl, &rs);
    save("dia_vacio");
    rem_edit_open(&re, &rs, 0, 0, 0, 0, 0, today, 540);
    form_forget();
    rem_edit_draw(fb, &re);
    save("nota_editor");
    NoteLook look = {r, texts[2], today, 22 * 60 + 14, 0, 2};
    note_draw(fb, &look);
    save("nota");
    RingLook rung = {texts[1], 17 * 60, 0, 0, 0, 0, 1, &rs.r[0], 30};
    alarmui_draw_ring(fb, &rung);
    save("nota_sonando");

    SetClock sc;
    setclock_open(&sc, NOW);
    form(MODE_SET, 22 * 60 + 14);
    setclock_draw(fb, &sc, SOURCE_RTC_LOST);
    save("ajuste");
    static SaveData d;
    SettingsUI u;
    save_defaults(&d);
    settings_open(&u);
    static const struct { int row; const char *file; } PAGES[] = {
        {ST_TIME, "ajustes_reloj"}, {ST_THEME, "ajustes"}, {ST_NAP, "ajustes_noche"}};
    d.nap = 2;
    d.dim = 1;
    for (unsigned i = 0; i < sizeof PAGES / sizeof *PAGES; i++) {
        u.row = PAGES[i].row;
        screen_init(&scr, MODE_SETTINGS, &THEMES[0]);
        dial(MODE_SETTINGS, NOW);
        form_forget();
        settings_draw(fb, &u, &d, NOW, SOURCE_RTC);
        save(PAGES[i].file);
    }
    /* To sleep: with a cartridge that wakes it, with one that does not, with
     * nothing to wake for, and without a clock. */
    static const struct { int wakes, clock, rings; const char *file; } NAPS_[] = {
        {1, 1, 1, "dormir"}, {0, 1, 1, "dormir_elegir"}, {0, 1, 0, "dormir_nada"}, {0, 0, 1, "dormir_sin_reloj"}};
    for (unsigned i = 0; i < sizeof NAPS_ / sizeof *NAPS_; i++) {
        Nap n = {NAPS_[i].wakes, NAPS_[i].clock, NAPS_[i].rings ? NOW + 9 * 3600 + 16 * 60 : NEVER, "Medicinas", 0};
        nap_open(&n);
        nap_draw(fb, &n, NOW);
        save(NAPS_[i].file);
    }
}

static void place_shot(const char *name, int asking, const char *file)
{
    static SaveData d;
    PlaceUI u;
    int i = place_named(name), x, y;
    save_defaults(&d);
    d.place = (u16)i;
    placeui_open(&u, &d, -1);
    u.asking = asking;
    long long utc = place_to_utc(&PLACES[PLACE_HOME], NOW);
    int top = map_top(&PLACES[i], PU_MAP_H);
    map_draw(fb, 0, PU_MAP_H, top, utc);
    map_spot(&PLACES[PLACE_HOME], 0, top, &x, &y);
    map_dot(fb, (Rect){0, 0, SCR_W, PU_MAP_H}, x, y, HEX(0xFFFFFF));
    map_spot(&PLACES[i], 0, top, &x, &y);
    map_mark(fb, (Rect){0, 0, SCR_W, PU_MAP_H}, x, y, 700);
    form_forget();
    placeui_draw(fb, &u, PLACE_HOME, NOW);
    save(file);
}

static void places(void)
{
    place_shot("Tokio", 0, "lugares");
    place_shot("Santiago de Compostela", 0, "lugares_largo");
    place_shot("McMurdo", 0, "lugares_sur");
    place_shot("Nueva York", 1, "lugares_pregunta");
    place_shot("Tokio", 1, "lugares_pregunta_dia");
}

int main(int argc, char **argv)
{
    dir = argc > 1 ? argv[1] : ".";
    clocks();
    digits();
    skies();
    watches();
    agenda();
    places();
    return 0;
}
