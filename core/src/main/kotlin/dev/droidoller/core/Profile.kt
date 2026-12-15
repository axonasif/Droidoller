package dev.droidoller.core

data class ButtonMacro(
    val followUps: List<Button> = listOf(Button.EAST),
    val tapMillis: Int = DEFAULT_TAP_MILLIS,
) {
    init {
        require(followUps.size in 1..MAX_FOLLOW_UPS) { "A macro needs 1 to $MAX_FOLLOW_UPS follow-up outputs." }
        require(tapMillis in TAP_MILLIS) { "Macro tap length must be 40–500 ms." }
    }

    companion object {
        const val MAX_FOLLOW_UPS = 7
        const val DEFAULT_TAP_MILLIS = 80
        val TAP_MILLIS = 40..500
    }
}

enum class HapticStyle(val label: String) {
    AUTO("Automatic"), OFF("Off"), FIRM("Firm click"), LIGHT("Light tap"), SNAP("Snap"),
    DOUBLE("Double tap"), BUMPER("Bumper"), TRIGGER("Trigger"), ROCKER("D-pad"),
    STICK_CLICK("Stick click"), SYSTEM("Menu click");

    companion object {
        fun forButton(button: Button): HapticStyle = when (button) {
            Button.EAST -> FIRM
            Button.SOUTH -> LIGHT
            Button.NORTH -> SNAP
            Button.WEST -> DOUBLE
            Button.L, Button.R -> BUMPER
            Button.ZL, Button.ZR -> TRIGGER
            Button.UP, Button.DOWN, Button.LEFT, Button.RIGHT -> ROCKER
            Button.L3, Button.R3 -> STICK_CLICK
            Button.PLUS, Button.MINUS, Button.HOME, Button.CAPTURE -> SYSTEM
        }
    }
}

enum class VolumeKey(val label: String, val badge: String) {
    UP("Volume up", "Vol +"), DOWN("Volume down", "Vol -"),
}

data class Control(
    val id: String,
    val kind: ControlKind,
    val x: Float,
    val y: Float,
    val size: Float,
    val label: String = "",
    val button: Button = Button.EAST,
    val stick: StickConfig = StickConfig(),
    val opacity: Float = 1f,
    val color: Int = 0xff19212a.toInt(),
    val hidden: Boolean = false,
    val pressure: Boolean = false,
    val macro: ButtonMacro? = null,
    val haptic: HapticStyle = HapticStyle.AUTO,
    val tapToHold: Boolean = false,
    val description: String = "",
    val volumeKeys: Set<VolumeKey> = emptySet(),
) {
    init {
        require(macro == null || kind == ControlKind.BUTTON) { "Only touch buttons can run a macro." }
        require(!tapToHold || (kind == ControlKind.BUTTON && macro == null)) {
            "Tap to hold requires a regular touch button."
        }
        require(volumeKeys.isEmpty() || kind == ControlKind.BUTTON) { "Only buttons can use volume keys." }
    }

    fun hapticStyle(): HapticStyle = when {
        kind == ControlKind.STICK -> HapticStyle.OFF
        haptic != HapticStyle.AUTO -> haptic
        kind == ControlKind.DPAD -> HapticStyle.ROCKER
        else -> HapticStyle.forButton(button)
    }
}

data class Profile(
    val id: String,
    val name: String,
    val controls: List<Control>,
    val preset: String = "standard",
    val labels: Labels = Labels.NINTENDO,
    val combined: Boolean = false,
    val combinedX: Axis = Axis.LX,
    val combinedY: Axis = Axis.RY,
    val motion: MotionConfig = MotionConfig(),
    val swipeButtons: Boolean = false,
    val rollButtons: Boolean = false,
    val showGuideOnFirstPlay: Boolean = true,
)

object Presets {
    private const val ICE = 0xff132d36.toInt()
    private const val LILAC = 0xff27243a.toInt()

    val profiles = listOf(standard(), racing("racing", "Conventional racing"),
        racing("combined", "Combined racing"), racing("tilt", "Tilt steering"))
    fun baseline(id: String) = profiles.firstOrNull { it.id == id } ?: profiles.first()

    private fun button(id: String, x: Float, y: Float, button: Button, label: String = "",
        size: Float = .092f, color: Int = 0xff19212a.toInt()) =
        Control(id, ControlKind.BUTTON, x, y, size, label, button, color = color)

    private fun standard() = Profile("standard", "Standard gamepad", listOf(
        button("zl", .10f, .15f, Button.ZL), button("l", .23f, .15f, Button.L),
        button("r", .77f, .15f, Button.R), button("zr", .90f, .15f, Button.ZR),
        button("minus", .42f, .19f, Button.MINUS, size = .07f),
        button("plus", .58f, .19f, Button.PLUS, size = .07f),
        Control("left-stick", ControlKind.STICK, .15f, .45f, .142f, "LEFT STICK", color = ICE),
        Control("dpad", ControlKind.DPAD, .27f, .76f, .127f),
        Control("right-stick", ControlKind.STICK, .73f, .76f, .142f, "RIGHT STICK",
            stick = StickConfig(Axis.RX, Axis.RY), color = LILAC),
        button("north", .85f, .29f, Button.NORTH, color = LILAC),
        button("west", .788f, .45f, Button.WEST),
        button("east", .912f, .45f, Button.EAST, color = ICE),
        button("south", .85f, .61f, Button.SOUTH),
        button("l3", .36f, .46f, Button.L3, size = .067f),
        button("r3", .64f, .46f, Button.R3, size = .067f),
        button("capture", .43f, .79f, Button.CAPTURE, size = .07f),
        button("home", .57f, .79f, Button.HOME, size = .07f),
    ), swipeButtons = true)

    private fun racing(id: String, name: String): Profile {
        val combined = id == "combined"
        val tilt = id == "tilt"
        val controls = listOf(
            button("drift", .17f, .35f, Button.ZR, "DRIFT", .146f, ICE),
            button("item", .17f, .73f, Button.ZL, "ITEM", .146f, LILAC),
            button("rear", .40f, .57f, Button.NORTH, "REAR", .106f),
            button("pause", .52f, .25f, Button.PLUS, "PAUSE", .086f),
            Control("upper", ControlKind.STICK, .80f, .28f, .159f,
                if (combined) "↑ THROTTLE" else "STEER",
                stick = StickConfig(Axis.LX, Axis.NONE, combined = true), color = ICE, hidden = tilt),
            Control("lower", ControlKind.STICK, .80f, .76f, .159f, "↓ THROTTLE",
                stick = StickConfig(Axis.NONE, Axis.RY, invertY = true, combined = true), color = LILAC),
        )
        return Profile(id, name, controls, id, combined = combined,
            motion = MotionConfig(mode = if (tilt) MotionMode.TILT else MotionMode.DISABLED),
            swipeButtons = true)
    }
}
