package net.reiga7953.otonaru.ui

import kotlinx.coroutines.test.TestScope
import net.reiga7953.otonaru.shared.Work
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SelectionTest {
    private val model = BrowseModel(TestScope(), autoLoad = false) { _, _, _ -> error("not loaded in this test") }
    private val a = Work(1, "a")
    private val b = Work(2, "b")

    @Test
    fun longPressStartsSelectingAndTapsToggle() {
        assertNull(model.selection)
        model.toggleSelected(a)
        model.toggleSelected(b)
        assertEquals(listOf(1, 2), model.selection?.map { it.id })

        // 同じ作品（検索し直して別のインスタンスになっても）を押すと外れる
        model.toggleSelected(a.copy(title = "again"))
        assertEquals(listOf(2), model.selection?.map { it.id })

        model.stopSelecting()
        assertNull(model.selection)
    }
}
