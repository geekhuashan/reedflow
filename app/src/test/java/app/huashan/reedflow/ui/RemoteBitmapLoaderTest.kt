package app.huashan.reedflow.ui

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteBitmapLoaderTest {
    private val loader = RemoteBitmapLoader(OkHttpClient())

    @Test
    fun malformedImageAddressesFailQuietlyInsteadOfThrowing() = runTest {
        // Each of these made OkHttp throw inside a composition effect, which closed the app.
        val bad = listOf(
            "https://img host.example.com/a.jpg",
            "/relative/path.jpg",
            "ftp://example.com/a.jpg",
            "https://",
            "http://exa mple.com/legacy.jpg"
        )
        for (url in bad) {
            assertNull(url, loader.loadImage(url, maxDimPx = 1280))
            assertTrue(url, loader.isKnownFailed(url))
        }
    }
}
