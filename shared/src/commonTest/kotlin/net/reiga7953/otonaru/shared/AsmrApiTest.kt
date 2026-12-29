package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.cache.HttpCache
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AsmrApiTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val authHeaders = mutableListOf<String?>()
    private val paths = mutableListOf<String>()
    private val seeds = mutableListOf<String?>()

    private fun api(loginStatus: HttpStatusCode) = AsmrApi(
        client = HttpClient(MockEngine { req ->
            authHeaders += req.headers[HttpHeaders.Authorization]
            paths += req.url.encodedPath
            seeds += req.url.parameters["seed"]
            when (req.url.encodedPath) {
                "/api/auth/me" -> respond("""{"user":{"loggedIn":true,"name":"tester"},"token":"t0ken"}""", loginStatus, json)
                else -> respond("""{"works":[],"pagination":{"currentPage":1,"pageSize":20,"totalCount":0}}""", HttpStatusCode.OK, json)
            }
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(AsmrJson) }
        },
    )

    @Test
    fun loginReturnsTokenAndLaterRequestsSendIt() = runTest {
        val api = api(HttpStatusCode.OK)

        api.token = api.login("tester", "secret")
        api.works()

        assertEquals("t0ken", api.token)
        assertEquals("Bearer t0ken", authHeaders.last())
    }

    @Test
    fun wrongPasswordIsReportedAsWrongCredentials() = runTest {
        val e = assertFailsWith<LoginException> { api(HttpStatusCode.Unauthorized).login("tester", "wrong") }

        assertEquals(LoginError.WRONG_CREDENTIALS, e.reason)
    }

    @Test
    fun slashInAKeywordDoesNotSplitThePath() = runTest {
        api(HttpStatusCode.OK).works(keyword = "a/b")

        assertEquals("/api/search/a%2Fb", paths.single())
    }

    @Test
    fun randomWorkKeepsTheFilterAndChangesTheSeed() = runTest {
        val api = api(HttpStatusCode.OK)

        assertEquals(null, api.randomWork("a/b")) // 条件に合う作品が無い
        api.randomWork(null)

        assertEquals(listOf("/api/search/a%2Fb", "/api/works"), paths)
        assertEquals(2, seeds.filterNotNull().distinct().size)
    }
}

class HttpCacheTest {
    @Test
    fun cacheableResponsesAreNotRequestedAgain() = runTest {
        var requests = 0
        val api = AsmrApi(
            client = HttpClient(MockEngine {
                requests++
                when (it.url.encodedPath) {
                    "/api/tracks/1" -> respond("[]", HttpStatusCode.OK, headersOf(HttpHeaders.CacheControl, "public, max-age=14400"))
                    else -> respond(
                        """{"works":[],"pagination":{"currentPage":1,"pageSize":20,"totalCount":0}}""",
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            }) { apiDefaults() },
        )

        api.tracksJson(1)
        api.tracksJson(1)
        assertEquals(1, requests) // トラック一覧は 4 時間キャッシュしてよいと言われている

        api.works()
        api.works()
        assertEquals(3, requests) // 一覧は Cache-Control が無いので毎回取りに行く
    }

    @Test
    fun storageForgetsTheLeastRecentlyUsedUrl() = runTest {
        var requests = 0
        val client = HttpClient(MockEngine {
            requests++
            respond("[]", HttpStatusCode.OK, headersOf(HttpHeaders.CacheControl, "max-age=14400"))
        }) { install(HttpCache) { publicStorage(BoundedCacheStorage(maxUrls = 2)) } }

        client.get("https://x/api/tracks/1")
        client.get("https://x/api/tracks/2")
        client.get("https://x/api/tracks/1") // キャッシュから。1 が最近使った側になる
        assertEquals(2, requests)

        client.get("https://x/api/tracks/3") // 上限を超えたので 2 を忘れる
        client.get("https://x/api/tracks/1")
        assertEquals(3, requests)
        client.get("https://x/api/tracks/2")
        assertEquals(4, requests)
    }
}

class ReviewApiTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<String>()

    private val api = AsmrApi(
        client = HttpClient(MockEngine { req ->
            requests += "${req.method.value} ${req.url.encodedPath}?${req.url.encodedQuery} ${(req.body as? io.ktor.http.content.TextContent)?.text.orEmpty()}"
            when (req.url.encodedPath) {
                "/api/review" -> respond(
                    """{"works":[{"id":7,"title":"t","progress":"listening","userRating":4,"review_text":null}],"pagination":{"currentPage":1,"pageSize":12,"totalCount":1}}""",
                    HttpStatusCode.OK, json,
                )
                "/api/work/7" -> respond("""{"id":7,"title":"t","progress":"listened","userRating":5,"review_text":"良い"}""", HttpStatusCode.OK, json)
                else -> respond("{}", HttpStatusCode.OK, json)
            }
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(AsmrJson) }
        },
    ).apply { token = "t" }

    @Test
    fun listsWorksByProgress() = runTest {
        val work = api.progressWorks("listening", 2).works.single()

        assertEquals(ListenProgress.LISTENING, work.listenProgress)
        assertEquals(4, work.userRating)
        assertEquals("GET /api/review?order=updated_at&sort=desc&page=2&filter=listening&pageSize=96 ", requests.single())
    }

    @Test
    fun readsOwnReviewFromTheWorkEndpoint() = runTest {
        // workInfo には自分の評価・感想・視聴進捗が入らない
        val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()
        val work = Library(dir, dir, api).review(Work(id = 7, title = "t"))

        assertEquals(ListenProgress.LISTENED, work.listenProgress)
        assertEquals(5, work.userRating)
        assertEquals("良い", work.reviewText)
        assertEquals("GET /api/work/7? ", requests.single())
    }

    @Test
    fun putSendsRatingAndTextAlongWithProgress() = runTest {
        api.putReview(7, rating = 4, reviewText = null, progress = "replay")

        assertEquals("""PUT /api/review? {"work_id":7,"rating":4,"review_text":null,"progress":"replay"}""", requests.single())
    }
}

class PlaylistApiTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<String>()
    private var metadata = """{"id":"p2","name":"夜","privacy":2,"description":"寝る前に","user_name":"tester","works_count":3}"""

    private val api = AsmrApi(
        client = HttpClient(MockEngine { req ->
            requests += "${req.method.value} ${req.url.encodedPath}?${req.url.encodedQuery} ${(req.body as? io.ktor.http.content.TextContent)?.text.orEmpty()}"
            when (req.url.encodedPath) {
                // 1 ページ 2 件・全 3 件として、2 ページに分けて返す
                "/api/playlist/get-work-exist-status-in-my-playlists" -> respond(
                    if (req.url.parameters["page"] == "1") {
                        """{"playlists":[{"id":"p1","name":"__SYS_PLAYLIST_MARKED","works_count":3,"exist":true,"extra":1},{"id":"p2","name":"夜","works_count":0,"exist":false}],"pagination":{"currentPage":1,"pageSize":2,"totalCount":3}}"""
                    } else {
                        """{"playlists":[{"id":"p3","name":"朝","works_count":1,"exist":true}],"pagination":{"currentPage":2,"pageSize":2,"totalCount":3}}"""
                    },
                    HttpStatusCode.OK, json,
                )
                // 1 ページ 1 件・全 2 件
                "/api/playlist/get-playlists" -> {
                    val page = req.url.parameters["page"]
                    respond("""{"playlists":[{"id":"p$page","name":"n"}],"pagination":{"currentPage":$page,"pageSize":1,"totalCount":2}}""", HttpStatusCode.OK, json)
                }
                "/api/playlist/get-playlist-works", "/api/playlist/get-playlist-works-by-keyword" ->
                    respond("""{"works":[],"pagination":{"currentPage":1,"pageSize":24,"totalCount":0}}""", HttpStatusCode.OK, json)
                "/api/playlist/get-playlist-metadata" -> respond(metadata, HttpStatusCode.OK, json)
                else -> respond("{}", HttpStatusCode.OK, json)
            }
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(AsmrJson) }
        },
    ).apply { token = "t" }

    @Test
    fun renamingKeepsPrivacyAndDescription() = runTest {
        api.renamePlaylist("p2", "朝")

        assertEquals(
            listOf(
                "GET /api/playlist/get-playlist-metadata?id=p2 ",
                """POST /api/playlist/edit-playlist-metadata? {"id":"p2","data":{"name":"朝","privacy":2,"description":"寝る前に"}}""",
            ),
            requests,
        )
    }

    @Test
    fun renamingSendsNothingWhenTheDescriptionIsUnknown() = runTest {
        metadata = """{"id":"p2","name":"夜","privacy":2}"""

        assertFailsWith<Exception> { api.renamePlaylist("p2", "朝") }
        assertEquals(listOf("GET /api/playlist/get-playlist-metadata?id=p2 "), requests)
    }

    @Test
    fun searchesInsideAPlaylistOnlyWithAKeyword() = runTest {
        api.playlistWorks("p2", 1, keyword = " ")
        api.playlistWorks("p2", 2, keyword = "耳かき ")

        assertEquals(
            listOf(
                "GET /api/playlist/get-playlist-works?id=p2&page=1&pageSize=96 ",
                "POST /api/playlist/get-playlist-works-by-keyword? " +
                    """{"id":"p2","keyword":"耳かき","page":2,"pageSize":96,"orderBy":"create_date","sort":"desc","subtitlesOnly":false,"localSubtitledWorks":[],"includeTranslationWorks":true}""",
            ),
            requests,
        )
    }

    @Test
    fun deletesById() = runTest {
        api.deletePlaylist("p2")

        assertEquals(listOf("""POST /api/playlist/delete-playlist? {"id":"p2"}"""), requests)
    }

    @Test
    fun onlyOwnPlaylistsAreEditable() {
        val own = Playlist("p", "夜", userName = "Tester")

        assertEquals(true, own.isEditableBy("tester")) // ログインに打った名前の大文字小文字は違うことがある
        assertEquals(false, own.isEditableBy("other"))
        assertEquals(false, own.isEditableBy(null))
        assertEquals(false, own.copy(name = Playlist.LIKED).isEditableBy("tester"))
        assertEquals(false, own.copy(userName = "").isEditableBy(""))
    }

    @Test
    fun readsEveryPageOfPlaylistsWithExistFlag() = runTest {
        val playlists = api.playlistsContaining(42)

        assertEquals(listOf("p1", "p2", "p3"), playlists.map { it.id })
        assertEquals(listOf(true, false, true), playlists.map { it.exist })
        assertEquals(true, playlists[0].isSystem)
        assertEquals(3, playlists[0].worksCount)
        assertEquals(
            listOf(
                "GET /api/playlist/get-work-exist-status-in-my-playlists?workID=42&page=1&pageSize=96&version=2 ",
                "GET /api/playlist/get-work-exist-status-in-my-playlists?workID=42&page=2&pageSize=96&version=2 ",
            ),
            requests,
        )
    }

    @Test
    fun addAndRemoveSendTheWorkId() = runTest {
        api.setInPlaylist("p2", 42, include = true)
        api.setInPlaylist("p2", 42, include = false)

        assertEquals(
            listOf(
                """POST /api/playlist/add-works-to-playlist? {"id":"p2","works":[42]}""",
                """POST /api/playlist/remove-works-from-playlist? {"id":"p2","works":[42]}""",
            ),
            requests,
        )
    }

    @Test
    fun readsEveryPageOfOwnedPlaylists() = runTest {
        assertEquals(listOf("p1", "p2"), api.ownedPlaylists().map { it.id })
        assertEquals(
            listOf(
                "GET /api/playlist/get-playlists?page=1&pageSize=96&filterBy=owned ",
                "GET /api/playlist/get-playlists?page=2&pageSize=96&filterBy=owned ",
            ),
            requests,
        )
    }

    @Test
    fun addsSeveralWorksInOneRequest() = runTest {
        api.addToPlaylist("p2", listOf(42, 43, 44))

        assertEquals(listOf("""POST /api/playlist/add-works-to-playlist? {"id":"p2","works":[42,43,44]}"""), requests)
    }
}
