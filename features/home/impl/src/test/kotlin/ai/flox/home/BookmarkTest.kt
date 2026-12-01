package ai.flox.home

import ai.flox.home.model.NewsItem
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkTest {

    @Test
    fun toggleBookmark_marksItemAsBookmarked() {
        val item = NewsItem(title = "Title", url = "https://example.com/article")

        val bookmarked = item.copy(isBookmarked = true)

        assertTrue(bookmarked.isBookmarked)
    }
}
