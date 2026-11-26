package com.romanianguy.klover.data.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DownloadFoldersTest {
    private fun entry(id: Int, server: String = "http://a") = DownloadEntry(
        chapterId = id, seriesId = 1, server = server, seriesName = "S", title = "T$id", format = 0, state = DownloadState.Completed,
    )

    private fun withFolders(block: (DownloadFolders, File) -> Unit) {
        val base = kotlin.io.path.createTempDirectory("downloads").toFile()
        try {
            block(DownloadFolders(base), base)
        } finally {
            base.deleteRecursively()
        }
    }

    // a download as the version before accounts left it: index.json and one folder per chapter in the base folder
    private fun legacy(base: File, vararg entries: DownloadEntry) {
        DownloadStore(File(base, "index.json")).save(entries.toList())
        for (e in entries) File(base, e.chapterId.toString()).apply { mkdirs() }.resolve("p0").writeText("page")
    }

    @Test
    fun theFirstAccountOnAServerTakesTheOldDownloads() = withFolders { folders, base ->
        legacy(base, entry(1), entry(2))
        folders.adopt("acc1", "http://a")

        assertEquals(listOf(1, 2), folders.store("acc1").load().map { it.chapterId }.sorted())
        assertEquals("page", folders.files("acc1").page(1, 0).readText())
        assertFalse(File(base, "1").exists())
        assertEquals(emptyList<DownloadEntry>(), DownloadStore(File(base, "index.json")).load())
    }

    @Test
    fun downloadsFromAnotherServerStayForAnAccountOnThatServer() = withFolders { folders, base ->
        legacy(base, entry(1, "http://a"), entry(2, "http://b"))
        folders.adopt("acc1", "http://a")

        assertEquals(listOf(1), folders.store("acc1").load().map { it.chapterId })
        assertEquals(listOf(2), DownloadStore(File(base, "index.json")).load().map { it.chapterId })
        assertTrue(File(base, "2/p0").isFile)

        folders.adopt("acc2", "http://b")
        assertEquals(listOf(2), folders.store("acc2").load().map { it.chapterId })
        assertEquals("page", folders.files("acc2").page(2, 0).readText())
    }

    @Test
    fun anotherAccountOnTheSameServerGetsNothingAfterTheFirst() = withFolders { folders, base ->
        legacy(base, entry(1))
        folders.adopt("acc1", "http://a")
        folders.adopt("acc2", "http://a")

        assertEquals(listOf(1), folders.store("acc1").load().map { it.chapterId })
        assertEquals(emptyList<DownloadEntry>(), folders.store("acc2").load())
    }

    @Test
    fun adoptingAgainChangesNothing() = withFolders { folders, base ->
        legacy(base, entry(1))
        folders.adopt("acc1", "http://a")
        val once = folders.store("acc1").load()
        folders.adopt("acc1", "http://a")

        assertEquals(once, folders.store("acc1").load())
        assertEquals("page", folders.files("acc1").page(1, 0).readText())
    }

    @Test
    fun anInterruptedAdoptionFinishesTheNextTime() = withFolders { folders, base ->
        legacy(base, entry(1), entry(2))
        // the folder of chapter 1 had already moved when the app stopped, the indexes were not written yet
        folders.files("acc1").root.mkdirs()
        File(base, "1").renameTo(folders.files("acc1").dir(1))

        folders.adopt("acc1", "http://a")

        assertEquals(listOf(1, 2), folders.store("acc1").load().map { it.chapterId }.sorted())
        assertEquals("page", folders.files("acc1").page(1, 0).readText())
        assertEquals("page", folders.files("acc1").page(2, 0).readText())
        assertEquals(emptyList<DownloadEntry>(), DownloadStore(File(base, "index.json")).load())
    }

    @Test
    fun anUnreadableOldIndexIsLeftAlone() = withFolders { folders, base ->
        legacy(base, entry(1))
        File(base, "index.json").writeText("{not json")
        folders.adopt("acc1", "http://a")

        assertEquals(emptyList<DownloadEntry>(), folders.store("acc1").load())
        assertTrue(File(base, "1/p0").isFile)
    }

    @Test
    fun accountsKeepTheirOwnCopiesOfTheSameChapter() = withFolders { folders, _ ->
        for (key in listOf("acc1", "acc2")) {
            folders.files(key).dir(7).mkdirs()
            folders.files(key).page(7, 0).writeText(key)
            folders.store(key).save(listOf(entry(7)))
        }
        folders.delete("acc1")

        assertFalse(folders.files("acc1").dir(7).exists())
        assertEquals(emptyList<DownloadEntry>(), folders.store("acc1").load())
        assertEquals("acc2", folders.files("acc2").page(7, 0).readText())
        assertEquals(listOf(7), folders.store("acc2").load().map { it.chapterId })
    }
}
