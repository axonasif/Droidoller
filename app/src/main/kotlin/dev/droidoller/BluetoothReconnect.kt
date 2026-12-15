package dev.droidoller

/** Recent successful hosts, with at most one automatic connection attempt per foreground session. */
internal class BluetoothReconnect(saved: List<String>, private val save: (List<String>) -> Unit) {
    var enabled = true
    var recent = saved.filter { ADDRESS.matches(it) }.distinct().take(MAX_HOSTS)
        private set
    private var attempted = false

    fun begin() { attempted = false }

    fun skipForSession() { attempted = true }

    fun connected(address: String) {
        val next = (listOf(address) + recent.filterNot { it == address }).take(MAX_HOSTS)
        if (next == recent) return
        recent = next
        save(next)
    }

    fun target(paired: List<String>): String? {
        if (!enabled || attempted) return null
        return recent.firstOrNull { it in paired }?.also { attempted = true }
    }

    private companion object {
        const val MAX_HOSTS = 5
        val ADDRESS = Regex("(?:[0-9A-F]{2}:){5}[0-9A-F]{2}", RegexOption.IGNORE_CASE)
    }
}

/** A manual selection takes precedence over reconnects and callbacks from another host. */
internal class BluetoothHostSelection {
    var target: String? = null
        private set
    var allowsAutomaticConnection = true
        private set

    fun select(address: String?) {
        target = address
        allowsAutomaticConnection = false
    }

    fun allowConnections() {
        target = null
        allowsAutomaticConnection = true
    }

    fun accepts(address: String) = allowsAutomaticConnection || address == target
}
