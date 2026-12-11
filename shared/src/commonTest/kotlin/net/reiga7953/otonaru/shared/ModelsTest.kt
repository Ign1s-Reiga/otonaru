package net.reiga7953.otonaru.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class ModelsTest {
    @Test
    fun flattensAudioFilesWithFolderPath() {
        val json = """
            [
              {"type":"folder","title":"WAV","children":[
                {"type":"audio","title":"01.wav","hash":"1/1","mediaStreamUrl":"s1","mediaDownloadUrl":"d1","duration":10.5,"size":100,"extra":1},
                {"type":"text","title":"01.txt","hash":"1/2","mediaStreamUrl":"t"}
              ]},
              {"type":"audio","title":"bonus.mp3","hash":"1/3","mediaStreamUrl":"s3"},
              {"type":"image","title":"cover.png","hash":"1/4","mediaStreamUrl":"i"}
            ]
        """.trimIndent()

        val tracks = parseTracks(json)

        assertEquals(listOf("WAV/01.wav", "bonus.mp3"), tracks.map { it.relativePath })
        assertEquals("d1", tracks[0].downloadUrl)
        assertEquals("s3", tracks[1].downloadUrl) // download URL が無ければ stream URL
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
