package net.reiga7953.otonaru.shared

import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString

/**
 * 画面から使う唯一の入口。API・オフライン保存・ダウンロードキューをまとめる。
 *
 * 保存レイアウト: `<root>/<Work.key>/{work.json, tracks.json, <フォルダ>/<ファイル>}`。
 * 設定は他アプリから読めない場所に置けるよう `<configDir>/settings.json` に分ける。
 */
class Library internal constructor(
    rootPath: String,
    configDir: String,
    private val api: AsmrApi,
    private val time: TimeSource = TimeSource.Monotonic,
) {
    constructor(rootPath: String, configDir: String) : this(rootPath, configDir, AsmrApi())
    constructor(rootPath: String) : this(rootPath, rootPath)

    private val root = Path(rootPath)
    private val settingsFile = Path(configDir, SETTINGS_FILE_NAME)
    // 音声は数百 MB になるので、HTTP キャッシュ付きの API 用クライアントとは分ける（キャッシュがメモリに溜め込まないように）
    private val downloader = SegmentedDownloader(HttpClient { install(HttpTimeout) { connectTimeoutMillis = 15_000 } })
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val fileSlots = Semaphore(MAX_PARALLEL_FILES)

    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())

    /** ダウンロード中のトラック id → 0..1。失敗は -1。完了すると消える（以後は [localPath] が非 null）。 */
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    private val _deletions = MutableStateFlow(0)
    private val _failures = MutableSharedFlow<ApiFailure>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** API の失敗（ログインを除く）とログインの期限切れ。画面はトースト（スナックバー・バナー）で知らせる。続けて失敗したら最後の 1 件だけ残す。 */
    val failures: SharedFlow<ApiFailure> = _failures.asSharedFlow()
    private val _downloadServer = MutableStateFlow<String?>(null)

    /** [downloadToLocalServer] を頼めると分かったローカルサーバーの URL。設定中のものと同じ間だけ、画面に項目を出す。 */
    val downloadServer: StateFlow<String?> = _downloadServer.asStateFlow()
    private val workJobs = MutableStateFlow<Map<String, Job>>(emptyMap())
    private val suggestionLock = Mutex()
    private var suggestionLoad: Deferred<SuggestionIndex>? = null
    private var suggestionLoadFailed = time.markNow()
    /** 覚えたカバーと、それを捨てた回数。捨てる前に始まった取得の結果は入れない。 */
    private val covers = MutableStateFlow(0 to emptyMap<String, String>())

    /** 削除のたびに増える。削除は [progress] を動かさないので、画面はこれでも読み直す。 */
    val deletions: StateFlow<Int> = _deletions.asStateFlow()

    private val _settings = MutableStateFlow(
        if (SystemFileSystem.exists(settingsFile)) {
            runCatching { AsmrJson.decodeFromString<Settings>(readText(settingsFile)) }.getOrDefault(Settings())
        } else {
            Settings()
        }
    )
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    init {
        apply(_settings.value)
    }

    fun setTheme(theme: ThemeMode) = updateSettings { it.copy(theme = theme) }
    fun setLanguage(language: Language) = updateSettings { it.copy(language = language) }
    fun setServer(server: Server) = updateSettings { it.copy(server = server) }
    /** [url] が URL として読めなければ変えずに false を返す。空なら使うのをやめる。 */
    fun setLocalServer(url: String): Boolean {
        val normalized = normalizeServerUrl(url) ?: return false
        updateSettings { it.copy(localServer = normalized) }
        return true
    }

    fun setForwardSeconds(seconds: Int) = updateSettings { it.copy(forwardSeconds = seconds) }
    fun setRewindSeconds(seconds: Int) = updateSettings { it.copy(rewindSeconds = seconds) }
    fun setQuality(quality: StreamQuality) = updateSettings { it.copy(quality = quality) }
    fun setGlobalFilter(filter: String) = updateSettings { it.copy(globalFilter = filter.trim()) }
    fun setPlaylistCards(cards: Boolean) = updateSettings { it.copy(playlistCards = cards) }

    /** 失敗時は理由付きの [LoginException] を投げる。 */
    @Throws(Exception::class)
    suspend fun login(name: String, password: String) {
        val token = api.login(name.trim(), password)
        updateSettings { it.copy(userName = name.trim(), token = token) }
    }

    fun logout() = updateSettings { it.copy(userName = null, token = null) }

    /**
     * 起動時に呼ぶ。保存したトークンがもう使えなければログアウトし、[failures] で知らせる。
     * 通信できないときはそのまま（オフラインでもログインしたままにする）。
     */
    @Throws(Exception::class)
    suspend fun checkSession() {
        val token = api.token ?: return
        val valid = try {
            api.sessionValid()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        }
        // 確かめている間にログインし直していたら、新しいトークンは消さない
        if (!valid && api.token == token) expire()
    }

    /** トークンが拒否された。ログアウトし、もう一度ログインするようトーストで知らせる。 */
    private fun expire() {
        logout()
        _failures.tryEmit(ApiFailure(HttpStatusCode.Unauthorized.value, sessionExpired = true))
    }

    /** 失敗を [failures] に流してから投げ直す。トークンが拒否されたらログアウトし、匿名でやり直す。 */
    private suspend fun <T> request(block: suspend () -> T): T = reporting { withAuthRetry(block) }

    private inline fun <T> reporting(toastLocalServer: Boolean = true, block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val status = (e as? ResponseException)?.response?.status?.value
        val local = e as? LocalServerException
        // 401 はログインが要るということ。期限切れの知らせかログインを促す画面で伝わるので、トーストを重ねない
        if (status != HttpStatusCode.Unauthorized.value && (local == null || toastLocalServer)) {
            _failures.tryEmit(ApiFailure(status, otherLocalServer = local?.notSet == false, noLocalServer = local?.notSet == true))
        }
        throw e
    }

    /** 期限切れなどでトークンが拒否されたらログアウトし、匿名でやり直す。 */
    private suspend fun <T> withAuthRetry(block: suspend () -> T): T = try {
        block()
    } catch (e: ClientRequestException) {
        if (e.response.status != HttpStatusCode.Unauthorized || api.token == null) throw e
        expire()
        block()
    }

    private fun updateSettings(change: (Settings) -> Settings) {
        val next = _settings.updateAndGet(change)
        apply(next)
        settingsFile.parent?.let { SystemFileSystem.createDirectories(it) }
        writeText(settingsFile, AsmrJson.encodeToString(Settings.serializer(), next))
    }

    /** 視聴進捗が [progress] の作品（要ログイン）。 */
    @Throws(Exception::class)
    suspend fun progressWorks(progress: ListenProgress, page: Int): WorksPage = request { api.progressWorks(progress.key, page) }

    /** 作品に付けた自分の評価・感想・視聴進捗を、作品情報ごと取り直す（要ログイン）。 */
    @Throws(Exception::class)
    suspend fun review(work: Work): Work = request { api.userWork(work.id) }

    /**
     * [Work.key] だけ分かっている作品（別言語版・再生中の作品）を開くための作品情報。
     * 通信できなければダウンロードしたときに保存した情報を使う（オフラインでも再生中の作品を開けるように）。
     */
    @Throws(Exception::class)
    suspend fun work(key: String): Work = reporting {
        val id = key.substringAfterLast('-').toInt()
        try {
            if (key.startsWith(LOCAL_PREFIX)) localServer(key).let { it.localWork(id).fromLocalServer(it.baseUrl) } else withAuthRetry { api.work(id) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val saved = Path(root, key, WORK_FILE)
            if (SystemFileSystem.exists(saved)) AsmrJson.decodeFromString<Work>(readText(saved)) else throw e
        }
    }

    /**
     * 視聴進捗を付ける。サイトと同じく評価と感想も一緒に送るので、[review] で読んだ値をそのまま送り直す。
     * 付け直した作品情報（進捗を入れたもの）を返す。
     */
    @Throws(Exception::class)
    suspend fun setProgress(review: Work, progress: ListenProgress): Work {
        request { api.putReview(review.id, review.userRating, review.reviewText, progress.key) }
        return review.copy(progress = progress.key)
    }

    @Throws(Exception::class)
    suspend fun works(page: Int, order: Order, keyword: String?): WorksPage =
        request { api.works(page, order, searchKeyword(settings.value.globalFilter, keyword)) }

    /** グローバルフィルターに合う作品から無作為に 1 件。合う作品が無ければ null。 */
    @Throws(Exception::class)
    suspend fun randomWork(): Work? = request { api.randomWork(searchKeyword(settings.value.globalFilter, null)) }

    /** ローカルサーバーの作品。サーバーの既定の順に並ぶ。 */
    @Throws(Exception::class)
    suspend fun localWorks(page: Int): WorksPage = reporting { localServer().let { it.works(page, order = null).fromLocalServer(it.baseUrl, page) } }

    /**
     * 設定中のローカルサーバー。[key] の作品が前に設定していた別のサーバーのものなら、同じ番号の別の作品を読まないよう失敗させる。
     * asmr.one のトークンを渡さないよう [api] とは分け、読み込み中に設定が変わっても応答と URL が食い違わないよう毎回作る。
     */
    private fun localServer(key: String? = null): AsmrApi {
        val url = settings.value.localServer
        if (url.isEmpty()) throw LocalServerException(notSet = true)
        if (key != null && key != workKey(key.substringAfterLast('-').toInt(), url)) throw LocalServerException(notSet = false)
        return AsmrApi(url, api.client, worksPageSize = null)
    }

    private suspend fun tracksJson(work: Work): String =
        if (work.local) localServer(work.key).tracksJson(work.id) else withAuthRetry { api.tracksJson(work.id) }

    // --- プレイリスト（asmr.one アカウントと同期。要ログイン） ---

    @Throws(Exception::class)
    suspend fun playlists(page: Int): PlaylistsPage = request { api.playlists(page) }

    /** プレイリストの中身。[keyword] があれば、その中から検索キーワードと同じ書き方で探す。 */
    @Throws(Exception::class)
    suspend fun playlistWorks(playlist: Playlist, page: Int, keyword: String?): WorksPage =
        request { api.playlistWorks(playlist.id, page, keyword = keyword) }

    /**
     * カード表示でプレイリストの顔にするカバー。一覧の応答に入っていればそれを使い、通信しない。
     * 入っていなければ中身の先頭（サイトの並びは追加が新しい順）の 1 件だけ取る。
     * カードの数だけ呼ばれるので、失敗してもトーストは出さない（呼び出し側は無ければアイコンにする）。
     * 一度取ったものは覚えておき、カードが画面の外に出て作り直されても取り直さない（作品数が変わったときと、[forgetPlaylistCovers] の後は取り直す）。
     */
    @Throws(Exception::class)
    suspend fun playlistCover(playlist: Playlist): String? {
        if (playlist.worksCount == 0) return null
        cachedPlaylistCover(playlist)?.let { return it }
        val generation = covers.value.first
        val url = withAuthRetry { api.playlistWorks(playlist.id, 1, pageSize = 1) }.works.firstOrNull()?.mainCoverUrl ?: return null
        covers.update { (gen, urls) -> if (gen == generation) gen to urls + (coverKey(playlist) to url) else gen to urls }
        return url
    }

    /** 一覧の応答に入っていたか、覚えているカバー（通信しない）。カードを作った最初の描画から出すのに使う。 */
    fun cachedPlaylistCover(playlist: Playlist): String? =
        if (playlist.worksCount == 0) null else https(playlist.mainCoverUrl) ?: covers.value.second[coverKey(playlist)]

    /** 覚えたカバーを捨てる。引っ張って更新したときに呼ぶ（作品数が同じでも先頭の作品は入れ替わりうる）。 */
    fun forgetPlaylistCovers() = covers.update { (gen, _) -> gen + 1 to emptyMap() }

    private fun coverKey(playlist: Playlist) = "${playlist.id}:${playlist.worksCount}"

    /** 自分のプレイリスト一覧。各要素の exist が「[work] が入っているか」。 */
    @Throws(Exception::class)
    suspend fun playlistsContaining(work: Work): List<Playlist> = request { api.playlistsContaining(work.id) }

    @Throws(Exception::class)
    suspend fun createPlaylist(name: String) = request { api.createPlaylist(name.trim(), settings.value.language.tagKey) }

    /** 名前を変えたプレイリストを返す。 */
    @Throws(Exception::class)
    suspend fun renamePlaylist(playlist: Playlist, name: String): Playlist {
        val renamed = playlist.copy(name = name.trim())
        request { api.renamePlaylist(playlist.id, renamed.name) }
        return renamed
    }

    @Throws(Exception::class)
    suspend fun deletePlaylist(playlist: Playlist) = request { api.deletePlaylist(playlist.id) }

    @Throws(Exception::class)
    suspend fun setInPlaylist(playlist: Playlist, work: Work, include: Boolean) = request { api.setInPlaylist(playlist.id, work.id, include) }

    /** サイトの一覧（タグ・サークル・声優の全件）。初めて使うときに取り、以後は覚えておく。前に失敗していたら、[retryNow] でなければ少し待ってから取り直す。 */
    private suspend fun nameIndex(retryNow: Boolean): SuggestionIndex = suggestionLock.withLock {
        // 打つたびに呼ばれるので、取得は呼び出し側から切り離し、途中で打ち直されても続ける
        suggestionLoad?.takeUnless { it.isCancelled && (retryNow || suggestionLoadFailed.elapsedNow() >= SUGGESTION_RETRY) } ?: scope.async {
            try {
                coroutineScope {
                    SuggestionKind.entries.map { kind -> async { kind to api.names(kind) } }.awaitAll().toMap()
                }.let(::SuggestionIndex)
            } catch (e: Exception) {
                // 待つ間は失敗した時から数える（取得に時間がかかって失敗したとき、すぐ取り直さないように）
                suggestionLoadFailed = time.markNow()
                throw e
            }
        }.also { suggestionLoad = it }
    }.await()

    /** サークル・タグ・声優の一覧（作品数の多い順）。[filter] があれば、名前の一部が合うものだけ。 */
    @Throws(Exception::class)
    suspend fun names(kind: SuggestionKind, filter: String): List<Suggestion> {
        val index = reporting { nameIndex(retryNow = true) }
        return withContext(Dispatchers.Default) { index.all(kind, filter, settings.value.language) }
    }

    /**
     * 検索欄・フィルター欄の候補。補助なので、一覧が取れなければ黙って候補なしにする。
     * オフラインで打つたびに取りに行かないよう、取り直すのは少し待ってから。
     */
    @Throws(Exception::class)
    suspend fun suggestions(text: String): List<Suggestion> {
        val index = try {
            nameIndex(retryNow = false)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return emptyList()
        }
        return withContext(Dispatchers.Default) { index.suggest(text, settings.value.language) }
    }

    /** 作品をまとめて追加できる、自分のプレイリスト。 */
    @Throws(Exception::class)
    suspend fun ownedPlaylists(): List<Playlist> = request { api.ownedPlaylists() }

    /** 検索結果から選んだ作品を、1 回の要求でまとめて追加する。 */
    @Throws(Exception::class)
    suspend fun addToPlaylist(playlist: Playlist, works: List<Work>) = request { api.addToPlaylist(playlist.id, works.map { it.id }) }

    /**
     * ネットワーク優先。オフライン時はダウンロード済み作品の保存済みトラック一覧を使う。
     * 作品ページはローカルサーバーの問題（[LocalServerException]）を画面に書くので、[toastLocalServer] を false にしてトーストを重ねない。
     */
    @Throws(Exception::class)
    suspend fun tracks(work: Work, toastLocalServer: Boolean = true): List<Track> = reporting(toastLocalServer) {
        val cache = Path(workDir(work), TRACKS_FILE)
        val json = try {
            tracksJson(work).also { if (SystemFileSystem.exists(workDir(work))) writeText(cache, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (SystemFileSystem.exists(cache)) readText(cache) else throw e
        }
        parseTracks(json, work.server)
    }

    private fun apply(settings: Settings) {
        api.baseUrl = settings.server.url
        api.token = settings.token
    }

    /** 再生に使う URI。ダウンロード済みならローカルパス、なければ設定の品質に合わせた配信 URL。 */
    fun playbackUri(work: Work, track: Track): String =
        localPath(work, track)
            ?: track.lowQualityUrl?.takeIf { settings.value.quality == StreamQuality.SMOOTH }
            ?: track.streamUrl

    fun localPath(work: Work, track: Track): String? =
        fileOf(work, track).takeIf { SystemFileSystem.exists(it) }?.toString()

    fun downloadedWorks(): List<Work> {
        if (!SystemFileSystem.exists(root)) return emptyList()
        return SystemFileSystem.list(root).mapNotNull { dir ->
            val meta = Path(dir, WORK_FILE)
            if (!SystemFileSystem.exists(meta)) return@mapNotNull null
            // 別のフォルダーを指す work.json は出さない（一覧から消すと、そちらの作品が消えてしまう）
            runCatching { AsmrJson.decodeFromString<Work>(readText(meta)).takeIf { it.key == dir.name } }.getOrNull()
        }
    }

    /** 未取得・失敗済みのトラックだけをキューに積む。同時に落とすファイル数は [MAX_PARALLEL_FILES]。 */
    fun download(work: Work, tracks: List<Track>) {
        SystemFileSystem.createDirectories(workDir(work))
        writeText(Path(workDir(work), WORK_FILE), AsmrJson.encodeToString(Work.serializer(), work))
        val tracksFile = Path(workDir(work), TRACKS_FILE)
        if (!SystemFileSystem.exists(tracksFile)) {
            scope.launch(workJob(work)) {
                // 直前に詳細画面で取った応答が HTTP キャッシュにあるので、通常は通信しない。
                // 失敗しても詳細画面がオンラインで開ければ足りるので握りつぶす
                try {
                    writeText(tracksFile, tracksJson(work))
                } catch (_: Exception) {
                }
            }
        }

        tracks.filter { localPath(work, it) == null && (_progress.value[it.id] ?: -1f) < 0f }.forEach { track ->
            _progress.update { it + (track.id to 0f) }
            scope.launch(workJob(work)) {
                try {
                    fileSlots.withPermit {
                        downloader.download(track.downloadUrl, fileOf(work, track)) { done, total ->
                            if (total > 0) setProgress(track.id, (done * 100 / total) / 100f)
                        }
                    }
                    _progress.update { it - track.id }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _progress.update { it + (track.id to -1f) }
                }
            }.invokeOnCompletion { cause ->
                // 作品の削除で止めたとき。始まる前に止めると本体は動かないので、ここで外す
                if (cause is CancellationException) _progress.update { it - track.id }
            }
        }
    }

    /** 設定中のローカルサーバーにダウンロードを頼めるかを確かめ、[downloadServer] に入れる。頼めると分かったら、もう通信しない。 */
    suspend fun checkDownloadServer() {
        val url = settings.value.localServer
        if (url.isEmpty() || url == downloadServer.value) return
        // 確かめている間に設定が変わっていたら、新しいサーバーの結果を消さない
        if (AsmrApi(url, api.client).canDownloadOnServer() && url == settings.value.localServer) _downloadServer.value = url
    }

    /**
     * asmr.one の作品を、設定中のローカルサーバーにダウンロードさせる（字幕や画像も含めた全ファイル）。
     * 頼めたら true。サーバーがこの機能に対応していなければ false。
     */
    @Throws(Exception::class)
    suspend fun downloadToLocalServer(work: Work): Boolean = reporting {
        require(!work.local && WORK_CODE.matches(work.sourceId)) { "not a work of asmr.one: ${work.key}" }
        val server = localServer()
        server.downloadOnServer(work.sourceId, api.baseUrl, AsmrJson.decodeFromString<List<TrackNode>>(tracksJson(work)).forServer())
    }

    /**
     * 1 曲を消す。音声が 1 つも残らなければ作品ごと消し、ダウンロード一覧からも外す。
     * 順番待ちの曲がある作品は残す（後から書かれるファイルが work.json の無いフォルダーに入り、一覧から漏れるため）。
     */
    @Throws(IOException::class)
    fun deleteDownload(work: Work, track: Track) = notifyingDeletion {
        SystemFileSystem.delete(fileOf(work, track), mustExist = false)
        val busy = workJobs.value[work.key]?.children?.any() == true
        if (!busy && !hasAudio(workDir(work))) deleteRecursively(workDir(work))
    }

    /** 作品のダウンロードを止め、終わるのを待ってからフォルダーごと消す。止めずに消すと、順番待ちの曲がフォルダーを作り直す。 */
    @Throws(Exception::class)
    suspend fun deleteWork(work: Work) = notifyingDeletion {
        workJobs.value[work.key]?.cancelAndJoin()
        workJobs.update { it - work.key }
        deleteRecursively(workDir(work))
    }

    // 作品ごとのダウンロードの親。削除のときに、走っている曲も順番待ちの曲もまとめて止める
    private fun workJob(work: Work): Job = workJobs.updateAndGet { jobs ->
        if (jobs[work.key]?.isActive == true) jobs else jobs + (work.key to SupervisorJob(scope.coroutineContext[Job]))
    }.getValue(work.key)

    // 途中で失敗しても消えた分はあるので、画面には必ず読み直させる
    private inline fun notifyingDeletion(block: () -> Unit) = try {
        block()
    } finally {
        _deletions.update { it + 1 }
    }

    // 書きかけ（.partN）も音声として数え、ダウンロード中の作品を消さない
    private fun hasAudio(dir: Path): Boolean = SystemFileSystem.list(dir).any {
        if (SystemFileSystem.metadataOrNull(it)?.isDirectory == true) hasAudio(it) else it.name != WORK_FILE && it.name != TRACKS_FILE
    }

    private fun deleteRecursively(path: Path) {
        if (SystemFileSystem.metadataOrNull(path)?.isDirectory == true) SystemFileSystem.list(path).forEach(::deleteRecursively)
        SystemFileSystem.delete(path, mustExist = false)
    }

    // 1% 刻みでだけ通知して UI の再描画を抑える
    private fun setProgress(id: String, value: Float) =
        _progress.update { if (it[id] == value) it else it + (id to value) }

    private fun workDir(work: Work) = Path(root, work.key)

    private fun fileOf(work: Work, track: Track) =
        Path(workDir(work), *track.folder.split('/').filter { it.isNotEmpty() }.map(::safeName).toTypedArray(), fileName(track))

    private fun writeText(path: Path, text: String) =
        SystemFileSystem.sink(path).buffered().use { it.writeString(text) }

    private fun readText(path: Path) = SystemFileSystem.source(path).buffered().use { it.readString() }

    private companion object {
        const val MAX_PARALLEL_FILES = 2
        const val WORK_FILE = "work.json"

        /** 候補の一覧が取れなかったとき、次に取りに行くまでの間。 */
        private val SUGGESTION_RETRY = 30.seconds
        const val TRACKS_FILE = "tracks.json"

        /** サーバーで保存先のフォルダー名になるので、番号の形だけを通す。 */
        private val WORK_CODE = Regex("[A-Z]{2}[0-9]{6,8}")
    }
}

/**
 * API の失敗。[status] は HTTP ステータス（応答が無かったときは null）。[sessionExpired] はトークンが拒否されてログアウトしたとき。
 * [otherLocalServer] は、設定中のローカルサーバーの作品ではないので通信しなかったとき（[LocalServerException]）。
 * [noLocalServer] は、ローカルサーバーを設定していないので通信しなかったとき。
 */
data class ApiFailure(
    val status: Int?,
    val sessionExpired: Boolean = false,
    val otherLocalServer: Boolean = false,
    val noLocalServer: Boolean = false,
)

/** サイトと同じく、グローバルフィルターを検索キーワードの前に付ける。どちらも空なら通常の一覧（null）。 */
internal fun searchKeyword(filter: String, keyword: String?): String? =
    listOfNotNull(filter, keyword).filter { it.isNotBlank() }.joinToString(" ").ifBlank { null }

/** 置き換えが起きた名前は別トラックと衝突しうるので、トラック ID を前に付けて一意にする。 */
internal fun fileName(track: Track): String {
    val safe = safeName(track.title)
    return if (safe == track.title) safe else "${safeName(track.id.substringAfterLast('/'))}_$safe"
}

/** Windows / iOS で使えない文字を置き換える。 */
internal fun safeName(name: String): String =
    name.replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1F]"), "_").trimEnd('.', ' ').ifEmpty { "_" }
