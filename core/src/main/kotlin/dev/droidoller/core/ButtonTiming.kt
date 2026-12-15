package dev.droidoller.core

/** Keeps distinct logical taps visible to a polling receiver after input sources have been merged. */
internal class ButtonTiming(
    private val scheduler: MacroScheduler,
    private val nowMillis: () -> Long,
    private val publish: () -> Unit,
) {
    private var requested = 0
    private var output = 0
    private var pending = 0
    private var timedDirections = 0
    private var lastVisible = 0
    private val transitions = IntArray(32)
    private val nextEdge = LongArray(32) { Long.MIN_VALUE }
    private val lastPressure = IntArray(Pressures.buttons.size)
    private var scheduledAt = Long.MAX_VALUE
    private var cancelTimer: (() -> Unit)? = null

    fun update(mask: Int, pressures: IntArray, cancelled: Int, retriggered: Int): Int {
        // Direction changes stay immediate unless a directional button explicitly replays a latch.
        val replayedDirections = retriggered and IMMEDIATE and lastVisible
        timedDirections = timedDirections or replayedDirections
        requested = requested or replayedDirections
        output = output or replayedDirections
        val immediate = IMMEDIATE and timedDirections.inv()
        val timedMask = mask and immediate.inv()
        val forceRelease = cancelled and timedMask.inv() and immediate.inv()
        if (forceRelease != 0) {
            output = output and forceRelease.inv()
            pending = pending and forceRelease.inv()
            requested = requested and forceRelease.inv()
            forEachBit(forceRelease) { _, index ->
                transitions[index] = 0
                nextEdge[index] = Long.MIN_VALUE
            }
        }

        val replay = retriggered and requested
        forEachBit(replay, ::queueEdge)
        requested = requested and replay.inv()
        forEachBit(timedMask xor requested, ::queueEdge)
        requested = timedMask

        var earliest = Long.MAX_VALUE
        if (pending != 0) {
            val now = nowMillis()
            forEachBit(pending) { bit, index ->
                if (now >= nextEdge[index]) {
                    output = output xor bit
                    nextEdge[index] = now + if (output and bit != 0) PRESS_MILLIS else RELEASE_MILLIS
                    if (--transitions[index] == 0) pending = pending and bit.inv()
                }
                if (pending and bit != 0) earliest = minOf(earliest, nextEdge[index])
            }
            schedule(earliest, now)
        } else if (cancelTimer != null) {
            schedule(Long.MAX_VALUE, 0L)
        }

        val visible = output or (mask and immediate)
        lastVisible = visible
        timedDirections = timedDirections and (output or requested or pending)
        for (i in pressures.indices) {
            val bit = Pressures.buttons[i].bit
            if (mask and bit != 0) lastPressure[i] = pressures[i]
            pressures[i] = if (visible and bit != 0) lastPressure[i] else 0
        }
        return visible
    }

    fun clear() {
        schedule(Long.MAX_VALUE, 0L)
        requested = 0
        output = 0
        pending = 0
        timedDirections = 0
        lastVisible = 0
        transitions.fill(0)
        nextEdge.fill(Long.MIN_VALUE)
        lastPressure.fill(0)
    }

    private fun queueEdge(bit: Int, index: Int) {
        // At capacity, two opposite edges cancel at the end of the queue. The latest state wins.
        transitions[index] += if (transitions[index] < MAX_QUEUED_EDGES) 1 else -1
        pending = pending or bit
    }

    private fun schedule(at: Long, now: Long) {
        if (at == scheduledAt) return
        cancelTimer?.invoke()
        scheduledAt = at
        cancelTimer = if (at == Long.MAX_VALUE) null else scheduler.post(at - now) {
            scheduledAt = Long.MAX_VALUE
            cancelTimer = null
            publish()
        }
    }

    private inline fun forEachBit(value: Int, handle: (bit: Int, index: Int) -> Unit) {
        var remaining = value
        while (remaining != 0) {
            val index = Integer.numberOfTrailingZeros(remaining)
            val bit = 1 shl index
            handle(bit, index)
            remaining = remaining xor bit
        }
    }

    companion object {
        const val PRESS_MILLIS = 35L
        const val RELEASE_MILLIS = 17L
        private const val MAX_QUEUED_EDGES = 4
        // Directional changes must immediately release the opposite direction.
        private val IMMEDIATE = Button.LEFT.bit or Button.RIGHT.bit or Button.UP.bit or Button.DOWN.bit
    }
}
