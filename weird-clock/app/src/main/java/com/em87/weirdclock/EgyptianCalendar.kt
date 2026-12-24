package com.em87.weirdclock

/**
 * The Egyptian civil calendar, and the dates written in it.
 *
 * The hieroglyph date this dial used to draw was our own date with our own
 * numbers carved into it: day, month, year, in the Gregorian arrangement,
 * with the year counted back from a Christian epoch nobody in Egypt had
 * heard of. That is a transliteration, not a date, and the user was right
 * to call it out.
 *
 * A real one reads: *regnal year N, month M of season S, day D*, under the
 * king whose year it is. Four facts, and every one of them is different
 * from ours.
 *
 * **The year has 365 days and no leap day.** Twelve months of thirty days
 * in three seasons of four months, and five days over at the end — the
 * "days upon the year", which belonged to no month and on which five gods
 * were born. Because there is no leap day the civil year slips against the
 * sun by a day every four years, so 1 Thoth walks backwards through the
 * seasons and comes home after 1,460 years. Nobody fixed it for three
 * thousand years, which is not an oversight: a calendar that never changes
 * length is a calendar you can do arithmetic in, and Egyptian astronomers
 * kept using it long after Egypt stopped existing. Ptolemy computed in it.
 * Copernicus computed in it.
 *
 * **The seasons are the Nile's, not the sun's.** Akhet is the inundation,
 * Peret the coming-forth of the land from under the water, Shemu the
 * harvest. They were named when the calendar was young and the drift had
 * not started; a thousand years later Akhet fell in the spring and the
 * names went on meaning what they had always meant, which is its own small
 * comedy and is drawn here as it happened.
 *
 * **The year count belongs to the king.** There is no continuous era.
 * Year 30 is the thirtieth year of whoever is on the throne, and the count
 * starts again at 1 when he dies. So a date without a king is not a date,
 * and this one carries his name.
 *
 * The anchor is the Era of Nabonassar — 1 Thoth of year 1 falls on 26
 * February 747 BC in the Julian calendar — which is the standard peg for
 * this calendar and is the one Ptolemy's own tables are reckoned from. The
 * arithmetic from there is exact, because a 365-day year with no
 * exceptions is the easiest calendar there has ever been.
 *
 * What is *not* exact is the king list before 690 BC. Egyptian chronology
 * is a reconstruction: the New Kingdom is good to about a decade, the
 * Middle Kingdom to a few decades, and the Old Kingdom and before to a
 * century or worse. The years here are one published reckoning's — see
 * [kings] — and should be read as "about". What is right whatever the
 * century turns out to be is how a date is made: on which day the year of
 * a king goes up, and that nobody's goes on after him.
 */
object EgyptianCalendar {

    /**
     * The three seasons of the Nile: the flood, the land coming out from
     * under it, and the harvest.
     */
    enum class Season { AKHET, PERET, SHEMU }

    /**
     * One date, as a scribe would have set it down.
     *
     * [epagomenal] marks the five days at the end of the year that belong
     * to no month and no season. They are not a mistake or a remainder:
     * they are the birthdays of Osiris, Horus, Set, Isis and Nephthys, and
     * a date falling on one says so instead of naming a month.
     */
    data class Date(
        val regnalYear: Int,
        val king: King?,
        val season: Season?,
        val monthOfSeason: Int,
        val day: Int,
        val epagomenal: Boolean
    )

    /**
     * A king, by the name the books in English have for him.
     *
     * [from] is the first day a date is his, and [one] the first day of
     * his year one: the same day, but for the few who had been counting
     * before the country was theirs alone. Julian Day Numbers, both.
     * [one] is null for the kings from before years had numbers.
     */
    data class King(val name: String, val from: Int, val one: Int?)

    /** Days in the civil year: twelve thirties and five over. */
    const val YEAR_DAYS = 365

    /** Months in the year, and days in each of them. */
    const val MONTHS = 12
    const val MONTH_DAYS = 30

    /** The days upon the year, which belong to no month. */
    const val EPAGOMENAL = 5

    /**
     * 1 Thoth of year 1 of Nabonassar, as a Julian Day Number.
     *
     * 26 February 747 BC in the Julian calendar. The standard anchor for
     * this calendar and the one Ptolemy reckoned from, which is why it is
     * used here rather than a date closer to the dynasties: it is the peg
     * every published table of Egyptian dates is hung on, so a date this
     * produces can be checked against one.
     */
    const val NABONASSAR_JDN = 1_448_638

    /** The Julian Day Number of 1 January 1970, to get from one to the other. */
    private const val UNIX_EPOCH_JDN = 2_440_588

    /** The first of Thoth that a day comes after, or is. */
    private fun newYearBefore(jdn: Int): Int = jdn - Math.floorMod(jdn - NABONASSAR_JDN, YEAR_DAYS)

    /** The first day in a year BC that is the [n]th of the Egyptian year, 0 being 1 Thoth. */
    private fun dayIn(bc: Int, n: Int): Int {
        val january = AstroCalendar.jdnOfJulian(1 - bc, 1, 1).toInt()
        return january + Math.floorMod(NABONASSAR_JDN + n - january, YEAR_DAYS)
    }

    /**
     * A king of whom the books say only the year BC: his is the Egyptian
     * year that most of it falls in, and he starts with that. [counts] is
     * the year he counted from, for one who went on with another's count.
     */
    private fun about(name: String, bc: Int, counts: Int = bc): King {
        fun mostOf(year: Int) = newYearBefore(AstroCalendar.jdnOfJulian(1 - year, 7, 2).toInt())
        return King(name, mostOf(bc), mostOf(counts))
    }

    /** One from before years had numbers. */
    private fun unnumbered(name: String, bc: Int): King = about(name, bc).copy(one = null)

    /** One whose day is known: the [day]th of the [month]th month of a season, in a year BC. */
    private fun onDay(name: String, bc: Int, season: Season, month: Int, day: Int): King {
        val from = dayIn(bc, (season.ordinal * 4 + month - 1) * MONTH_DAYS + day - 1)
        return King(name, from, from)
    }

    /** One from the centuries the astronomers kept: from the New Year's day in a year BC, counting from the one in [counts]. */
    private fun canon(name: String, bc: Int, counts: Int = bc): King = King(name, dayIn(bc, 0), dayIn(counts, 0))

    /** From here on nobody who can be told, until the next. */
    private fun nobody(bc: Int): King = about("", bc)

    /**
     * The kings in the order they reigned, and the holes between them.
     *
     * The years are those of *The Oxford History of Ancient Egypt* (Shaw,
     * 2000), and all of them, because a king left out is his years given
     * to the one before: it is how the eighty-third year of Sobekneferu
     * came to be written here, who had not five. Where it gives no years,
     * or several kings at once in different cities, there is nobody: a day
     * with no year in front of it, which is what is known. Where two
     * reigned together it is the elder's count until he dies, and one who
     * only ever reigned beside another is not here.
     *
     * What is from somewhere else:
     *  - The First Dynasty, which Oxford does not divide, is by the
     *    radiocarbon of its tombs (Dee and others, *Proceedings of the
     *    Royal Society A* 469, 2013): each king from the middle of the
     *    years it gives him two chances in three of. Those years have no
     *    number because they had none: a year was called after what had
     *    happened in it.
     *  - The Third Dynasty starts with Djoser, whose seals are on the tomb
     *    of the last king of the Second. Nebka, whom Oxford has before
     *    him, may have come after, so his nineteen years are nobody's.
     *  - Ramesses X stops in his fourth year, where a papyrus in Turin has
     *    him stop (Demarée, *Rivista del Museo Egizio* 7, 2023). Oxford
     *    had given him nine, and whose the other five were is not known.
     *  - Shebitku comes before Shabaka, since somebody saw which of their
     *    two inscriptions on the quay at Karnak is cut over the other
     *    (Broekman, *Göttinger Miszellen* 251, 2017).
     *
     * **When the year goes up.** On New Year's day, the first of Thoth,
     * but not in the New Kingdom: there it was on the day the king had
     * taken the throne, so that is the day here for all of those it is
     * known of — from the annals at Karnak for Thutmose III, and from the
     * days off of the workmen who dug the tombs, for the kings called
     * Ramesses. From Cambyses on it is as Ptolemy the astronomer has it in
     * his canon of kings, which is right to the day.
     */
    private val turns: List<King> = listOf(
        // Early Dynastic.
        unnumbered("Djer", 3055),
        unnumbered("Djet", 2965),
        unnumbered("Merneith", 2931),
        unnumbered("Den", 2920),
        unnumbered("Anedjib", 2906),
        unnumbered("Semerkhet", 2902),
        unnumbered("Qa'a", 2896),
        // The First Dynasty lasted some 220 years, by the carbon. Of the
        // Second there are seven names and not one year.
        nobody(2865),
        // Old Kingdom: the pyramid builders. What they numbered was the
        // counts of the cattle, every other year or so; the books turn
        // those into years of the king, and so does this.
        about("Djoser", 2667),
        about("Sekhemkhet", 2648),
        about("Khaba", 2640),
        about("Huni", 2637),
        about("Sneferu", 2613),
        about("Khufu", 2589),
        about("Djedefre", 2566),
        about("Khafre", 2558),
        about("Menkaure", 2532),
        about("Shepseskaf", 2503),
        nobody(2498),
        about("Userkaf", 2494),
        about("Sahure", 2487),
        about("Neferirkare", 2475),
        about("Shepseskare", 2455),
        about("Neferefre", 2448),
        about("Nyuserre", 2445),
        about("Menkauhor", 2421),
        about("Djedkare", 2414),
        about("Unas", 2375),
        about("Teti", 2345),
        about("Userkare", 2323),
        about("Pepi I", 2321),
        about("Merenre", 2287),
        about("Pepi II", 2278),
        // First Intermediate Period, until there is one line again at
        // Thebes, which is the one that won.
        nobody(2184),
        about("Intef I", 2125),
        about("Intef II", 2112),
        about("Intef III", 2063),
        // Middle Kingdom.
        about("Mentuhotep II", 2055),
        about("Mentuhotep III", 2004),
        about("Mentuhotep IV", 1992),
        about("Amenemhat I", 1985),
        about("Senusret I", 1956),
        about("Amenemhat II", 1911),
        about("Senusret II", 1877),
        about("Senusret III", 1870),
        about("Amenemhat III", 1831),
        about("Amenemhat IV", 1786),
        about("Sobekneferu", 1777),
        // Second Intermediate Period: some seventy kings, the Hyksos and
        // the first of Thebes, on top of one another.
        nobody(1773),
        about("Kamose", 1555),
        // New Kingdom. Hatshepsut is left out on purpose: she and Thutmose
        // III were on the throne together and the regnal years were
        // counted by his reign throughout, so a list that switched to her
        // would restart a count that never restarted. And so is Smenkhkare,
        // of whom it is not known that he had one of his own.
        about("Ahmose I", 1550),
        about("Amenhotep I", 1525),
        about("Thutmose I", 1504),
        about("Thutmose II", 1492),
        onDay("Thutmose III", 1479, Season.SHEMU, 1, 4),
        // Beside his father since the first of the fourth month of the
        // flood of 1427, and alone from the day after he died.
        onDay("Amenhotep II", 1425, Season.PERET, 4, 1).copy(one = dayIn(1427, 3 * MONTH_DAYS)),
        about("Thutmose IV", 1400),
        about("Amenhotep III", 1390),
        about("Akhenaten", 1352),
        about("Tutankhamun", 1336),
        about("Ay", 1327),
        about("Horemheb", 1323),
        about("Ramesses I", 1295),
        about("Seti I", 1294),
        onDay("Ramesses II", 1279, Season.SHEMU, 3, 27),
        onDay("Merenptah", 1213, Season.AKHET, 2, 7),
        about("Amenmesse", 1203),
        about("Seti II", 1200),
        about("Siptah", 1194),
        // Who had ruled for the boy, and went on with his count.
        about("Twosret", 1188, counts = 1194),
        about("Setnakhte", 1186),
        onDay("Ramesses III", 1184, Season.SHEMU, 1, 26),
        onDay("Ramesses IV", 1153, Season.SHEMU, 3, 15),
        about("Ramesses V", 1147),
        about("Ramesses VI", 1143),
        about("Ramesses VII", 1136),
        about("Ramesses VIII", 1129),
        about("Ramesses IX", 1126),
        onDay("Ramesses X", 1108, Season.PERET, 1, 27),
        onDay("", 1104, Season.AKHET, 4, 1),
        onDay("Ramesses XI", 1099, Season.AKHET, 4, 1),
        // Third Intermediate Period, by the kings of Tanis, and the
        // Kushite kings.
        about("Smendes", 1069),
        about("Amenemnisu", 1043),
        about("Psusennes I", 1039),
        about("Amenemope", 991, counts = 993),
        about("Osochor", 984),
        about("Siamun", 978),
        about("Psusennes II", 959),
        about("Shoshenq I", 945),
        about("Osorkon I", 924),
        about("Takelot I", 889),
        about("Osorkon II", 874),
        about("Takelot II", 850),
        about("Shoshenq III", 825),
        about("Pami", 773),
        about("Shoshenq V", 767),
        about("Piye", 747),
        about("Shebitku", 714),
        about("Shabaka", 705),
        about("Taharqa", 690),
        // Late Period.
        about("Psamtik I", 664),
        about("Necho II", 610),
        about("Psamtik II", 595),
        about("Apries", 589),
        about("Amasis", 570),
        about("Psamtik III", 526),
        // The Persians, whose count was of their years in Persia.
        canon("Cambyses", 525, counts = 529),
        canon("Darius I", 521),
        canon("Xerxes I", 486),
        canon("Artaxerxes I", 465),
        canon("Darius II", 424),
        canon("Amyrtaeus", 404),
        canon("Nepherites I", 399),
        canon("Hakor", 393),
        canon("Nectanebo I", 380),
        canon("Teos", 362),
        canon("Nectanebo II", 360),
        canon("Artaxerxes III", 343, counts = 359),
        canon("Arses", 338),
        canon("Darius III", 336),
        // Macedonian and Ptolemaic. The calendar did not change with the
        // dynasty; Ptolemy III tried to add a leap day in 238 BC and the
        // priests ignored him, which is why it still had not one two
        // hundred years later.
        canon("Alexander", 332),
        canon("Philip III", 324),
        canon("Alexander IV", 317),
        canon("Ptolemy I", 305),
        canon("Ptolemy II", 285),
        canon("Ptolemy III", 247),
        canon("Ptolemy IV", 222),
        canon("Ptolemy V", 205),
        canon("Ptolemy VI", 181),
        // Who had been king once before, with his brother, and counted
        // from then; and the two who drove each other out.
        canon("Ptolemy VIII", 146, counts = 170),
        canon("Ptolemy IX", 117),
        canon("Ptolemy X", 107, counts = 114),
        canon("Ptolemy IX", 88, counts = 117),
        canon("Ptolemy XII", 81),
        canon("Cleopatra VII", 52),
        // And Rome, which finally did fix the leap day: from 25 BC Egypt
        // kept an "Alexandrian" year with one, and the old wandering year
        // went on beside it in the astronomers' tables.
        canon("Augustus", 30)
    )

    /** The kings, without the holes. */
    val kings: List<King> = turns.filter { it.name.isNotEmpty() }

    /** Whose a day is, or null if nobody can say. */
    private fun kingOn(jdn: Int): King? = turns.lastOrNull { it.from <= jdn }?.takeIf { it.name.isNotEmpty() }

    /** Memphis, and how far under its horizon the Sun is when a day begins: see [dayAt]. */
    private const val LATITUDE = 29.85
    private const val LONGITUDE = 31.25
    private const val FIRST_LIGHT = -12.0

    /**
     * Which day it is there at an instant, in days since 1970 by their
     * daylight. Theirs began at dawn, before the Sun was up, as most of
     * those who have worked on it hold (Metropolitan Museum, *Telling Time in
     * Ancient Egypt*); there are some for sunrise. So what is left of a night
     * after our midnight is the day before's yet. "Que en el planetario el
     * día empiece al amanecer en Egipto."
     *
     * Nobody says how much light is a dawn. Here it is when the edge of the
     * land can be told from the sky, with the Sun twelve degrees under it: soon
     * enough for what was looked for in the dawn to belong to the day it
     * began — Sothis come back, see [sothicDayOfYear], and the old Moon gone,
     * which was the first of the Moon's month. And it is Memphis's, as the
     * star's return is.
     */
    fun dayAt(atMs: Long): Int {
        val there = atMs + (LONGITUDE / 360.0 * CivilDays.DAY_MS).toLong()
        val day = Math.floorDiv(there, CivilDays.DAY_MS).toInt()
        val afternoon = Math.floorMod(there, CivilDays.DAY_MS) >= CivilDays.DAY_MS / 2
        return if (afternoon || SolarTime.position(LATITUDE, LONGITUDE, atMs).altitudeDeg >= FIRST_LIGHT) day else day - 1
    }

    /** Which day of the civil year a day since 1970 is, 0 being 1 Thoth. */
    fun dayOfYearOn(day: Int): Int = Math.floorMod(day + UNIX_EPOCH_JDN - NABONASSAR_JDN, YEAR_DAYS)

    /**
     * The date of a day since 1970 — which one it is there at an instant,
     * see [dayAt].
     *
     * The whole conversion is one division, because a calendar of 365 days
     * with no exceptions has nothing else in it. The awkward part is the
     * signs: every date this is asked for is thousands of years before the
     * epoch, so the day count is negative and an ordinary division would
     * round the wrong way at every year boundary — [Math.floorDiv] and
     * [Math.floorMod] rather than `/` and `%`.
     */
    fun dateOf(day: Int): Date {
        val jdn = day + UNIX_EPOCH_JDN
        val dayOfYear = dayOfYearOn(day)
        val king = kingOn(jdn)
        // The day he is king is in his year one, and every 365 days it is
        // another: from a first of Thoth that is New Year's day, and from
        // any other the day he took the throne.
        val regnal = king?.one?.let { Math.floorDiv(jdn - it, YEAR_DAYS) + 1 } ?: 0
        if (dayOfYear >= MONTHS * MONTH_DAYS) {
            return Date(
                regnalYear = regnal,
                king = king,
                season = null,
                monthOfSeason = 0,
                day = dayOfYear - MONTHS * MONTH_DAYS + 1,
                epagomenal = true
            )
        }
        val month = dayOfYear / MONTH_DAYS
        return Date(
            regnalYear = regnal,
            king = king,
            season = Season.entries[month / 4],
            monthOfSeason = month % 4 + 1,
            day = dayOfYear % MONTH_DAYS + 1,
            epagomenal = false
        )
    }

    /**
     * The year the rising of Sothis fell on 1 Thoth, and the day it was.
     *
     * AD 139, the 20th of July, and it is the one hard peg this whole
     * calendar has. Censorinus wrote in 238 that the two had coincided a
     * hundred years earlier, and because the civil year loses a day every
     * four years against the star, that one coincidence fixes where the
     * rising falls in the civil year for every other year there has ever
     * been.
     */
    private const val SOTHIC_YEAR = 139
    private const val SOTHIC_JDN = 1_772_028

    /**
     * From one rising to the next, in days, by the star as it is seen from
     * Memphis: a hair over the Julian year, so that the day in July goes
     * from the 17th to the 20th in three thousand years.
     */
    private const val SOTHIC_DAYS = 365.2506

    /**
     * Which day of the civil year the star Sothis rises on, in a given
     * year — 0 being 1 Thoth.
     *
     * Sopdet to the Egyptians, Sirius to us: the brightest star in the
     * sky, which spends seventy days each year too near the sun to be
     * seen and then comes back, rising in the east a few minutes before
     * dawn. That morning was the Egyptian new year — *wepet renpet*, the
     * opening of the year — and it arrived within days of the Nile's
     * flood, which is the whole reason anybody was watching.
     *
     * It is the one astronomical event Egypt genuinely wrote down, over
     * and over, for three thousand years. There is no certain Egyptian
     * record of a solar eclipse at all, which is a strange and famous
     * hole in the record of a civilisation that watched the sky as
     * carefully as this one did.
     *
     * The arithmetic is the star's own year, counted from Censorinus. The
     * civil calendar loses a day against the star every four years, so the
     * rising walks forward through the civil year at that rate and comes
     * home after some 1,460 of them. The decree of Canopus is the check: it
     * has it on the first of Payni in 238 BC, and so has this.
     */
    fun sothicDayOfYear(civilYear: Int): Int {
        // A tenth of a day over, or the first day of all would be a hair
        // from being the one before.
        val rises = SOTHIC_JDN + Math.floor(0.1 + (civilYear - SOTHIC_YEAR) * SOTHIC_DAYS).toInt()
        return Math.floorMod(rises - NABONASSAR_JDN, YEAR_DAYS)
    }

    /** Which day of the civil year a date falls on, 0 being 1 Thoth. */
    fun dayOfYear(date: Date): Int = if (date.epagomenal) {
        MONTHS * MONTH_DAYS + date.day - 1
    } else {
        (
            (date.season?.ordinal ?: 0) * 4 + date.monthOfSeason - 1
            ) * MONTH_DAYS + date.day - 1
    }

    /** Whether Sothis rises on this date, opening the year. */
    fun isSothicRising(date: Date, civilYear: Int): Boolean =
        dayOfYear(date) == sothicDayOfYear(civilYear)
}
