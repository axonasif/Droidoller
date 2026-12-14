package dev.droidoller.core

/** Posts a callback on the input thread and returns a function that cancels it. */
fun interface MacroScheduler {
    fun post(delayMillis: Long, action: () -> Unit): () -> Unit
}

/** A touch triggers one sequence. A held touch extends its final step. */
internal class ButtonMacros(private val input: InputState, private val scheduler: MacroScheduler) {
    private val active = mutableMapOf<String, Run>()

    fun start(control: Control, macro: ButtonMacro) {
        val previous = active.remove(control.id)
        previous?.cancelTimer()
        if (previous != null) input.release(control.id)

        val run = Run(control.id, listOf(control.button) + macro.followUps, macro.tapMillis.toLong())
        active[control.id] = run
        if (previous == null) run.pressStep() else run.post(STEP_GAP_MILLIS, run::pressStep)
    }

    fun up(id: String) {
        active[id]?.releaseTouch()
    }

    fun cancel(id: String) {
        active.remove(id)?.cancelTimer()
        input.releaseButton(id, cancelled = true)
    }

    fun cancelAll() {
        for ((id, run) in active) {
            run.cancelTimer()
            input.releaseButton(id, cancelled = true)
        }
        active.clear()
    }

    private inner class Run(
        private val id: String,
        private val steps: List<Button>,
        private val tapMillis: Long,
    ) {
        private var step = 0
        private var held = true
        private var waitingForRelease = false
        private var cancel: (() -> Unit)? = null

        fun pressStep() {
            input.button(id, steps[step])
            post(tapMillis, ::afterTap)
        }

        private fun afterTap() {
            if (step == steps.lastIndex) {
                if (held) waitingForRelease = true else finish()
                return
            }
            input.release(id)
            step++
            post(STEP_GAP_MILLIS, ::pressStep)
        }

        fun releaseTouch() {
            held = false
            if (waitingForRelease) finish()
        }

        fun post(delayMillis: Long, action: () -> Unit) {
            cancel = scheduler.post(delayMillis) {
                if (active[id] === this) {
                    cancel = null
                    action()
                }
            }
        }

        fun cancelTimer() {
            cancel?.invoke()
            cancel = null
        }

        private fun finish() {
            active.remove(id)
            input.release(id)
        }
    }

    companion object {
        private const val STEP_GAP_MILLIS = 40L
    }
}
