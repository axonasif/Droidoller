package dev.droidoller.core

/** Reports physical key ownership. The shared logical output handles tap timing. */
class VolumeButtons(private val input: InputState) {
    private data class Source(val key: Int)
    private val pressed = mutableSetOf<Int>()

    fun owns(key: Int) = key in pressed

    fun down(key: Int, button: Button) {
        if (pressed.add(key)) input.button(Source(key), button)
    }

    fun up(key: Int, cancelled: Boolean = false) {
        if (pressed.remove(key)) input.releaseButton(Source(key), cancelled)
    }

    fun clear() = input.frame {
        for (key in pressed) input.releaseButton(Source(key), cancelled = true)
        pressed.clear()
    }
}
