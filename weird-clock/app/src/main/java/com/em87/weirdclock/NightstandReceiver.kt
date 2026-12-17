package com.em87.weirdclock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Where the bedside clock's two alarms arrive — the glance and the round,
 * see [Nightstand.plan] — and each is one more look: see [Nightstand.look].
 */
class NightstandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Nightstand.ACTION_GLANCE, Nightstand.ACTION_ROUND -> Nightstand.look(context)
        }
    }
}
