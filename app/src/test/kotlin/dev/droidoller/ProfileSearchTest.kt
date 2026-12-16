package dev.droidoller

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileSearchTest {
    @Test fun ranksNameMatchesBeforeDescriptionAndAuthorMatches() {
        val entries = listOf(
            CommunityEntry("one.json", "Gamepad", author = "Racer"),
            CommunityEntry("two.json", "Two hands", description = "For racing games, by a racer"),
            CommunityEntry("three.json", "Racer", description = "An arcade layout"),
            CommunityEntry("four.json", "Racer compact"),
            CommunityEntry("five.json", "Platformer"),
        )
        val selected = entries.rankedProfileMatches {
            profileMatchRank("RaCeR", it.title, it.description, it.author)
        }
        assertEquals(listOf("three.json", "four.json", "two.json", "one.json"), selected.map { it.filename })
        assertEquals(entries, entries.rankedProfileMatches {
            profileMatchRank("", it.title, it.description, it.author)
        })
    }

    @Test fun usesFilenameBeforeCommunityDetailsArrive() {
        val entry = CommunityEntry("arcade-racer.json")
        assertEquals(0, profileMatchRank("arcade racer", entry.title, entry.description, entry.author))
    }
}
