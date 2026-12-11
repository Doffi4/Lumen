package com.lumen.app.data.provider.cherkasy

import com.lumen.app.domain.model.ScheduleSnapshot
import com.lumen.app.domain.provider.ScheduleProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

class CherkasyTelegramProvider(
    private val client: OkHttpClient = defaultClient(),
) : ScheduleProvider {

    override val regionId: String = CherkasyScheduleParser.REGION_ID

    override suspend fun fetchLatest(): Result<ScheduleSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(CHANNEL_URL)
                .header("User-Agent", "Mozilla/5.0 (Android 16; Mobile; Lumen/1.0)")
                .build()

            val html = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} fetching $CHANNEL_URL")
                }
                response.body?.string() ?: throw IOException("Empty response body")
            }

            val posts = extractPosts(html)
            if (posts.isEmpty()) {
                throw IOException("No messages parsed from $CHANNEL_URL")
            }
            CherkasyScheduleParser.parse(posts, System.currentTimeMillis())
        }
    }

    internal fun extractPosts(html: String): List<RawTelegramPost> {
        val doc: Document = Jsoup.parse(html)
        val elements = doc.select("div.tgme_widget_message[data-post]")
        return elements.mapNotNull { el ->
            val dataPost = el.attr("data-post")
            val messageId = dataPost.substringAfterLast('/').toLongOrNull() ?: return@mapNotNull null

            val timeAttr = el.selectFirst("time[datetime]")?.attr("datetime").orEmpty()
            val publishedAt = runCatching {
                OffsetDateTime.parse(timeAttr).toInstant().toEpochMilli()
            }.getOrDefault(System.currentTimeMillis())

            val textEl = el.selectFirst("div.tgme_widget_message_text") ?: return@mapNotNull null
            // Preserve explicit line breaks from <br> before extracting plain text.
            textEl.select("br").append("\\n")
            val text = textEl.text()
                .replace("\\n ", "\n")
                .replace("\\n", "\n")
                .trim()

            RawTelegramPost(
                messageId = messageId,
                publishedAtMillis = publishedAt,
                text = text,
            )
        }
    }

    companion object {
        private const val CHANNEL_URL = "https://t.me/s/pat_cherkasyoblenergo"

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
