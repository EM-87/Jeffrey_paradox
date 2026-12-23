package com.em87.weirdclock

object Roman {

    private val NUMERALS = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
        100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
        10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
    )

    /** A number as it is written now, and was in print: IX for nine. */
    fun of(value: Int): String = written(value, NUMERALS)

    /** And as Rome mostly wrote it, on its lists and on its stones: VIIII, each figure added to the last. */
    fun added(value: Int): String = written(value, NUMERALS.filter { it.second.length == 1 })

    private fun written(value: Int, numerals: List<Pair<Int, String>>): String {
        var remainder = value
        val sb = StringBuilder()
        for ((weight, symbol) in numerals) {
            while (remainder >= weight) {
                sb.append(symbol)
                remainder -= weight
            }
        }
        return sb.toString()
    }
}
