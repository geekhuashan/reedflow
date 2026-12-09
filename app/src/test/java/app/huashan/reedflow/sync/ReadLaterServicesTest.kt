package app.huashan.reedflow.sync

import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.Request
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadLaterServicesTest {

    private fun Request.bodyText(): String = Buffer().also { body!!.writeTo(it) }.readUtf8()

    private fun FormBody.asMap(): Map<String, String> = (0 until size).associate { name(it) to value(it) }

    private val articleUrl = "https://example.com/post?id=1&ref=rss"
    private val articleTitle = "Hello \"World\" & 你好"

    @Test
    fun `instapaper add uses basic auth and form fields`() {
        val req = ReadLaterRequests.instapaperAdd("UNIT_TEST_PLACEHOLDER", "PASSWORD_SENTINEL", articleUrl, articleTitle)
        assertEquals("https://www.instapaper.com/api/add", req.url.toString())
        assertEquals("POST", req.method)
        assertEquals(Credentials.basic("UNIT_TEST_PLACEHOLDER", "PASSWORD_SENTINEL"), req.header("Authorization"))
        assertEquals(mapOf("url" to articleUrl, "title" to articleTitle), (req.body as FormBody).asMap())
    }

    @Test
    fun `instapaper accepts an account without a password`() {
        val req = ReadLaterRequests.instapaperAuthenticate("UNIT_TEST_PLACEHOLDER", "")
        assertEquals(Credentials.basic("UNIT_TEST_PLACEHOLDER", ""), req.header("Authorization"))
        assertEquals("https://www.instapaper.com/api/authenticate", req.url.toString())
    }

    @Test
    fun `raindrop create sends link title and unsorted collection`() {
        val req = ReadLaterRequests.raindropCreate("NOT_A_REAL_TOKEN", articleUrl, articleTitle)
        assertEquals("https://api.raindrop.io/rest/v1/raindrop", req.url.toString())
        assertEquals("Bearer NOT_A_REAL_TOKEN", req.header("Authorization"))
        val json = JSONObject(req.bodyText())
        assertEquals(articleUrl, json.getString("link"))
        assertEquals(articleTitle, json.getString("title"))
        assertEquals(-1, json.getJSONObject("collection").getInt("\$id"))
        assertTrue(json.has("pleaseParse"))
    }

    @Test
    fun `wallabag token and entry requests`() {
        val token = ReadLaterRequests.wallabagToken(
            server = "wallabag.example.com/",
            clientId = "UNIT_TEST_PLACEHOLDER",
            clientSecret = "NOT_A_REAL_TOKEN",
            username = "reader",
            password = "PASSWORD_SENTINEL"
        )
        assertEquals("https://wallabag.example.com/oauth/v2/token", token.url.toString())
        assertEquals(
            mapOf(
                "grant_type" to "password",
                "client_id" to "UNIT_TEST_PLACEHOLDER",
                "client_secret" to "NOT_A_REAL_TOKEN",
                "username" to "reader",
                "password" to "PASSWORD_SENTINEL"
            ),
            (token.body as FormBody).asMap()
        )
        val entry = ReadLaterRequests.wallabagEntry("https://wallabag.example.com", "NOT_A_REAL_TOKEN", articleUrl, articleTitle)
        assertEquals("https://wallabag.example.com/api/entries.json", entry.url.toString())
        assertEquals("Bearer NOT_A_REAL_TOKEN", entry.header("Authorization"))
        assertEquals(mapOf("url" to articleUrl, "title" to articleTitle), (entry.body as FormBody).asMap())
    }

    @Test
    fun `custom GET encodes placeholders in the url and sets the header`() {
        val req = ReadLaterRequests.custom(
            mapOf(
                "method" to "GET",
                "url" to "https://save.example.com/add?u={url}&t={title}",
                "header" to "Authorization: Bearer NOT_A_REAL_TOKEN"
            ),
            articleUrl,
            articleTitle
        )
        assertEquals("GET", req.method)
        assertEquals(articleUrl, req.url.queryParameter("u"))
        assertEquals(articleTitle, req.url.queryParameter("t"))
        assertEquals("Bearer NOT_A_REAL_TOKEN", req.header("Authorization"))
    }

    @Test
    fun `custom POST json template escapes values`() {
        val req = ReadLaterRequests.custom(
            mapOf(
                "method" to "POST",
                "url" to "https://save.example.com/api",
                "body_type" to "JSON",
                "body" to "{\"link\": \"{url}\", \"name\": \"{title}\"}"
            ),
            articleUrl,
            articleTitle
        )
        val json = JSONObject(req.bodyText())
        assertEquals(articleUrl, json.getString("link"))
        assertEquals(articleTitle, json.getString("name"))
        assertTrue(req.body!!.contentType().toString().startsWith("application/json"))
    }

    @Test
    fun `custom POST form template url-encodes values`() {
        val req = ReadLaterRequests.custom(
            mapOf("url" to "https://save.example.com/api", "body_type" to "Form", "body" to "u={url}&t={title}"),
            articleUrl,
            articleTitle
        )
        assertEquals("POST", req.method)
        val body = req.bodyText()
        val pairs = body.split('&').associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        assertEquals(articleUrl, pairs["u"])
        assertEquals(articleTitle, pairs["t"])
    }

    @Test
    fun `custom POST without template sends url and title as json`() {
        val req = ReadLaterRequests.custom(mapOf("url" to "https://save.example.com/api"), articleUrl, articleTitle)
        val json = JSONObject(req.bodyText())
        assertEquals(articleUrl, json.getString("url"))
        assertEquals(articleTitle, json.getString("title"))
    }

    @Test(expected = IllegalStateException::class)
    fun `custom request rejects a url that is not http`() {
        ReadLaterRequests.custom(mapOf("url" to "ftp://example.com/{url}"), articleUrl, articleTitle)
    }

    @Test
    fun `explicitly encoded placeholders and header parsing`() {
        assertEquals(
            "x=" + java.net.URLEncoder.encode(articleUrl, "UTF-8"),
            ReadLaterRequests.expand("x={url_encoded}", articleUrl, articleTitle, ReadLaterRequests.Encoding.JSON)
        )
        assertEquals("X-Api-Key" to "abc: def", ReadLaterRequests.parseHeader("X-Api-Key: abc: def"))
        assertNull(ReadLaterRequests.parseHeader("no colon here"))
        assertNull(ReadLaterRequests.parseHeader("Bad Name: value"))
        assertNull(ReadLaterRequests.parseHeader(""))
    }
}
