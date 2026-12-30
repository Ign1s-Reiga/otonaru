package net.reiga7953.otonaru.ui

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.reiga7953.otonaru.shared.Pagination
import net.reiga7953.otonaru.shared.Work
import net.reiga7953.otonaru.shared.WorksPage
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchPagingTest {
    @Test
    fun nextPageKeepsTheSearchedKeywordWhileTyping() = runTest(StandardTestDispatcher()) {
        val requests = mutableListOf<Pair<Int, String?>>()
        val model = BrowseModel(TestScope(testScheduler)) { page, _, keyword ->
            requests += page to keyword
            WorksPage(listOf(Work(page, "w")), Pagination(page, 1, 10))
        }
        runCurrent()
        model.keyword = "耳かき"
        model.search()
        runCurrent()
        model.keyword = "耳かき 囁" // まだ検索していない打ちかけ
        model.loadMore()
        runCurrent()

        assertEquals(listOf(1 to null, 1 to "耳かき", 2 to "耳かき"), requests)
    }

    @Test
    fun filterChangeAndClearLeaveTheSearchTabUnsearched() = runTest(StandardTestDispatcher()) {
        val requests = mutableListOf<String?>()
        val model = BrowseModel(TestScope(testScheduler), autoLoad = false) { page, _, keyword ->
            requests += keyword
            WorksPage(listOf(Work(page, "w")), Pagination(page, 1, 10))
        }
        model.onFilterChanged("\$-tag:x\$")
        runCurrent()
        assertEquals(false to emptyList<String?>(), model.started to requests)

        model.keyword = "耳かき"
        model.search()
        model.clear() // 読み込み中にやめる
        runCurrent()
        assertEquals(false to "", model.started to model.keyword)

        model.keyword = "囁き"
        model.search()
        runCurrent()
        assertEquals(listOf<String?>("囁き"), requests)
        assertEquals(false, model.loading)
    }
}
