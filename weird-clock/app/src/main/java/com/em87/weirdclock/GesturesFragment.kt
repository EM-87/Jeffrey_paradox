package com.em87.weirdclock

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * The help for the gestures, a page of the settings: the clock's parts along
 * the top, the one chosen on its stage with a finger doing to it what is
 * chosen in the list under it — see [GestureHelp] and [GestureStage]. The
 * stage is the clock itself, and answers a finger that is not drawn too.
 */
class GesturesFragment : Fragment() {

    private var face = Face.ANALOG
    private var part: GestureHelp.Part = GestureHelp.Part.DIAL
    private var chosen = 0
    private var stand: GestureHelp.Stand? = null

    private lateinit var stage: GestureStage
    private lateinit var list: RecyclerView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        inflater.inflate(R.layout.fragment_gestures, container, false)

    override fun onViewCreated(view: View, state: Bundle?) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        face = arguments?.getString(FACE)?.let { key -> Face.entries.firstOrNull { it.key == key } } ?: Face.of(prefs)
        val parts = GestureHelp.partsFor(face)
        part = state?.getString(PART)?.let { GestureHelp.Part.valueOf(it) } ?: parts.first()
        chosen = state?.getInt(CHOSEN) ?: 0

        stage = view.findViewById(R.id.gesture_stage)
        list = view.findViewById<RecyclerView>(R.id.gesture_list).also {
            it.layoutManager = LinearLayoutManager(requireContext())
            it.itemAnimator = null
        }
        val row = view.findViewById<ChipGroup>(R.id.gesture_parts)
        for (each in parts) {
            row.addView(Chip(requireContext()).apply {
                id = each.ordinal + 1
                setText(each.title)
                setChipIconResource(each.icon)
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = each == part
            })
        }
        row.setOnCheckedStateChangeListener { _, ids ->
            val next = GestureHelp.Part.entries[(ids.firstOrNull() ?: return@setOnCheckedStateChangeListener) - 1]
            if (next != part) open(next, 0)
        }
        open(part, chosen)
    }

    /** [part] on the stage, and its gestures under it, the one at [first] being shown. */
    private fun open(part: GestureHelp.Part, first: Int) {
        this.part = part
        val made = part.stand(requireContext(), PreferenceManager.getDefaultSharedPreferences(requireContext()), face)
        stand = made
        stage.put(made.view)
        list.adapter = Rows(made.gestures)
        show(first.coerceIn(made.gestures.indices))
    }

    private fun show(which: Int) {
        val on = stand ?: return
        val was = chosen
        chosen = which
        list.adapter?.notifyItemChanged(was)
        list.adapter?.notifyItemChanged(which)
        val gesture = on.gestures[which]
        stage.play({ on.ready(gesture) }) { GestureScript(gesture.script) }
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putString(PART, part.name)
        state.putInt(CHOSEN, chosen)
    }

    override fun onResume() {
        super.onResume()
        (activity as? AppCompatActivity)?.supportActionBar?.setTitle(R.string.title_gestures)
    }

    override fun onDestroyView() {
        stage.stop()
        stand = null
        super.onDestroyView()
    }

    private inner class Rows(private val gestures: List<GestureHelp.Gesture>) : RecyclerView.Adapter<Row>() {

        override fun getItemCount(): Int = gestures.size

        override fun onCreateViewHolder(parent: ViewGroup, type: Int) =
            Row(LayoutInflater.from(parent.context).inflate(R.layout.item_gesture, parent, false))

        override fun onBindViewHolder(row: Row, position: Int) {
            row.name.setText(gestures[position].name)
            row.words.setText(gestures[position].words)
            row.on.visibility = if (position == chosen) View.VISIBLE else View.INVISIBLE
            row.itemView.isSelected = position == chosen
            row.itemView.setOnClickListener { row.bindingAdapterPosition.takeIf { it >= 0 }?.let(::show) }
        }
    }

    private class Row(view: View) : RecyclerView.ViewHolder(view) {
        val on: View = view.findViewById(R.id.gesture_on)
        val name: TextView = view.findViewById(R.id.gesture_name)
        val words: TextView = view.findViewById(R.id.gesture_words)
    }

    companion object {
        private const val FACE = "face"
        private const val PART = "part"
        private const val CHOSEN = "chosen"

        /** For the clock that is on the screen, which may be one lent for a visit. */
        internal fun about(face: Face) = GesturesFragment().apply {
            arguments = Bundle().apply { putString(FACE, face.key) }
        }
    }
}
