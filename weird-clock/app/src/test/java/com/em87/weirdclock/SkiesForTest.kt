package com.em87.weirdclock

/**
 * A sky as it is at an instant, read out into one picture, for the tests
 * that ask what there is over the world. Of a [SatelliteClouds.Field] this
 * size it is that field, to the byte.
 */
internal fun Sky.pictureAt(ms: Long, width: Int = 720, height: Int = 360): SatelliteClouds.Field {
    val then = at(ms)
    return SatelliteClouds.Field(width, height, ByteArray(width * height) { i ->
        then.over((i % width + 0.5) / width, (i / width + 0.5) / height).toByte()
    })
}
