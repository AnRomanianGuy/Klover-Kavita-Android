package com.romanianguy.klover.data.downloads

import java.io.File

// downloads live in a folder per account, so accounts never share or delete each other's copies. Chapter folders and an
// index.json straight in [base] are from before accounts: the first account on their server takes them over
class DownloadFolders(val base: File) {
    fun files(key: String) = DownloadFiles(File(base, key))

    fun store(key: String) = DownloadStore(File(base, "$key/index.json"))

    fun delete(key: String) {
        File(base, key).deleteRecursively()
    }

    // moves the old downloads that came from [server] into the folder of the account; ones from other servers stay for
    // an account on that server. Safe to run again after an interruption
    fun adopt(key: String, server: String) {
        val old = DownloadStore(File(base, "index.json"))
        if (!old.isReadable()) return
        val legacy = old.load()
        val mine = legacy.filter { it.server == server }
        if (mine.isEmpty()) return
        val store = store(key)
        if (!store.isReadable()) return
        val files = files(key)
        val adopted = mine.filter { entry ->
            val from = File(base, entry.chapterId.toString())
            val to = files.dir(entry.chapterId)
            when {
                !from.exists() -> true
                to.exists() -> from.deleteRecursively()
                else -> {
                    files.root.mkdirs()
                    from.renameTo(to)
                }
            }
        }
        if (adopted.isEmpty()) return
        // what the account already has wins; the index is written before the old one forgets the entries
        store.save((adopted.associateBy { it.chapterId } + store.load().associateBy { it.chapterId }).values.toList())
        val gone = adopted.map { it.chapterId }.toSet()
        old.save(legacy.filterNot { it.chapterId in gone })
    }
}
