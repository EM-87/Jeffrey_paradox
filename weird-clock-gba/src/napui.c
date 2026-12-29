/* napui.c — see napui.h. */
#include "napui.h"
#include "alarm.h"
#include "form.h"
#include "keys.h"
#include "shape.h"
#include "words.h"

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

int nap_choice(const Nap *n) { return n->clock && !n->wakes && n->at != NEVER; }

void nap_open(Nap *n) { n->deep = n->clock; }
int nap_safe(const Nap *n) { return n->clock && (n->wakes || n->at == NEVER); }

int nap_step(Nap *n, unsigned hit)
{
    if (hit & (K_B | K_START)) return NAP_BACK;
    if (hit & K_A) return NAP_GO;
    if (!nap_choice(n) || !(hit & (K_LEFT | K_RIGHT | K_UP | K_DOWN | K_L | K_R))) return NAP_NONE;
    n->deep = !n->deep;
    return NAP_MOVED;
}

/* "hoy", "mañana", "el lunes", "el 3 ene". */
static char *w_day(char *p, u32 at, u32 now)
{
    int day = (int)(at / 86400), away = day - (int)(now / 86400), y, m, d;
    if (away <= 0) return w_str(p, T("hoy", "today"));
    if (away == 1) return w_str(p, T("mañana", "tomorrow"));
    p = w_str(p, T("el ", "on "));
    if (away < 7) return w_str(p, DAY_NAMES[lang][civil_weekday(day)]);
    civil_from_days(day, &y, &m, &d);
    p = w_num(p, d);
    *p++ = ' ';
    return w_str(p, MONTH_3[lang][m - 1]);
}

/* A moon as on whatever says "night", and some stars. */
#define MOONLIGHT (DAYLIT ? HEX(0xE8C35A) : HEX(0xEDE6CE))
static void night_sky(u16 *fb)
{
    static const u8 STAR[][3] = {{92, 18, 200}, {146, 12, 150}, {152, 38, 220}, {84, 40, 130}, {104, 8, 120}};
    disc_put(fb, SCREEN, 120 * 256, 26 * 256, 15 * 256, MOONLIGHT, 256);
    disc_put(fb, SCREEN, 127 * 256, 21 * 256, 13 * 256, PAGE_BG, 256);
    for (unsigned i = 0; i < sizeof STAR / sizeof *STAR; i++)
        disc_put(fb, SCREEN, STAR[i][0] * 256 + 128, STAR[i][1] * 256 + 128, 210, INK_2, STAR[i][2]);
}

static void draw_box(u16 *fb, Rect r, const char *name, const char *about, int on, int warn)
{
    int x = (r.x0 + r.x1) / 2;
    if (on) box_lined(fb, SCREEN, r, 7, 256, PRIMARY, CARD_UP);
    else box_lined(fb, SCREEN, r, 7, 256, CARD_LINE, CARD);
    text_mid(fb, SCREEN, x, r.y0 + 14, name, &F_TEXT, on ? INK : INK_2);
    text_mid(fb, SCREEN, x, r.y0 + 27, about, &F_TINY, warn && on ? RED : on ? CYAN : INK_3);
}

void nap_draw(u16 *fb, const Nap *n, u32 now)
{
    char buf[80], *p;
    fill_rect(fb, SCREEN, PAGE_BG);
    night_sky(fb);
    int any = n->at != NEVER, choice = nap_choice(n);
    if (any) {
        int lost = choice && n->deep;
        hour_mid(fb, SCREEN, 120, 82, (int)(n->at % 86400 / 60), &F_BIG, lost ? INK_3 : INK);
        p = w_day(buf, n->at, now);
        p = w_str(p, " · ");
        *w_str(p, n->what) = 0;
        int w = text_px(&F_SMALL, buf), room = 220;
        u16 c = lost ? INK_3 : INK_2;
        if (w <= room) text_mid(fb, SCREEN, 120, 96, buf, &F_SMALL, c);
        else text_fit(fb, SCREEN, 10, 96, buf, &F_SMALL, c, room);
    } else text_mid(fb, SCREEN, 120, 78, T("Nada pendiente", "Nothing due"), &F_BOLD, INK);
    if (choice) {
        draw_box(fb, (Rect){6, 103, 117, 136}, T("Dormida", "Asleep"), T("no sonará", "it will not ring"), n->deep, 1);
        draw_box(fb, (Rect){123, 103, 234, 136}, T("Solo a oscuras", "Only dark"),
                 T("sonará, y gasta más", "it rings, and uses more"), !n->deep, 0);
    } else {
        /* What there is to know, in a line or two. */
        const char *one, *two = 0;
        u16 c = INK_2;
        if (!n->clock) {
            one = T("Este cartucho no tiene reloj:", "This cartridge has no clock:");
            two = T("se queda a oscuras, y sigue contando", "it stays in the dark, and goes on counting");
        } else if (any) { one = T("El cartucho despertará a la consola", "The cartridge will wake the console"); c = CYAN; }
        else one = T("Se despierta con cualquier botón", "Any button wakes it");
        text_mid(fb, SCREEN, 120, two ? 114 : 120, one, &F_SMALL, c);
        if (two) text_mid(fb, SCREEN, 120, 127, two, &F_SMALL, c);
    }
    form_forget();
    form_legend(fb, choice ? T(GLR " elegir   " GA " dormir   " GB " volver", GLR " choose   " GA " sleep   " GB " back") :
                             T(GA " dormir   " GB " volver", GA " sleep   " GB " back"), 0);
}
