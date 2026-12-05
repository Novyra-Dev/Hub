package dev.hub.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class UtilTest {
    @Test fun addsHttpsWhenMissing() = assertEquals("https://github.com", normalizeUrl("github.com"))
    @Test fun keepsExistingScheme() = assertEquals("http://a.io/x", normalizeUrl("  http://a.io/x "))
    @Test fun rejectsOtherSchemes() {
        assertNull(normalizeUrl("ftp://x.com"))
        assertNull(normalizeUrl("javascript:alert(1)"))
    }
    @Test fun rejectsNonsense() {
        assertNull(normalizeUrl(""))
        assertNull(normalizeUrl("hello"))
        assertNull(normalizeUrl("a b.com"))
    }
    @Test fun hostStripsWww() = assertEquals("github.com", hostOf("https://www.github.com/a/b"))

    @Test fun relativeTimes() {
        val now = 1_000_000_000_000L
        assertEquals("Never visited", relativeTime(now, 0))
        assertEquals("Just now", relativeTime(now, now - 30_000))
        assertEquals("5 min ago", relativeTime(now, now - 5 * 60_000))
        assertEquals("3 h ago", relativeTime(now, now - 3 * 3_600_000L))
        assertEquals("Yesterday", relativeTime(now, now - 30 * 3_600_000L))
        assertEquals("5 days ago", relativeTime(now, now - 5 * 86_400_000L))
    }

    // ---- share ----
    @Test fun sharedLinkTakesTitleFromTextBeforeTheLink() {
        val s = extractSharedLink("Great post\nhttps://a.com/p?x=1).", null)
        assertEquals("https://a.com/p?x=1", s?.url)
        assertEquals("Great post", s?.name)
    }
    @Test fun sharedSubjectWinsOverTextBeforeTheLink() {
        val s = extractSharedLink("Look https://a.com", "My Site")
        assertEquals("My Site", s?.name)
    }
    @Test fun sharedBareDomainIsAccepted() = assertEquals("https://github.com", extractSharedLink("github.com", null)?.url)
    @Test fun sharedTextWithoutLinkIsRejected() {
        assertNull(extractSharedLink("hello there", null))
        assertNull(extractSharedLink(null, "x"))
        assertNull(extractSharedLink("   ", null))
    }

    // ---- merge / import ----
    @Test fun mergeSkipsDuplicatesAndBadLinks() {
        val existing = listOf(Site(1, "A", "https://a.com"))
        val incoming = listOf(
            Site(0, "A again", "https://A.com/"),
            Site(0, " B ", "b.com", lastVisited = 5, visits = 2),
            Site(0, "bad", "javascript:alert(1)"),
        )
        val r = mergeSites(existing, incoming, now = 1000L)
        assertEquals(1, r.added)
        assertEquals(2, r.skipped)
        assertEquals(2, r.sites.size)
        val b = r.sites[1]
        assertEquals("B", b.name)
        assertEquals("https://b.com", b.url)
        assertEquals(1000L, b.id)
        assertEquals(2, b.visits)
    }
    @Test fun mergeGivesEachNewSiteItsOwnId() {
        val r = mergeSites(emptyList(), listOf(Site(7, "A", "a.com"), Site(7, "B", "b.com")), now = 50L)
        assertEquals(listOf(50L, 51L), r.sites.map { it.id })
    }
    @Test fun mergeNamesBlankSitesAfterTheirHost() {
        val r = mergeSites(emptyList(), listOf(Site(1, "  ", "https://www.example.org/x")), now = 1L)
        assertEquals("example.org", r.sites.single().name)
    }
    @Test fun readLimitedStopsAtTheCap() {
        assertNull(readLimited(ByteArrayInputStream(ByteArray(10)), 5))
        assertEquals(10, readLimited(ByteArrayInputStream(ByteArray(10)), 10)?.size)
    }

    // ---- sorting ----
    private val sample = listOf(
        Site(1, "beta", "https://b.com", lastVisited = 300, visits = 1),
        Site(2, "Alpha", "https://a.com", lastVisited = 100, visits = 9),
        Site(3, "gamma", "https://g.com", lastVisited = 200, visits = 4, pinned = true),
    )
    @Test fun pinnedAlwaysComesFirst() {
        for (m in SortMode.entries) assertEquals(3L, sortSites(sample, m).first().id)
    }
    @Test fun recentSortsByLastVisitAfterPinned() = assertEquals(listOf(3L, 1L, 2L), sortSites(sample, SortMode.RECENT).map { it.id })
    @Test fun visitsSortsMostVisitedFirst() = assertEquals(listOf(3L, 2L, 1L), sortSites(sample, SortMode.VISITS).map { it.id })
    @Test fun nameIgnoresCase() = assertEquals(listOf(3L, 2L, 1L), sortSites(sample, SortMode.NAME).map { it.id })
    @Test fun addedSortsNewestIdFirst() = assertEquals(listOf(3L, 2L, 1L), sortSites(sample, SortMode.ADDED).map { it.id })
    @Test fun exportFileNameHasDate() = assertTrue(exportFileName(0L).matches(Regex("hub-sites-\\d{4}-\\d{2}-\\d{2}\\.json")))
}
