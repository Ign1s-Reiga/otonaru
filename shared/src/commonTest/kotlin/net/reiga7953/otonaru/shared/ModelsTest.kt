package net.reiga7953.otonaru.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class ModelsTest {
    @Test
    fun countsPagesIncludingAPartlyFilledLastOne() {
        assertEquals(listOf(1, 1, 1, 2, 4), listOf(0, 1, 96, 97, 365).map { Pagination(1, 96, it).pageCount })
        assertEquals(1, Pagination().pageCount) // ページ送りの項目が無い返事
    }

    @Test
    fun flattensAudioFilesWithFolderPath() {
        val json = """
            [
              {"type":"folder","title":"WAV","children":[
                {"type":"audio","title":"01.wav","hash":"1/1","mediaStreamUrl":"https://x/s1","mediaDownloadUrl":"https://x/d1","duration":10.5,"size":100,"extra":1},
                {"type":"text","title":"01.txt","hash":"1/2","mediaStreamUrl":"t"}
              ]},
              {"type":"audio","title":"bonus.mp3","hash":"1/3","mediaStreamUrl":"https://x/s3"},
              {"type":"image","title":"cover.png","hash":"1/4","mediaStreamUrl":"i"}
            ]
        """.trimIndent()

        val tracks = parseTracks(json)

        assertEquals(listOf("WAV/01.wav", "bonus.mp3"), tracks.map { it.relativePath })
        assertEquals("https://x/d1", tracks[0].downloadUrl)
        assertEquals("https://x/s3", tracks[1].downloadUrl) // download URL が無ければ stream URL
    }
}

class FolderTest {
    private fun track(folder: String, title: String) = Track("$folder/$title", title, folder, "s", "d", 1.0, 1)
    private val tracks = listOf(track("", "intro.mp3"), track("MP3", "01.mp3"), track("MP3/Bonus", "b.mp3"), track("WAV", "01.wav"), track("MP3B", "x.mp3"))

    @Test
    fun listsFoldersAndTracksOfOneLevel() {
        val root = tracks.folder("")
        assertEquals(listOf("MP3", "WAV", "MP3B"), root.folders)
        assertEquals(listOf("intro.mp3"), root.tracks.map { it.title })
        assertEquals(null, root.parent)

        val mp3 = tracks.folder(root.child("MP3"))
        assertEquals(listOf("Bonus"), mp3.folders) // MP3B は MP3 の中ではない
        assertEquals(listOf("01.mp3"), mp3.tracks.map { it.title })
        assertEquals("", mp3.parent)
        assertEquals("MP3", tracks.folder(mp3.child("Bonus")).parent)
    }
}

class WorkJsonTest {
    @Test
    fun toleratesNullTagNames() {
        val json = """{"id":1,"title":"t","name":null,"tags":[{"id":2,"name":"萌え","i18n":{"en-us":{"name":null},"ja-jp":{"name":null}}}]}"""

        val work = AsmrJson.decodeFromString<Work>(json)

        assertEquals("", work.name)
        assertEquals("萌え", work.tags.single().label(Language.JA))
    }

    @Test
    fun readsWorkDetails() {
        val json = """
            {"id":1,"title":"t","price":1188,"review_count":197,"rate_count":15128,"has_subtitle":true,
             "rate_count_detail":[{"review_point":5,"count":14317,"ratio":94}],"age_category_string":"general",
             "source_url":"https://www.dlsite.com/maniax/work/=/product_id/RJ1.html","create_date":"2022-07-30",
             "other_language_editions_in_db":[{"id":2,"lang":"English","title":"t (EN)","source_id":"RJ2","is_original":true}],
             "language_editions":null,"translation_info":null}
        """.trimIndent()

        val work = AsmrJson.decodeFromString<Work>(json)

        assertEquals(1188, work.price)
        assertEquals(RateCount(5, 14317, 94), work.rateCountDetail.single())
        assertEquals("general", work.ageCategory)
        assertEquals(LanguageEdition(2, "English", "t (EN)", "RJ2"), work.otherEditions.single())
        assertEquals(0, AsmrJson.decodeFromString<Work>("""{"id":1,"title":"t","rate_count_detail":null}""").rateCountDetail.size)
        assertEquals(work.sourceUrl, work.dlsiteUrl)
        listOf("http://www.dlsite.com/x", "javascript:alert(1)", "https://dlsite.com.evil.example/x", "https://evil.example/dlsite.com/").forEach {
            assertEquals(null, work.copy(sourceUrl = it).dlsiteUrl, it)
        }
    }
}

class SafeNameTest {
    @Test
    fun replacesCharactersInvalidOnWindows() {
        assertEquals("a_b_c", safeName("a:b?c"))
        assertEquals("track", safeName("track. "))
        assertEquals("_", safeName(""))
    }

    @Test
    fun keepsTracksWithCollidingSanitizedNamesApart() {
        fun track(id: String, title: String) = Track(id, title, "", "", "", 0.0, 0)

        assertEquals("01.wav", fileName(track("1/1", "01.wav")))
        assertEquals("2_a_b.wav", fileName(track("1/2", "a:b.wav")))
        assertEquals("3_a_b.wav", fileName(track("1/3", "a?b.wav")))
    }
}
