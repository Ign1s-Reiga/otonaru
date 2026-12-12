package net.reiga7953.otonaru.shared

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.io.writeString

class LibraryTest {
    @Test
    fun settingsSurviveRestart() {
        val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()

        Library(dir).setTheme(ThemeMode.DARK)

        assertEquals(ThemeMode.DARK, Library(dir).settings.value.theme)
    }

    @Test
    fun legacySettingsMoveToTheNewDirectoryWithoutOverwriting() {
        val base = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()
        val old = "$base/old"
        val new = "$base/new"
        Library(old).setTheme(ThemeMode.DARK)

        assertEquals(new, settingsDir(old, new))
        assertEquals(ThemeMode.DARK, Library(new, new).settings.value.theme)
        assertEquals(ThemeMode.SYSTEM, Library(old).settings.value.theme) // 移動済み

        Library(old).setTheme(ThemeMode.LIGHT)
        assertEquals(new, settingsDir(old, new))
        assertEquals(ThemeMode.DARK, Library(new, new).settings.value.theme) // 既存は上書きしない
    }

    @Test
    fun failedMigrationKeepsUsingTheLegacySettings() {
        val base = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()
        val old = "$base/old"
        val blocked = "$base/blocked"
        Library(old).setTheme(ThemeMode.DARK)
        // 移動先のディレクトリ名と同じファイルを置き、ディレクトリを作れなくする
        SystemFileSystem.sink(Path(blocked)).close()

        val dir = settingsDir(old, blocked)

        assertEquals(old, dir)
        assertEquals(ThemeMode.DARK, Library(dir, dir).settings.value.theme)
    }

    @Test
    fun globalFilterIsPrependedToTheSearchKeyword() {
        assertEquals(null, searchKeyword("", null))
        assertEquals("\$-tag:a\$", searchKeyword("\$-tag:a\$", null))
        assertEquals("\$-tag:a\$ 耳かき", searchKeyword("\$-tag:a\$", "耳かき"))
        assertEquals("耳かき", searchKeyword(" ", "耳かき"))
    }

    @Test
    fun deletingTheLastTrackRemovesTheWork() {
        val root = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}")
        val library = Library(root.toString())
        val work = Work(id = 1, title = "w")
        val a = Track("1/1", "a.wav", "", "", "", 0.0, 0)
        val b = Track("1/2", "b.wav", "sub", "", "", 0.0, 0)
        val dir = Path(root, "1")
        SystemFileSystem.createDirectories(Path(dir, "sub"))
        SystemFileSystem.sink(Path(dir, "work.json")).buffered().use { it.writeString(AsmrJson.encodeToString(Work.serializer(), work)) }
        listOf(Path(dir, "a.wav"), Path(dir, "sub", "b.wav")).forEach { SystemFileSystem.sink(it).close() }

        library.deleteDownload(work, a)
        assertEquals(null, library.localPath(work, a))
        assertEquals(listOf(1), library.downloadedWorks().map { it.id })

        library.deleteDownload(work, b)
        assertEquals(emptyList(), library.downloadedWorks())
        assertFalse(SystemFileSystem.exists(dir))
        assertEquals(2, library.deletions.value)
    }

    @Test
    fun playbackUriFollowsStreamingQuality() {
        val library = Library(Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString())
        val work = Work(id = 1, title = "w")
        val track = Track("1/1", "a.wav", "", "https://x/a.wav", "https://x/dl", 0.0, 0, lowQualityUrl = "https://x/a.m4a")

        assertEquals("https://x/a.m4a", library.playbackUri(work, track))
        library.setQuality(StreamQuality.QUALITY)
        assertEquals("https://x/a.wav", library.playbackUri(work, track))
        assertEquals("https://x/a.wav", library.playbackUri(work, track.copy(lowQualityUrl = null)))
    }
}
