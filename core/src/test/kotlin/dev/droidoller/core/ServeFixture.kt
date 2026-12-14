package dev.droidoller.core

/** Hosts a deterministic controller so tools/dsu_client.py can exercise the production UDP server. */
fun main(args: Array<String>) {
    val port = args.getOrNull(0)?.toInt() ?: Dsu.DEFAULT_PORT
    val rate = args.getOrNull(1)?.toInt() ?: 125
    val pressure = Pressures.from(intArrayOf(0, 0, 0, 0, 255, 0, 0, 0, 0, 0, 160, 0))
    val state = PadState(
        buttons = Button.WEST.bit or Button.ZR.bit, lx = -.5f, ly = .25f, rx = .75f, ry = -1f,
        pressures = pressure, motion = MotionSample(123456, .25f, -1f, .5f, 90f, -45f, 10f),
    )
    DsuServer(Identity(0x10203040, byteArrayOf(2, 6, 9, 12, 15, 21)), { state }, { 0x04 }).use {
        it.start(port, rate)
        while (it.stats.state == ServerState.STARTING) Thread.sleep(20)
        check(it.stats.state == ServerState.RUNNING) { it.stats.error ?: "Server did not start" }
        println("Ready on UDP $port at $rate Hz")
        Thread.sleep(20_000)
    }
}
