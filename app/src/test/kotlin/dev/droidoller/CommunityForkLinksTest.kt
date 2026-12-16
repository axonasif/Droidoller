package dev.droidoller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommunityForkLinksTest {
    @Test fun uploadAndPullRequestTargetTheContributorFork() {
        val links = checkNotNull(CommunityForkLinks.fromOwner(" @example-owner "))
        assertEquals("https://github.com/example-owner/Droidoller/upload/main/community-profiles", links.upload)
        assertEquals("https://github.com/github-activity/Droidoller/compare/main...example-owner:main?expand=1", links.pullRequest)
    }

    @Test fun rejectsNonOwnerInputBeforeBuildingLinks() {
        val invalidOwners = listOf("", "@", "display name", "owner/repo", "owner?x=1", "a--b", "a".repeat(40))
        for (owner in invalidOwners) assertNull(owner, CommunityForkLinks.fromOwner(owner))
    }
}
