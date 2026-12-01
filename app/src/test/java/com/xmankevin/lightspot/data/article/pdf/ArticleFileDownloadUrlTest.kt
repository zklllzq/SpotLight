package com.xmankevin.lightspot.data.article.pdf

import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleFileDownloadUrlTest {

    @Test
    fun githubBlob_mapsToRaw() {
        assertEquals(
            "https://github.com/anthropics/formal-math/raw/main/lattices/papers/01-quasi-polynomial-quantum-algorithms.pdf",
            articleFileDownloadUrl(
                "https://github.com/anthropics/formal-math/blob/main/lattices/papers/01-quasi-polynomial-quantum-algorithms.pdf",
            ),
        )
    }

    @Test
    fun gitlabBlob_mapsToRaw() {
        assertEquals(
            "https://gitlab.com/group/sub/repo/-/raw/main/docs/a.pdf",
            articleFileDownloadUrl("https://gitlab.com/group/sub/repo/-/blob/main/docs/a.pdf"),
        )
    }

    @Test
    fun plainFileUrl_unchanged() {
        val url = "http://www.johngustafson.net/pdfs/BeatingFloatingPoint.pdf"
        assertEquals(url, articleFileDownloadUrl(url))
        val githubRepoPage = "https://github.com/anthropics/formal-math"
        assertEquals(githubRepoPage, articleFileDownloadUrl(githubRepoPage))
    }
}
