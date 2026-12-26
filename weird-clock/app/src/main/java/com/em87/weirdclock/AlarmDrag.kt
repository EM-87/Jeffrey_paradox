package com.em87.weirdclock

import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView

/**
 * Takes hold of an alarm card and carries it up or down the list.
 *
 * Long press to pick one up, which is the gesture everything else on a
 * phone uses for it, and which leaves an ordinary press and an ordinary
 * scroll alone. The card lifts while it is held, because a card being
 * carried and a card sitting still have to look different or the gesture
 * reads as the list having gone wrong.
 *
 * The list stops sorting itself the moment anything is dropped somewhere
 * new — see [AlarmOrder].
 *
 * Its own class since the help shows it being done — see [HelpAlarms] —
 * for what is shown there to be what is done here.
 */
internal class AlarmDrag(
    private val alarms: MutableList<Alarm>,
    private val adapter: RecyclerView.Adapter<*>,
    /** Whether they may be carried now: not on the stage, where the list is only switches — see [ExhibitRoom]. */
    private val mayCarry: () -> Boolean = { true },
    private val lifted: () -> Unit = {},
    private val putDown: () -> Unit = {}
) : ItemTouchHelper.SimpleCallback(
    ItemTouchHelper.UP or ItemTouchHelper.DOWN,
    // Nothing sideways. A card swiped off the list would be an alarm
    // deleted by a gesture that is one slip from a page change, and this
    // app is somebody's morning.
    0
) {

    override fun onMove(
        recycler: RecyclerView,
        holder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        val from = holder.bindingAdapterPosition
        val to = target.bindingAdapterPosition
        if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
        AlarmOrder.moved(alarms, from, to)
        adapter.notifyItemMoved(from, to)
        return true
    }

    override fun onSwiped(holder: RecyclerView.ViewHolder, direction: Int) = Unit

    override fun isLongPressDragEnabled(): Boolean = mayCarry()

    override fun onSelectedChanged(holder: RecyclerView.ViewHolder?, actionState: Int) {
        super.onSelectedChanged(holder, actionState)
        // Lifted, not enlarged. Scaling a card up made it wider than the row
        // it lives in, and a list clips its children — so the card being
        // carried had its own edges sliced off, which is the one card you
        // are looking at. The lift is the helper's own shadow, which cannot
        // be clipped because it is not size.
        if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) lifted()
    }

    override fun clearView(recycler: RecyclerView, holder: RecyclerView.ViewHolder) {
        super.clearView(recycler, holder)
        // Written down when it is put down, not on every step of the way: a
        // drag across six cards is one decision.
        putDown()
    }
}
