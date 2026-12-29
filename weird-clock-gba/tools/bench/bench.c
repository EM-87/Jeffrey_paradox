/* bench.c — the ROM on a bench: run without a screen by libmgba, a frame at
 * a time, with buttons on exact frames, photographs of exact frames, the
 * cartridge's clock at a given time and going with the frames, what it
 * sounds like, how busy the processor is and how deep its stacks get. A
 * minute of clock takes a second.
 *
 *   bench ROM OUTDIR [rtc=2026-12-26T22:14:00|none] [save=sram|flash1m|none]
 *         [sav=FILE] [wire=alarm|minutes|none] COMMAND...
 *
 *   120          run that many frames, with the keys that are held
 *   +r  -r       hold, let go: a b s=SELECT t=START r l u d R L, or several
 *   r            tap it: three frames down, three up
 *   @name        this frame, to OUTDIR/name.ppm
 *   rec:name:n   the next n frames, to name_000.ppm and on
 *   wav:name:n   the next n frames as they sound, to OUTDIR/name.wav (32,768
 *                a second, 16 bits), and how loud they get; without n, all
 *                there is from here to a wav: alone
 *   film:name    all there is from here on, to name.rgb and name.wav, and the
 *                keys that are held on each frame, two bytes, to name.keys;
 *                film: alone, until here (film.sh makes a film of them)
 *   busy:n       n frames: how busy the processor is on each, %
 *   diff:n       n frames: how many pixels change on each
 *   prof:name:n  n frames: the cycles spent at each address, to name.prof
 *                (prof.py says in which functions)
 *   top:hex      where the program's stack begins (__sp_usr), for these:
 *   paint:hex    fill from that address (__bss_end) to the stack
 *   depth:hex    and how deep it has been since
 *   irq+  irq?   the same two for the interrupts' stack
 *   sram:file    the cartridge's memory, to a file; sav=file starts with it
 *   clock        what the cartridge's clock says, and how long it has been on
 *   awake        and for how much of that it has not been stopped, seconds,
 *                since the last time this was asked
 *   lit:n        until there is something on the screen, n frames at the
 *   heard:n      most, or to be heard: and what that clock says then
 *   io  hex:adr  the display's registers; 512 bytes from there
 *   peek:adr     the word that is there, as a number
 *   mem:adr:n:f  n bytes from there, to OUTDIR/f
 *   tap:s,k      the next time it is stopped (the BIOS's Stop) for s seconds
 *                with nothing to wake it, key k does
 *
 * wire= has the cartridge call the console as its clock would (an S-3511A,
 * by its data sheet, worked out from what is written to its port): at the
 * alarm, or every minute (minutes). With none of it a Stop is only ended by
 * tap; without wire= it comes back at once, as in most emulators. With wire=,
 * whatever it is, the clock can be set as well: without, what is written to
 * it is lost, as in some cartridges.
 */
#include <mgba/core/blip_buf.h>
#include <mgba/core/core.h>
#include <mgba/core/config.h>
#include <mgba/core/log.h>
#include <mgba/gba/core.h>
#include <mgba/internal/arm/arm.h>
#include <mgba/internal/gba/gba.h>
#include <mgba/internal/gba/overrides.h>
#include <mgba/internal/gba/savedata.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

static struct mCore *core;
static color_t *buf;
static unsigned stride = 256;
static uint32_t keys;
static const char *outdir;

static void nolog(struct mLogger *l, int c, enum mLogLevel v, const char *f, va_list a) { (void)l; (void)c; (void)v; (void)f; (void)a; }
static struct mLogger quiet = { .log = nolog };

static int key_of(char c)
{
    switch (c) {
    case 'a': return 0; case 'b': return 1; case 's': return 2; case 't': return 3;
    case 'r': return 4; case 'l': return 5; case 'u': return 6; case 'd': return 7;
    case 'R': return 8; case 'L': return 9;
    }
    return -1;
}

/* ---- the clock chip's output, and the line it is on ---------------------------- */

static int wired, inverted;              /* it is on the line; and which way up */
static struct GBA *board;
static int pins_was, chip_on, chip_bits, chip_byte, chip_cmd, chip_n;
static int st_ae, st_me, st_fe, al_h, al_m, al_new;
static int held_low, minute_was = -1, carried, line_was;
static int64_t put_on;                   /* seconds it has been put on by, all told */

static int64_t chip_secs(void)
{
    return (core->rtc.value + core->frameCounter(core) * (core->frameCycles(core) * 1000LL) / core->frequency(core)) / 1000;
}

/* What the line is at now, and whether it has just gone up. */
static int line(void)
{
    int64_t t = chip_secs();
    int sec = (int)(t % 60), minute = (int)(t / 60 % 1440);
    int low = 0;
    if (st_ae && !st_me && !st_fe) {
        if (minute == al_h * 60 + al_m) held_low = 1;
        low = held_low;
    } else held_low = 0;
    if (st_me && st_fe) { if (minute != minute_was && minute_was >= 0) carried = 1; low = carried && sec < 30; }
    else carried = 0;
    minute_was = minute;
    int pin = inverted ? low : !low, up = pin && !line_was;
    line_was = pin;
    return up;
}

static int from_bcd(int v) { return (v >> 4) * 10 + (v & 15); }

/* It is set: it goes on from there, from the start of that second. */
static void chip_set(const int b[7])
{
    struct tm tm = {0};
    tm.tm_year = 100 + from_bcd(b[0]);
    tm.tm_mon = from_bcd(b[1]) - 1;
    tm.tm_mday = from_bcd(b[2]);
    tm.tm_hour = from_bcd(b[4] & 0x3F);
    tm.tm_min = from_bcd(b[5]);
    tm.tm_sec = from_bcd(b[6]);
    int64_t was = chip_secs(), is = timegm(&tm);
    core->rtc.value += is * 1000 - (core->rtc.value + core->frameCounter(core) * (core->frameCycles(core) * 1000LL) / core->frequency(core));
    put_on += is - was;
}

static void chip_wrote(int cmd, int n, int v)
{
    static int date[7];
    if (cmd == 0x64 && n < 7) { date[n] = v; if (n == 6) chip_set(date); }
    if (cmd == 0x62) { st_ae = v >> 5 & 1; st_me = v >> 3 & 1; st_fe = v >> 1 & 1; held_low = 0; }
    if (cmd == 0x68) {
        if (n == 0) {
            int h = ((v & 0x3F) >> 4) * 10 + (v & 15);
            if ((h >= 12) != (v >> 7 & 1)) h = 99;       /* the afternoon's bit is wrong: it never meets */
            al_h = h; al_new = 1;
        } else al_m = (v >> 4) * 10 + (v & 15);
    }
}

/* The port's three lines, after every instruction. */
static void chip_look(void)
{
    int p = board->memory.hw.pinState & 7;
    if (p == pins_was) return;
    int cs = p >> 2 & 1, sck = p & 1, was_cs = pins_was >> 2 & 1, was_sck = pins_was & 1;
    if (cs && !was_cs) { chip_on = 1; chip_bits = chip_byte = chip_n = 0; chip_cmd = -1; }
    if (!cs) chip_on = 0;
    if (chip_on && was_cs && sck && !was_sck) {
        int bit = p >> 1 & 1;
        if (chip_cmd < 0) chip_byte = chip_byte << 1 | bit;
        else chip_byte |= bit << chip_bits;
        if (++chip_bits == 8) {
            if (chip_cmd < 0) chip_cmd = chip_byte;
            else if (!(chip_cmd & 1)) chip_wrote(chip_cmd, chip_n++, chip_byte);
            chip_bits = chip_byte = 0;
        }
    }
    pins_was = p;
    if (line()) GBARaiseIRQ(board, GBA_IRQ_GAMEPAK, 0);
}

static int stops;
static int64_t stopped;                  /* and for how long, all of them */
static int64_t tap_after = -1;
static uint32_t tap_key;

static void on_sleep(void *c)
{
    (void)c;
    int64_t t = chip_secs(), from = t;
    int ie = core->busRead16(core, 0x4000200), line_on = ie & 0x2000;
    stops++;
    if (!wired && tap_after < 0) { printf("stop %d at %02d:%02d:%02d: comes back at once\n", stops, (int)(t / 3600 % 24), (int)(t / 60 % 60), (int)(t % 60)); return; }
    const char *by = "?";
    line();
    for (int64_t k = 0; ; k++) {
        core->rtc.value += 1000;
        if (line() && wired && line_on) { by = "the cartridge"; break; }
        if (tap_after >= 0 && k + 1 >= tap_after) {
            keys |= tap_key; core->setKeys(core, keys);
            tap_after = -1; by = "a button"; break;
        }
        if (k > 40 * 86400LL) { by = "nothing: it would sleep on"; break; }
    }
    t = chip_secs();
    stopped += t - from;
    printf("stop %d at %02d:%02d:%02d, IE %04x, DISPCNT %04x, SOUNDCNT_X %04x: woken by %s after %lld s, at %02d:%02d:%02d\n", stops,
           (int)(from / 3600 % 24), (int)(from / 60 % 60), (int)(from % 60), ie, core->busRead16(core, 0x4000000),
           core->busRead16(core, 0x4000084), by, (long long)(t - from), (int)(t / 3600 % 24), (int)(t / 60 % 60), (int)(t % 60));
}

/* ---- what is heard ---------------------------------------------------------------- */

#define HEARD 32768
static FILE *wav;
static uint32_t wav_n;
static int wav_top, loud;                /* the peak of the recording, and of the last frame */
static void put32(FILE *f, uint32_t v) { for (int i = 0; i < 4; i++) fputc(v >> 8 * i & 255, f); }

static void hear(void)
{
    static short out[8192];
    struct blip_t *l = core->getAudioChannel(core, 0);
    int k;
    loud = 0;
    while ((k = blip_read_samples(l, out, 8192, 0)) > 0) {
        for (int i = 0; i < k; i++) if (abs(out[i]) > loud) loud = abs(out[i]);
        if (!wav) continue;
        fwrite(out, 2, (size_t)k, wav);
        if (loud > wav_top) wav_top = loud;
        wav_n += (uint32_t)k;
    }
    blip_clear(core->getAudioChannel(core, 1));
}

static void wav_end(void)
{
    if (!wav) return;
    fseek(wav, 4, SEEK_SET); put32(wav, 36 + wav_n * 2);
    fseek(wav, 40, SEEK_SET); put32(wav, wav_n * 2);
    fclose(wav);
    wav = 0;
    printf("heard %.2f s, peak %d\n", wav_n / (double)HEARD, wav_top);
}

static void wav_begin(const char *name)
{
    char p[600];
    wav_end();
    snprintf(p, sizeof p, "%s/%s.wav", outdir, name);
    wav = fopen(p, "wb");
    if (!wav) { perror(p); exit(1); }
    fwrite("RIFF", 1, 4, wav); put32(wav, 0); fwrite("WAVEfmt ", 1, 8, wav);
    put32(wav, 16); put32(wav, 1 | 1 << 16); put32(wav, HEARD); put32(wav, HEARD * 2); put32(wav, 2 | 16 << 16);
    fwrite("data", 1, 4, wav); put32(wav, 0);
    wav_n = 0; wav_top = 0;
    blip_clear(core->getAudioChannel(core, 0));
    blip_clear(core->getAudioChannel(core, 1));
}

/* ---- what is seen ------------------------------------------------------------------ */

static void put_picture(FILE *f)
{
    static unsigned char t[160 * 240 * 3];
    unsigned char *p = t;
    for (int y = 0; y < 160; y++)
        for (int x = 0; x < 240; x++) {
            uint32_t c = buf[y * stride + x];
            *p++ = (unsigned char)c; *p++ = (unsigned char)(c >> 8); *p++ = (unsigned char)(c >> 16);
        }
    fwrite(t, 1, sizeof t, f);
}

static FILE *film, *pressed;

static void film_end(void)
{
    if (!film) return;
    fclose(film); fclose(pressed);
    film = pressed = 0;
    wav_end();
}

static void film_begin(const char *name)
{
    char p[600];
    film_end();
    snprintf(p, sizeof p, "%s/%s.rgb", outdir, name);
    film = fopen(p, "wb");
    snprintf(p, sizeof p, "%s/%s.keys", outdir, name);
    pressed = fopen(p, "wb");
    if (!film || !pressed) { perror(p); exit(1); }
    wav_begin(name);
}

static int stack_top = 0x7DC0;

static void run(int n)
{
    while (n-- > 0) {
        core->setKeys(core, keys);
        if (!wired) core->runFrame(core);
        else {
            uint32_t f0 = core->frameCounter(core);
            while (core->frameCounter(core) == f0) { core->step(core); chip_look(); }
            if (line()) GBARaiseIRQ(board, GBA_IRQ_GAMEPAK, 0);
        }
        hear();
        if (!film) continue;
        put_picture(film);
        fputc((int)(keys & 255), pressed); fputc((int)(keys >> 8), pressed);
    }
}

static int is_lit(void)
{
    for (int y = 0; y < 160; y++) for (int x = 0; x < 240; x++) if (buf[y * stride + x] & 0xF8F8F8) return 1;
    return 0;
}

static void dump(const char *name)
{
    char p[600];
    snprintf(p, sizeof p, "%s/%s.ppm", outdir, name);
    FILE *f = fopen(p, "wb");
    if (!f) { perror(p); exit(1); }
    fprintf(f, "P6\n240 160\n255\n");
    put_picture(f);
    fclose(f);
}

int main(int argc, char **argv)
{
    if (argc < 4) return 2;
    setenv("TZ", "UTC", 1);
    tzset();
    mLogSetDefaultLogger(&quiet);
    outdir = argv[2];
    core = mCoreFind(argv[1]);
    if (!core || !core->init(core)) return 3;
    mCoreInitConfig(core, NULL);
    buf = calloc(256 * 256, sizeof *buf);
    core->setVideoBuffer(core, buf, stride);
    core->setAudioBufferSize(core, 2048);
    blip_set_rates(core->getAudioChannel(core, 0), core->frequency(core), HEARD);
    blip_set_rates(core->getAudioChannel(core, 1), core->frequency(core), HEARD);
    if (!mCoreLoadFile(core, argv[1])) return 4;
    struct GBA *gba = core->board;
    struct GBACartridgeOverride ov = {{0}, SAVEDATA_AUTODETECT, HW_RTC, IDLE_LOOP_NONE, false, false};
    int i = 3;
    int64_t t0 = 1798323240;
    for (; i < argc && strchr(argv[i], '='); i++) {
        char *v = strchr(argv[i], '=') + 1;
        if (!strncmp(argv[i], "rtc=", 4)) {
            if (!strcmp(v, "none")) ov.hardware = HW_NONE;
            else {
                struct tm tm = {0};
                strptime(v, "%Y-%m-%dT%H:%M:%S", &tm);
                t0 = timegm(&tm);
            }
        } else if (!strncmp(argv[i], "save=", 5)) {
            ov.savetype = !strcmp(v, "sram") ? SAVEDATA_SRAM : !strcmp(v, "flash1m") ? SAVEDATA_FLASH1M : SAVEDATA_AUTODETECT;
        } else if (!strncmp(argv[i], "wire=", 5)) {
            wired = strcmp(v, "none") != 0;
            inverted = !strcmp(v, "alarm");
        } else if (!strncmp(argv[i], "sav=", 4)) {
            if (!mCoreLoadSaveFile(core, v, true)) return 5;
        }
    }
    memcpy(ov.id, ((char *)gba->memory.rom) + 0xAC, 4);
    board = gba;
    static struct mCoreCallbacks cb;
    cb.sleep = on_sleep;
    core->addCoreCallbacks(core, &cb);
    core->reset(core);
    GBAOverrideApply(gba, &ov);
    core->rtc.override = RTC_FAKE_EPOCH;
    core->rtc.value = t0 * 1000LL;
    for (; i < argc; i++) {
        char *c = argv[i];
        if (c[0] >= '0' && c[0] <= '9') run(atoi(c));
        else if (c[0] == '+') { for (c++; *c; c++) keys |= 1u << key_of(*c); }
        else if (c[0] == '-') { for (c++; *c; c++) keys &= ~(1u << key_of(*c)); }
        else if (c[0] == '@') dump(c + 1);
        else if (!strcmp(c, "wav:")) wav_end();
        else if (!strncmp(c, "wav:", 4)) {
            char nm[200]; int n = 0;
            sscanf(c + 4, "%150[^:]:%d", nm, &n);
            wav_begin(nm);
            if (n) { run(n); wav_end(); }
        }
        else if (!strcmp(c, "film:")) film_end();
        else if (!strncmp(c, "film:", 5)) film_begin(c + 5);
        else if (!strncmp(c, "peek:", 5)) printf("%d\n", (int)core->busRead32(core, (uint32_t)strtoul(c + 5, 0, 16)));
        else if (!strncmp(c, "tap:", 4)) {
            char k; long long secs;
            if (sscanf(c + 4, "%lld,%c", &secs, &k) != 2) return 6;
            tap_after = secs; tap_key = 1u << key_of(k);
        } else if (!strncmp(c, "clock", 5)) {
            time_t t = (time_t)chip_secs();
            char says[40];
            strftime(says, sizeof says, "%F %T", gmtime(&t));
            printf("clock %s, %lld s on\n", says, (long long)(t - t0 - put_on));
        } else if (!strncmp(c, "awake", 5)) {
            static int64_t was;
            int64_t up = chip_secs() - t0 - put_on - stopped;
            printf("awake %lld s\n", (long long)(up - was));
            was = up;
        } else if (!strncmp(c, "lit:", 4) || !strncmp(c, "heard:", 6)) {
            int lit = c[0] == 'l', left = atoi(strchr(c, ':') + 1), got = 0;
            for (; left > 0 && !got; left--) { run(1); got = lit ? is_lit() : loud > 100; }
            int64_t t = chip_secs();
            printf(got ? "%s at %02d:%02d:%02d\n" : "never %s, by %02d:%02d:%02d\n", lit ? "lit" : "heard", (int)(t / 3600 % 24), (int)(t / 60 % 60), (int)(t % 60));
        } else if (!strncmp(c, "rec:", 4)) {
            char nm[200]; int n;
            if (sscanf(c + 4, "%150[^:]:%d", nm, &n) != 2) return 6;
            for (int k = 0; k < n; k++) { char b[220]; run(1); snprintf(b, sizeof b, "%s_%03d", nm, k); dump(b); }
        } else if (!strncmp(c, "diff:", 5)) {
            int n = atoi(c + 5);
            color_t *old = malloc(160 * stride * sizeof *old);
            for (int k = 0; k < n; k++) {
                memcpy(old, buf, 160 * stride * sizeof *old);
                run(1);
                int d = 0;
                for (int y = 0; y < 160; y++) for (int x = 0; x < 240; x++) d += old[y * stride + x] != buf[y * stride + x];
                printf("%d%s", d, k == n - 1 ? "\n" : " ");
            }
            free(old);
        } else if (!strncmp(c, "busy:", 5)) {
            int n = atoi(c + 5);
            struct ARMCore *cpu = core->cpu;
            for (int k = 0; k < n; k++) {
                uint32_t f0 = core->frameCounter(core);
                int64_t work = 0, idle = 0;
                core->setKeys(core, keys);
                while (core->frameCounter(core) == f0) {
                    int h = cpu->halted;
                    int32_t a = mTimingCurrentTime(&gba->timing);
                    core->step(core);
                    int32_t b = mTimingCurrentTime(&gba->timing);
                    if (h || cpu->halted) idle += b - a; else work += b - a;
                }
                printf("%d%%%s", (int)(100 * work / (work + idle)), k == n - 1 ? "\n" : " ");
            }
        } else if (!strncmp(c, "prof:", 5)) {
            char nm[200]; int n;
            if (sscanf(c + 5, "%150[^:]:%d", nm, &n) != 2) return 6;
            static uint32_t rom[1 << 20], ram[1 << 13], bios[1 << 12];
            memset(rom, 0, sizeof rom); memset(ram, 0, sizeof ram); memset(bios, 0, sizeof bios);
            struct ARMCore *cpu = core->cpu;
            for (int k = 0; k < n; k++) {
                uint32_t f0 = core->frameCounter(core);
                core->setKeys(core, keys);
                while (core->frameCounter(core) == f0) {
                    int h = cpu->halted;
                    uint32_t pc = cpu->gprs[15];
                    int32_t a = mTimingCurrentTime(&gba->timing);
                    core->step(core);
                    int32_t b = mTimingCurrentTime(&gba->timing);
                    if (h || cpu->halted) continue;
                    if ((pc >> 24) == 8) rom[(pc >> 2) & 0xFFFFF] += (uint32_t)(b - a);
                    else if ((pc >> 24) == 3) ram[(pc >> 2) & 0x1FFF] += (uint32_t)(b - a);
                    else if (pc < 0x4000) bios[pc >> 2] += (uint32_t)(b - a);
                }
            }
            char pth[600];
            snprintf(pth, sizeof pth, "%s/%s.prof", outdir, nm);
            FILE *f = fopen(pth, "w");
            for (int q = 0; q < 1 << 20; q++) if (rom[q]) fprintf(f, "%x %u\n", 0x08000000 + q * 4, rom[q]);
            for (int q = 0; q < 1 << 13; q++) if (ram[q]) fprintf(f, "%x %u\n", 0x03000000 + q * 4, ram[q]);
            for (int q = 0; q < 1 << 12; q++) if (bios[q]) fprintf(f, "%x %u\n", q * 4, bios[q]);
            fclose(f);
        } else if (!strncmp(c, "hex:", 4)) {
            uint32_t a = (uint32_t)strtoul(c + 4, 0, 16);
            for (int q = 0; q < 512; q++) printf("%s%02x", q % 32 ? " " : "\n", core->busRead8(core, a + (uint32_t)q));
            printf("\n");
        } else if (!strncmp(c, "mem:", 4)) {
            unsigned adr, n;
            char name[64], path[512];
            if (sscanf(c + 4, "%x:%u:%63s", &adr, &n, name) != 3) return 6;
            snprintf(path, sizeof path, "%s/%s", outdir, name);
            FILE *f = fopen(path, "wb");
            if (!f) { perror(path); return 8; }
            for (unsigned q = 0; q < n; q++) fputc(core->busRead8(core, adr + q), f);
            fclose(f);
        } else if (!strncmp(c, "top:", 4)) {
            stack_top = (int)(strtoul(c + 4, 0, 16) & 0x7FFF);
        } else if (!strncmp(c, "paint:", 6)) {
            /* The room between the variables and the stack, in a pattern: the
             * program's own stack, and not the BIOS's if it is asleep in it. */
            while (((struct ARMCore *)core->cpu)->privilegeMode != MODE_SYSTEM) core->step(core);
            uint32_t from = (uint32_t)strtoul(c + 6, 0, 16), sp = (uint32_t)((struct ARMCore *)core->cpu)->gprs[13];
            uint8_t *ram = (uint8_t *)gba->memory.iwram;
            for (uint32_t q = from & 0x7FFF; q < (sp & 0x7FFF) - 256; q++) ram[q] = 0xA5;
        } else if (!strncmp(c, "depth:", 6)) {
            uint32_t from = (uint32_t)strtoul(c + 6, 0, 16), q = from & 0x7FFF;
            uint8_t *ram = (uint8_t *)gba->memory.iwram;
            while ((int)q < stack_top && ram[q] == 0xA5) q++;
            printf("stack: %d of %d bytes used at most\n", stack_top - (int)q, stack_top - (int)(from & 0x7FFF));
        } else if (!strcmp(c, "irq+") || !strcmp(c, "irq?")) {
            /* The interrupts' stack, from there to 0x3007F00: painted, and how deep since. */
            uint8_t *ram = (uint8_t *)gba->memory.iwram;
            if (c[3] == '+') {
                while (((struct ARMCore *)core->cpu)->privilegeMode != MODE_SYSTEM) core->step(core);
                memset(ram + stack_top, 0xA5, (size_t)(0x7F00 - stack_top));
            } else {
                int q = stack_top;
                while (q < 0x7F00 && ram[q] == 0xA5) q++;
                printf("interrupts' stack: %d of %d bytes used at most\n", 0x7F00 - q, 0x7F00 - stack_top);
            }
        } else if (!strncmp(c, "sram:", 5)) {
            /* The cartridge's memory, to a file: sav=FILE starts with it. */
            FILE *f = fopen(c + 5, "wb");
            if (!f) { perror(c); return 8; }
            fwrite(gba->memory.savedata.data, 1, 32768, f);
            fclose(f);
        } else if (!strcmp(c, "io")) {
            printf("DISPCNT %04x BLDCNT %04x BLDALPHA %04x BLDY %04x WAITCNT %04x IE %04x IME %d\n",
                   core->busRead16(core, 0x4000000), core->busRead16(core, 0x4000050), core->busRead16(core, 0x4000052),
                   core->busRead16(core, 0x4000054), core->busRead16(core, 0x4000204), core->busRead16(core, 0x4000200),
                   core->busRead16(core, 0x4000208));
        } else {
            for (; *c; c++) { int k = key_of(*c); if (k < 0) { fprintf(stderr, "bad %s\n", argv[i]); return 7; }
                keys |= 1u << k; run(3); keys &= ~(1u << k); run(3); }
        }
        fflush(stdout);
    }
    film_end();
    wav_end();
    core->deinit(core);
    return 0;
}
