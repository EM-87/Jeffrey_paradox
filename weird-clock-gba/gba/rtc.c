/* rtc.c — see rtc.h.
 *
 * The protocol, after GBATEK ("GBA Cart Real-Time Clock") and the way the
 * Pokémon games drive it (pret's decompilation, siirtc.c): three lines on
 * the cartridge's GPIO port, bit-banged.
 *
 *   0x080000C4  data:      bit 0 SCK, bit 1 SIO, bit 2 CS
 *   0x080000C6  direction: 1 = the GBA drives that line
 *   0x080000C8  control:   1 = the port can be read back
 *
 * A transfer raises CS, sends a command byte most significant bit first
 * (0110 = the chip, three bits of register, one of read/write), then reads
 * or writes the register's bytes least significant bit first. A bit goes
 * out by setting SIO with SCK low and then raising SCK; one comes in by
 * raising SCK and reading SIO. The repeated writes are the delays the
 * chip needs between edges, as the games do them.
 */
#include "rtc.h"

#define GPIO_DATA (*(volatile unsigned short *)0x080000C4)
#define GPIO_DIR  (*(volatile unsigned short *)0x080000C6)
#define GPIO_CTRL (*(volatile unsigned short *)0x080000C8)

#define SCK 1
#define SIO 2
#define CS  4

#define CMD_RESET    0x60
#define CMD_STATUS   0x62
#define CMD_DATETIME 0x64
#define CMD_ALARM    0x68
#define RD 1

#define STATUS_POWER 0x80        /* it lost power since the flag was cleared */
#define STATUS_24H   0x40
#define STATUS_ALARM 0x20        /* INTAE: its output is the alarm's */
#define STATUS_MINUTES 0x0A      /* INTME and INTFE: or the minutes' */

/* The lines are made outputs FIRST: a write to the data register only
 * reaches the lines set as outputs, and the chip starts a transfer when it
 * sees SCK high with CS low and then CS rising. The Pokémon games set the
 * direction after those two writes and get away with it because an earlier
 * transfer left it set; the very first one of a session would be lost. */
static void begin(void)
{
    GPIO_DIR = SCK | SIO | CS;
    GPIO_DATA = SCK;
    GPIO_DATA = SCK | CS;
}

static void end(void)
{
    GPIO_DATA = SCK;
    GPIO_DATA = SCK;
}

static void send_command(int v)
{
    for (int i = 7; i >= 0; i--) {
        unsigned short b = (unsigned short)(((v >> i) & 1) << 1);
        GPIO_DATA = b | CS;
        GPIO_DATA = b | CS;
        GPIO_DATA = b | CS;
        GPIO_DATA = b | CS | SCK;
    }
}

static void send_byte(int v)
{
    for (int i = 0; i < 8; i++) {
        unsigned short b = (unsigned short)(((v >> i) & 1) << 1);
        GPIO_DATA = b | CS;
        GPIO_DATA = b | CS;
        GPIO_DATA = b | CS;
        GPIO_DATA = b | CS | SCK;
    }
}

static int read_byte(void)
{
    int v = 0;
    for (int i = 0; i < 8; i++) {
        GPIO_DATA = CS;
        GPIO_DATA = CS;
        GPIO_DATA = CS;
        GPIO_DATA = CS;
        GPIO_DATA = CS;
        GPIO_DATA = CS | SCK;
        v |= ((GPIO_DATA & SIO) >> 1) << i;
    }
    return v;
}

static int read_status(void)
{
    begin();
    send_command(CMD_STATUS | RD);
    GPIO_DIR = SCK | CS;
    int s = read_byte();
    end();
    return s;
}

static void write_status(int s)
{
    begin();
    send_command(CMD_STATUS);
    send_byte(s);
    end();
}

static void reset(void)
{
    begin();
    send_command(CMD_RESET);
    end();
}

int rtc_read(DateTime *t)
{
    unsigned char b[7];
    begin();
    send_command(CMD_DATETIME | RD);
    GPIO_DIR = SCK | CS;
    for (int i = 0; i < 7; i++) b[i] = (unsigned char)read_byte();
    end();
    /* Every byte must be BCD: a cartridge with no chip reads back the ROM
     * (zeros, see crt0.s) and fails here or in civil_valid. */
    for (int i = 0; i < 7; i++) {
        int v = b[i] & (i == 4 ? 0x3F : 0xFF);   /* the hour's bit 7 is PM */
        if ((v & 15) > 9 || (v >> 4) > 9) return 0;
    }
    DateTime d;
    d.year = 2000 + civil_from_bcd(b[0]);
    d.month = civil_from_bcd(b[1]);
    d.day = civil_from_bcd(b[2]);
    d.hour = civil_from_bcd(b[4] & 0x3F);
    d.min = civil_from_bcd(b[5]);
    d.sec = civil_from_bcd(b[6]);
    if (!civil_valid(&d)) return 0;
    d.wday = civil_weekday(civil_days(d.year, d.month, d.day));
    *t = d;
    return 1;
}

void rtc_write(const DateTime *t)
{
    int wday = civil_weekday(civil_days(t->year, t->month, t->day));
    int b[7] = {t->year - 2000, t->month, t->day, wday, t->hour, t->min, t->sec};
    begin();
    send_command(CMD_DATETIME);
    for (int i = 0; i < 7; i++) send_byte(civil_to_bcd(b[i]));
    end();
}

void rtc_alarm(int minute_of_day)
{
    int hour = minute_of_day / 60;
    /* The bit for the afternoon has to be right even counting to 24, or
     * the hour never matches (the data sheet, "INT register"). */
    begin();
    send_command(CMD_ALARM);
    send_byte(civil_to_bcd(hour) | (hour >= 12 ? 0x80 : 0));
    send_byte(civil_to_bcd(minute_of_day % 60));
    end();
    write_status(STATUS_24H | STATUS_ALARM);
}

void rtc_alarm_off(void) { write_status(STATUS_24H); }
void rtc_minutes(void) { write_status(STATUS_24H | STATUS_MINUTES); }

int rtc_init(void)
{
    GPIO_CTRL = 1;
    int s = read_status();
    int lost = 0;
    if ((s & STATUS_POWER) || !(s & STATUS_24H)) {
        /* Power lost, or never set up, or nothing there at all. A reset
         * clears the time to 2000-01-01; then 24-hour mode. */
        reset();
        write_status(STATUS_24H);
        lost = 1;
        s = read_status();
    }
    /* Switched off while it slept: the line may be held yet. */
    if (s & (STATUS_ALARM | STATUS_MINUTES)) rtc_alarm_off();
    /* A chip that will not hold the 24-hour flag is not there. */
    if (!(s & STATUS_24H) || (s & STATUS_POWER)) return RTC_NONE;
    DateTime t;
    if (!rtc_read(&t)) {
        if (lost) return RTC_NONE;
        reset();
        write_status(STATUS_24H);
        if (!rtc_read(&t)) return RTC_NONE;
        lost = 1;
    }
    return lost ? RTC_LOST : RTC_OK;
}
