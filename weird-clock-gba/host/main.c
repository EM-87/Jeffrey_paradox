/* host/main.c — renders the screens to PPM through the same code the ROM
 * runs, so the pictures are what the GBA draws, pixel for pixel.
 *
 *   ./weirdclock_host OUTDIR
 */
#include <stdio.h>
#include "../src/screens.h"
#include "../src/setclock.h"
#include "../src/alarmui.h"
#include "../src/calendar.h"
#include "../src/remindui.h"
#include "../src/digital.h"
#include "../src/sundial.h"
#include "../src/hemisphere.h"
#include "../src/orrery.h"
#include "../src/settings.h"
#include "../src/civil.h"
#include "../src/reminder.h"
#include "../src/keys.h"

static u16 fb[SCR_W * SCR_H];

static int write_ppm(const char *path)
{
    FILE *f = fopen(path, "wb");
    if (!f) { perror(path); return 1; }
    fprintf(f, "P6\n%d %d\n255\n", SCR_W, SCR_H);
    for (int i = 0; i < SCR_W * SCR_H; i++) {
        u16 c = fb[i];
        /* 5 bits to 8 the way the GBA's DAC spreads them. */
        unsigned char rgb[3] = {
            (unsigned char)((c & 31) << 3 | (c & 31) >> 2),
            (unsigned char)(((c >> 5) & 31) << 3 | ((c >> 5) & 31) >> 2),
            (unsigned char)(((c >> 10) & 31) << 3 | ((c >> 10) & 31) >> 2) };
        fwrite(rgb, 1, 3, f);
    }
    return fclose(f);
}

static int render(const char *out, const char *name, int mode, int source, u32 secs)
{
    Screen s;
    DateTime t;
    screen_init(&s, mode, source, &THEMES[0]);
    civil_from_secs(secs, &t);
    screen_set_label(&s, &t);
    screen_prerender(fb, &s);
    Rect all = {0, 0, SCR_W, SCR_H};
    dial_angles(&s.dial, (int)(secs % 86400u), 0, 0, s.dial.ang);
    dial_draw_hands(fb, all, &s.dial, s.dial.ang);
    screen_draw_panel(fb, &s, &t, PANEL_ALL);
    char path[512];
    snprintf(path, sizeof path, "%s/%s.ppm", out, name);
    if (write_ppm(path)) return 1;
    printf("%s\n", path);
    return 0;
}

static int save(const char *out, const char *name)
{
    char path[512];
    snprintf(path, sizeof path, "%s/%s.ppm", out, name);
    if (write_ppm(path)) return 1;
    printf("%s\n", path);
    return 0;
}

/* The chronographs, as the ROM composes them: the plain dial, then the
 * ghosts and the stamp, then the hands; the panel over it. */
static int render_stopwatch(const char *out)
{
    static Stopwatch w;
    Screen s;
    screen_init(&s, MODE_STOPWATCH, SOURCE_RTC, &THEMES[0]);
    screen_prerender(fb, &s);
    stopwatch_init(&w);
    stopwatch_start_stop(&w, 0);
    /* Three honest laps, and one wound a minute ahead. */
    ms_t at[4] = {21340, 47120, 75900, 98000}, shown[4] = {21340, 47120, 75900, 158000};
    for (int i = 0; i < 4; i++) {
        u16 a[HANDS];
        chrono_angles(&s.dial, shown[i], a);
        stopwatch_lap_or_reset(&w, at[i], shown[i], a);
    }
    ms_t now = 123456;
    screen_draw_ghosts(fb, &s, &w, now);
    Rect all = {0, 0, SCR_W, SCR_H};
    chrono_angles(&s.dial, stopwatch_elapsed(&w, now), s.dial.ang);
    dial_draw_hands(fb, all, &s.dial, s.dial.ang);
    screen_draw_readout(fb, &s, stopwatch_elapsed(&w, now), PANEL_TIME);
    screen_draw_laps(fb, &s, &w);
    screen_draw_help(fb, &s, 1);
    return save(out, "cronometro");
}

static int render_countdown(const char *out, int hourglass)
{
    Countdown c;
    Screen s;
    screen_init(&s, hourglass ? MODE_HOURGLASS : MODE_COUNTDOWN, SOURCE_RTC, &THEMES[0]);
    screen_prerender(fb, &s);
    countdown_init(&c, 5 * 60000);
    countdown_start_stop(&c, 0);
    ms_t now = 83400, left = countdown_remaining(&c, now);
    Rect all = {0, 0, SCR_W, SCR_H};
    if (hourglass) screen_draw_sand(fb, &s, c.total, left, 1);
    else {
        chrono_angles(&s.dial, left, s.dial.ang);
        dial_draw_hands(fb, all, &s.dial, s.dial.ang);
    }
    screen_draw_readout(fb, &s, left, PANEL_TIME);
    char buf[16];
    fmt_duration(buf, c.total - left);
    screen_draw_under(fb, &s, buf);
    screen_draw_help(fb, &s, 1);
    return save(out, hourglass ? "reloj_de_arena" : "cuenta_atras");
}

/* The alarms: the card, the editor on the days, and one ringing. */
static int render_alarms(const char *out, u32 now)
{
    static Alarms as;
    alarm_new(&as.a[0], 1, 7 * 60 + 30);
    as.a[0].days = WEEKDAYS;
    alarm_new(&as.a[1], 2, 8 * 60);
    { const char *n = "PASTILLAS"; int i = 0; while ((as.a[1].label[i] = n[i]) != 0) i++; }
    as.a[1].times[1] = 14 * 60; as.a[1].times[2] = 22 * 60; as.a[1].ntimes = 3;
    alarm_new(&as.a[2], 3, 9 * 60 + 15);
    as.a[2].days = 0;
    as.a[2].enabled = 0;
    alarm_new(&as.a[3], 4, 6 * 60 + 45);
    alarm_skip_next(&as.a[3], now);
    AlarmList l;
    list_open(&l);
    l.sel = 1;
    Rect all = {0, 0, SCR_W, SCR_H};
    for (int k = 0; k < 3; k++) {
        Screen s;
        int mode = k == 0 ? MODE_ALARMS : k == 1 ? MODE_ALARM_EDIT : MODE_RING;
        screen_init(&s, mode, SOURCE_RTC, &THEMES[0]);
        int m;
        AlarmEdit e;
        if (k == 0) { m = 7 * 60 + 30; alarm_label(s.label, &as.a[list_selected(&l, &as)], now); }
        else if (k == 1) {
            edit_open(&e, &as, 1, 0, 0);
            e.field = F_DAYS;
            e.day = 2;
            m = edit_minute(&e);
        } else {
            DateTime t;
            civil_from_secs(now, &t);
            screen_set_label(&s, &t);
            m = (int)(now % 86400 / 60);
        }
        screen_prerender(fb, &s);
        dial_angles(&s.dial, m * 60, 0, 0, s.dial.ang);
        s.dial.ang[HAND_FAST] = 0;
        dial_draw_hands(fb, all, &s.dial, s.dial.ang);
        if (k == 0) alarmui_draw_list(fb, &as, &l, now);
        else if (k == 1) alarmui_draw_edit(fb, &e);
        else alarmui_draw_ring(fb, "ALARMA", as.a[1].label, 8 * 60, 1, 5, 1);
        if (save(out, k == 0 ? "alarmas" : k == 1 ? "alarma_editor" : "alarma_suena")) return 1;
    }
    return 0;
}

static u16 dnow[SCR_W * SCR_H], dwas[SCR_W * SCR_H];

/* The digital face in each of its mechanisms, at 23:59:58 going to 00:00,
 * and a frame part of the way through the change. */
static int render_digital(const char *out)
{
    static const char *const NAME[DSTYLES] = {"digital_segmentos", "digital_imprenta",
        "digital_paletas", "digital_rodillos", "digital_lumitime"};
    digital_init();
    for (int st = 0; st < DSTYLES; st++) {
        Digital d;
        digital_open(&d, st, "235958", "SÁB 26 DIC", "ALARMA JUE 07:30", dnow, fb);
        Rect dirty[DCELLS + 1];
        digital_step(&d, "235958", 0, 123456, dnow, dwas, fb, dirty);
        if (save(out, NAME[st])) return 1;
        if (st >= DS_CARD) {
            /* to midnight, and a third of the way */
            int of = st == DS_CARD ? 640 : st == DS_ROLLER ? 520 : 540;
            digital_step(&d, "000000", 1000, 124456, dnow, dwas, fb, dirty);
            digital_step(&d, "000000", 1000 + of * (st == DS_CARD ? 45 : st == DS_ROLLER ? 18 : 35) / 100, 124700, dnow, dwas, fb, dirty);
            char nm[40], *p = nm; const char *q = NAME[st];
            while (*q) *p++ = *q++;
            q = "_cambio"; while ((*p++ = *q++) != 0) {}
            if (save(out, nm)) return 1;
        }
    }
    return 0;
}

/* The sundial in Madrid on the morning of the 26th, its clock's shadow
 * too; at the equator, and in the polar night. */
static int render_sundial(const char *out)
{
    static const struct { int place, h, m, civil; const char *name; } SHOT[] = {
        {0, 11, 20, 1, "sol_madrid"}, {0, 16, 40, 0, "sol_tarde"},
        {19, 10, 0, 0, "sol_quito"}, {0, 23, 30, 0, "sol_noche"}, {56, 14, 0, 0, "sol_sidney"},
        {0, 18, 30, 0, "sol_crepusculo"}, {56, 23, 0, 0, "sol_noche_sur"},
        {33, 2, 0, 0, "sol_noche_polar"},
    };
    for (unsigned i = 0; i < sizeof SHOT / sizeof SHOT[0]; i++) {
        const Place *p = &PLACES[SHOT[i].place];
        DateTime t = {2026, 12, 26, SHOT[i].h, SHOT[i].m, 25, 6};
        u32 local = civil_to_secs(&t);
        SunDay sun = sun_at(place_to_utc(p, local));
        SunSky k;
        SunPanel pn;
        sundial_sky(p, local, sun, SHOT[i].civil, &k, &pn);
        fill_rect(fb, (Rect){0, 0, SCR_W, SCR_H}, PAGE_BG);
        static u16 still[SCR_W * SCR_H], scratch[SCR_W * SCR_H];
        sundial_draw_still(still, &k);
        sundial_draw_plate(fb, still, scratch, &k);
        sundial_draw_panel(fb, &pn, SP_ALL);
        if (save(out, SHOT[i].name)) return 1;
    }
    return 0;
}

/* The hemisphere: Madrid at night from over the north pole, in June;
 * Sydney from under the south; the globe at Madrid's morning. */
static int render_hemisphere(const char *out)
{
    static const struct { int place, month, h, m, view; const char *name; } SHOT[] = {
        {0, 12, 22, 14, HEMI_NORTH, "hemi_norte"}, {0, 6, 22, 14, HEMI_NORTH, "hemi_norte_junio"},
        {56, 12, 21, 0, HEMI_SOUTH, "hemi_sur"}, {0, 12, 10, 5, HEMI_GLOBE, "hemi_globo"},
        {0, 3, 19, 0, HEMI_GLOBE, "hemi_globo_marzo"},
    };
    for (unsigned i = 0; i < sizeof SHOT / sizeof SHOT[0]; i++) {
        const Place *p = &PLACES[SHOT[i].place];
        DateTime t = {2026, SHOT[i].month, 26, SHOT[i].h, SHOT[i].m, 25, 0};
        u32 local = civil_to_secs(&t);
        SunDay sun = sun_at(place_to_utc(p, local));
        Earth e;
        EarthPanel pn;
        hemi_sky(p, local, sun, SHOT[i].view, &e, &pn);
        fill_rect(fb, (Rect){0, 0, SCR_W, SCR_H}, PAGE_BG);
        static u16 still[SCR_W * SCR_H];
        hemi_draw_still(still, SHOT[i].view);
        hemi_draw(fb, still, &e);
        hemi_draw_panel(fb, &pn, SP_ALL);
        if (save(out, SHOT[i].name)) return 1;
    }
    return 0;
}

/* The settings, wearing four of their looks. */
static int render_settings(const char *out)
{
    static const struct { int row, theme, shape, h24, num; const char *name; } SHOT[] = {
        {ST_TIME, 0, 0, 0, 0, "ajustes"}, {ST_THEME, 1, 3, 0, 1, "ajustes_marfil_octogono"},
        {ST_HOURS, 3, 0, 1, 0, "ajustes_terminal_24h"}, {ST_SHAPE, 4, 2, 0, 2, "ajustes_atardecer_hexagono"},
        {ST_NUMERALS, 1, 3, 1, 1, "ajustes_romanos_24h"},
        {ST_SHAPE, 5, 4, 0, 0, "ajustes_dia_dodecagono"}, {ST_HOURS, 5, 0, 1, 0, "ajustes_dia_24h"},
    };
    Rect all = {0, 0, SCR_W, SCR_H};
    for (unsigned i = 0; i < sizeof SHOT / sizeof SHOT[0]; i++) {
        SaveData d;
        save_defaults(&d);
        d.theme = (u8)SHOT[i].theme; d.shape = (u8)SHOT[i].shape;
        d.hours24 = (u8)SHOT[i].h24; d.numerals = (u8)SHOT[i].num;
        screen_look(settings_sides(&d), settings_hours(&d), settings_numerals(&d));
        Screen s;
        screen_init(&s, MODE_SETTINGS, SOURCE_RTC, &THEMES[d.theme]);
        DateTime t = {2026, 12, 26, 22, 14, 25, 6};
        screen_set_label(&s, &t);
        screen_prerender(fb, &s);
        dial_angles(&s.dial, (22 * 60 + 14) * 60 + 25, 0, 0, s.dial.ang);
        s.dial.ang[HAND_FAST] = 0;
        dial_draw_hands(fb, all, &s.dial, s.dial.ang);
        SettingsUI u;
        settings_open(&u);
        u.row = SHOT[i].row;
        settings_draw(fb, &u, &d);
        if (save(out, SHOT[i].name)) return 1;
    }
    screen_look(0, 12, NUM_ARABIC);
    return 0;
}

/* The orrery: today; Mars at opposition; and centuries either way. */
static int render_orrery(const char *out)
{
    static const struct { int y, mo, d; const char *name; } SHOT[] = {
        {2026, 12, 26, "orrery_hoy"}, {2025, 1, 16, "orrery_marte"},
        {2040, 9, 8, "orrery_linea"}, {1610, 1, 7, "orrery_galileo"},
    };
    static u16 still[SCR_W * SCR_H];
    orrery_draw_still(still);
    int today = civil_days(2026, 12, 26);
    for (unsigned i = 0; i < sizeof SHOT / sizeof SHOT[0]; i++) {
        int day = civil_days(SHOT[i].y, SHOT[i].mo, SHOT[i].d);
        OrrerySky sky;
        orrery_sky((long long)day * 86400 + 12 * 3600, &sky);
        fill_rect(fb, (Rect){0, 0, SCR_W, SCR_H}, PAGE_BG);
        copy_rect(fb, still, orrery_rect());
        orrery_draw(fb, &sky);
        OrreryPanel pn = {0};
        civil_from_days(day, &pn.year, &pn.month, &pn.day);
        pn.wday = civil_weekday(day);
        pn.offset = day - today;
        for (int b = 0; b < 8; b++) pn.aligned += (sky.aligned >> b) & 1;
        orrery_draw_panel(fb, &pn, SP_ALL);
        if (save(out, SHOT[i].name)) return 1;
    }
    return 0;
}

static void label(char *dst, const char *src) { while ((*dst++ = *src++) != 0) {} }

static int render_calendar(const char *out)
{
    static Reminders l;
    rem_new(&l.r[0], 1, 2026, 12, 26, 9 * 60 + 30);
    label(l.r[0].label, "PAN DE AYER");
    l.r[0].rings = 0;
    rem_new(&l.r[1], 2, 2026, 12, 26, 18 * 60);
    label(l.r[1].label, "CENA ABUELA");
    l.r[1].lead = 60;
    rem_new(&l.r[2], 3, 2026, 12, 3, 17 * 60);
    label(l.r[2].label, "PISCINA");
    l.r[2].repeat = REPEAT_WEEKLY;
    rem_new(&l.r[3], 4, 2026, 12, 24, 21 * 60);
    rem_new(&l.r[4], 5, 2026, 12, 26, 11 * 60 + 45);
    label(l.r[4].label, "DENTISTA");
    l.r[4].repeat = REPEAT_YEARLY;
    u32 mor, eve;
    rems_month(&l, 2026, 12, &mor, &eve);
    cal_draw(fb, 2026, 12, 26, mor, eve, 0);
    cal_draw_cursor(fb, 2026, 12, 29);
    if (save(out, "calendario")) return 1;

    Rect all = {0, 0, SCR_W, SCR_H};
    DayList dl;
    day_open(&dl, 2026, 12, 26);
    dl.sel = 1;
    RemEdit e;
    for (int k = 0; k < 4; k++) {
        Screen s;
        int mode = k == 0 ? MODE_DAY : k == 3 ? MODE_RING : MODE_REM_EDIT;
        screen_init(&s, mode, SOURCE_RTC, &THEMES[0]);
        int m;
        if (k == 0) {
            fmt_day(s.label, 2026, 12, 26, 0);
            int idx[MAX_MARKS], n = rems_on_day(&l, 2026, 12, 26, idx, MAX_MARKS);
            for (int i = 0; i < n; i++) s.marks[i] = (u16)((l.r[idx[i]].minute % 720u) * 65536u / 720u);
            s.nmarks = n;
            s.rem_from = 0;
            m = l.r[day_selected(&dl, &l)].minute;
        } else if (k < 3) {
            rem_edit_open(&e, &l, 4, 0, 0, 0, 0, 0);
            e.field = R_LEAD;
            e.w.lead = 1440;
            if (k == 2) {
                e.field = R_LABEL;
                kb_open(&e.kb, "DENTI", LABEL_LEN);
                e.kb.row = 2; e.kb.col = 5;
                e.typing = 1;
            }
            fmt_day(s.label, e.w.year, e.w.month, e.w.day, 0);
            m = e.w.minute;
        } else {
            DateTime t;
            civil_from_secs((u32)civil_days(2026, 12, 26) * 86400u + 17 * 3600, &t);
            screen_set_label(&s, &t);
            m = 17 * 60;
        }
        screen_prerender(fb, &s);
        dial_angles(&s.dial, m * 60, 0, 0, s.dial.ang);
        s.dial.ang[HAND_FAST] = 0;
        dial_draw_hands(fb, all, &s.dial, s.dial.ang);
        if (k == 0) day_draw(fb, &dl, &l);
        else if (k < 3) rem_edit_draw(fb, &e);
        else alarmui_draw_ring(fb, "RECORDATORIO", l.r[1].label, 18 * 60, 0, 0, 0);
        static const char *const NAME[] = {"dia", "recordatorio", "teclado", "recordatorio_suena"};
        if (save(out, NAME[k])) return 1;
    }
    return 0;
}

int main(int argc, char **argv)
{
    const char *out = argc > 1 ? argv[1] : ".";
    DateTime t = {2026, 12, 26, 10, 9, 30, 0};
    u32 now = civil_to_secs(&t);
    return render(out, "reloj_rtc", MODE_CLOCK, SOURCE_RTC, now) ||
           render(out, "reloj_sin_rtc", MODE_CLOCK, SOURCE_SOFT, now) ||
           render(out, "reloj_rtc_sin_poner", MODE_CLOCK, SOURCE_RTC_LOST, 0) ||
           render(out, "poner_en_hora", MODE_SET, SOURCE_RTC, now - now % 60) ||
           render_stopwatch(out) || render_countdown(out, 0) || render_countdown(out, 1) ||
           render_alarms(out, now) || render_calendar(out) || render_digital(out) ||
           render_sundial(out) || render_hemisphere(out) || render_orrery(out) || render_settings(out);
}
