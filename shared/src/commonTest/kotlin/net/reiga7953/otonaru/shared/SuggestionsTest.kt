package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class SuggestionsTest {
    private val index = SuggestionIndex(
        mapOf(
            SuggestionKind.TAG to listOf(
                NamedEntry("耳かき", 5000, mapOf("en-us" to TagName("Ear Cleaning"))),
                NamedEntry("囁き", 9000),
                NamedEntry("ささやき耳かき", 10),
            ),
            SuggestionKind.CIRCLE to listOf(NamedEntry("Sound Lab", 30)),
            SuggestionKind.VA to listOf(NamedEntry("耳野 ささら", 200)),
        ),
    )

    private fun texts(text: String, language: Language = Language.JA) = index.suggest(text, language).map { it.text }

    @Test
    fun plainWordSuggestsEveryKindPrefixMatchesFirst() {
        assertEquals(listOf("\$tag:耳かき\$ ", "\$va:耳野 ささら\$ ", "\$tag:ささやき耳かき\$ "), texts("耳"))
    }

    @Test
    fun keepsWhatComesBeforeTheWordAndHandlesExclusion() {
        assertEquals(listOf("\$tag:囁き\$ \$-tag:耳かき\$ "), texts("\$tag:囁き\$ -ear", Language.EN))
        assertEquals("Ear Cleaning", index.suggest("-ear", Language.EN).single().label)
    }

    @Test
    fun namespaceLimitsTheKindAndNamesMayContainSpaces() {
        assertEquals(listOf("\$va:耳野 ささら\$ "), texts("\$va:耳"))
        assertEquals(listOf("耳 \$circle:Sound Lab\$ "), texts("耳 \$circle:sound l"))
    }

    @Test
    fun noSuggestionsForFinishedTermsOtherConditionsOrNothingTyped() {
        assertEquals(emptyList(), texts("\$tag:耳かき\$"))
        assertEquals(emptyList(), texts("\$rate:4"))
        assertEquals(emptyList(), texts("耳 "))
        assertEquals(emptyList(), texts(""))
    }

    @Test
    fun listsAKindByWorksCountAndFiltersByTheNameInAnyLanguage() {
        fun all(filter: String, kind: SuggestionKind = SuggestionKind.TAG) = index.all(kind, filter, Language.EN).map { it.label to it.text }

        assertEquals(listOf("囁き" to "\$tag:囁き\$", "Ear Cleaning" to "\$tag:耳かき\$", "ささやき耳かき" to "\$tag:ささやき耳かき\$"), all(""))
        assertEquals(listOf("Ear Cleaning", "ささやき耳かき"), all(" 耳かき ").map { it.first })
        assertEquals(listOf("Ear Cleaning"), all("CLEAN").map { it.first })
        assertEquals(listOf("Sound Lab" to "\$circle:Sound Lab\$"), all("", SuggestionKind.CIRCLE))
    }

    @Test
    fun entriesWithTheSameNameBecomeOne() {
        val same = SuggestionIndex(mapOf(SuggestionKind.CIRCLE to listOf(NamedEntry("斉藤", 73), NamedEntry("斉藤", 105))))

        assertEquals(listOf(178), same.all(SuggestionKind.CIRCLE, "", Language.JA).map { it.count })
        assertEquals(1, same.suggest("斉", Language.JA).size)
    }

    @Test
    fun libraryReadsTheThreeListsOnce() = runTest {
        val requests = mutableListOf<String>()
        val lock = Mutex() // 3 つの一覧は別々のスレッドで同時に取りに来る
        val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()
        val library = Library(dir, dir, AsmrApi(
            client = HttpClient(MockEngine { req ->
                lock.withLock { requests += req.url.encodedPath }
                val body = if (req.url.encodedPath == "/api/vas/") """[{"id":"u","name":"耳野","count":1,"i18n":{}}]""" else "[]"
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }) {
                expectSuccess = true
                install(ContentNegotiation) { json(AsmrJson) }
            },
        ))

        assertEquals(listOf("\$va:耳野\$ "), library.suggestions("耳").map { it.text })
        assertEquals(1, library.suggestions("耳").size)
        assertEquals(listOf("\$va:耳野\$"), library.names(SuggestionKind.VA, "").map { it.text })
        assertEquals(listOf("/api/circles/", "/api/tags/", "/api/vas/"), requests.sorted())
    }

    @Test
    fun aFailedLoadIsRetriedOnlyAfterAWait() = runTest {
        var requests = 0
        var offline = true
        val lock = Mutex()
        val time = TestTimeSource()
        val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()
        val library = Library(dir, dir, AsmrApi(
            client = HttpClient(MockEngine { req ->
                lock.withLock {
                    requests++
                    if (offline) {
                        time += 30.seconds // 時間切れまで待ってから失敗する
                        throw IOException("offline")
                    }
                }
                val body = if (req.url.encodedPath == "/api/vas/") """[{"id":"u","name":"耳野","count":1,"i18n":{}}]""" else "[]"
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }) {
                install(ContentNegotiation) { json(AsmrJson) }
            },
        ), time)

        assertEquals(emptyList(), library.suggestions("耳"))
        val first = requests // 1 つ失敗すると残りは取り消されるので、1〜3 件
        // 取得に 30 秒かかっても、失敗した時から数えるので、続けて打っても取りに行かない
        assertEquals(emptyList(), library.suggestions("耳か"))
        assertEquals(first, requests)
        // 一覧の画面は待たずに取りに行き、失敗を画面に出せるよう投げる
        assertFailsWith<IOException> { library.names(SuggestionKind.VA, "") }
        assertTrue(requests > first)

        offline = false
        time += 30.seconds
        assertEquals(1, library.suggestions("耳").size)
    }
}
