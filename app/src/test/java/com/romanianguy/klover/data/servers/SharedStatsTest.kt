package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.session.SharedFolders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SharedStatsTest {
    private val root = Files.createTempDirectory("shared").toFile()

    private fun days(seconds: Long) = """{"2026-12-01":{"seconds":$seconds,"pages":10,"chapters":1}}"""

    private fun account(key: String, seconds: Long?, pace: String? = null) {
        val dir = File(root, key).apply { mkdirs() }
        if (seconds != null) File(dir, "stats.json").writeText(days(seconds))
        if (pace != null) File(dir, "pace.json").writeText(pace)
    }

    private fun stats() = SharedStats(
        object : SharedFolders {
            override fun folder(key: String) = File(root, key)

            override fun flushAll() = Unit
        },
    )

    @Test
    fun theAccountThatHasReadTheMostBecomesTheSharedSet() {
        account("a", 600, pace = "{\"a\":1}")
        account("b", 9_000, pace = "{\"b\":1}")
        stats().joined(MergeGroup(listOf("a", "b"), "g1"), listOf("a", "b"))
        val shared = File(root, "shared-g1")
        assertEquals(days(9_000), File(shared, "stats.json").readText())
        assertEquals("{\"b\":1}", File(shared, "pace.json").readText())
    }

    @Test
    fun aJoinerThatHasReadLessDoesNotReplaceTheSharedSet() {
        File(root, "shared-g1").apply { mkdirs() }.let { File(it, "stats.json").writeText(days(5_000)) }
        account("c", 100)
        stats().joined(MergeGroup(listOf("a", "b", "c"), "g1"), listOf("c"))
        assertEquals(days(5_000), File(root, "shared-g1/stats.json").readText())
    }

    @Test
    fun aJoinerThatHasReadMoreReplacesIt() {
        File(root, "shared-g1").apply { mkdirs() }.let { File(it, "stats.json").writeText(days(5_000)) }
        account("c", 70_000)
        stats().joined(MergeGroup(listOf("a", "b", "c"), "g1"), listOf("c"))
        assertEquals(days(70_000), File(root, "shared-g1/stats.json").readText())
    }

    @Test
    fun aFileTheWinnerLacksIsNotLeftBehindFromAnotherSet() {
        account("a", 100, pace = "{\"a\":1}")
        account("b", 900)
        stats().joined(MergeGroup(listOf("a", "b"), "g1"), listOf("a", "b"))
        assertFalse(File(root, "shared-g1/pace.json").exists())
    }

    @Test
    fun noStatsAnywhereCreatesNothing() {
        account("a", null)
        account("b", null)
        stats().joined(MergeGroup(listOf("a", "b"), "g1"), listOf("a", "b"))
        assertFalse(File(root, "shared-g1/stats.json").exists())
    }

    @Test
    fun anAccountThatLeavesTakesTheSharedSetWithIt() {
        File(root, "shared-g1").apply { mkdirs() }.let { File(it, "stats.json").writeText(days(9_000)) }
        account("a", 10)
        stats().left("g1", "a", groupEnded = false)
        assertEquals(days(9_000), File(root, "a/stats.json").readText())
        assertTrue(File(root, "shared-g1/stats.json").exists())
    }
}
