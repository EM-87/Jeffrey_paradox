# Weird Clock for GBA — the port (PLAN.md). The graphics mockup it grew out
# of is in mockup/, frozen as measured.
#
#   make          the core's tests, then the screens as PNG (build/png/)
#   make test     the core's tests alone
#   make gba      build/weirdclock.gba, header fixed, boots on hardware
#   make shots    the ROM run in mGBA under Xvfb and photographed
#
# src/ is C99 that knows nothing of the GBA; gba/ is the console. Needs
# gcc and ImageMagick on the host, arm-none-eabi-gcc for the ROM (Ubuntu:
# gcc-arm-none-eabi, libnewlib-arm-none-eabi), and mgba-sdl, xvfb and
# xdotool for the shots.

CC      ?= gcc
CFLAGS  ?= -std=c99 -Wall -Wextra -Wno-missing-field-initializers -O1 -g
SAN     := -fsanitize=address,undefined -fno-sanitize-recover=all
BUILD   := build
CORE    := src/render.c src/shape.c src/text.c src/fonts.S src/words.c src/form.c src/civil.c \
           src/setclock.c src/screens.c src/wind.c src/chrono.c src/sand.c src/alarm.c src/save.c src/alarmui.c \
           src/reminder.c src/calendar.c src/skyevents.c src/keyboard.c src/remindui.c src/digital.c src/place.c \
           src/sun.c src/daynight.c src/sundial.c src/nocturnal.c src/hemisphere.c src/orrery.c src/around.c \
           src/settings.c src/worldmap.c src/placeui.c src/napui.c
EARTH   := $(BUILD)/earth.S
BLOBS   := assets/fonts.bin assets/digits.bin
HDRS    := $(wildcard src/*.h) src/mechtab.h src/startab.h src/earthtab.h tests/placeref.h

.PHONY: all test gba shots clean FORCE
all: test $(BUILD)/png/reloj.png

$(BUILD):
	mkdir -p $(BUILD)/png

src/sintab.h: tools/gen_sintab.py
	python3 tools/gen_sintab.py $@

src/startab.h: tools/gen_stars.py tools/stars.txt
	python3 tools/gen_stars.py $@

# The earth's maps, a megabyte and a half, into the build and from there
# into the ROM by .incbin; the small header with them is kept in git.
$(EARTH): tools/gen_earth.py $(wildcard assets/earth/*.webp) | $(BUILD)
	python3 tools/gen_earth.py src/earthtab.h $@ $(BUILD)/earth.bin

src/mechtab.h: tools/gen_mech.py
	python3 tools/gen_mech.py $@

$(BUILD)/test_core: $(CORE) $(HDRS) $(BLOBS) $(EARTH) tests/test_core.c | $(BUILD)
	$(CC) $(CFLAGS) $(SAN) $(CORE) $(EARTH) tests/test_core.c -o $@ -lm

test: $(BUILD)/test_core
	./$(BUILD)/test_core

$(BUILD)/weirdclock_host: $(CORE) $(HDRS) $(BLOBS) $(EARTH) host/main.c | $(BUILD)
	$(CC) $(CFLAGS) $(SAN) $(CORE) $(EARTH) host/main.c -o $@ -lm

$(BUILD)/png/reloj.png: $(BUILD)/weirdclock_host
	./$(BUILD)/weirdclock_host $(BUILD)
	for f in $(BUILD)/*.ppm; do \
	    convert $$f -filter point -resize 300% $(BUILD)/png/$$(basename $$f .ppm).png; done

# ---- the ROM -------------------------------------------------------------

ARMCC    := arm-none-eabi-gcc
ARMCOPY  := arm-none-eabi-objcopy
ARMFLAGS := -mcpu=arm7tdmi -mthumb -mthumb-interwork -O2 -std=c99 -Wall \
            -Wno-missing-field-initializers -ffunction-sections -fdata-sections
ARMLD    := -T gba/gba.ld -nostartfiles -Wl,--gc-sections -specs=nosys.specs
GBASRC   := gba/crt0.s gba/main.c gba/faces.c gba/watches.c gba/agenda.c gba/help.c gba/sleep.c gba/power.c gba/frame.c gba/stage.c \
            gba/sprites.c gba/clock.c gba/rtc.c gba/sound.c gba/sram.c
ROM      := $(BUILD)/weirdclock.gba
GBAFIX   := $(BUILD)/gbafix

gba: $(ROM)

$(GBAFIX): tools/gbafix/gbafix.c | $(BUILD)
	$(CC) -O2 -w $< -o $@ -lm

# The build's date goes into the ROM (gba/clock.c: where a clock with no RTC
# starts), so it is linked again every time.
$(BUILD)/weirdclock.elf: $(CORE) $(HDRS) $(BLOBS) $(EARTH) $(GBASRC) $(wildcard gba/*.h) gba/gba.ld FORCE | $(BUILD)
	$(ARMCC) $(ARMFLAGS) $(ARMLD) $(GBASRC) $(CORE) $(EARTH) -o $@ -lm

$(ROM): $(BUILD)/weirdclock.elf $(GBAFIX)
	$(ARMCOPY) -O binary $< $@
	./$(GBAFIX) $@ -tWEIRDCLOCK -cCWCE -m00 >/dev/null
	@echo "Built $@ ($$(wc -c < $@) bytes)"

shots: $(ROM)
	./tools/shots.sh $(ROM) $(BUILD)/shots

FORCE:

clean:
	rm -r -f build
