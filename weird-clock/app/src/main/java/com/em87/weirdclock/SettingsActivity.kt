package com.em87.weirdclock

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.appbar.MaterialToolbar

class SettingsActivity : AppCompatActivity() {

    companion object {
        /**
         * The face on the clock's screen, which the settings are about.
         *
         * The stored one unless a widget has lent another for the visit —
         * see [MainActivity.EXTRA_SHOW_FACE]. Come in by the globe's widget
         * on a phone that keeps a dial, and the settings were the dial's.
         */
        const val EXTRA_FACE = "extra_settings_face"

        /** Whether to open on the works of the future, for somebody who has just been told of one — see [FutureCatalogue]. */
        const val EXTRA_WORKS = "extra_settings_works"

        /**
         * How far a row that hangs off another one is drawn in.
         *
         * Enough to be seen without being read as a different list — the
         * point is that "Bell style" belongs to "Hourly bells", not that it
         * is somewhere else entirely.
         */
        const val NESTED_INDENT_DP = 24f
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        SystemChrome.paint(this)
        // The toolbar carries the status bar on its shoulders; the list
        // below it keeps clear of the gesture bar.
        SystemChrome.padForBars(findViewById(R.id.settings_root), bottom = false)
        SystemChrome.padForBars(findViewById(R.id.settings_container), top = false)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener {
            if (!supportFragmentManager.popBackStackImmediate()) finish()
        }

        supportFragmentManager.addOnBackStackChangedListener { invalidateMenu() }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(
                    R.id.settings_container,
                    if (intent.getBooleanExtra(EXTRA_WORKS, false)) FutureCatalogueFragment() else RootSettingsFragment()
                )
                .commit()
        }
    }

    /** The face a widget has lent the clock's screen for this visit, or null — see [EXTRA_FACE]. */
    private fun lent(): Face? =
        intent.getStringExtra(EXTRA_FACE)?.let { key -> Face.entries.firstOrNull { it.key == key } }

    /**
     * The help for the gestures — see [GesturesFragment]. On the bar, over
     * every one of these pages, and not a row of the first of them: what
     * nobody knows is there has to be in sight and not looked for, and the
     * order of the rows is one that was asked for.
     */
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.settings, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_gestures)?.isVisible =
            supportFragmentManager.findFragmentById(R.id.settings_container) !is GesturesFragment
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != R.id.action_gestures) return super.onOptionsItemSelected(item)
        val face = lent() ?: Face.of(PreferenceManager.getDefaultSharedPreferences(this))
        supportFragmentManager.beginTransaction()
            .replace(R.id.settings_container, GesturesFragment.about(face))
            .addToBackStack(null)
            .commit()
        return true
    }

    /**
     * The widgets are repainted when the app is left, and this is one of
     * the two doors out of it.
     *
     * The clock's screen used to repaint them on the way *into* the
     * settings — before anything here had been changed, and with every
     * widget's drawing between the tap and this screen appearing — and
     * nothing repainted them on the way out through here, so a theme
     * changed and then the home button pressed left the widgets as they
     * were until their next tick. Going back to the clock is not leaving:
     * that screen repaints them when it is left in its turn. Nor is this
     * screen being built again around a new face.
     */
    override fun onStop() {
        super.onStop()
        if (isFinishing || isChangingConfigurations) return
        ClockWidgetProvider.refreshAll(this)
        ClockWidgetProvider.scheduleSkyTick(this)
        HourglassWidgetProvider.refreshAll(this)
    }


    /**
     * A preference screen, with the two things every one of them needs.
     *
     * [follows] is the conditional-row rule: a row whose answer only means
     * something once another row is switched on is not shown until it is.
     * [go] is the way down, which every screen now uses to reach every
     * other, because the screens are a fan and no longer a ladder.
     */
    abstract class Screen : PreferenceFragmentCompat() {

        /**
         * Shows [children] only while the switch at [parent] is on.
         *
         * All of them in one call, and not one call each, because a
         * preference has room for exactly one change listener: asking twice
         * about the same switch quietly threw the first answer away. Which
         * is what happened — the second hand had two refinements under it,
         * and turning the hand off hid the second one and left the first
         * sitting there smoothing a hand that was no longer drawn.
         */
        protected fun follows(parent: String, vararg children: String) {
            nest(parent, children)
            val rows = children.mapNotNull { findPreference<Preference>(it) }
            val on = findPreference<SwitchPreferenceCompat>(parent)
            fun apply(visible: Boolean) { rows.forEach { it.isVisible = visible } }
            apply(on?.isChecked == true)
            on?.setOnPreferenceChangeListener { _, newValue ->
                apply(newValue == true)
                true
            }
        }

        /**
         * The same, but a row deep: each key is shown only while every
         * switch above it in the list is on.
         *
         * Two [follows] calls cannot do this. `follows(a, b)` then
         * `follows(b, c)` leaves `c` showing whenever `b` is on — even with
         * `a` off and `b` itself hidden, so the page ends with a row
         * indented under nothing. And putting `c` in both calls does not
         * fix it either: the second call decides, and it is the one that
         * does not know about `a`.
         *
         * Each switch still gets exactly one listener, which is the rule
         * this whole mechanism exists to keep.
         */
        protected fun followsChain(vararg keys: String) {
            for (i in 1 until keys.size) nested[keys[i]] = i
            val switches = keys.map { findPreference<SwitchPreferenceCompat>(it) }

            // [changed] is the switch being answered right now: its stored
            // value is still the old one while the listener runs, so it is
            // read from the answer instead.
            fun apply(changed: Int, to: Boolean) {
                var on = true
                for (i in keys.indices) {
                    if (i > 0) findPreference<Preference>(keys[i])?.isVisible = on
                    on = on && (if (i == changed) to else switches[i]?.isChecked == true)
                }
            }
            apply(-1, false)
            for (i in 0 until keys.size - 1) {
                switches[i]?.setOnPreferenceChangeListener { _, newValue ->
                    apply(i, newValue == true)
                    true
                }
            }
        }

        /**
         * The rows that hang off another row, and how deep, so each is
         * drawn that many steps in.
         *
         * Registered by [follows], [followsChain] and [visibleWhen] rather
         * than listed anywhere: hanging off a switch and being drawn as
         * though you do are the same fact, and two lists of it would be
         * two lists to keep in step.
         *
         * A depth rather than a yes-or-no, because a row two deep drawn at
         * one step in is a row that claims to belong to the wrong parent.
         * The comets hang off the solar system, which hangs off the sky
         * token, and level with the solar system they read as a second
         * thing the sky token governs.
         */
        private val nested = HashMap<String, Int>()

        /** How deep the row at [key] hangs, zero if it hangs off nothing. */
        private fun depthOf(key: String): Int = nested[key] ?: 0

        /** Records [children] as hanging one step below [parent]. */
        private fun nest(parent: String, children: Array<out String>) {
            val below = depthOf(parent) + 1
            for (child in children) nested[child] = maxOf(depthOf(child), below)
        }

        /**
         * The step itself.
         *
         * An inset on the row as the list lays it out. Two other ways were
         * tried and rejected: the attribute that reserves room for an icon,
         * which this theme grants to every row already so it changed
         * nothing at all, and a subclass of the preference adapter, which
         * is library-private and rightly refused. This is the public way
         * and the only one of the three that moves anything.
         */
        override fun onCreateRecyclerView(
            inflater: android.view.LayoutInflater,
            parent: android.view.ViewGroup,
            savedInstanceState: Bundle?
        ): androidx.recyclerview.widget.RecyclerView {
            val list = super.onCreateRecyclerView(inflater, parent, savedInstanceState)
            val step = (NESTED_INDENT_DP * resources.displayMetrics.density).toInt()
            list.addItemDecoration(object :
                androidx.recyclerview.widget.RecyclerView.ItemDecoration() {
                override fun getItemOffsets(
                    outRect: android.graphics.Rect,
                    view: android.view.View,
                    recycler: androidx.recyclerview.widget.RecyclerView,
                    state: androidx.recyclerview.widget.RecyclerView.State
                ) {
                    // By title, because the adapter that could name the row
                    // outright is library-private. Every row's title is its
                    // own on these screens.
                    val title = view.findViewById<android.widget.TextView>(android.R.id.title)
                    outRect.left = step * (nestedTitles()[title?.text?.toString()] ?: 0)
                }
            })
            // And the fading, done as each row arrives rather than once at
            // the start: the rows are recycled, so there is no moment at
            // which they all exist to be painted.
            list.addOnChildAttachStateChangeListener(
                object : androidx.recyclerview.widget.RecyclerView.OnChildAttachStateChangeListener {
                    override fun onChildViewAttachedToWindow(view: android.view.View) {
                        paintFaded(view)
                        letItFinish(view)
                    }

                    override fun onChildViewDetachedFromWindow(view: android.view.View) = Unit
                }
            )
            return list
        }

        /**
         * Lets a summary run to the end of its last sentence.
         *
         * AndroidX stops one at ten lines and does not ellipsise the
         * eleventh — it clips it, mid-word, behind a scroll bar that a
         * settings list will not let anybody drag. Ten lines is a sensible
         * cap for an app whose summaries are labels. It is the wrong one
         * here, where they are how the app explains itself and several of
         * them are a paragraph on purpose.
         *
         * Found on the row that could least afford it. *Hand shadows*
         * carries an extra sentence while the phone has no location fix,
         * which took it to eleven lines and cut it at "It will use yours
         * once the dial has" — and a phone with no fix yet is a first run,
         * the only time that sentence is ever shown at all.
         *
         * No cap at all, where for a while there was one of sixteen: a
         * phone whose letters are set large needs more lines for the same
         * words, and a phone full of pictures has more of them to say. How
         * much a row may say is held in the writing of it, by
         * [RowFitTest].
         */
        private fun letItFinish(view: android.view.View) {
            view.findViewById<android.widget.TextView>(android.R.id.summary)?.maxLines = Int.MAX_VALUE
        }

        /** What the nested rows are called, and how deep — titles are how
         *  a row is known here, the adapter that could name it outright
         *  being library-private. */
        private fun nestedTitles(): Map<String, Int> =
            nested.mapNotNull { (key, depth) ->
                findPreference<Preference>(key)?.title?.toString()?.let { it to depth }
            }.toMap()

        /**
         * The rows drawn faded because the switch that gives them their
         * effect is off, and which switch that is.
         *
         * Different from [follows] on purpose, and the difference is what
         * the row is for. A row that is hidden until its parent is on keeps
         * the list short, which is right when the parent is on the same
         * screen and one thumb-length away. It is wrong when the parent is
         * two screens away: the bells' settings would simply not be on the
         * advanced page at all, and somebody who came looking for them
         * would conclude the app had lost them.
         *
         * So they stay, faded, and still work. Setting them up with the
         * bells switched off and turning the bells on afterwards is a
         * perfectly ordinary thing to want to do, and a disabled row would
         * refuse it — which is why this fades rather than disabling.
         *
         * And they are *not* drawn a step in, unlike the rows that hang off
         * a switch on their own page. An indent is a claim about the row
         * above: it says "I belong to that one". With the parent two
         * screens away there is no row above to belong to, so the indent
         * pointed at whatever happened to be there — the night hours
         * reading as a refinement of the hand shadows, a whole category
         * shunted right for no reason a reader could see. The fading is
         * what says these are waiting on something; it does not need the
         * step, and the step was saying something false.
         */
        private val dimmedBy = HashMap<String, () -> Boolean>()

        /** How faded a row whose switch is off is drawn. */
        private val fadedAlpha = 0.45f

        /**
         * Draws [children] faded whenever the preference at [parent] is
         * off, wherever that preference lives, without taking them away
         * and without making them unusable.
         */
        protected fun dimmedWhen(parent: String, vararg children: String) {
            for (child in children) {
                dimmedBy[child] = {
                    preferenceManager.sharedPreferences?.getBoolean(parent, false) == true
                }
            }
        }

        /**
         * The same, for a row whose effect depends on something that is not
         * a switch.
         *
         * The weekday is the case that needed it. It is a real question on
         * three of the four alphabets and an impossible one on the fourth:
         * the panel writes its date on a rail of Rome's module, and Rome's
         * module has eight letters in it — none of the Latin day names fit
         * inside I, V, X, L, C, D, M and N. So the row cannot be answered
         * while that script is chosen, and a switch that is drawn, tapped
         * and ignored is the thing this app keeps having to go back and
         * remove.
         */
        protected fun dimmedUnless(child: String, bright: () -> Boolean) {
            dimmedBy[child] = bright
        }


        /** Whether the clock's time goes by as everybody's does, and not faster or slower. */
        protected fun timeAtItsPace(): Boolean =
            preferenceManager.sharedPreferences?.getInt(Prefs.TIME_SPEED, 100) == 100

        /** Which faded rows are called what, and what each is waiting on. */
        private fun dimmedTitles(): Map<String, () -> Boolean> =
            dimmedBy.mapNotNull { (key, bright) ->
                findPreference<Preference>(key)?.title?.toString()?.let { it to bright }
            }.toMap()

        /**
         * Fades a row as it comes on screen, or restores it.
         *
         * Both halves matter: the list recycles its rows, so a view that
         * carried a faded row a moment ago will carry an ordinary one next,
         * and a version that only ever faded would leave grey rows
         * scattered down the page.
         */
        private fun paintFaded(view: android.view.View) {
            val title = view.findViewById<android.widget.TextView>(android.R.id.title)
                ?.text?.toString()
            val bright = dimmedTitles()[title]
            if (bright == null) {
                view.alpha = 1f
                return
            }
            view.alpha = if (bright()) 1f else fadedAlpha
        }

        /**
         * Takes off this screen every row the chosen face has no use for.
         *
         * Called by each screen before it does anything else, so the rest
         * of a screen's set-up — the nesting, the fading, the conditional
         * rows — only ever sees rows that are really there. A row removed
         * here is gone rather than hidden: it is not a thing you might want
         * later, it is a question this clock cannot be asked. There is no
         * minute hand on a screenful of digits to switch off.
         *
         * The rule lives in [FaceOptions] and not here, and defaults to
         * "both", so a third face means revisiting one table.
         */
        protected fun keepOnlyFor(face: Face) {
            val screen = preferenceScreen ?: return
            val doomed = ArrayList<Preference>()
            fun walk(group: androidx.preference.PreferenceGroup) {
                for (i in 0 until group.preferenceCount) {
                    val row = group.getPreference(i)
                    if (row is androidx.preference.PreferenceGroup) walk(row)
                    val key = row.key
                    if (key != null && !FaceOptions.shows(face, key)) doomed += row
                }
            }
            walk(screen)
            for (row in doomed) row.parent?.removePreference(row)
            // And a category left with nothing in it is a heading over a
            // hole, so it goes too.
            val empty = ArrayList<androidx.preference.PreferenceGroup>()
            for (i in 0 until screen.preferenceCount) {
                val row = screen.getPreference(i)
                if (row is androidx.preference.PreferenceGroup && row.preferenceCount == 0 &&
                    row.title?.isNotEmpty() == true
                ) {
                    empty += row
                }
            }
            for (row in empty) screen.removePreference(row)
            // The rows that ask the same question on both faces answer to
            // different names on each.
            for (i in 0 until screen.preferenceCount) renameFor(face, screen.getPreference(i))
        }

        private fun renameFor(face: Face, row: Preference) {
            if (row is androidx.preference.PreferenceGroup) {
                for (i in 0 until row.preferenceCount) renameFor(face, row.getPreference(i))
            }
            val key = row.key ?: return
            FaceOptions.titleFor(face, key)?.let { row.setTitle(it) }
            FaceOptions.summaryFor(face, key)?.let { row.setSummary(it) }
        }

        /**
         * The face this app is wearing, for the screens to build against:
         * the one on the clock's screen, which a widget may have lent —
         * see [EXTRA_FACE] — and otherwise the one stored.
         */
        protected fun face(): Face {
            (activity as? SettingsActivity)?.lent()?.let { return it }
            val prefs = preferenceManager.sharedPreferences ?: return Face.ANALOG
            return Face.of(prefs)
        }

        /** What the hours are struck on, on the face these settings are about. */
        protected fun bellStyle(): String? {
            val prefs = preferenceManager.sharedPreferences ?: return null
            return Prefs.bellStyle(prefs, face())
        }

        /** For the tests: that. */
        internal fun bellStyleForTest(): String? = bellStyle()

        /**
         * A player for the sounds a screen makes — the loudness sliders,
         * heard at where they are put, and the bells' own row — made the
         * first time one is wanted.
         */
        private var sounder: ChimePlayer? = null

        private fun sounder(): ChimePlayer = sounder ?: ChimePlayer().also {
            it.prepareTick(requireContext())
            sounder = it
        }

        /** For the tests: what the bells' row last played. */
        internal var pealTestedForTest: Bells.Peal? = null
            private set

        /**
         * The row that lets the bells be heard, on whichever screen it is.
         *
         * "Test the bells no suena." It moved to the second screen with
         * the bells' other rows, and what it did when pressed stayed on the
         * first, in that screen's list of rows it answers — so pressed
         * where it is, it was nobody's, and did nothing. Answered here, it
         * is every screen's.
         */
        override fun onPreferenceTreeClick(preference: Preference): Boolean {
            if (preference.key == Prefs.TEST_BELLS) {
                playTestBells()
                return true
            }
            // To the sky, which sets out as soon as it is there to be seen.
            if (preference.key == Prefs.ALL_OF_TIME) {
                MainActivity.allOfTimeAsked = true
                startActivity(MainActivity.door(requireContext()))
                return true
            }
            // To the clock, which does it as soon as it is looked at. One
            // whose time runs at its own pace has none of it to rehearse.
            if (preference.key == Prefs.NEW_YEAR_REHEARSE) {
                if (!timeAtItsPace()) {
                    android.widget.Toast.makeText(
                        requireContext(), R.string.new_year_at_its_pace, android.widget.Toast.LENGTH_LONG
                    ).show()
                    return true
                }
                MainActivity.rehearsalAsked = true
                startActivity(MainActivity.door(requireContext()))
                return true
            }
            return super.onPreferenceTreeClick(preference)
        }

        /**
         * Plays a sample of whatever bell style is currently selected.
         *
         * This was the third copy of the striking rule, and the one most
         * likely to drift: adding a style meant remembering that the button
         * which exists to let you hear it also needed telling, or it would
         * cheerfully play the previous style instead.
         */
        private fun playTestBells() {
            val peal = Bells.sample(bellStyle() ?: return)
            pealTestedForTest = peal
            sounder().play(peal)
        }

        /** For the tests: the level a loudness slider was last heard at. */
        internal var heardAtForTest: Float = -1f
            private set

        /** For the tests: the player the screen's sounds are made on, once there is one. */
        internal fun sounderForTest(): ChimePlayer? = sounder

        /**
         * Lets the loudness slider at [key] be heard as it is moved: its own
         * sound, played by [sound] at the level that position is — see
         * [Ticker.volume].
         */
        protected fun heardWhenMoved(key: String, sound: (ChimePlayer, Float) -> Unit) {
            findPreference<androidx.preference.SeekBarPreference>(key)?.let { row ->
                row.updatesContinuously = false
                row.setOnPreferenceChangeListener { _, value ->
                    val level = Ticker.volume((value as? Int) ?: return@setOnPreferenceChangeListener true, night = false)
                    heardAtForTest = level
                    sound(sounder(), level)
                    true
                }
            }
        }

        override fun onDestroy() {
            sounder?.release()
            sounder = null
            planets?.release()
            planets = null
            super.onDestroy()
        }

        /** And the planets, for their own slider: they are not a sound of the clock's player's. */
        private var planets: SkySinger? = null

        protected fun planetsHeard(level: Float) {
            // Asked from the thread that sings, which may outlast this screen.
            val phone = requireContext().applicationContext
            val heard = planets ?: SkySinger({ OnTheLine.now(phone) }).also { planets = it }
            heard.volume = level
            heard.sample()
        }

        /** For the tests: those. */
        internal fun planetsForTest(): SkySinger? = planets

        /** For the tests: paints one row as the list would when it arrives. */
        internal fun paintRowForTest(view: android.view.View) = paintFaded(view)

        /** For the tests: whether the row at [key] is one drawn faded just now. */
        internal fun waitingForTest(key: String): Boolean = dimmedBy[key]?.let { !it() } ?: false

        /**
         * Shows [children] only while the preference [key] is on, wherever
         * that preference lives.
         *
         * The sibling version above needs both rows on one screen, because
         * that is all `android:dependency` and a change listener can see.
         * This one reads the stored value instead, for the case where the
         * switch and the question it governs belong on different screens —
         * whether the dial shows a date at all is something you decide once
         * and forget, and how it is written is a decision for the screen
         * where the rest of the dial's spelling lives.
         */
        protected fun visibleWhen(key: String, vararg children: String) {
            nest(key, children)
            val on = preferenceManager.sharedPreferences?.getBoolean(key, false) == true
            children.forEach { findPreference<Preference>(it)?.isVisible = on }
        }

        /**
         * What the bar at the top says this screen is.
         *
         * Every screen said "Settings", which is true of all three and
         * useful about none: two taps down there is no way to tell the
         * advanced page from the too-advanced one except by recognising a
         * row on it. The default stays for the first screen, where it is
         * the right answer.
         */
        open fun titleRes(): Int = R.string.settings_title

        override fun onStart() {
            super.onStart()
            (activity as? androidx.appcompat.app.AppCompatActivity)
                ?.supportActionBar?.setTitle(titleRes())
        }

        protected fun go(screen: PreferenceFragmentCompat) {
            parentFragmentManager.beginTransaction()
                .replace(R.id.settings_container, screen)
                .addToBackStack(null)
                .commit()
        }

        /**
         * Month and day only: a birthday repeats, so the year it first
         * happened is not what the calendar needs — and asking for it makes
         * the field feel like an identity form rather than a date to mark.
         */
        protected fun showBirthdayDialog() {
            val stored = preferenceManager.sharedPreferences?.getInt(Prefs.BIRTHDAY, 0) ?: 0
            val cal = java.util.Calendar.getInstance()
            if (stored != 0) {
                cal.set(java.util.Calendar.MONTH, stored / 100 - 1)
                cal.set(java.util.Calendar.DAY_OF_MONTH, stored % 100)
            }
            // A leap year, so 29 February can be picked at all.
            val picker = android.app.DatePickerDialog(
                requireContext(),
                { _, _, month, day ->
                    preferenceManager.sharedPreferences?.edit()
                        ?.putInt(Prefs.BIRTHDAY, (month + 1) * 100 + day)?.apply()
                    updateBirthdaySummary()
                },
                2024, cal.get(java.util.Calendar.MONTH),
                cal.get(java.util.Calendar.DAY_OF_MONTH)
            )
            picker.setButton(
                android.app.DatePickerDialog.BUTTON_NEUTRAL,
                getString(R.string.pref_birthday_clear)
            ) { _, _ ->
                preferenceManager.sharedPreferences?.edit()?.remove(Prefs.BIRTHDAY)?.apply()
                updateBirthdaySummary()
            }
            picker.show()
        }

        /**
         * The birthday row reads back the date it holds, because a settings
         * row that says only "Birthday" gives no way to check what the app
         * thinks yours is.
         */
        protected fun updateBirthdaySummary() {
            val pref = findPreference<Preference>(Prefs.BIRTHDAY) ?: return
            val stored = preferenceManager.sharedPreferences?.getInt(Prefs.BIRTHDAY, 0) ?: 0
            pref.summary = if (stored == 0) {
                getString(R.string.pref_birthday_summary)
            } else {
                val cal = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.MONTH, stored / 100 - 1)
                    set(java.util.Calendar.DAY_OF_MONTH, stored % 100)
                }
                java.text.SimpleDateFormat("d MMMM", java.util.Locale.getDefault())
                    .format(cal.time)
            }
        }
    }

    /** The simple menu: only what the average user comes looking for. */
    class RootSettingsFragment : Screen() {

        /** Taps so far on the version row. Seven opens the clock behind it — see [ElectronActivity]. */
        private var versionTaps = 0

        /**
         * The backup file, written and read wherever the user keeps files.
         *
         * Through the document picker rather than to a folder of our own:
         * it needs no permission, works on every version the app supports,
         * and — the point of the whole exercise — lands somewhere that
         * survives the app being uninstalled.
         */
        private val exportLauncher = registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri -> if (uri != null) writeBackup(uri) }

        private val importLauncher = registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri -> if (uri != null) readBackup(uri) }

        private fun writeBackup(uri: Uri) {
            val ok = try {
                requireContext().contentResolver.openOutputStream(uri)?.use {
                    it.write(Backup.export(requireContext()).toByteArray())
                } != null
            } catch (e: java.io.IOException) {
                false
            } catch (e: SecurityException) {
                false
            }
            Toast.makeText(
                requireContext(),
                if (ok) R.string.backup_saved else R.string.backup_failed,
                Toast.LENGTH_SHORT
            ).show()
        }

        private fun readBackup(uri: Uri) {
            val text = try {
                requireContext().contentResolver.openInputStream(uri)
                    ?.use { it.readBytes().toString(Charsets.UTF_8) }
            } catch (e: java.io.IOException) {
                null
            } catch (e: SecurityException) {
                null
            }
            val restored = text?.let { Backup.import(requireContext(), it) }
            if (restored == null) {
                Toast.makeText(requireContext(), R.string.backup_unreadable, Toast.LENGTH_LONG)
                    .show()
                return
            }
            // Every alarm in the restored file needs its place in the
            // system's alarm queue back; the queue is not ours and knew
            // nothing about the restore.
            AlarmScheduler.update(requireContext())
            Toast.makeText(
                requireContext(),
                getString(R.string.backup_restored, restored.alarms, restored.reminders),
                Toast.LENGTH_LONG
            ).show()
            // The settings screen is now showing values that no longer
            // exist, and so is the clock behind it. Start again from the
            // restored file rather than write the stale ones back over it.
            requireActivity().finishAffinity()
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.root_preferences, rootKey)
            keepOnlyFor(face())
            // The day of the week, which one of the numerals cannot write.
            // The panel's date is a rail of Rome's module, Rome's module
            // has eight letters in it, and every Latin day name wants one
            // it has not got — see [CometPanel.rails].
            //
            // Registered here and not beside the numerals it depends on,
            // which is two screens away: the fading is looked up on the
            // screen the *row* is on, so a rule written next to its cause
            // rather than next to its effect never fires at all. It was,
            // for one build.
            dimmedUnless(Prefs.SHOW_WEEKDAY) {
                preferenceManager.sharedPreferences?.let {
                    DigitStyle.of(it) != DigitStyle.COMET
                } ?: true
            }
            // A typeface is a question for the mechanisms made of type.
            // Bars have none: the row waits, faded, for a mechanism that
            // prints.
            dimmedUnless(Prefs.DIGIT_FONT) {
                preferenceManager.sharedPreferences?.let {
                    DigitLook.printed(DigitStyle.of(it))
                } ?: true
            }
            // Switched off, the sky it was told of goes with it: what the
            // weather was doing says where the phone was.
            findPreference<SwitchPreferenceCompat>(Prefs.WEATHER)?.setOnPreferenceChangeListener { _, on ->
                if (on == false) WeatherStore.forget(requireContext())
                true
            }
            // The planets' loudness, under them and heard as it is moved.
            follows(Prefs.SKY_SONG, Prefs.SKY_SONG_VOLUME)
            heardWhenMoved(Prefs.SKY_SONG_VOLUME) { _, level -> planetsHeard(level) }
            // The paint is a question while there is any, and what each
            // one does, which is all there is to choose by, is said under
            // the row for the one chosen.
            follows(Prefs.LUME, Prefs.LUME_PAINT)
            findPreference<ListPreference>(Prefs.LUME_PAINT)?.let { row ->
                fun tell(key: String?) {
                    row.summary = getString(
                        when (LumePaint.of(key)) {
                            LumePaint.GREEN -> R.string.lume_paint_green_summary
                            LumePaint.BLUE -> R.string.lume_paint_blue_summary
                            LumePaint.TRITIUM -> R.string.lume_paint_tritium_summary
                            LumePaint.RADIUM -> R.string.lume_paint_radium_summary
                        }
                    )
                }
                tell(row.value)
                row.setOnPreferenceChangeListener { _, value ->
                    tell(value as? String)
                    true
                }
            }
            // And the alphabet follows the mechanism it is written on.
            //
            // Two of the three can be printed as well as lit — ours and
            // theirs are alphabets, and a flip card can be stamped with
            // either. The Comet's nine cannot: they are the shape nine
            // pieces of metal make when they are lit, and a card with
            // them printed on it would be a photograph of a display, not
            // a card. So the row keeps its two answers on a printed
            // mechanism and gains the third on a lit one, rather than
            // offering a choice that silently changes the mechanism back
            // — which is what it did.
            // The calendar row says out loud when it has been switched on
            // and refused, which is a state somebody can otherwise sit in
            // for weeks wondering why the month page is empty. Read every
            // time the screen is opened, because the answer can change in
            // the system settings while this app is not looking.
            findPreference<SwitchPreferenceCompat>(Prefs.AGENDA)?.let { row ->
                row.summary =
                    if (row.isChecked && !AgendaStore.allowed(requireContext())) {
                        // The refusal *instead of* the ordinary
                        // description, not in front of it. Prepending it
                        // gave a row that said "there is nothing to draw"
                        // and then "Off." under a switch that was visibly
                        // on — see the pictures taken of this row, which
                        // is the only reason anybody saw it.
                        getString(R.string.pref_agenda_denied) + " " +
                            getString(R.string.pref_agenda_promise)
                    } else {
                        getString(R.string.pref_agenda_summary)
                    }
            }
            // Changing the face changes what every screen is *about*, so
            // the screens are built again rather than edited in place.
            // Without this the row above says "digits" while the fifty rows
            // under it go on asking about hands until you back out and come
            // in again.
            //
            // And the face a widget lent is the one these screens are
            // about — see [EXTRA_FACE] — so the row says so, and a face
            // tapped that is not it is the one they are about from then on.
            findPreference<FaceRowPreference>(Prefs.FACE)?.let { row ->
                row.wearing = face()
                row.chosen = { picked ->
                    activity?.intent?.removeExtra(EXTRA_FACE)
                    if (picked != row.wearing) view?.post { activity?.recreate() }
                }
            }
            updateCitiesSummary()
            updateBirthdaySummary()
            // The bedside clock, which happens while nobody is looking: its
            // line says what it is waiting for — see [onResume]. Turned on
            // without leave to come up from behind, the phone's own screen
            // for that leave is opened, as the floating hourglass's is.
            findPreference<SwitchPreferenceCompat>(Prefs.NIGHTSTAND)?.setOnPreferenceChangeListener { _, newValue ->
                if (newValue == true && !Nightstand.mayOpen(requireContext())) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${requireContext().packageName}")
                        )
                    )
                }
                // Read again once the answer is written, which is after this.
                view?.post { updateNightstandSummary() }
                true
            }
            // A row whose answer only matters once another row is on does
            // not appear until it is — and appears straight away when it
            // does, rather than on the next visit to this screen. Which is
            // most of what keeps this list short enough to read.
            //
            // Hiding rather than grâce-and-grey, deliberately: a disabled
            // row still costs a line of scrolling and still has to be read
            // past to find out it is not the one you want.
            follows(Prefs.WORLD_CLOCK, Prefs.WORLD_SECONDS, Prefs.WORLD_CITIES)
            // Small or whole, a question only while there are seconds.
            follows(Prefs.DIGITAL_SECONDS, Prefs.SECONDS_SMALL)
            findPreference<Preference>("pref_version")?.summary = try {
                val info = requireContext().packageManager
                    .getPackageInfo(requireContext().packageName, 0)
                "v${info.versionName}"
            } catch (e: Exception) {
                ""
            }
        }

        override fun onResume() {
            super.onResume()
            // On the way in, and back from the phone's own screen for the
            // leave or from the advanced page, where what it waits for may
            // have changed.
            updateNightstandSummary()
        }

        override fun onPause() {
            // Background bells re-arm whenever their settings change.
            BellScheduler.update(requireContext())
            // And so does the bedside clock's watch — see [Nightstand.look].
            Nightstand.look(requireContext())
            super.onPause()
        }

        private fun updateNightstandSummary() {
            findPreference<SwitchPreferenceCompat>(Prefs.NIGHTSTAND)?.summary = Nightstand.describe(requireContext())
        }

        override fun onPreferenceTreeClick(preference: Preference): Boolean {
            when (preference.key) {
                Prefs.ADVANCED -> {
                    go(AdvancedSettingsFragment())
                    return true
                }
                // Both deeper screens hang off this one now. They used to be
                // a ladder, and coming back to the clock from the far end
                // meant pressing Back three times to see what you had done.
                "pref_very_advanced" -> {
                    go(VeryAdvancedSettingsFragment())
                    return true
                }
                Prefs.BIRTHDAY -> {
                    showBirthdayDialog()
                    return true
                }
                Prefs.CYCLE -> {
                    CycleSheet(requireActivity()) { }.show()
                    return true
                }
                Prefs.WORLD_CITIES -> {
                    showCitiesDialog()
                    return true
                }
                "pref_backup_export" -> {
                    exportLauncher.launch("weird-clock-backup.json")
                    return true
                }
                "pref_backup_import" -> {
                    // Anything, not just application/json: file managers and
                    // cloud providers hand these back as octet-stream or
                    // text/plain often enough that filtering hides the very
                    // file the user is looking for.
                    importLauncher.launch(arrayOf("*/*"))
                    return true
                }
                "pref_version" -> {
                    // In the finest Android tradition: seven taps on the
                    // version number, and there is a clock behind it.
                    versionTaps++
                    when {
                        versionTaps >= 7 -> {
                            versionTaps = 0
                            Toast.makeText(
                                requireContext(), R.string.egg_unlocked, Toast.LENGTH_SHORT
                            ).show()
                            startActivity(Intent(requireContext(), ElectronActivity::class.java))
                        }
                        versionTaps >= 4 -> Toast.makeText(
                            requireContext(),
                            resources.getQuantityString(R.plurals.egg_countdown, 7 - versionTaps, 7 - versionTaps),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    return true
                }
            }
            return super.onPreferenceTreeClick(preference)
        }

        // -------------------------------------------------- world cities

        private fun cityName(tzId: String): String = WorldClocks.nameOf(tzId)

        private fun currentCities(): MutableList<String> =
            preferenceManager.sharedPreferences?.let { WorldClocks.ids(it) }.orEmpty().toMutableList()

        private fun saveCities(cities: Collection<String>) {
            preferenceManager.sharedPreferences?.edit()
                ?.putStringSet(Prefs.WORLD_TZS, HashSet(cities))
                ?.apply()
            updateCitiesSummary()
        }

        private fun updateCitiesSummary() {
            findPreference<Preference>(Prefs.WORLD_CITIES)?.summary =
                currentCities().joinToString(" · ") { cityName(it) }
                    .ifBlank { getString(R.string.world_add_city) }
        }

        /** Current cities (tap one to remove it) plus the add entry. */
        private fun showCitiesDialog() {
            val cities = currentCities()
            val items = (
                cities.map { "✕  ${cityName(it)}" } + getString(R.string.world_add_city)
                ).toTypedArray()
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.pref_world_cities_title)
                .setItems(items) { _, which ->
                    if (which < cities.size) {
                        cities.removeAt(which)
                        saveCities(cities)
                        showCitiesDialog()
                    } else {
                        showAddCityDialog()
                    }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        /**
         * Every city there is, with the hour it is there, and a line to
         * type into that leaves the ones it is looking for: see
         * [CityFinder]. One touch adds it.
         */
        private fun showAddCityDialog() {
            val context = requireContext()
            if (currentCities().size >= WorldClocks.MOST) {
                Toast.makeText(context, R.string.world_bubble_limit, Toast.LENGTH_SHORT).show()
                return
            }
            val chosen = currentCities().toSet()
            // By name: a zone chosen by another of its names is the same city.
            val names = chosen.map { cityName(it) }.toSet()
            val finder = CityFinder(context)
            val clock = WorldClocks.hours(preferenceManager.sharedPreferences?.getBoolean(Prefs.HOUR_24, true) ?: true)
            val found = ArrayList(finder.all.filter { it.name !in names })
            val rows = object : android.widget.BaseAdapter() {
                override fun getCount() = found.size
                override fun getItem(at: Int) = found[at]
                override fun getItemId(at: Int) = at.toLong()
                override fun getView(at: Int, old: android.view.View?, parent: android.view.ViewGroup): android.view.View {
                    val row = old ?: layoutInflater.inflate(android.R.layout.simple_list_item_2, parent, false)
                    val city = found[at]
                    clock.timeZone = java.util.TimeZone.getTimeZone(city.tzId)
                    row.findViewById<android.widget.TextView>(android.R.id.text1).text = city.name
                    row.findViewById<android.widget.TextView>(android.R.id.text2).text = clock.format(java.util.Date(TimeKeeper.nowMs()))
                    return row
                }
            }
            val pad = (20 * resources.displayMetrics.density).toInt()
            val line = android.widget.EditText(context).apply {
                hint = getString(R.string.world_city_hint)
                maxLines = 1
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            val list = android.widget.ListView(context).apply { adapter = rows }
            // What there is to see when no city is called that.
            val none = android.widget.TextView(context).apply {
                setText(R.string.world_city_not_found)
                setPadding(0, pad, 0, pad)
            }
            list.emptyView = none
            val body = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(pad, pad / 2, pad, 0)
                addView(line)
                addView(none)
                // Tall enough to choose from and short enough to leave the
                // keyboard its room.
                addView(list, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, (280 * resources.displayMetrics.density).toInt()))
            }
            val dialog = AlertDialog.Builder(context)
                .setTitle(R.string.world_add_city)
                .setView(body)
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            line.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) {
                    found.clear()
                    found += finder.find(s?.toString().orEmpty()).filter { it.name !in names }
                    rows.notifyDataSetChanged()
                    list.setSelection(0)
                }
            })
            list.setOnItemClickListener { _, _, at, _ ->
                saveCities(chosen + found[at].tzId)
                dialog.dismiss()
                showCitiesDialog()
            }
        }
    }

    /** The things you set once and then live with. */
    class AdvancedSettingsFragment : Screen() {

        override fun titleRes(): Int = R.string.title_advanced

        /**
         * What is said under the row that asks which clouds: what the
         * kind chosen is and costs, and what the phone has of it — the
         * week is the promise and this is what has been kept of it,
         * which is the first thing to look at when the clouds are seen
         * not to change as the world is wound back. Per cent signs
         * doubled, because a list row runs its summary through a
         * formatter.
         */
        private fun cloudsKindSummary(key: String?): String = when (SatelliteClouds.Kind.of(key)) {
            SatelliteClouds.Kind.VEIL ->
                getString(R.string.clouds_kind_veil_summary) + "\n" + CloudStore.describe(requireContext())
            SatelliteClouds.Kind.LIVE ->
                getString(R.string.clouds_kind_live_summary) + "\n" + LiveCloudStore.describe(requireContext())
            SatelliteClouds.Kind.PHOTO ->
                getString(R.string.clouds_kind_photo_summary) + "\n" + PhotoStore.describe(requireContext())
        }.replace("%", "%%")

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            // The blink's length chosen from the list it was, on the slider
            // it is before the slider is drawn — see [DigitalReadout.carryBlink].
            preferenceManager.sharedPreferences?.let { DigitalReadout.carryBlink(it) }
            setPreferencesFromResource(R.xml.advanced_preferences, rootKey)
            // Switched on, the soft dial is shown to whoever switched it on
            // — see [MainActivity.softPutOn] — whether or not they went to
            // look at it off.
            findPreference<SwitchPreferenceCompat>(Prefs.SOFT_WATCH)?.setOnPreferenceChangeListener { _, on ->
                MainActivity.softPutOn = on == true
                true
            }
            keepOnlyFor(face())
            // The bedside clock's refinements wait, faded, on its switch on
            // the first screen.
            for (row in listOf(Prefs.NIGHTSTAND_NIGHT, Prefs.NIGHTSTAND_HOME)) {
                dimmedUnless(row) { preferenceManager.sharedPreferences?.getBoolean(Prefs.NIGHTSTAND, false) == true }
            }
            // The beep's own rows, under it and only while it is on; its
            // loudness heard as the slider is moved.
            follows(Prefs.DIGITAL_BEEP, Prefs.BEEP_VOLUME, Prefs.BEEP_EVERY, Prefs.BEEP_TWICE)
            heardWhenMoved(Prefs.BEEP_VOLUME) { player, level -> player.playBeep(level) }
            // And the cards', the same: its loudness under it, heard as the
            // slider is moved — one of the time's cards turning. Both faded
            // while the mechanism is not cards, which is two screens away.
            follows(Prefs.FLIP_SOUND, Prefs.FLIP_VOLUME)
            heardWhenMoved(Prefs.FLIP_VOLUME) { player, level ->
                player.playFlips(listOf(FlipSound.Turn(1f, "0", "t0")), level)
            }
            for (row in listOf(Prefs.FLIP_SOUND, Prefs.FLIP_VOLUME)) {
                dimmedUnless(row) {
                    preferenceManager.sharedPreferences?.let { DigitStyle.of(it) == DigitStyle.CARD } ?: true
                }
            }
            // The dial in your hand is the flat one. A wall dial is set on
            // a wall and an equatorial plate is tilted to the equator, and
            // neither is in the plane a phone held level is in, so turning
            // the phone says nothing about either — see [Sundial.pointable].
            dimmedUnless(Prefs.SUNDIAL_COMPASS) {
                Sundial.pointable(
                    Sundial.Kind.entries.firstOrNull {
                        it.key == preferenceManager.sharedPreferences
                            ?.getString(Prefs.SUNDIAL_KIND, null)
                    } ?: Sundial.Kind.HORIZONTAL
                )
            }

            // How a date is written is no question at all while the dial is
            // not showing one, and that switch lives on the first screen.
            visibleWhen(Prefs.SHOW_DATE, Prefs.DATE_FORMAT, Prefs.DATE_ORDER)

            // A shadow has to fall on something, and where the clock is
            // standing decides what the sun does to it: across the face,
            // or at it.
            follows(Prefs.HAND_SHADOWS, Prefs.SHADOW_SURFACE)

            // The works of the future, all together, and how many have been
            // come across: there for as long as there is a future.
            follows(Prefs.ORRERY_FUTURE, Prefs.FUTURE_WORKS)
            findPreference<Preference>(Prefs.FUTURE_WORKS)?.let { row ->
                row.summary = FutureCatalogue.told(requireContext())
                row.setOnPreferenceClickListener {
                    go(FutureCatalogueFragment())
                    true
                }
            }

            // Breathing is how the blink is done, so it means nothing
            // with the blink off.
            dimmedWhen(Prefs.BLINK_COLON, Prefs.COLON_BREATHES, Prefs.COLON_TENTHS)

            // The rows whose switch is two screens away. Faded rather than
            // hidden, and still usable — see [dimmedWhen]. Setting the bell
            // style up before turning the bells on is an ordinary thing to
            // want, and hiding the row would have refused it while looking
            // like the app had lost the setting.
            // The night's hours are the night mode's, and the dial's
            // luminous paint glows in them too, night mode or not.
            dimmedUnless(Prefs.NIGHT_WINDOW) {
                val prefs = preferenceManager.sharedPreferences
                prefs?.getBoolean(Prefs.NIGHT_DIM, false) == true ||
                    (prefs?.getBoolean(Prefs.LUME, false) == true && FaceOptions.shows(face(), Prefs.LUME))
            }
            dimmedWhen(
                Prefs.BELLS,
                Prefs.BELL_MARKS, Prefs.BELL_STYLE, Prefs.BELL_STYLE_SUNDIAL, Prefs.BELLS_BACKGROUND,
                Prefs.BELLS_AS_ALARM, Prefs.BELL_PRIORITY, Prefs.TEST_BELLS
            )
            // Not faded with them: that night is rung whether they are or
            // not, and only if a second is a second.
            follows(Prefs.NEW_YEAR, Prefs.NEW_YEAR_REHEARSE)
            dimmedUnless(Prefs.NEW_YEAR, ::timeAtItsPace)
            dimmedUnless(Prefs.NEW_YEAR_REHEARSE, ::timeAtItsPace)
            // What the row does, how late the phone has been about it, and
            // anything on the phone standing in its way — see the scheduler.
            findPreference<Preference>(Prefs.BELLS_BACKGROUND)?.summary =
                BellScheduler.describe(requireContext())
            dimmedWhen(Prefs.ALARM_MARKERS, Prefs.MARK_COLORS)
            // And two needles with nothing to point at while the
            // network switch is off.
            dimmedWhen(
                Prefs.WEATHER, Prefs.SUNDIAL_GLASS, Prefs.HEMISPHERE_CLOUDS,
                Prefs.HEMISPHERE_LIGHTS
            )
            // Which clouds, said under the row for the kind chosen: what
            // it is, what it costs, and what the phone has of it. A
            // question about nothing while there are no clouds at all,
            // whichever of the two switches that is down to.
            dimmedUnless(Prefs.HEMISPHERE_CLOUDS_KIND) { CloudStore.kind(requireContext()) != null }
            findPreference<ListPreference>(Prefs.HEMISPHERE_CLOUDS_KIND)?.let { row ->
                row.summary = cloudsKindSummary(row.value)
                row.setOnPreferenceChangeListener { _, value ->
                    // The pictures of a kind no longer worn go with it.
                    // The veil's are the hourly kind's too — see
                    // [CloudStore.wanted] — and stay for both.
                    val chosen = SatelliteClouds.Kind.of(value as? String)
                    if (chosen != SatelliteClouds.Kind.LIVE) LiveCloudStore.forget(requireContext())
                    if (chosen != SatelliteClouds.Kind.PHOTO) PhotoStore.forget(requireContext())
                    if (chosen == SatelliteClouds.Kind.PHOTO) CloudStore.forget(requireContext())
                    row.summary = cloudsKindSummary(value as? String)
                    true
                }
            }
            // Which night each layer of lights would show, and how far
            // behind that is — always said here, and on the globe only
            // when it is further behind than is ordinary.
            findPreference<ListPreference>(Prefs.HEMISPHERE_LIGHTS)?.let { row ->
                // A list row runs its summary through String.format to
                // put the chosen entry where a %s is, so a bare per cent
                // sign in it — "50% lit" — is read as a conversion and
                // throws. Doubled, it is a per cent sign again.
                row.summary = NightLightStore.describe(requireContext()).replace("%", "%%")
                NightLightStore.measure(requireContext()) {
                    if (isAdded) row.summary = NightLightStore.describe(requireContext()).replace("%", "%%")
                }
                row.setOnPreferenceChangeListener { _, value ->
                    // Turned off, the pictures go; turned on, they are
                    // fetched when the globe is next looked at.
                    if (value == NightLights.Mode.NONE.key) NightLightStore.forget(requireContext())
                    true
                }
            }
            // Where the sun is nailed means nothing while the phone is
            // doing the pointing. Registered on this screen because that
            // is the screen both rows are on — see [FadedRowTest], which
            // exists because this rule was once written on the wrong one.
            // Everything drawn round the rim is exact on the two flat
            // views and meaningless on the ball, so none of it is drawn
            // there — see [Hemisphere.hasRimScale]. The rows fade rather
            // than vanish: changing the view back is one tap.
            for (key in listOf(
                Prefs.HEMISPHERE_RING, Prefs.HEMISPHERE_NUMBERS,
                Prefs.HEMISPHERE_MOON, Prefs.HEMISPHERE_ALARMS
            )) {
                dimmedUnless(key) {
                    Hemisphere.hasRimScale(
                        Hemisphere.View.entries.firstOrNull {
                            it.key == preferenceManager.sharedPreferences
                                ?.getString(Prefs.HEMISPHERE_VIEW, null)
                        } ?: Hemisphere.View.NORTH
                    )
                }
            }
            dimmedUnless(Prefs.HEMISPHERE_SUN_AT) {
                preferenceManager.sharedPreferences
                    ?.getBoolean(Prefs.HEMISPHERE_COMPASS, false) != true
            }

            // The shadows need a place to put the sun over. Without one
            // they still work, from a middle latitude, and the row says so
            // rather than leaving somebody to wonder why their December
            // shadows are the wrong length.
            DayNight.configure(requireContext())
            if (!DayNight.hasFix()) {
                findPreference<Preference>(Prefs.HAND_SHADOWS)?.let {
                    it.summary = getString(R.string.pref_hand_shadows_summary) + " " +
                        getString(R.string.pref_hand_shadows_nofix)
                }
            }

            // How many hours the dial carries is a list, and "some other
            // number" is one of its answers; the slider that asks which is
            // no question at all until then.
            val preset = findPreference<ListPreference>(Prefs.HOURS_PRESET)
            val custom = findPreference<SeekBarPreference>(Prefs.HOURS_CUSTOM)
            fun updateCustomVisibility(value: String?) {
                custom?.isVisible = value == Prefs.HOURS_CUSTOM_VALUE
            }
            updateCustomVisibility(preset?.value)
            preset?.setOnPreferenceChangeListener { _, newValue ->
                updateCustomVisibility(newValue as? String)
                true
            }
        }

        /** The light sensor listened to while this screen is up, for the row that says what it reads. */
        private var lightWatch: android.hardware.SensorEventListener? = null

        override fun onResume() {
            super.onResume()
            watchTheLight()
        }

        override fun onPause() {
            lightWatch?.let { requireContext().getSystemService(android.hardware.SensorManager::class.java)?.unregisterListener(it) }
            lightWatch = null
            // The bedside clock's watch, for its two rows and the night's
            // hours above them — see [Nightstand.look].
            Nightstand.look(requireContext())
            super.onPause()
        }

        /**
         * Says under the reflection's row whether the phone has a light
         * sensor, what it reads as it reads it, and whether it is believed
         * — see [LightSensor]: "lo podemos identificar, ¿verdad? Si tiene
         * o no tiene LDR y si da o no señal." Light seen here is light
         * seen, and written down as such.
         */
        private fun watchTheLight() {
            val row = findPreference<Preference>(Prefs.LIGHT_SENSOR) ?: return
            val context = requireContext()
            val sensors = context.getSystemService(android.hardware.SensorManager::class.java)
            val sensor = sensors?.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT)
            var readings = 0
            var lux = Double.NaN
            fun tell() {
                row.summary = LightSensor.describe(context, sensor, readings, lux, LightSensor.believed(context))
            }
            tell()
            if (sensors == null || sensor == null) return
            val watch = object : android.hardware.SensorEventListener {
                override fun onSensorChanged(event: android.hardware.SensorEvent) {
                    readings++
                    lux = event.values[0].toDouble()
                    if (lux >= LightSensor.SEEN) LightSensor.saw(context, LightSensor.now())
                    tell()
                }

                override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
            }
            sensors.registerListener(watch, sensor, android.hardware.SensorManager.SENSOR_DELAY_NORMAL)
            lightWatch = watch
        }
    }

    /**
     * The machinery: what answers to a finger, what can make the clock lie,
     * and the two ways your data leaves the phone.
     */
    class VeryAdvancedSettingsFragment :
        Screen(),
        SharedPreferences.OnSharedPreferenceChangeListener {

        private val exportLauncher = registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri -> if (uri != null) writeBackup(uri) }

        private val importLauncher = registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri -> if (uri != null) readBackup(uri) }

        override fun titleRes(): Int = R.string.title_very_advanced

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.very_advanced_preferences, rootKey)
            keepOnlyFor(face())

            // Both of the second hand's refinements are questions about a
            // hand that may not be there.
            // The tick joins them: it is the sound of the second hand
            // moving, and a dial with no second hand on it has nothing to
            // make that sound.
            follows(
                Prefs.SECOND_HAND,
                Prefs.SECOND_MOTION, Prefs.FAST_HAND, Prefs.TICKING
            )
            // And how loud the tick is, heard as it is moved: waiting,
            // faded, while there is no tick to be loud.
            heardWhenMoved(Prefs.TICK_VOLUME) { player, level -> player.playTick(level) }
            dimmedUnless(Prefs.TICK_VOLUME) {
                preferenceManager.sharedPreferences?.let {
                    it.getBoolean(Prefs.TICKING, false) && it.getBoolean(Prefs.SECOND_HAND, true)
                } ?: false
            }

            // Installed version, so it's always clear which build is running.
            // What the *system* thinks is armed, read back from
             // AlarmManager rather than from our own list.
            //
            // Its whole reason for existing is a question nobody could
            // answer from here: the little clock in the status bar is drawn
            // by Android whenever some app has an alarm clock registered,
            // and when it does not appear there is no way to tell from
            // inside the app whether the registration failed or the phone
            // simply is not drawing it. This says which.
            // Whether there is a key at all, said out loud. An
            // EditTextPreference with a fixed summary looks the same empty
            // as full, and this one is deliberately in no backup — so the
            // first thing on a new phone would otherwise be a switch that
            // says it is on, a row that says nothing, and a house that
            // never hears anything again.
            //
            // The row reads and writes the key's own file rather than the
            // shared one the rest of this screen uses (see
            // [PhoneOnly.FILE]). It had already read its text from the
            // shared file by the time it got here, so it is handed the real
            // one; and it says what it now holds as soon as a key is typed,
            // not on the next visit.
            findPreference<EditTextPreference>(Prefs.IFTTT_KEY)?.let { row ->
                row.preferenceDataStore = IftttStore.Row(requireContext())
                row.text = IftttStore.storedKey(requireContext())
                row.summary = keySummary(row.text)
                row.setOnPreferenceChangeListener { _, typed ->
                    row.summary = keySummary(typed as? String)
                    true
                }
            }
            findPreference<Preference>("pref_armed")?.summary = run {
                val manager = requireContext()
                    .getSystemService(android.app.AlarmManager::class.java)
                val next = manager?.nextAlarmClock
                if (next == null) {
                    getString(R.string.pref_armed_none)
                } else {
                    val at = java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.SHORT, java.text.DateFormat.SHORT
                    ).format(java.util.Date(next.triggerTime))
                    getString(R.string.pref_armed_at, at)
                }
            }
            // And what the tick has actually been doing. A tick heard to
            // skip and never measured is an argument rather than a bug;
            // these three numbers say which half is at fault — lateness is
            // the scheduler's, a refusal is the audio system's, and a beat
            // that never ran is neither.
            findPreference<Preference>("pref_tick_precision")?.summary = run {
                val beat = MainActivity.lastTickRecord
                if (beat == null || beat.played == 0L) {
                    getString(R.string.pref_tick_precision_none)
                } else {
                    getString(
                        R.string.pref_tick_precision_at,
                        beat.played, beat.worstLagMs, beat.lost, beat.refused
                    )
                }
            }
            // And where it lives, as far as it has learnt: how many nights,
            // how sure, whether it knows the home's network and how many
            // places it has in mind — never where, on a screen anybody
            // holding the phone can read — and the way to have it forget
            // the lot.
            showResidence()
            findPreference<Preference>("pref_residence_seen")?.setOnPreferenceClickListener {
                offerToForget()
                true
            }
            findPreference<SwitchPreferenceCompat>(Prefs.RESIDENCE)?.setOnPreferenceChangeListener { _, on ->
                if (on == false) forgetWhere()
                showResidence(on == true)
                true
            }
            updateBackupFolderSummary()
            // And why it last went down — see [LastFall].
            findPreference<Preference>("pref_last_fall")?.let { row ->
                val last = LastFall.summary(requireContext())
                row.summary = last ?: getString(R.string.pref_last_fall_none)
                row.isSelectable = last != null
            }

            findPreference<SeekBarPreference>(Prefs.TIME_SPEED)
                ?.setOnPreferenceChangeListener { _, newValue ->
                    if (newValue != 100) showSpeedWarning()
                    true
                }

            // The floating hourglass draws over other apps, and Android only
            // lets it once the user has said so somewhere we cannot ask.
            findPreference<ListPreference>(Prefs.COUNTDOWN_FLOAT)
                ?.setOnPreferenceChangeListener { _, newValue ->
                    if (newValue == Prefs.FLOAT_OVERLAY &&
                        !Settings.canDrawOverlays(requireContext())
                    ) {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${requireContext().packageName}")
                            )
                        )
                    }
                    true
                }

            // Marks by the sun need somewhere to stand. Without a fix the
            // app falls back to the dial's two turns — which is the honest
            // thing to do and, until now, entirely silent: the setting said
            // "by the sun" and the dots carried on saying morning and
            // evening, with nothing anywhere to explain why.
            findPreference<ListPreference>(Prefs.MARK_COLORS)
                ?.setOnPreferenceChangeListener { _, newValue ->
                    if (newValue == DayNight.MARKS_SUN &&
                        DayNight.wantsLocation(requireContext())
                    ) {
                        Toast.makeText(
                            requireContext(),
                            R.string.mark_colors_needs_location,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    true
                }
        }

        override fun onPreferenceTreeClick(preference: Preference): Boolean {
            when (preference.key) {
                "pref_system_time" -> {
                    // Android forbids apps from setting the clock, so this
                    // hands over to the system's own date & time screen,
                    // where the network resync toggle and the manual
                    // setting both live.
                    startActivity(Intent(Settings.ACTION_DATE_SETTINGS))
                    return true
                }
                "pref_backup_export" -> {
                    exportLauncher.launch("weird-clock-backup.json")
                    return true
                }
                "pref_backup_import" -> {
                    offerRestorePoints()
                    return true
                }
                Prefs.BACKUP_FOLDER -> {
                    folderLauncher.launch(null)
                    return true
                }
                "pref_last_fall" -> {
                    tellTheFall()
                    return true
                }
            }
            return super.onPreferenceTreeClick(preference)
        }

        /** The whole of [LastFall.report], to be read here and sent from here. */
        private fun tellTheFall() {
            val told = LastFall.report(requireContext())
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.pref_last_fall_title)
                .setMessage(told)
                .setPositiveButton(R.string.fall_share) { _, _ ->
                    startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, told), null
                        )
                    )
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        /**
         * The days there is a backup for, offered before the file picker.
         *
         * The app has been keeping one a day in a folder of its own, and
         * making somebody go and find it in a file browser — among
         * everything else in Documents, by a filename — is asking them to
         * do the work the automatic backup was for. So the days come
         * first, newest at the top, and "a file instead" is the last line
         * for anybody restoring something they saved themselves.
         *
         * With no folder chosen there is nothing to list, and the picker
         * opens as it always did.
         */
        private fun offerRestorePoints() {
            val folder = preferenceManager.sharedPreferences
                ?.getString(Prefs.BACKUP_FOLDER, "").orEmpty()
            val tree = folder.takeIf { it.isNotBlank() }?.let {
                androidx.documentfile.provider.DocumentFile.fromTreeUri(
                    requireContext(), Uri.parse(it)
                )
            }
            val points = tree?.listFiles()?.mapNotNull { it.name }
                ?.let { Backup.pointsIn(it) }
                .orEmpty()
            if (points.isEmpty()) {
                // Anything, not just application/json: file managers and
                // cloud providers hand these back as octet-stream or
                // text/plain often enough that filtering hides the very
                // file the user is looking for.
                importLauncher.launch(arrayOf("*/*"))
                return
            }
            val labels = points.map { dayLabel(it) } + getString(R.string.backup_from_a_file)
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.pref_backup_import_title)
                .setItems(labels.toTypedArray()) { _, which ->
                    if (which >= points.size) {
                        importLauncher.launch(arrayOf("*/*"))
                        return@setItems
                    }
                    tree?.findFile(points[which])?.uri?.let { readBackup(it) }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        /** A restore point's day, written the way the phone writes dates. */
        private fun dayLabel(name: String): String {
            val day = Backup.savedOn(name) ?: return name
            val (year, month, dayOfMonth) = CivilDays.dateOf(day)
            val cal = java.util.Calendar.getInstance().apply {
                set(year, month - 1, dayOfMonth, 12, 0, 0)
            }
            return android.text.format.DateFormat.getMediumDateFormat(requireContext())
                .format(cal.time)
        }

        /**
         * The folder the app keeps its own restore points in.
         *
         * A folder rather than a file, and granted once rather than asked
         * for each time: the whole point is that it happens without anybody
         * remembering to do it. Documents is the obvious place and the
         * picker opens there, but it is the user's choice — a backup they
         * cannot find is a backup they do not have.
         */
        private val folderLauncher =
            registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                if (uri == null) return@registerForActivityResult
                try {
                    requireContext().contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (e: SecurityException) {
                    Toast.makeText(
                        requireContext(), R.string.backup_folder_refused, Toast.LENGTH_LONG
                    ).show()
                    return@registerForActivityResult
                }
                preferenceManager.sharedPreferences?.edit()
                    ?.putString(Prefs.BACKUP_FOLDER, uri.toString())
                    // A folder just chosen has nothing in it yet, so the
                    // first restore point is due now rather than tomorrow.
                    ?.putLong(Prefs.BACKUP_AT, 0L)
                    ?.commit()
                Backup.autoSave(requireContext())
                updateBackupFolderSummary()
            }

        /**
         * The row says where the restore points go, or that nobody has
         * said yet.
         *
         * A row reading only "Automatic backups" gives no way to find out
         * where they are, which is the one thing you need to know on the
         * day you want one.
         */
        protected fun updateBackupFolderSummary() {
            val row = findPreference<Preference>(Prefs.BACKUP_FOLDER) ?: return
            val stored = preferenceManager.sharedPreferences
                ?.getString(Prefs.BACKUP_FOLDER, "").orEmpty()
            row.summary = if (stored.isBlank()) {
                getString(R.string.pref_backup_folder_summary)
            } else {
                val tree = androidx.documentfile.provider.DocumentFile.fromTreeUri(
                    requireContext(), android.net.Uri.parse(stored)
                )
                getString(
                    R.string.pref_backup_folder_where,
                    tree?.name ?: android.net.Uri.parse(stored).lastPathSegment.orEmpty()
                )
            }
        }

        /**
         * The backup file, written and read wherever the user keeps files.
         *
         * Through the document picker rather than to a folder of our own:
         * it needs no permission, works on every version the app supports,
         * and — the point of the whole exercise — lands somewhere that
         * survives the app being uninstalled.
         */
        private fun writeBackup(uri: Uri) {
            val ok = try {
                requireContext().contentResolver.openOutputStream(uri)?.use {
                    it.write(Backup.export(requireContext()).toByteArray())
                } != null
            } catch (e: java.io.IOException) {
                false
            } catch (e: SecurityException) {
                false
            }
            Toast.makeText(
                requireContext(),
                if (ok) R.string.backup_saved else R.string.backup_failed,
                Toast.LENGTH_SHORT
            ).show()
        }

        private fun readBackup(uri: Uri) {
            val text = try {
                requireContext().contentResolver.openInputStream(uri)
                    ?.use { it.readBytes().toString(Charsets.UTF_8) }
            } catch (e: java.io.IOException) {
                null
            } catch (e: SecurityException) {
                null
            }
            val restored = text?.let { Backup.import(requireContext(), it) }
            if (restored == null) {
                Toast.makeText(requireContext(), R.string.backup_unreadable, Toast.LENGTH_LONG)
                    .show()
                return
            }
            // Every alarm in the restored file needs its place in the
            // system's alarm queue back; the queue is not ours and knew
            // nothing about the restore.
            AlarmScheduler.update(requireContext())
            Toast.makeText(
                requireContext(),
                getString(R.string.backup_restored, restored.alarms, restored.reminders),
                Toast.LENGTH_LONG
            ).show()
            // The settings screen is now showing values that no longer
            // exist, and so is the clock behind it. Start again from the
            // restored file rather than write the stale ones back over it.
            requireActivity().finishAffinity()
        }

        private fun showSpeedWarning() {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.speed_warning_title)
                .setMessage(R.string.speed_warning_message)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }

        /** The row that says what has been learnt of where the phone lives, and is pressed to forget it when there is something. */
        private fun showResidence(on: Boolean = Residence.learning(requireContext())) {
            val row = findPreference<Preference>("pref_residence_seen") ?: return
            val learned = if (on) Residence.learned(requireContext()) else null
            row.summary = residenceSummary(learned)
            row.isSelectable = learned != null && learned.count > 0
        }

        /**
         * What has been learnt of where the phone lives — see [Residence]:
         * null while it is not learning; how far along it is; or home, how
         * many nights it stands on and how sure, and whether its network is
         * known; of how many places; and how they are kept — see [Rampart].
         */
        private fun residenceSummary(learned: Residence.Learned?): String {
            if (learned == null) return getString(R.string.pref_residence_off)
            if (learned.count == 0) return getString(R.string.pref_residence_nothing)
            val home = learned.home
            val said = when {
                home == null -> getString(
                    R.string.pref_residence_learning,
                    (learned.best?.nights ?: 0).coerceAtMost(Residence.MIN_NIGHTS), Residence.MIN_NIGHTS
                )
                learned.networks.isEmpty() -> getString(R.string.pref_residence_found, home.nights, Math.round(home.accuracyM).toInt())
                else -> getString(R.string.pref_residence_found_network, home.nights, Math.round(home.accuracyM).toInt())
            }
            val how = if (Castle.kept(requireContext()) && Rampart.isSafe()) R.string.castle_chip else R.string.castle_none
            return getString(R.string.pref_residence_places, said, learned.count, getString(how))
        }

        /** Asked once, because there is no undoing it. */
        private fun offerToForget() {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.residence_forget_title)
                .setMessage(R.string.residence_forget_message)
                .setPositiveButton(R.string.residence_forget) { _, _ ->
                    forgetWhere()
                    showResidence()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        /** The places it has slept at, and the last it was told to work from, which was most likely one of them. */
        private fun forgetWhere() {
            Residence.forget(requireContext())
            Whereabouts.forget(requireContext())
        }

        /** The key row's summary: whether there is one, then what it is for. */
        private fun keySummary(key: String?): String {
            val note = getString(R.string.pref_ifttt_key_summary)
            return if (Ifttt.usable(key)) {
                getString(R.string.pref_ifttt_key_set, note)
            } else {
                getString(R.string.pref_ifttt_key_none, note)
            }
        }

        override fun onResume() {
            super.onResume()
            preferenceManager.sharedPreferences?.registerOnSharedPreferenceChangeListener(this)
        }

        override fun onPause() {
            preferenceManager.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(this)
            super.onPause()
        }

        override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
            if (key == Prefs.TIME_SPEED) {
                AlarmScheduler.update(requireContext())
            }
        }
    }
}
