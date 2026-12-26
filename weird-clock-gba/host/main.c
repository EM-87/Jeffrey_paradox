/* host/main.c — renders the screens to PPM through the same code the ROM
 * runs, so the pictures are what the GBA draws, pixel for pixel.
 *
 *   ./weirdclock_host OUTDIR
 */
#include <stdio.h>
#include "../src/screens.h"
#include "../src/setclock.h"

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

int main(int argc, char **argv)
{
    const char *out = argc > 1 ? argv[1] : ".";
    DateTime t = {2026, 12, 26, 10, 9, 30, 0};
    u32 now = civil_to_secs(&t);
    return render(out, "reloj_rtc", MODE_CLOCK, SOURCE_RTC, now) ||
           render(out, "reloj_sin_rtc", MODE_CLOCK, SOURCE_SOFT, now) ||
           render(out, "reloj_rtc_sin_poner", MODE_CLOCK, SOURCE_RTC_LOST, 0) ||
           render(out, "poner_en_hora", MODE_SET, SOURCE_RTC, now - now % 60);
}
