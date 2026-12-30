# Weird Clock for GBA — the port (PLAN.md). The graphics mockup it grew out
# of is in mockup/, frozen as measured.
#
#   make test     the core's tests; make by itself does the same
#   make gba      build/weirdclock.gba, header fixed, boots on hardware
#   make shots    the ROM on the bench (tools/bench/), and photographed
#   make film     and filmed there, with its sound: build/weirdclock.mp4
#   make pictures the manual's, in capturas/
#   make measure  on the bench too: how busy each card is, and the stacks
#   make wakes    and there again: asleep, whether it is up for what rings
#   make sky      the table of oppositions, src/skytab.h, which is kept in git
#   make host     the screens without the ROM, as PNG (build/png/): from
#                 before there was a bench, and kept as it was
#
# src/ is C99 that knows nothing of the GBA; gba/ is the console. Needs
# gcc and ImageMagick on the host, arm-none-eabi-gcc for the ROM (Ubuntu:
# gcc-arm-none-eabi, libnewlib-arm-none-eabi), and libmgba-dev for the
# bench.

CC      ?= gcc
CFLAGS  ?= -std=c99 -Wall -Wextra -Wno-missing-field-initializers -O1 -g
SAN     := -fsanitize=address,undefined -fno-sanitize-recover=all
BUILD   := build
CORE    := src/render.c src/shape.c src/text.c src/fonts.S src/words.c src/form.c src/civil.c \
           src/keys.c src/setclock.c src/screens.c src/charts.c src/wind.c src/chrono.c src/sand.c src/alarm.c src/save.c src/alarmui.c \
           src/reminder.c src/calendar.c src/skyevents.c src/keyboard.c src/remindui.c src/digital.c src/place.c \
           src/sun.c src/daynight.c src/sundial.c src/nocturnal.c src/hemisphere.c src/orrery.c src/around.c \
           src/settings.c src/world.c src/newyear.c src/snowfall.c src/worldmap.c src/placeui.c src/helloui.c src/napui.c src/mix.c src/bells.c src/nextring.c \
           src/dawn.c src/mission.c src/turns.c src/moonsky.c src/moon.c src/latin.c src/lunation.c src/flight.c src/song.c src/organ.c src/ball.c src/swing.c \
           src/deeptime.c src/deepwords.c src/deepsky.c src/deepstory.c src/deepsays.c src/beside.c
EARTH   := $(BUILD)/earth.S
MOON    := $(BUILD)/moon.S
DEEP    := $(BUILD)/deep.S
BLOBS   := assets/fonts.bin assets/digits.bin assets/sounds.bin assets/song.bin
HOSTOBJ := $(patsubst %,$(BUILD)/host/%.o,$(CORE)) $(BUILD)/host/earth.o $(BUILD)/host/moon.o $(BUILD)/host/deep.o

.PHONY: all test gba shots film pictures measure wakes sky host clean FORCE
all: test
host: $(BUILD)/png/reloj.png

# What is being made, and not how: make V=1 says that too.
ifeq (,$(V))
.SILENT:
endif
# As many at a time as there are processors, unless told otherwise.
ifeq (,$(filter -j%,$(MAKEFLAGS)))
MAKEFLAGS += -j$(shell nproc 2>/dev/null || echo 2)
endif

$(BUILD):
	mkdir -p $(BUILD)/png

src/sintab.h: tools/gen_sintab.py
	python3 tools/gen_sintab.py $@

src/startab.h: tools/gen_stars.py tools/stars.txt
	python3 tools/gen_stars.py $@

# The earth's maps, two megabytes, into the build and from there
# into the ROM by .incbin; the small header with them is kept in git.
$(EARTH): tools/gen_earth.py $(wildcard assets/earth/*.webp) | $(BUILD)
	python3 tools/gen_earth.py src/earthtab.h $@ $(BUILD)/earth.bin

# The Moon's the same way, a hundred kilobytes.
$(MOON): tools/gen_moon.py $(wildcard assets/moon/*.jpg) | $(BUILD)
	python3 tools/gen_moon.py $@ $(BUILD)/moon.bin

# And what there is to be seen past either end of the planets' calendar, four
# hundred.
$(DEEP): tools/gen_deep.py assets/deep/deep_worlds.webp | $(BUILD)
	python3 tools/gen_deep.py $@ $(BUILD)/deep.bin

src/ringtab.h: tools/gen_rings.py
	python3 tools/gen_rings.py $@

src/mechtab.h: tools/gen_mech.py
	python3 tools/gen_mech.py $@

src/nighttab.h: tools/gen_newyear.py
	python3 tools/gen_newyear.py $@

# Every file by itself, with a note of the headers it reads; fonts.S has the
# blobs in it.
$(BUILD)/host/%.c.o: %.c | src/earthtab.h src/ringtab.h src/mechtab.h src/startab.h src/sintab.h src/nighttab.h
	@mkdir -p $(@D)
	@echo "  $<"
	$(CC) $(CFLAGS) $(SAN) -MMD -MP -c $< -o $@

$(BUILD)/host/%.S.o: %.S $(BLOBS)
	@mkdir -p $(@D)
	$(CC) -c $< -o $@

$(BUILD)/host/earth.o $(BUILD)/host/moon.o $(BUILD)/host/deep.o: $(BUILD)/host/%.o: $(BUILD)/%.S
	@mkdir -p $(@D)
	$(CC) -c $< -o $@

src/earthtab.h: $(EARTH)

$(BUILD)/test_core: $(HOSTOBJ) $(BUILD)/host/tests/test_core.c.o
	$(CC) $(SAN) $^ -o $@ -lm

test: $(BUILD)/test_core
	./$(BUILD)/test_core

$(BUILD)/gen_sky: $(HOSTOBJ) $(BUILD)/host/tools/gen_sky.c.o
	$(CC) $(SAN) $^ -o $@ -lm

sky: $(BUILD)/gen_sky
	./$(BUILD)/gen_sky > $(BUILD)/skytab.h && cp $(BUILD)/skytab.h src/skytab.h

$(BUILD)/weirdclock_host: $(HOSTOBJ) $(BUILD)/host/host/main.c.o
	$(CC) $(SAN) $^ -o $@ -lm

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
GBASRC   := gba/crt0.s gba/main.c gba/faces.c gba/earth.c gba/planets.c gba/beyond.c gba/bubbles.c gba/aside.c gba/watches.c gba/agenda.c gba/ringing.c gba/help.c gba/sleep.c gba/power.c gba/parts.c gba/frame.c gba/stage.c \
            gba/sprites.c gba/clock.c gba/rtc.c gba/sound.c gba/chimes.c gba/sram.c gba/party.c gba/ballspin.s gba/orbspin.s
ROM      := $(BUILD)/weirdclock.gba
GBAFIX   := $(BUILD)/gbafix
GBAOBJ   := $(patsubst %,$(BUILD)/arm/%.o,$(GBASRC) $(CORE)) $(BUILD)/arm/earth.o $(BUILD)/arm/moon.o $(BUILD)/arm/deep.o

gba: $(ROM)

$(GBAFIX): tools/gbafix/gbafix.c | $(BUILD)
	$(CC) -O2 -w $< -o $@ -lm

$(BUILD)/arm/%.c.o: %.c | src/earthtab.h src/ringtab.h src/mechtab.h src/startab.h src/sintab.h src/nighttab.h
	@mkdir -p $(@D)
	@echo "  $< (arm)"
	$(ARMCC) $(ARMFLAGS) -MMD -MP -c $< -o $@

$(BUILD)/arm/%.S.o: %.S $(BLOBS)
	@mkdir -p $(@D)
	$(ARMCC) $(ARMFLAGS) -c $< -o $@

$(BUILD)/arm/%.s.o: %.s
	@mkdir -p $(@D)
	$(ARMCC) $(ARMFLAGS) -c $< -o $@

$(BUILD)/arm/earth.o $(BUILD)/arm/moon.o $(BUILD)/arm/deep.o: $(BUILD)/arm/%.o: $(BUILD)/%.S
	@mkdir -p $(@D)
	$(ARMCC) $(ARMFLAGS) -c $< -o $@

# The build's date goes into the ROM (gba/clock.c: where a clock with no RTC
# starts), so that one is compiled every time.
$(BUILD)/arm/gba/clock.c.o: FORCE

$(BUILD)/weirdclock.elf: $(GBAOBJ) gba/gba.ld
	$(ARMCC) $(ARMFLAGS) $(ARMLD) $(GBAOBJ) -o $@ -lm

$(ROM): $(BUILD)/weirdclock.elf $(GBAFIX)
	$(ARMCOPY) -O binary $< $@
	./$(GBAFIX) $@ -tWEIRDCLOCK -cCWCE -m00 >/dev/null
	@echo "Built $@ ($$(wc -c < $@) bytes)"

# ---- the ROM on the bench ------------------------------------------------

BENCH := $(BUILD)/bench

$(BENCH): tools/bench/bench.c | $(BUILD)
	$(CC) -O2 -Wall -D_GNU_SOURCE -include /usr/include/mgba/flags.h $< -lmgba -o $@

$(BUILD)/mksav: $(HOSTOBJ) $(BUILD)/host/tools/bench/mksav.c.o
	$(CC) $(SAN) $^ -o $@ -lm

shots: $(ROM) $(BENCH) $(BUILD)/mksav
	./tools/shots.sh $(ROM) $(BUILD)/shots

film: $(ROM) $(BENCH) $(BUILD)/mksav
	./tools/film.sh $(ROM) $(BUILD)/weirdclock.elf $(BUILD)/weirdclock.mp4
	SPEAK=en ./tools/film.sh $(ROM) $(BUILD)/weirdclock.elf $(BUILD)/weirdclock_en.mp4

pictures: $(ROM) $(BENCH) $(BUILD)/mksav
	./tools/pictures.sh $(ROM) capturas
	./tools/pictures.sh $(ROM) capturas/en en

measure: $(ROM) $(BENCH) $(BUILD)/mksav
	@./tools/bench/busy.sh $(ROM) & ./tools/bench/stack.sh $(ROM) $(BUILD)/weirdclock.elf & wait

wakes: $(ROM) $(BENCH) $(BUILD)/mksav
	./tools/bench/wakes.sh $(ROM)

FORCE:

-include $(patsubst %.o,%.d,$(HOSTOBJ) $(GBAOBJ)) $(BUILD)/host/tests/test_core.c.d $(BUILD)/host/host/main.c.d $(BUILD)/host/tools/gen_sky.c.d \
         $(BUILD)/host/tools/bench/mksav.c.d

clean:
	rm -r -f build
