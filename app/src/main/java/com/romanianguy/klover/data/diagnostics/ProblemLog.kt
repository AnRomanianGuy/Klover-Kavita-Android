package com.romanianguy.klover.data.diagnostics

import java.io.File

data class Problem(val text: String, val count: Int, val at: Long)

data class Crash(val at: Long, val build: String, val text: String)

// what went wrong lately, kept on this phone for the diagnostic report: the last crash in a file (it has to survive the
// process) and the last few failed requests in memory. Nothing in here leaves the phone unless the reader copies the report
class ProblemLog(private val dir: File, private val clock: () -> Long = System::currentTimeMillis) {
    private val recent = ArrayDeque<Problem>()

    @Synchronized
    fun note(text: String) {
        val clean = scrub(text, MAX_LINE)
        val last = recent.lastOrNull()
        if (last != null && last.text == clean) {
            recent[recent.lastIndex] = last.copy(count = last.count + 1, at = clock())
            return
        }
        recent.addLast(Problem(clean, 1, clock()))
        while (recent.size > KEEP) recent.removeFirst()
    }

    @Synchronized
    fun recent(): List<Problem> = recent.toList()

    // the build goes with it, since the next run may be a newer version
    fun recordCrash(thread: Thread, error: Throwable, build: String) {
        runCatching {
            dir.mkdirs()
            File(dir, CRASH_FILE).writeText("${clock()}\n$build\nThread ${thread.name}\n${describe(error)}")
        }
    }

    fun lastCrash(): Crash? = runCatching {
        val lines = File(dir, CRASH_FILE).takeIf { it.isFile }?.readLines() ?: return null
        val at = lines.getOrNull(0)?.toLongOrNull() ?: return null
        Crash(at, lines.getOrNull(1).orEmpty(), lines.drop(2).joinToString("\n"))
    }.getOrNull()

    fun clearCrash() {
        File(dir, CRASH_FILE).delete()
    }

    private companion object {
        const val KEEP = 20
        const val MAX_LINE = 160
        const val CRASH_FILE = "last-crash.txt"
    }
}

private val URL = Regex("""https?://\S+""")
private val ADDRESS = Regex("""\b\d{1,3}(\.\d{1,3}){3}(:\d+)?\b""")

// no address survives: a crash message can quote the url that failed. The JSON parser quotes a piece of the reply after
// "JSON input", which can hold a title or a summary, so everything from there on is dropped
fun scrub(text: String, limit: Int = Int.MAX_VALUE): String {
    val clean = text.substringBefore("JSON input").replace(URL, "<url>").replace(ADDRESS, "<address>").replace('\n', ' ').trim()
    return if (clean.length > limit) clean.take(limit) + "..." else clean
}

// the error, its stack and up to three causes, with the messages scrubbed. The names are readable because the release
// build is not obfuscated
fun describe(error: Throwable, frames: Int = 25): String = buildString {
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < 4) {
        if (depth > 0) append("Caused by: ")
        append(current.javaClass.name)
        current.message?.let { append(": ").append(scrub(it, 300)) }
        append('\n')
        val shown = if (depth == 0) frames else 8
        current.stackTrace.take(shown).forEach { append("    at ").append(it).append('\n') }
        current = current.cause?.takeIf { it !== current }
        depth++
    }
}.trimEnd()
