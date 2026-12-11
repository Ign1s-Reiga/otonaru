package net.reiga7953.otonaru.shared

import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryTest {
    @Test
    fun settingsSurviveRestart() {
        val dir = Path(SystemTemporaryDirectory, "otonaru-test-${Random.nextLong().toULong()}").toString()

        Library(dir).setTheme(ThemeMode.DARK)

        assertEquals(ThemeMode.DARK, Library(dir).settings.value.theme)
    }
}
