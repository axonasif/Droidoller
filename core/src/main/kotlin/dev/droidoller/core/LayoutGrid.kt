package dev.droidoller.core

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/** The same square lattice is drawn and used for placement. Coordinates are in pixels. */
fun snapControlCenter(position: Float, extent: Float, radius: Float, step: Float): Float {
    val center = extent * .5f
    val inset = radius.coerceIn(0f, center)
    val clamped = position.coerceIn(inset, extent - inset)
    if (step <= 0f) return clamped
    val first = ceil((inset - center) / step)
    val last = floor((extent - inset - center) / step)
    val cell = round((clamped - center) / step).coerceIn(first, last)
    return center + step * cell
}
