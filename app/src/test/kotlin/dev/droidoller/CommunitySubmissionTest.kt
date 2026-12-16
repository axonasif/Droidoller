package dev.droidoller

import org.junit.Assert.assertEquals
import org.junit.Test

class CommunitySubmissionTest {
    @Test fun newFileLinkTargetsUpstreamWithOnlyTheFilename() {
        assertEquals(
            "https://github.com/github-activity/Droidoller/new/main/community-profiles?filename=Standard-gamepad.json",
            communityEditorUrl("Standard gamepad"),
        )
    }

    @Test fun profileNamesCannotChangeTheDestinationOrAddQueryParameters() {
        assertEquals("Mario-Kart-test-value-bad.json", profileFilename("../Mario Kart/test?value=bad"))
        assertEquals("droidoller-profile.json", profileFilename("🎮"))
    }
}
