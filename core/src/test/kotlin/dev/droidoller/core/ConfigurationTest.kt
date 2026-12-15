package dev.droidoller.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ConfigurationTest {
    @Test fun guideDescriptionsAndOptionalFeedbackSettingsRoundTrip() {
        val preset = Presets.profiles.first()
        val profile = preset.copy(showGuideOnFirstPlay = false, controls = preset.controls.map { control ->
            if (control.id == "l") control.copy(description = "Trail a shell for defense") else control
        })
        val imported = Configuration.import(Configuration.export(profile))
        assertEquals(profile, imported.copy(id = profile.id))
        assertEquals(profile, Configuration.loadProfiles(Configuration.saveProfiles(listOf(profile))).single())

        val settings = Settings(showInputTiming = true, stickFeedback = StickFeedbackSettings(
            enabled = false, strength = .82f, feel = StickFeel.FIRM, edge = true, straight = true, visualCenter = false,
        ))
        assertEquals(settings, Configuration.decodeSettings(Configuration.encodeSettings(settings)))
        assertFalse(Configuration.decodeSettings("{}").showInputTiming)
    }
    @Test fun savesBuiltInProfilesWithAndroidJson() {
        val presets = Presets.profiles
        val changed = presets.map { profile ->
            if (profile.id == "combined") {
                profile.copy(controls = profile.controls.map { it.copy(opacity = .62f) })
            } else profile
        }
        assertEquals(changed, Configuration.loadProfiles(Configuration.saveProfiles(changed)))
    }

    @Test fun profileExportImportRetainsSettingsAndCreatesIndependentIdentity() {
        val baseline = Presets.baseline("combined")
        val first = baseline.controls.first().copy(hidden = true, pressure = true, opacity = .4f, label = "USE")
        val edited = baseline.copy(name = "My racing layout", labels = Labels.XBOX,
            combinedX = Axis.RX, combinedY = Axis.LY, controls = listOf(first) + baseline.controls.drop(1),
            motion = MotionConfig(MotionMode.BOTH, Axis.RX, 36f, 1.4f, .14f, .6f, true))
        val json = Configuration.export(edited)
        assertEquals(Configuration.SCHEMA, JSONObject(json).getInt("schema"))
        val result = Configuration.import(json)
        assertNotEquals(edited.id, result.id)
        assertEquals(edited, result.copy(id = edited.id))
        assertEquals(listOf(edited, baseline), Configuration.loadProfiles(Configuration.saveProfiles(listOf(edited, baseline.copy(id = "another"))))
            .map { if (it.id == "another") it.copy(id = baseline.id) else it })
    }

    @Test fun rejectsMalformedOutOfRangeAndTooManyControls() {
        val original = Configuration.export(Presets.baseline("standard"))
        val malformed = listOf("", "{broken", "{\"schema\":2}", " ".repeat(Configuration.MAX_BYTES + 10),
            "[ ".repeat(20) + "0" + "]".repeat(20), original + original,
            JSONObject(original).put("schema", Configuration.SCHEMA + 1).toString())
        for (source in malformed) assertThrows(Exception::class.java) { Configuration.import(source) }
        val objectValue = JSONObject(original)
        val controls = objectValue.getJSONArray("controls")
        controls.getJSONObject(0).put("size", 2.0)
        assertThrows(IllegalArgumentException::class.java) { Configuration.import(objectValue.toString()) }
        controls.getJSONObject(0).put("size", .1)
        controls.getJSONObject(0).put("id", controls.getJSONObject(1).getString("id"))
        assertThrows(IllegalArgumentException::class.java) { Configuration.import(objectValue.toString()) }
        repeat(48) { controls.put(JSONObject()) }
        assertThrows(IllegalArgumentException::class.java) { Configuration.import(objectValue.toString()) }
    }

    @Test fun migratesSchemaOneAndPreservesLegacyAxisInversion() {
        val source = JSONObject(Configuration.export(Presets.baseline("combined"))).put("schema", 1)
        source.remove("motion")
        source.remove("combinedX")
        source.remove("combinedY")
        val controls = source.getJSONArray("controls")
        repeat(controls.length()) { controls.getJSONObject(it).getJSONObject("stick").remove("combined") }
        val imported = Configuration.import(source.toString())
        assertEquals(Axis.LX, imported.combinedX)
        assertEquals(Axis.RY, imported.combinedY)
        assertEquals(MotionMode.DISABLED, imported.motion.mode)
        assertTrue(imported.controls.first { it.id == "lower" }.stick.combined)
        assertTrue(imported.controls.first { it.id == "lower" }.stick.invertY)
    }

    @Test fun validProfilesSurviveMalformedSiblingAndResetPreservesName() {
        val base = Presets.baseline("combined")
        val edited = base.copy(id = "custom", name = "Custom", combined = false, controls = emptyList())
        val saved = "[{},${Configuration.export(edited)}]"
        assertEquals(listOf(edited), Configuration.loadProfiles(saved))
        assertEquals(Presets.profiles, Configuration.loadProfiles("[{}]"))
        assertEquals(base.copy(id = "custom", name = "Custom"), Configuration.reset(edited))
    }

    @Test fun preservesMacroThroughProfileSaveAndExport() {
        val preset = Presets.baseline("standard")
        val edited = preset.copy(controls = preset.controls.map { control ->
            if (control.id == "r") control.copy(macro = ButtonMacro(listOf(Button.EAST, Button.ZR), 100))
            else control
        })
        assertEquals(listOf(edited), Configuration.loadProfiles(Configuration.saveProfiles(listOf(edited))))
        assertEquals(edited, Configuration.import(Configuration.export(edited)).copy(id = edited.id))
    }

    @Test fun perControlHapticsPersistAndOlderProfilesUseAutomaticSignatures() {
        val base = Presets.baseline("standard")
        val customized = base.copy(controls = base.controls.map {
            when (it.id) {
                "east" -> it.copy(haptic = HapticStyle.DOUBLE)
                "r" -> it.copy(haptic = HapticStyle.OFF)
                else -> it
            }
        })
        assertEquals(customized, Configuration.loadProfiles(Configuration.saveProfiles(listOf(customized))).single())
        assertEquals(customized, Configuration.import(Configuration.export(customized)).copy(id = base.id))
        assertEquals(HapticStyle.DOUBLE, customized.controls.first { it.id == "east" }.hapticStyle())
        assertEquals(HapticStyle.OFF, customized.controls.first { it.id == "r" }.hapticStyle())

        val previous = JSONObject(Configuration.export(base)).put("schema", 3)
        val automatic = Configuration.loadProfiles("[$previous]").single().controls.associateBy { it.id }
        assertEquals(HapticStyle.FIRM, automatic.getValue("east").hapticStyle())
        assertEquals(HapticStyle.BUMPER, automatic.getValue("r").hapticStyle())
        assertEquals(HapticStyle.TRIGGER, automatic.getValue("zr").hapticStyle())
        assertEquals(HapticStyle.ROCKER, automatic.getValue("dpad").hapticStyle())
        val face = listOf("east", "south", "north", "west")
        assertEquals(4, face.map { automatic.getValue(it).hapticStyle() }.toSet().size)
    }

    @Test fun swipeButtonsAreStoredPerProfileAndOffInOlderProfiles() {
        val preset = Presets.baseline("standard")
        val enabled = preset.copy(id = "swipe", swipeButtons = true)
        val saved = listOf(preset, enabled)
        assertEquals(saved, Configuration.loadProfiles(Configuration.saveProfiles(saved)))
        assertTrue(Configuration.import(Configuration.export(enabled)).swipeButtons)

        val old = JSONObject(Configuration.export(preset))
        old.remove("swipeButtons")
        assertEquals(preset, Configuration.loadProfiles("[$old]").single())
        assertFalse(Configuration.reset(enabled).swipeButtons)
    }

    @Test fun olderProfilesKeepTheirExistingButtonsWithoutMacros() {
        val preset = Presets.baseline("standard")
        val old = JSONObject(Configuration.export(preset)).put("schema", 2)
        val loaded = Configuration.loadProfiles("[${old}]").single()
        assertEquals(preset, loaded)
        assertTrue(loaded.controls.none { it.macro != null })
    }

    @Test fun rejectsInvalidMacroOutputsAndTimingOnImport() {
        val preset = Presets.baseline("standard")
        val source = JSONObject(Configuration.export(preset))
        val control = source.getJSONArray("controls").getJSONObject(0)
        for (body in listOf(
            """{"tapMillis":10,"followUps":["EAST"]}""",
            """{"tapMillis":80,"followUps":[]}""",
            """{"tapMillis":80,"followUps":["A"]}""",
            """{"tapMillis":80.5,"followUps":["EAST"]}""",
            """{"tapMillis":80,"followUps":["EAST","EAST","EAST","EAST","EAST","EAST","EAST","EAST"]}""",
        )) {
            control.put("macro", JSONObject(body))
            assertThrows(IllegalArgumentException::class.java) { Configuration.import(source.toString()) }
        }
        control.put("kind", "STICK")
        control.put("macro", JSONObject("""{"tapMillis":80,"followUps":["EAST"]}"""))
        assertThrows(IllegalArgumentException::class.java) { Configuration.import(source.toString()) }
    }

    @Test fun settingsRoundTripAndRecoverIndividualInvalidValues() {
        val settings = Settings(23567, 250, false, .88f, false, .75f)
        assertEquals(settings, Configuration.decodeSettings(Configuration.encodeSettings(settings)))
        assertEquals(Settings(), Configuration.decodeSettings("broken"))
        val salvaged = Configuration.decodeSettings("""{"port":-1,"rate":60,"brightness":8,"volumeUp":"bad","animations":false}""")
        assertEquals(Settings(rate = 60, animations = false), salvaged)
    }

    @Test fun legacyVolumeKeysBecomeProfileBindingsAndTravelWithExports() {
        val legacy = Configuration.legacyVolumeKeys("""{"volumeUp":"L","volumeDown":"L"}""")
        val gamepad = Configuration.migrateVolumeKeys(Presets.baseline("standard"), legacy)
        val l = gamepad.controls.single { it.button == Button.L }
        assertEquals(setOf(VolumeKey.UP, VolumeKey.DOWN), l.volumeKeys)
        assertEquals(l, Configuration.import(Configuration.export(gamepad)).controls.single { it.id == l.id })

        val racing = Configuration.migrateVolumeKeys(Presets.baseline("racing"), legacy)
        val hardwareOnly = racing.controls.single { it.button == Button.L }
        assertTrue(hardwareOnly.hidden)
        assertEquals(legacy.keys, hardwareOnly.volumeKeys)
        assertEquals(racing, Configuration.migrateVolumeKeys(racing, legacy))
        assertFalse(Configuration.encodeSettings(Settings()).contains("volumeUp"))
    }

    @Test fun recentProfilesKeepExplicitVolumeAssignmentsAndOlderProfilesDefaultToNone() {
        val preset = Presets.baseline("standard")
        val first = preset.controls.first().copy(volumeKeys = setOf(VolumeKey.UP))
        val profile = preset.copy(controls = listOf(first) + preset.controls.drop(1))
        val migrated = Configuration.migrateVolumeKeys(profile, mapOf(VolumeKey.UP to Button.L))
        assertEquals(profile, migrated)
        assertEquals(profile, Configuration.loadProfiles(Configuration.saveProfiles(listOf(profile))).single())
        assertTrue(Configuration.import(JSONObject(Configuration.export(preset)).put("schema", 4).toString())
            .controls.all { it.volumeKeys.isEmpty() })
    }

    @Test fun retainsRolledButtonsAndGridAndRumblePreferences() {
        val profile = Presets.baseline("racing").copy(rollButtons = true)
        assertEquals(profile, Configuration.loadProfiles(Configuration.saveProfiles(listOf(profile))).single())
        val settings = Settings(snapToGrid = false, gridDp = 24, gameRumble = true, rumbleStrength = .45f,
            rumblePlayback = RumblePlayback.DIRECT)
        assertEquals(settings, Configuration.decodeSettings(Configuration.encodeSettings(settings)))
        assertEquals(16, Configuration.decodeSettings("""{"gridDp":22000}""").gridDp)
        for (legacy in listOf("DROIDOLLER", "PEANUTS", "bad")) {
            val migrated = Configuration.decodeSettings("""{"rumblePlayback":"$legacy"}""")
            assertEquals(RumblePlayback.IMMERSIVE, migrated.rumblePlayback)
        }
        assertEquals(RumblePlayback.IMMERSIVE, Configuration.decodeSettings("{}").rumblePlayback)
    }

    @Test fun tapToHoldSurvivesSavingAndSharingAndDefaultsOffForOlderProfiles() {
        val preset = Presets.baseline("standard")
        val profile = preset.copy(controls = preset.controls.map { it.copy(tapToHold = it.id == "l") })
        assertEquals(profile, Configuration.loadProfiles(Configuration.saveProfiles(listOf(profile))).single())
        assertEquals(profile.controls, Configuration.import(Configuration.export(profile)).controls)
        assertTrue(Configuration.import(Configuration.export(preset)).controls.none { it.tapToHold })
    }

    @Test fun defaultsToBluetoothAndEnablesBothKindsOfFeedback() {
        val defaults = Configuration.decodeSettings("{}")
        assertEquals(Transport.BLUETOOTH, defaults.transport)
        assertTrue(defaults.haptics)
        assertTrue(defaults.bluetoothRumble)
        assertTrue(defaults.gameRumble)
        assertEquals(.5f, defaults.hapticStrength, 0f)
        assertEquals(1f, defaults.rumbleStrength, 0f)
    }

    @Test fun preservesSavedTransportAndFeedbackPreferences() {
        val settings = Settings(transport = Transport.DSU, haptics = false, bluetoothRumble = false,
            gameRumble = false, hapticStrength = .25f, rumbleStrength = .4f, bluetoothAutoReconnect = false)
        assertEquals(settings, Configuration.decodeSettings(Configuration.encodeSettings(settings)))
        assertEquals(Settings(gameRumble = false), Configuration.decodeSettings("""{"gameRumble":false}"""))
    }
}
