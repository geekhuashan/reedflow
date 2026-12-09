package app.huashan.reedflow.sync

import android.content.Context
import app.huashan.reedflow.data.CredentialVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/*
 * Read-later services a starred article can also be sent to (besides Readwise Reader, which has its
 * own account integration). Pocket is not here: Mozilla shut it down and its API stopped on
 * 2025-10-08.
 */

enum class ReadLaterFieldKind { TEXT, URL, SECRET, CHOICE, MULTILINE }

data class ReadLaterField(
    val key: String,
    val label: String,
    val kind: ReadLaterFieldKind,
    val placeholder: String = "",
    val required: Boolean = true,
    val choices: List<String> = emptyList()
)

enum class ReadLaterService(
    val id: String,
    val displayName: String,
    val hint: String,
    val fields: List<ReadLaterField>,
    val canVerify: Boolean = true
) {
    INSTAPAPER(
        id = "instapaper",
        displayName = "Instapaper",
        hint = "Your Instapaper email (or username) and password. Leave the password empty if your account has none.",
        fields = listOf(
            ReadLaterField("username", "Email or username", ReadLaterFieldKind.TEXT, "you@example.com"),
            ReadLaterField("password", "Password", ReadLaterFieldKind.SECRET, "Password", required = false)
        )
    ),
    RAINDROP(
        id = "raindrop",
        displayName = "Raindrop.io",
        hint = "In app.raindrop.io → Settings → Integrations, create an app and copy its Test token. Articles go to Unsorted.",
        fields = listOf(
            ReadLaterField("token", "Test token", ReadLaterFieldKind.SECRET, "Paste test token")
        )
    ),
    WALLABAG(
        id = "wallabag",
        displayName = "Wallabag",
        hint = "In your wallabag, open API clients management and create a client to get the Client ID and secret.",
        fields = listOf(
            ReadLaterField("server", "Server URL", ReadLaterFieldKind.URL, "https://app.wallabag.it"),
            ReadLaterField("client_id", "Client ID", ReadLaterFieldKind.TEXT, "Client ID"),
            ReadLaterField("client_secret", "Client secret", ReadLaterFieldKind.SECRET, "Client secret"),
            ReadLaterField("username", "Username", ReadLaterFieldKind.TEXT, "Username"),
            ReadLaterField("password", "Password", ReadLaterFieldKind.SECRET, "Password")
        )
    ),
    CUSTOM(
        id = "custom",
        displayName = "Custom request",
        hint = "Any service with an HTTP API. Use {url} and {title}: they are URL-encoded in the request URL and form bodies, and escaped in JSON bodies.",
        fields = listOf(
            ReadLaterField("method", "Method", ReadLaterFieldKind.CHOICE, choices = listOf("POST", "GET")),
            ReadLaterField("url", "Request URL", ReadLaterFieldKind.URL, "https://example.com/api/save?url={url}"),
            ReadLaterField("body_type", "Body format", ReadLaterFieldKind.CHOICE, required = false, choices = listOf("JSON", "Form")),
            ReadLaterField("body", "Body template", ReadLaterFieldKind.MULTILINE, "{\"url\": \"{url}\", \"title\": \"{title}\"}", required = false),
            ReadLaterField("header", "Header (optional)", ReadLaterFieldKind.SECRET, "Authorization: Bearer …", required = false)
        ),
        canVerify = false
    );

    companion object {
        fun fromId(id: String): ReadLaterService? = entries.firstOrNull { it.id == id }
    }
}

data class ReadLaterServiceState(
    val enabled: Boolean = false,
    val configured: Boolean = false,
    /** Non-secret field values, shown pre-filled in the settings dialog. */
    val publicValues: Map<String, String> = emptyMap(),
    /** Secret fields that have a stored value (the values themselves never leave the vault). */
    val storedSecrets: Set<String> = emptySet()
)

/** Non-secret settings in SharedPreferences, secrets in the Keystore-encrypted [CredentialVault]. */
class ReadLaterStore(context: Context, private val vault: CredentialVault) {
    private val prefs = context.getSharedPreferences("reedflow_read_later", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Map<ReadLaterService, ReadLaterServiceState>> = _state.asStateFlow()

    private fun secretSlot(service: ReadLaterService, key: String) = "readlater_${service.id}_$key"
    private fun prefKey(service: ReadLaterService, key: String) = "${service.id}.$key"

    private fun load(): Map<ReadLaterService, ReadLaterServiceState> =
        ReadLaterService.entries.associateWith { service ->
            val public = service.fields
                .filter { it.kind != ReadLaterFieldKind.SECRET }
                .mapNotNull { f -> prefs.getString(prefKey(service, f.key), null)?.let { f.key to it } }
                .toMap()
            val secrets = service.fields
                .filter { it.kind == ReadLaterFieldKind.SECRET && vault.hasNamedSecret(secretSlot(service, it.key)) }
                .map { it.key }
                .toSet()
            val configured = service.fields.filter { it.required }.all { f ->
                if (f.kind == ReadLaterFieldKind.SECRET) f.key in secrets else !public[f.key].isNullOrBlank()
            }
            ReadLaterServiceState(
                enabled = configured && prefs.getBoolean(prefKey(service, "enabled"), false),
                configured = configured,
                publicValues = public,
                storedSecrets = secrets
            )
        }

    /** All field values including secrets, for sending. */
    fun values(service: ReadLaterService): Map<String, String> =
        service.fields.mapNotNull { f ->
            val value = if (f.kind == ReadLaterFieldKind.SECRET) {
                vault.readNamedSecret(secretSlot(service, f.key))
            } else {
                prefs.getString(prefKey(service, f.key), null)
            }
            value?.let { f.key to it }
        }.toMap()

    /**
     * The values a save would store: [input] over what is stored, where a blank secret field keeps
     * the stored secret (the dialog never shows secrets back).
     */
    fun merged(service: ReadLaterService, input: Map<String, String>): Map<String, String> {
        val stored = values(service)
        return service.fields.mapNotNull { f ->
            val typed = input[f.key]?.trim().orEmpty()
            val value = when {
                f.kind == ReadLaterFieldKind.SECRET && typed.isEmpty() -> stored[f.key].orEmpty()
                f.kind == ReadLaterFieldKind.CHOICE && typed.isEmpty() -> f.choices.firstOrNull().orEmpty()
                else -> typed
            }
            if (value.isEmpty()) null else f.key to value
        }.toMap()
    }

    fun save(service: ReadLaterService, values: Map<String, String>) {
        val edit = prefs.edit()
        service.fields.forEach { f ->
            val value = values[f.key].orEmpty()
            if (f.kind == ReadLaterFieldKind.SECRET) {
                vault.saveNamedSecret(secretSlot(service, f.key), value)
            } else if (value.isEmpty()) {
                edit.remove(prefKey(service, f.key))
            } else {
                edit.putString(prefKey(service, f.key), value)
            }
        }
        edit.putBoolean(prefKey(service, "enabled"), true).apply()
        _state.value = load()
    }

    fun setEnabled(service: ReadLaterService, enabled: Boolean) {
        prefs.edit().putBoolean(prefKey(service, "enabled"), enabled).apply()
        _state.value = load()
    }

    fun remove(service: ReadLaterService) {
        val edit = prefs.edit()
        service.fields.forEach { f ->
            if (f.kind == ReadLaterFieldKind.SECRET) vault.saveNamedSecret(secretSlot(service, f.key), "")
            else edit.remove(prefKey(service, f.key))
        }
        edit.remove(prefKey(service, "enabled")).apply()
        _state.value = load()
    }
}

/** Sends articles to the configured read-later services. */
class ReadLaterClient(private val httpClient: OkHttpClient) {
    private val wallabagTokens = ConcurrentHashMap<String, String>()

    /** Checks the credentials without saving anything. */
    suspend fun verify(service: ReadLaterService, values: Map<String, String>): Unit = withContext(Dispatchers.IO) {
        when (service) {
            ReadLaterService.INSTAPAPER -> execute(
                ReadLaterRequests.instapaperAuthenticate(values.require("username"), values["password"].orEmpty())
            ) { code, _ -> instapaperError(code) }
            ReadLaterService.RAINDROP -> execute(ReadLaterRequests.raindropUser(values.require("token"))) { code, _ ->
                if (code == 401 || code == 403) "the token is not valid" else null
            }
            ReadLaterService.WALLABAG -> {
                wallabagTokens.remove(wallabagKey(values))
                wallabagToken(values)
            }
            ReadLaterService.CUSTOM -> {
                // Only checks that the template builds a valid request.
                ReadLaterRequests.custom(values, "https://example.com/article", "Example")
            }
        }
    }

    suspend fun send(
        service: ReadLaterService,
        values: Map<String, String>,
        url: String,
        title: String
    ): Unit = withContext(Dispatchers.IO) {
        when (service) {
            ReadLaterService.INSTAPAPER -> execute(
                ReadLaterRequests.instapaperAdd(values.require("username"), values["password"].orEmpty(), url, title)
            ) { code, _ -> instapaperError(code) }
            ReadLaterService.RAINDROP -> execute(ReadLaterRequests.raindropCreate(values.require("token"), url, title)) { code, _ ->
                if (code == 401 || code == 403) "the token is not valid" else null
            }
            ReadLaterService.WALLABAG -> {
                val first = runCatching { sendWallabag(values, url, title) }
                if (first.exceptionOrNull() is WallabagTokenExpired) {
                    wallabagTokens.remove(wallabagKey(values))
                    sendWallabag(values, url, title)
                } else {
                    first.getOrThrow()
                }
            }
            ReadLaterService.CUSTOM -> execute(ReadLaterRequests.custom(values, url, title)) { _, _ -> null }
        }
    }

    private class WallabagTokenExpired : Exception("token expired")

    private fun sendWallabag(values: Map<String, String>, url: String, title: String) {
        val token = wallabagToken(values)
        execute(ReadLaterRequests.wallabagEntry(values.require("server"), token, url, title)) { code, _ ->
            if (code == 401) throw WallabagTokenExpired() else null
        }
    }

    private fun wallabagKey(values: Map<String, String>) =
        listOf(values["server"], values["client_id"], values["username"]).joinToString("|")

    private fun wallabagToken(values: Map<String, String>): String {
        wallabagTokens[wallabagKey(values)]?.let { return it }
        val request = ReadLaterRequests.wallabagToken(
            server = values.require("server"),
            clientId = values.require("client_id"),
            clientSecret = values.require("client_secret"),
            username = values.require("username"),
            password = values.require("password")
        )
        val body = execute(request) { code, _ ->
            if (code == 400 || code == 401) "wrong client ID, secret, username or password" else null
        }
        val token = runCatching { JSONObject(body).optString("access_token") }.getOrNull()
        if (token.isNullOrBlank()) error("the server did not return an access token")
        wallabagTokens[wallabagKey(values)] = token
        return token
    }

    private fun instapaperError(code: Int): String? = when (code) {
        403 -> "wrong username or password"
        400 -> "Instapaper rejected the request"
        else -> null
    }

    /** Runs [request]; non-2xx responses become errors, described by [describe] when it knows the code. */
    private fun execute(request: Request, describe: (Int, String) -> String?): String =
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error(describe(response.code, body) ?: "HTTP ${response.code}")
            }
            body
        }

    private fun Map<String, String>.require(key: String): String =
        this[key]?.takeIf { it.isNotBlank() } ?: error("$key is not set")
}

/** Pure request builders, kept separate so they can be unit-tested. */
internal object ReadLaterRequests {
    private const val USER_AGENT = "ReedFlow/1.0 (Android; ReadLater)"
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val FORM = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()

    enum class Encoding { URL, JSON, FORM }

    fun instapaperAdd(username: String, password: String, url: String, title: String): Request =
        Request.Builder()
            .url("https://www.instapaper.com/api/add")
            .header("Authorization", Credentials.basic(username, password))
            .header("User-Agent", USER_AGENT)
            .post(FormBody.Builder().add("url", url).apply { if (title.isNotBlank()) add("title", title) }.build())
            .build()

    fun instapaperAuthenticate(username: String, password: String): Request =
        Request.Builder()
            .url("https://www.instapaper.com/api/authenticate")
            .header("Authorization", Credentials.basic(username, password))
            .header("User-Agent", USER_AGENT)
            .post(FormBody.Builder().build())
            .build()

    fun raindropCreate(token: String, url: String, title: String): Request {
        val payload = JSONObject()
            .put("link", url)
            .put("collection", JSONObject().put("\$id", -1))
            .put("pleaseParse", JSONObject())
        if (title.isNotBlank()) payload.put("title", title)
        return Request.Builder()
            .url("https://api.raindrop.io/rest/v1/raindrop")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", USER_AGENT)
            .post(payload.toString().toRequestBody(JSON))
            .build()
    }

    fun raindropUser(token: String): Request =
        Request.Builder()
            .url("https://api.raindrop.io/rest/v1/user")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

    fun wallabagToken(server: String, clientId: String, clientSecret: String, username: String, password: String): Request =
        Request.Builder()
            .url(serverUrl(server, "oauth/v2/token"))
            .header("User-Agent", USER_AGENT)
            .post(
                FormBody.Builder()
                    .add("grant_type", "password")
                    .add("client_id", clientId)
                    .add("client_secret", clientSecret)
                    .add("username", username)
                    .add("password", password)
                    .build()
            )
            .build()

    fun wallabagEntry(server: String, accessToken: String, url: String, title: String): Request =
        Request.Builder()
            .url(serverUrl(server, "api/entries.json"))
            .header("Authorization", "Bearer $accessToken")
            .header("User-Agent", USER_AGENT)
            .post(FormBody.Builder().add("url", url).apply { if (title.isNotBlank()) add("title", title) }.build())
            .build()

    /** A request from the user's template: method, url, body_type (JSON or Form), body, header. */
    fun custom(values: Map<String, String>, url: String, title: String): Request {
        val method = values["method"]?.uppercase()?.takeIf { it == "GET" || it == "POST" } ?: "POST"
        val target = expand(values["url"].orEmpty(), url, title, Encoding.URL).trim()
        val httpUrl = target.toHttpUrlOrNull() ?: error("the request URL is not a valid http(s) URL")
        val builder = Request.Builder().url(httpUrl).header("User-Agent", USER_AGENT)
        parseHeader(values["header"].orEmpty())?.let { (name, value) -> builder.header(name, value) }
        if (method == "GET") return builder.get().build()
        val isForm = values["body_type"].equals("Form", ignoreCase = true)
        val template = values["body"].orEmpty()
        val body = when {
            template.isNotBlank() && isForm -> expand(template, url, title, Encoding.FORM).toRequestBody(FORM)
            template.isNotBlank() -> expand(template, url, title, Encoding.JSON).toRequestBody(JSON)
            isForm -> FormBody.Builder().add("url", url).add("title", title).build()
            else -> JSONObject().put("url", url).put("title", title).toString().toRequestBody(JSON)
        }
        return builder.post(body).build()
    }

    /**
     * Fills {url}, {title}, {url_encoded} and {title_encoded}. {url}/{title} are URL-encoded for
     * [Encoding.URL] and [Encoding.FORM], and JSON-escaped (without quotes) for [Encoding.JSON].
     */
    fun expand(template: String, url: String, title: String, encoding: Encoding): String {
        fun encoded(v: String) = URLEncoder.encode(v, "UTF-8")
        fun plain(v: String) = when (encoding) {
            Encoding.URL, Encoding.FORM -> encoded(v)
            Encoding.JSON -> JSONObject.quote(v).let { it.substring(1, it.length - 1) }
        }
        return template
            .replace("{url_encoded}", encoded(url))
            .replace("{title_encoded}", encoded(title))
            .replace("{url}", plain(url))
            .replace("{title}", plain(title))
    }

    /** "Name: value" → (Name, value); null when blank or malformed. */
    fun parseHeader(line: String): Pair<String, String>? {
        val idx = line.indexOf(':')
        if (idx <= 0) return null
        val name = line.substring(0, idx).trim()
        val value = line.substring(idx + 1).trim()
        if (name.isEmpty() || name.any { it.isWhitespace() }) return null
        return name to value
    }

    private fun serverUrl(server: String, path: String): String {
        val base = server.trim().trimEnd('/')
        val withScheme = if (base.startsWith("http://") || base.startsWith("https://")) base else "https://$base"
        return "$withScheme/$path"
    }
}

/** Sends to every enabled service in parallel; returns each service's result. */
suspend fun sendToEnabledReadLaterServices(
    store: ReadLaterStore,
    client: ReadLaterClient,
    url: String,
    title: String
): List<Pair<ReadLaterService, Result<Unit>>> = coroutineScope {
    if (!(url.startsWith("http://") || url.startsWith("https://"))) return@coroutineScope emptyList()
    store.state.value.filter { it.value.enabled }.keys.map { service ->
        async { service to runCatching { client.send(service, store.values(service), url, title) } }
    }.awaitAll()
}
