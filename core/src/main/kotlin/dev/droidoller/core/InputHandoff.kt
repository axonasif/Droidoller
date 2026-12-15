package dev.droidoller.core

/** Records the first successful local send for a touchscreen sample. Uses Android uptime in the app. */
class InputHandoff(private val nowMillis: () -> Long) {
    private data class Sample(val eventMillis: Long, val sentMillis: Long)
    @Volatile private var newest: Sample? = null
    @Volatile private var ignoredThrough = -1L

    fun sent(state: PadState) {
        val time = state.touchEventMillis
        if (time <= ignoredThrough || time <= (newest?.eventMillis ?: -1)) return
        newest = Sample(time, nowMillis())
    }

    fun latestMillis(): Long? = newest?.takeIf { it.eventMillis > ignoredThrough && nowMillis() - it.sentMillis <= 2_000 }
        ?.let { (it.sentMillis - it.eventMillis).coerceAtLeast(0) }

    fun clear() {
        ignoredThrough = nowMillis()
        newest = null
    }
}
