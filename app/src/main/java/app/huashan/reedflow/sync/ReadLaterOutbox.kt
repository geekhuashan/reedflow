package app.huashan.reedflow.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.huashan.reedflow.data.CredentialVault
import app.huashan.reedflow.data.PreferencesStore
import app.huashan.reedflow.data.ReedFlowDatabase
import app.huashan.reedflow.model.ArticleItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/*
 * Outbox for "star → send to read later". Every destination of a starred article is written here
 * first and removed once it has been sent. A star made offline, or while a service is down, stays
 * queued and goes out by itself later: on the next app start, or through [ReadLaterOutboxWorker] as
 * soon as the device is online again.
 */

/** A non-2xx response. [code] decides whether trying again later can help. */
class ReadLaterHttpException(val code: Int, message: String) : Exception(message)

/** The destination was turned off or removed after the article was queued; the send is dropped. */
class ReadLaterTargetOff : Exception("turned off")

/** Target id of the Readwise Reader auto-save (the other targets are [ReadLaterService.id]s). */
const val READWISE_TARGET = "readwise"

fun isWebUrl(url: String): Boolean = url.trim().let { it.startsWith("http://") || it.startsWith("https://") }

/** One starred article on its way to one destination. */
data class ReadLaterSend(
    val target: String,
    val url: String,
    val title: String,
    val articleId: Long,
    val queuedAtMs: Long,
    /** Failed attempts so far; > 0 means the article has been waiting. */
    val attempts: Int = 0
) {
    val key: String get() = "$target|$url"
    val displayName: String
        get() = if (target == READWISE_TARGET) "Readwise Reader" else ReadLaterService.fromId(target)?.displayName ?: target
}

sealed interface ReadLaterOutcome {
    data object Sent : ReadLaterOutcome

    /** Not sent yet (offline, timeout, server busy). Stays queued and is retried. */
    data class Waiting(val reason: String) : ReadLaterOutcome

    /** Trying again will not help (wrong credentials, rejected request). Removed. */
    data class Failed(val message: String) : ReadLaterOutcome

    /** The destination is off now. Removed quietly. */
    data object Dropped : ReadLaterOutcome
}

/** Queue rules, kept free of Android so they can be unit-tested. */
internal object ReadLaterQueue {
    const val GIVE_UP_AFTER_MS = 14L * 24 * 60 * 60 * 1000

    fun isRetryable(error: Throwable): Boolean = when (error) {
        is IOException -> true
        is ReadLaterHttpException -> error.code == 408 || error.code == 429 || error.code >= 500
        else -> false
    }

    /** Adds [items]; one entry per destination and article, keeping the first one's age and attempts. */
    fun upsert(queue: List<ReadLaterSend>, items: List<ReadLaterSend>): List<ReadLaterSend> {
        val byKey = LinkedHashMap<String, ReadLaterSend>()
        queue.forEach { byKey[it.key] = it }
        items.forEach { item ->
            val old = byKey[item.key]
            byKey[item.key] = old?.copy(title = item.title, articleId = item.articleId) ?: item
        }
        return byKey.values.toList()
    }

    /**
     * Tries [items]: destinations in parallel, each destination's items one after another. After a
     * network error the rest of that destination's items wait without being tried, so a long offline
     * backlog does not run into one timeout per article.
     */
    suspend fun process(
        items: List<ReadLaterSend>,
        nowMs: Long,
        send: suspend (ReadLaterSend) -> Unit
    ): List<Pair<ReadLaterSend, ReadLaterOutcome>> = coroutineScope {
        items.groupBy { it.target }.values.map { group ->
            async {
                var offline: String? = null
                group.map { item ->
                    val outcome = offline?.let { ReadLaterOutcome.Waiting(it) } ?: attempt(item, nowMs, send)
                    if (outcome is ReadLaterOutcome.Waiting) offline = outcome.reason
                    item to outcome
                }
            }
        }.awaitAll().flatten()
    }

    private suspend fun attempt(
        item: ReadLaterSend,
        nowMs: Long,
        send: suspend (ReadLaterSend) -> Unit
    ): ReadLaterOutcome = try {
        send(item)
        ReadLaterOutcome.Sent
    } catch (e: CancellationException) {
        throw e
    } catch (e: ReadLaterTargetOff) {
        ReadLaterOutcome.Dropped
    } catch (e: Exception) {
        val message = e.message ?: e.javaClass.simpleName
        when {
            !isRetryable(e) -> ReadLaterOutcome.Failed(message)
            nowMs - item.queuedAtMs > GIVE_UP_AFTER_MS -> ReadLaterOutcome.Failed("gave up after 14 days ($message)")
            else -> ReadLaterOutcome.Waiting(message)
        }
    }

    /** What stays queued after [results]: waiting items (one more attempt counted) and untried ones. */
    fun remaining(
        queue: List<ReadLaterSend>,
        results: List<Pair<ReadLaterSend, ReadLaterOutcome>>
    ): List<ReadLaterSend> {
        val outcomes = results.associate { it.first.key to it.second }
        return queue.mapNotNull { item ->
            when (outcomes[item.key]) {
                null -> item
                is ReadLaterOutcome.Waiting -> item.copy(attempts = item.attempts + 1)
                else -> null
            }
        }
    }

    fun encode(items: List<ReadLaterSend>): String = JSONArray().apply {
        items.forEach {
            put(
                JSONObject()
                    .put("target", it.target)
                    .put("url", it.url)
                    .put("title", it.title)
                    .put("articleId", it.articleId)
                    .put("queuedAt", it.queuedAtMs)
                    .put("attempts", it.attempts)
            )
        }
    }.toString()

    fun decode(text: String?): List<ReadLaterSend> {
        if (text.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val target = o.optString("target")
            val url = o.optString("url")
            if (target.isBlank() || !isWebUrl(url)) return@mapNotNull null
            ReadLaterSend(
                target = target,
                url = url,
                title = o.optString("title"),
                articleId = o.optLong("articleId"),
                queuedAtMs = o.optLong("queuedAt"),
                attempts = o.optInt("attempts")
            )
        }
    }
}

/** The persisted queue. All changes go through one process-wide lock (app and worker share it). */
class ReadLaterOutbox(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    init {
        _pending.value = items().size
    }

    fun items(): List<ReadLaterSend> = ReadLaterQueue.decode(prefs.getString(KEY, null))

    private fun write(items: List<ReadLaterSend>) {
        prefs.edit().putString(KEY, ReadLaterQueue.encode(items)).commit()
        _pending.value = items.size
    }

    suspend fun enqueue(items: List<ReadLaterSend>) = withContext(Dispatchers.IO) {
        lock.withLock { write(ReadLaterQueue.upsert(items(), items)) }
    }

    /** Unstarring an article cancels whatever of it has not been sent yet. */
    suspend fun removeArticle(url: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val queue = items()
            val left = queue.filterNot { it.url == url.trim() }
            if (left.size != queue.size) write(left)
        }
    }

    /** Tries the queued sends ([onlyUrl]: only that article's) and returns what happened to each. */
    suspend fun flush(
        send: suspend (ReadLaterSend) -> Unit,
        onlyUrl: String? = null
    ): List<Pair<ReadLaterSend, ReadLaterOutcome>> = withContext(Dispatchers.IO) {
        lock.withLock {
            val queue = items()
            val batch = if (onlyUrl == null) queue else queue.filter { it.url == onlyUrl.trim() }
            if (batch.isEmpty()) return@withLock emptyList()
            val results = ReadLaterQueue.process(batch, System.currentTimeMillis(), send)
            write(ReadLaterQueue.remaining(queue, results))
            val resentTo = results
                .filter { (item, outcome) -> outcome == ReadLaterOutcome.Sent && item.attempts > 0 }
                .map { it.first.displayName }
                .distinct()
            if (resentTo.isNotEmpty()) _resent.tryEmit(resentTo)
            results
        }
    }

    companion object {
        private const val PREFS = "reedflow_read_later_outbox"
        private const val KEY = "items"
        private val lock = Mutex()
        private val _pending = MutableStateFlow(0)
        private val _resent = MutableSharedFlow<List<String>>(extraBufferCapacity = 8)

        /** Sends still waiting, for Settings. */
        val pending: StateFlow<Int> = _pending.asStateFlow()

        /** Destinations that just received an article that had been waiting. */
        val resent: SharedFlow<List<String>> = _resent.asSharedFlow()
    }
}

/** Knows the destinations of a starred article and how to send to each. */
class ReadLaterSender(
    private val store: ReadLaterStore,
    private val client: ReadLaterClient,
    private val coordinator: CloudAndLocalSyncCoordinator
) {
    /** Where starring [article] should send it now: Readwise auto-save and every service that is on. */
    suspend fun targetsFor(article: ArticleItem): List<ReadLaterSend> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        buildList {
            if (coordinator.wantsReadwiseAutoSave(article)) add(READWISE_TARGET)
            store.state.value.filter { it.value.enabled }.keys.forEach { add(it.id) }
        }.map { ReadLaterSend(it, article.articleUrl.trim(), article.title, article.id, now) }
    }

    suspend fun send(item: ReadLaterSend) {
        if (item.target == READWISE_TARGET) {
            coordinator.saveStarredArticleToReadwise(item.articleId)
            return
        }
        val service = ReadLaterService.fromId(item.target) ?: throw ReadLaterTargetOff()
        if (store.state.value[service]?.enabled != true) throw ReadLaterTargetOff()
        client.send(service, store.values(service), item.url, item.title)
    }
}

/** Sends what is left in the outbox once the device is online; retries with backoff while it fails. */
class ReadLaterOutboxWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val outbox = ReadLaterOutbox(applicationContext)
        if (outbox.items().isEmpty()) return Result.success()
        val vault = CredentialVault(applicationContext)
        val http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
        val coordinator = CloudAndLocalSyncCoordinator(
            ReedFlowDatabase(applicationContext), vault, PreferencesStore(applicationContext), http
        )
        val sender = ReadLaterSender(ReadLaterStore(applicationContext, vault), ReadLaterClient(http), coordinator)
        outbox.flush(sender::send)
        return if (outbox.items().isEmpty()) Result.success() else Result.retry()
    }

    companion object {
        private const val WORK_NAME = "reedflow_read_later_outbox"

        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<ReadLaterOutboxWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
