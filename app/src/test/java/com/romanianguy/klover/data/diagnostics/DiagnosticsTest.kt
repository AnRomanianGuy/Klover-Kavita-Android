package com.romanianguy.klover.data.diagnostics

import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.VerticalEnglish
import com.romanianguy.klover.data.prefs.VerticalText
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class DiagnosticsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun log(clock: () -> Long = { 1_000L }) = ProblemLog(folder.newFolder(), clock)

    @Test
    fun theReportSaysWhetherAnExperimentalSwitchIsOn() {
        assertEquals("Experimental: none on, vertical text off, guided view off", experimentalLine(AppSettings()))
        val books = experimentalLine(AppSettings(verticalText = VerticalText.Books, verticalEnglish = VerticalEnglish.Words))
        assertEquals("Experimental: ON, vertical text on for books that ask for it, English Words, guided view off", books)
        assertEquals("Experimental: ON, vertical text off, guided view on", experimentalLine(AppSettings(guidedView = true)))
        assertEquals("Experimental: ON, vertical text off, guided view on with outlines", experimentalLine(AppSettings(guidedView = true, outlinePanels = true)))
        assertTrue(experimentalLine(AppSettings(verticalText = VerticalText.All)).startsWith("Experimental: ON, vertical text on for all text"))
    }

    @Test
    fun aMessageLosesItsAddresses() {
        val clean = scrub("failed to connect to https://my.server.example:5000/api/x?apiKey=secret and 192.168.1.20:5000")
        assertFalse(clean.contains("example"))
        assertFalse(clean.contains("secret"))
        assertFalse(clean.contains("192.168"))
        assertEquals("failed to connect to <url> and <address>", clean)
    }

    @Test
    fun theHostIsReadFromTheAddressWhateverItsShape() {
        assertEquals("fd00::1", serverHost("http://[fd00::1]:5000"))
        assertEquals("my.server.example", serverHost("https://My.Server.Example:5000/x"))
        assertEquals("192.168.1.5", serverHost("http://192.168.1.5:5000"))
        assertNull(serverHost("not an address"))
        assertNull(serverHost(null))
        assertEquals("home network", addressKind(serverHost("http://[fd00::1]:5000")!!))
    }

    @Test
    fun theServersNameIsCleanedWhateverItsCase() {
        val host = "my.server.example"
        assertEquals("failed to <server> twice", cleanServer("failed to My.Server.Example twice", host, includeServer = false))
        assertEquals("failed to My.Server.Example twice", cleanServer("failed to My.Server.Example twice", host, includeServer = true))
    }

    @Test
    fun aTinyOrMissingHostIsNeverReplaced() {
        assertEquals("a nasty crash [x]", cleanServer("a nasty crash [x]", "x", includeServer = false))
        assertEquals("a nasty crash", cleanServer("a nasty crash", "", includeServer = false))
        assertEquals("a nasty crash", cleanServer("a nasty crash", null, includeServer = false))
        assertEquals("nasty <server>.", cleanServer("nasty nas.", "nas", includeServer = false))
    }

    @Test
    fun anIpv6ServerIsCleanedWithoutTouchingOtherBrackets() {
        val text = "connect to [fd00::1]:5000 failed at [Lcom/x;"
        assertEquals("connect to [<server>]:5000 failed at [Lcom/x;", cleanServer(text, "fd00::1", includeServer = false))
        assertEquals("connect to <address> failed at [Lcom/x;", cleanServer(text, "fd00::1", includeServer = true))
    }

    @Test
    fun ipv6AddressesAreScrubbedLikeIpv4Ones() {
        assertEquals("connect to <address> failed", scrubbed("connect to fe80::1ff:fe23:4567:890a failed"))
        assertEquals("connect to <address> failed", scrubbed("connect to 2001:db8:85a3:0:0:8a2e:370:7334 failed"))
        assertEquals("connect to <address> failed", scrubbed("connect to [2001:db8::1]:8080 failed"))
        assertEquals("from <address> to <address>", scrubbed("from ::1 to 10.0.0.5:80"))
    }

    @Test
    fun timesAndNamesWithColonsAreNotTakenForIpv6() {
        assertEquals("at 12:30:45 in Foo::bar", scrubbed("at 12:30:45 in Foo::bar"))
    }

    @Test
    fun aQuotedPieceOfTheServersReplyIsDropped() {
        val clean = scrub("Unexpected JSON token at offset 12: Expected ','\nJSON input: {\"name\":\"My Private Series\"}")
        assertFalse(clean.contains("Private"))
        assertTrue(clean.startsWith("Unexpected JSON token at offset 12"))
    }

    @Test
    fun aLongMessageIsCutAndKeptOnOneLine() {
        val clean = scrub("a\nb\n" + "c".repeat(500), limit = 50)
        assertFalse(clean.contains('\n'))
        assertEquals(53, clean.length)
    }

    @Test
    fun anErrorIsDescribedWithItsStackAndItsCauses() {
        val text = describe(IllegalStateException("bad state at http://10.0.0.5/x", IOException("disk")))
        assertTrue(text.startsWith("java.lang.IllegalStateException: bad state at <url>"))
        assertTrue(text.contains("Caused by: java.io.IOException: disk"))
        assertTrue(text.contains("    at com.romanianguy.klover.data.diagnostics.DiagnosticsTest"))
        assertFalse(text.contains("10.0.0.5"))
    }

    @Test
    fun aCrashSurvivesInAFileWithItsBuild() {
        var now = 5_000L
        val problems = log { now }
        assertNull(problems.lastCrash())
        problems.recordCrash(Thread.currentThread(), IllegalArgumentException("boom"), "1.2 (4)")
        now = 9_000L
        val crash = problems.lastCrash()
        assertNotNull(crash)
        assertEquals(5_000L, crash!!.at)
        assertEquals("1.2 (4)", crash.build)
        assertTrue(crash.text.contains("java.lang.IllegalArgumentException: boom"))
        problems.clearCrash()
        assertNull(problems.lastCrash())
    }

    @Test
    fun theSameProblemTwiceInARowIsCountedNotRepeated() {
        val problems = log()
        problems.note("GET /api/Series/{n} answered 500")
        problems.note("GET /api/Series/{n} answered 500")
        problems.note("GET /api/Reader/image failed: SocketTimeoutException")
        val recent = problems.recent()
        assertEquals(2, recent.size)
        assertEquals(2, recent[0].count)
    }

    @Test
    fun onlyTheLastFewProblemsAreKept() {
        val problems = log()
        repeat(50) { problems.note("problem $it") }
        val recent = problems.recent()
        assertEquals(20, recent.size)
        assertEquals("problem 49", recent.last().text)
    }

    private fun clientFailing(error: IOException? = null, code: Int = 200, log: ProblemLog): OkHttpClient {
        val answer = Interceptor { chain ->
            if (error != null) throw error
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body("".toResponseBody()).build()
        }
        return OkHttpClient.Builder().addInterceptor(FailureNoter(log)).addInterceptor(answer).build()
    }

    @Test
    fun aFailedRequestIsNotedWithoutHostQueryOrNumbers() {
        val problems = log()
        val client = clientFailing(code = 404, log = problems)
        client.newCall(Request.Builder().url("https://secret.example:5000/api/Series/123/chapter/45?apiKey=k&q=name").build()).execute().close()
        val text = problems.recent().single().text
        assertEquals("GET /api/Series/{n}/chapter/{n} answered 404", text)
    }

    @Test
    fun aVersionInAPathNameIsNotTakenForAnId() {
        val problems = log()
        val client = clientFailing(code = 500, log = problems)
        client.newCall(Request.Builder().url("http://x.example/api/Series/recently-added-v2/7").build()).execute().close()
        assertEquals("GET /api/Series/recently-added-v2/{n} answered 500", problems.recent().single().text)
    }

    @Test
    fun aRequestThatThrewIsNotedByTheKindOfError() {
        val problems = log()
        val client = clientFailing(error = java.net.SocketTimeoutException("timeout to 10.0.0.2"), log = problems)
        runCatching { client.newCall(Request.Builder().url("http://10.0.0.2:5000/api/Library/libraries").build()).execute() }
        assertEquals("GET /api/Library/libraries failed: SocketTimeoutException", problems.recent().single().text)
    }

    @Test
    fun aGoodAnswerLeavesNothing() {
        val problems = log()
        clientFailing(code = 200, log = problems).newCall(Request.Builder().url("http://x.example/api/a").build()).execute().close()
        assertTrue(problems.recent().isEmpty())
    }

    @Test
    fun theReportHasAHeadingPerSectionAndSaysWhatIsLeftOut() {
        val text = renderReport(
            listOf(ReportSection("App", listOf("Version: 1.2 (build 4)")), ReportSection("Empty", emptyList())),
            includesServer = false,
        )
        assertTrue(text.contains("## App\nVersion: 1.2 (build 4)"))
        assertFalse(text.contains("## Empty"))
        assertTrue(text.contains("the server address"))
        assertFalse(renderReport(emptyList(), includesServer = true).contains("the server address"))
    }

    @Test
    fun anAddressIsOnlyToldApartAsHomeOrInternet() {
        assertEquals("home network", addressKind("192.168.1.5"))
        assertEquals("home network", addressKind("10.0.2.2"))
        assertEquals("home network", addressKind("172.20.0.1"))
        assertEquals("home network", addressKind("kavita.local"))
        assertEquals("home network", addressKind("nas"))
        assertEquals("home network", addressKind("100.88.1.2"))
        assertEquals("internet", addressKind("172.32.0.1"))
        assertEquals("internet", addressKind("books.example.com"))
        assertEquals("internet", addressKind("8.8.8.8"))
    }

    @Test
    fun theAgeOfAProblemReadsInPlainWords() {
        assertEquals("just now", ago(30_000))
        assertEquals("5 min ago", ago(5 * 60_000L))
        assertEquals("3 h ago", ago(3 * 3_600_000L))
        assertEquals("2 days ago", ago(48 * 3_600_000L))
    }

    @Test
    fun theInstallerIsNamedInPlainWords() {
        assertEquals("F-Droid", describeInstaller("org.fdroid.fdroid", null))
        assertEquals("Obtainium", describeInstaller("dev.imranr.obtainium", null))
        assertEquals("Obtainium", describeInstaller("dev.imranr.obtainium.fdroid", null))
        assertEquals("Google Play", describeInstaller("com.android.vending", null))
        assertEquals("adb (a developer install)", describeInstaller("com.android.shell", null))
        assertTrue(describeInstaller("com.google.android.packageinstaller", "com.android.chrome").contains("unknown sources"))
        assertEquals("Obtainium, through the system installer", describeInstaller("com.google.android.packageinstaller", "dev.imranr.obtainium"))
        assertTrue(describeInstaller(null, null).startsWith("unknown"))
    }

    @Test
    fun anotherAppsNameIsNotRevealed() {
        assertEquals("another app", describeInstaller("com.example.my.private.store", null))
        assertFalse(describeInstaller("com.google.android.packageinstaller", "com.example.secret").contains("secret"))
    }

    @Test
    fun theSigningKeyIsToldApart() {
        assertEquals("Klover's release key", describeSigner(RELEASE_KEY.uppercase()))
        assertTrue(describeSigner("ab12cd34ef56aa").startsWith("a different key (ab12cd34ef56"))
        assertEquals("unknown", describeSigner(null))
    }
}
