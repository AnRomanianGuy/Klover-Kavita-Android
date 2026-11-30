package com.romanianguy.klover.data.diagnostics

import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.VerticalText

class ReportSection(val title: String, val lines: List<String>)

private const val LEFT_OUT = "Left out on purpose: your username, password and API key, library, series and chapter names, " +
    "and your reading history."
private const val LEFT_OUT_WITHOUT_SERVER = "Left out on purpose: the server address, your username, password and API key, " +
    "library, series and chapter names, and your reading history."

// the report as plain text for an issue: a heading per section, one fact per line
fun renderReport(sections: List<ReportSection>, includesServer: Boolean): String = buildString {
    appendLine("Klover diagnostic report")
    appendLine("Made on this phone when you asked for it. Klover does not send it anywhere.")
    appendLine("Check it for anything private before you share it. It is your responsibility what you post.")
    for (section in sections) {
        if (section.lines.isEmpty()) continue
        appendLine()
        appendLine("## ${section.title}")
        section.lines.forEach { appendLine(it) }
    }
    appendLine()
    append(if (includesServer) LEFT_OUT else LEFT_OUT_WITHOUT_SERVER)
}

// "3 min ago", for when a problem happened
fun ago(millis: Long): String {
    val seconds = millis / 1000
    return when {
        seconds < 90 -> "just now"
        seconds < 90 * 60 -> "${(seconds + 30) / 60} min ago"
        seconds < 36 * 3600 -> "${(seconds + 1800) / 3600} h ago"
        else -> "${(seconds + 43200) / 86400} days ago"
    }
}

// whether an address is on the home network (a private or link-local number, a .local name or a bare name) or on the internet.
// Only this goes in the report, not the address
fun addressKind(host: String): String {
    val h = host.lowercase().trim('[', ']')
    val parts = h.split('.')
    val numbers = parts.mapNotNull { it.toIntOrNull() }
    val local = when {
        h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home") -> true
        numbers.size == 4 && parts.size == 4 -> {
            val (a, b) = numbers
            a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) ||
                (a == 169 && b == 254) || (a == 100 && b in 64..127)
        }
        h.contains(':') -> h.startsWith("fe80") || h.startsWith("fc") || h.startsWith("fd") || h == "::1"
        !h.contains('.') -> true
        else -> false
    }
    return if (local) "home network" else "internet"
}

// the switches that are marked experimental in Settings, so a report says at once whether one of them is on
fun experimentalLine(s: AppSettings): String {
    val vertical = when (s.verticalText) {
        VerticalText.Off -> "vertical text off"
        VerticalText.Books -> "vertical text on for books that ask for it, English ${s.verticalEnglish}"
        VerticalText.All -> "vertical text on for all text, English ${s.verticalEnglish}"
    }
    val guided = if (s.guidedView) "guided view on${if (s.outlinePanels) " with outlines" else ""}" else "guided view off"
    val anyOn = s.verticalText != VerticalText.Off || s.guidedView
    return "Experimental: ${if (anyOn) "ON, " else "none on, "}$vertical, $guided"
}
