package com.em87.weirdclock

import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * A security chip for the tests, which run on no phone: a key made and
 * kept here, as good as the phone's in all but where it is — see [Rampart.Keys].
 * [fresh] puts a new one in, with nothing in it; [none] is a phone that has
 * no such thing; and [gone] is for afterwards. With it, what is written
 * down is written there and then, and not on a thread of its own.
 */
internal class KeysForTest(var safe: Boolean = true) : Rampart.Keys {

    var there: SecretKey? = null

    /** How many have been made, and what it says instead of answering, if anything. */
    var made = 0
    var says: Exception? = null

    /** The threads it has been asked on. */
    val askedOn: MutableSet<Thread> = java.util.Collections.synchronizedSet(HashSet())

    /** Whether it will let go of the key even so. */
    var dropsAllTheSame = false

    override fun key(): SecretKey? {
        askedOn += Thread.currentThread()
        says?.let { throw it }
        return there
    }

    override fun make(): SecretKey {
        says?.let { throw it }
        made++
        return KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { there = it }
    }

    override fun drop() {
        says?.let { if (!dropsAllTheSame) throw it }
        there = null
    }

    /** What it says instead when it is asked where the key is, if anything. */
    var saysOfWhere: Exception? = null

    override fun safe(key: SecretKey): Boolean {
        saysOfWhere?.let { throw it }
        return safe
    }

    companion object {
        private val phones = Rampart.keys
        private val own = Residence.aside

        fun fresh(): KeysForTest = put(KeysForTest())
        fun none(): KeysForTest = put(KeysForTest(safe = false))

        private fun put(keys: KeysForTest): KeysForTest {
            Rampart.keys = keys
            Residence.aside = { it() }
            return keys
        }

        /** What is done aside done on a thread of its own, as on the phone. */
        fun onItsOwnThread() {
            Residence.aside = own
        }

        /** The phone's own again, as every test finds them. */
        fun gone() {
            Rampart.keys = phones
            Residence.aside = own
        }
    }
}
