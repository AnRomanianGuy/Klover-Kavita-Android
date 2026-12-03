package com.romanianguy.klover.data.tracking

import com.romanianguy.klover.data.network.KavitaJson
import com.romanianguy.klover.data.session.SingleFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class TrackerTest {
    // AniList as far as Klover asks it: answers by what the request is, and keeps what it was asked
    private class FakeAniList : Interceptor {
        val requests = ArrayList<String>()
        var offline = false
        var badToken = false
        var entry: String = "null"
        var chapters: String = "null"
        var found: List<Pair<Int, String>> = emptyList()

        val saves: List<JsonObject>
            get() = requests.filter { "SaveMediaListEntry" in it }.map { variables(it) }

        fun variables(body: String): JsonObject = KavitaJson.parseToJsonElement(body).jsonObject["variables"]!!.jsonObject

        private fun media(id: Int, title: String) =
            """{"id":$id,"title":{"romaji":"$title"},"synonyms":[],"chapters":$chapters,"volumes":null,"format":"MANGA""""

        override fun intercept(chain: Interceptor.Chain): Response {
            val buffer = Buffer().also { chain.request().body!!.writeTo(it) }
            val body = buffer.readUtf8()
            requests += body
            if (offline) throw IOException("no network")
            if (badToken) return answer(chain, 400, """{"errors":[{"message":"Invalid token"}]}""")
            val json = when {
                "Viewer" in body -> """{"data":{"Viewer":{"id":7,"name":"reader"}}}"""
                "Page(" in body ->
                    """{"data":{"Page":{"media":[${found.joinToString(",") { (id, title) -> media(id, title) + "}" }}]}}}"""
                "SaveMediaListEntry" in body ->
                    """{"data":{"SaveMediaListEntry":{"id":9,"status":"CURRENT","progress":1,"progressVolumes":0,"score":0}}}"""
                "Media(" in body -> """{"data":{"Media":${media(1, "Blue Box")},"mediaListEntry":$entry}}}"""
                else -> """{"data":{}}"""
            }
            return answer(chain, 200, json)
        }

        private fun answer(chain: Interceptor.Chain, code: Int, json: String) = Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("fake")
            .body(json.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private class Rig(scope: TestScope, val aniList: FakeAniList) {
        var clock = 0L
        val tracker = Tracker(
            api = AniListApi(
                OkHttpClient.Builder().addInterceptor(aniList).build(),
                url = { "http://anilist.test" },
                io = UnconfinedTestDispatcher(scope.testScheduler),
            ),
            storage = SingleFile(Files.createTempFile("tracking", ".json").toFile()),
            // not the test's own children (the stores never end) and not background work, so advanceUntilIdle runs them
            scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scope.testScheduler)),
            seal = { "sealed:$it" },
            unseal = { it.removePrefix("sealed:") },
            quietMs = 1_000,
            now = { clock },
            today = { FuzzyDate(2026, 12, 3) },
            backoff = { 30_000L },
        )
    }

    private fun TestScope.rig(connected: Boolean = true, setup: FakeAniList.() -> Unit = {}): Rig {
        val aniList = FakeAniList().apply(setup)
        val rig = Rig(this, aniList)
        if (connected) {
            rig.tracker.finishSignIn("token")
            advanceUntilIdle()
        }
        return rig
    }

    private val blueBox = TrackMedia(1, "Blue Box")

    @Test
    fun signingInKeepsTheNameAndASealedToken() = runTest {
        val rig = rig()
        val state = rig.tracker.state.value
        assertTrue(state.connected)
        assertEquals("reader", state.userName)
        assertEquals("sealed:token", state.token)
        assertEquals(SignIn.Idle, rig.tracker.signIn.value)
    }

    @Test
    fun aFailedSignInSaysSoAndKeepsNothing() = runTest {
        val rig = rig(connected = false) { badToken = true }
        rig.tracker.finishSignIn("nope")
        advanceUntilIdle()
        assertFalse(rig.tracker.state.value.connected)
        assertEquals(SignIn.Failed, rig.tracker.signIn.value)
    }

    @Test
    fun aFinishedChapterOfALinkedSeriesMovesTheEntry() = runTest {
        val rig = rig()
        rig.tracker.linkTo(10, blueBox)
        rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = 5))
        advanceUntilIdle()
        val save = rig.aniList.saves.single()
        assertEquals("5", save["p"]!!.jsonPrimitive.content)
        assertEquals("CURRENT", save["st"]!!.jsonPrimitive.content)
        assertTrue(rig.tracker.state.value.pending.isEmpty())
    }

    @Test
    fun anEntryFurtherAlongIsNotTakenBack() = runTest {
        val rig = rig {
            entry = """{"id":4,"status":"CURRENT","progress":8,"progressVolumes":0,"score":0}"""
        }
        rig.tracker.linkTo(10, blueBox)
        rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = 5))
        advanceUntilIdle()
        assertTrue(rig.aniList.saves.isEmpty())
    }

    @Test
    fun chaptersFinishedCloseTogetherAreSentOnce() = runTest {
        val rig = rig()
        rig.tracker.linkTo(10, blueBox)
        for (chapter in 1..3) rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = chapter))
        advanceUntilIdle()
        assertEquals(listOf("3"), rig.aniList.saves.map { it["p"]!!.jsonPrimitive.content })
    }

    @Test
    fun nothingIsSentWhenNotSignedIn() = runTest {
        val rig = rig(connected = false)
        rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = 5))
        advanceUntilIdle()
        assertTrue(rig.aniList.requests.isEmpty())
    }

    @Test
    fun aSeriesWithTheSameTitleIsLinkedAndUpdated() = runTest {
        val rig = rig { found = listOf(1 to "Blue Box", 2 to "Blue Box Gaiden") }
        rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = 2))
        advanceUntilIdle()
        val link = rig.tracker.link(10)!!
        assertEquals(1, link.mediaId)
        assertTrue(link.auto)
        assertEquals(1, rig.aniList.saves.size)
    }

    @Test
    fun aTitleWithTwoMatchesIsNotLinked() = runTest {
        val rig = rig { found = listOf(1 to "Blue Box", 3 to "blue box") }
        rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = 2))
        advanceUntilIdle()
        assertNull(rig.tracker.link(10))
        assertTrue(rig.aniList.saves.isEmpty())
    }

    @Test
    fun linkingByTitleCanBeSwitchedOff() = runTest {
        val rig = rig { found = listOf(1 to "Blue Box") }
        rig.tracker.setAutoLink(false)
        rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = 2))
        advanceUntilIdle()
        assertNull(rig.tracker.link(10))
        assertTrue(rig.aniList.requests.none { "Page(" in it })
    }

    @Test
    fun whatCouldNotBeSentIsKeptAndSentWhenTheNetworkIsBack() = runTest {
        val rig = rig()
        rig.tracker.linkTo(10, blueBox)
        rig.aniList.offline = true
        rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = 5))
        advanceTimeBy(5_000)
        assertEquals(1, rig.tracker.state.value.pending.size)
        rig.aniList.offline = false
        rig.tracker.nudge()
        advanceUntilIdle()
        assertTrue(rig.tracker.state.value.pending.isEmpty())
        assertEquals("5", rig.aniList.saves.single()["p"]!!.jsonPrimitive.content)
    }

    @Test
    fun aTokenAniListRefusesSignsOut() = runTest {
        val rig = rig()
        rig.tracker.linkTo(10, blueBox)
        rig.aniList.badToken = true
        rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = 5))
        advanceUntilIdle()
        assertFalse(rig.tracker.state.value.connected)
        assertTrue(rig.tracker.state.value.pending.isEmpty())
        assertEquals("the link is kept for the next sign-in", 1, rig.tracker.state.value.links.size)
    }

    @Test
    fun signingOutForgetsTheTokenButNotTheLinks() = runTest {
        val rig = rig()
        rig.tracker.linkTo(10, blueBox)
        rig.tracker.signOut()
        val state = rig.tracker.state.value
        assertFalse(state.connected)
        assertEquals("", state.token)
        assertEquals(1, state.links.size)
    }

    @Test
    fun aLinkCanBeTakenOffAndItsWaitingUpdateWithIt() = runTest {
        val rig = rig()
        rig.tracker.linkTo(10, blueBox)
        rig.aniList.offline = true
        rig.tracker.note(10, listOf("Blue Box"), ReadPoint(chapter = 5))
        advanceTimeBy(5_000)
        rig.tracker.unlink(10)
        assertNull(rig.tracker.link(10))
        assertTrue(rig.tracker.state.value.pending.isEmpty())
    }
}
