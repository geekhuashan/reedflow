package app.huashan.reedflow.sync

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSelfUpdaterReleaseSelectionTest {

    private fun release(tag: String, draft: Boolean = false, withApk: Boolean = true) = JSONObject()
        .put("tag_name", tag)
        .put("draft", draft)
        .put(
            "assets",
            JSONArray().apply {
                if (withApk) put(JSONObject().put("name", "ReedFlow-$tag-android-arm64-v8a.apk"))
                put(JSONObject().put("name", "ReedFlow-$tag-android-arm64-v8a.apk.sha256"))
            }
        )

    @Test
    fun `picks the highest version, not the first listed release`() {
        // The order GitHub returned on 2026-12-09: "latest" first, then tag names descending as
        // text, so beta.9 and beta.8 came before beta.14.
        val listed = JSONArray()
            .put(release("v0.1-beta.13"))
            .put(release("v0.1-beta.9"))
            .put(release("v0.1-beta.8"))
            .put(release("v0.1-beta.14"))
            .put(release("v0.1-beta.12"))
        val chosen = AppSelfUpdater.selectNewestRelease(listed)!!
        assertEquals("v0.1-beta.14", chosen.getString("tag_name"))
        assertTrue(AppSelfUpdater.parseReleaseJson(chosen, "0.1-beta.13").isNewer)
    }

    @Test
    fun `the 2_0 beta line is newer than every 0_1 beta`() {
        val listed = JSONArray()
            .put(release("v0.1-beta.29"))
            .put(release("v2.0-beta.1"))
            .put(release("v0.1-beta.9"))
        val chosen = AppSelfUpdater.selectNewestRelease(listed)!!
        assertEquals("v2.0-beta.1", chosen.getString("tag_name"))
        assertTrue(AppSelfUpdater.parseReleaseJson(chosen, "0.1-beta.29").isNewer)
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("2.0-beta.1", "2.0-beta.2"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("2.0-beta.9", "2.0-beta.10"))
        assertFalse(AppSelfUpdater.isRemoteVersionNewer("2.0-beta.1", "0.1-beta.29"))
        assertFalse(AppSelfUpdater.isRemoteVersionNewer("2.0-beta.1", "2.0-beta.1"))
    }

    @Test
    fun `skips drafts and releases without an apk`() {
        val listed = JSONArray()
            .put(release("v0.1-beta.16", draft = true))
            .put(release("v0.1-beta.15", withApk = false))
            .put(release("v0.1-beta.14"))
        assertEquals("v0.1-beta.14", AppSelfUpdater.selectNewestRelease(listed)!!.getString("tag_name"))
        assertNull(AppSelfUpdater.selectNewestRelease(JSONArray().put(release("v0.1-beta.3", draft = true))))
    }
}
