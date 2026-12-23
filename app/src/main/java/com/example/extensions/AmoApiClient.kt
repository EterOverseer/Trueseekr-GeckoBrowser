package com.example.extensions

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Official Mozilla Add-ons (AMO) REST API v5 client.
 * Queries only official JSON endpoints — never scrapes HTML.
 * Prioritizes extensions explicitly compatible with Firefox for Android (`app=android`).
 */
class AmoApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    companion object {
        private const val BASE_URL = "https://addons.mozilla.org/api/v5/addons"
    }

    sealed interface AmoResult<out T> {
        data class Success<T>(val data: T) : AmoResult<T>
        data class Error(val message: String) : AmoResult<Nothing>
    }

    suspend fun searchExtensions(
        query: String = "",
        category: AmoCategory = AmoCategory.RECOMMENDED,
        androidOnly: Boolean = true,
        page: Int = 1,
    ): AmoResult<List<AmoAddonItem>> = withContext(Dispatchers.IO) {
        try {
            val urlBuilder = "$BASE_URL/search/".toHttpUrl().newBuilder()
                .addQueryParameter("type", "extension")
                .addQueryParameter("page", page.coerceAtLeast(1).toString())
                .addQueryParameter("page_size", "25")
                .addQueryParameter("lang", "en-US")

            if (androidOnly) {
                urlBuilder.addQueryParameter("app", "android")
            }

            val trimmedQuery = query.trim()
            if (trimmedQuery.isNotEmpty()) {
                urlBuilder.addQueryParameter("q", trimmedQuery.take(100))
                urlBuilder.addQueryParameter("sort", "relevance")
            } else {
                when (category) {
                    AmoCategory.RECOMMENDED -> {
                        urlBuilder.addQueryParameter("promoted", "recommended")
                        urlBuilder.addQueryParameter("sort", "users")
                    }
                    AmoCategory.POPULAR -> {
                        urlBuilder.addQueryParameter("sort", "users")
                    }
                    else -> {
                        category.querySlug?.let { urlBuilder.addQueryParameter("category", it) }
                        urlBuilder.addQueryParameter("sort", "users")
                    }
                }
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("Accept", "application/json")
                .header("User-Agent", "TrueSeekr-GeckoBrowser/1.0")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AmoResult.Error("AMO API returned HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val items = parseSearchResponse(body)
                AmoResult.Success(items)
            }
        } catch (e: Exception) {
            AmoResult.Error(e.message ?: "Unable to connect to Mozilla Add-ons service")
        }
    }

    internal fun parseSearchResponse(rawJson: String): List<AmoAddonItem> {
        val root = JSONObject(rawJson)
        val results = root.optJSONArray("results") ?: return emptyList()
        val parsed = ArrayList<AmoAddonItem>(results.length())
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val item = parseAddonObject(obj) ?: continue
            parsed.add(item)
        }
        return parsed
    }

    private fun parseAddonObject(obj: JSONObject): AmoAddonItem? {
        val id = obj.optLong("id", 0L)
        val guid = obj.optString("guid").trim()
        val slug = obj.optString("slug").trim()
        val name = localizedString(obj.opt("name")).ifBlank { slug }
        if (guid.isBlank() || name.isBlank()) return null

        val summary = localizedString(obj.opt("summary"))
        val description = localizedString(obj.opt("description")).ifBlank { summary }
        val currentVersion = obj.optJSONObject("current_version")
        val version = currentVersion?.optString("version")?.trim().orEmpty().ifBlank { "1.0" }
        val fileObj = currentVersion?.optJSONObject("file")
        val downloadUrl = fileObj?.optString("url")?.trim()?.takeIf { it.startsWith("https://") }
        val permissions = jsonArrayToList(fileObj?.optJSONArray("permissions"))

        val compatArray = currentVersion?.optJSONArray("compatibility")
        val compatObj = currentVersion?.optJSONObject("compatibility")
        val isAndroidCompatible = when {
            compatObj != null -> compatObj.has("android")
            compatArray != null -> {
                var found = false
                for (i in 0 until compatArray.length()) {
                    if (compatArray.optString(i).equals("android", ignoreCase = true)) {
                        found = true
                        break
                    }
                }
                found
            }
            else -> false
        }

        val promoted = obj.optJSONObject("promoted")
        val isRecommended = promoted?.optString("category")?.equals("recommended", ignoreCase = true) == true

        val authors = obj.optJSONArray("authors")
        val developer = if (authors != null && authors.length() > 0) {
            authors.optJSONObject(0)?.optString("name").orEmpty().ifBlank { "Mozilla Contributor" }
        } else {
            "Mozilla Contributor"
        }

        val ratings = obj.optJSONObject("ratings")
        val ratingAvg = ratings?.optDouble("average", 0.0) ?: 0.0
        val ratingCount = ratings?.optInt("count", 0) ?: 0
        val weeklyUsers = obj.optInt("average_daily_users", 0)

        val iconUrl = obj.optString("icon_url").takeIf { it.startsWith("https://") }
            ?: obj.optJSONObject("icons")?.optString("64")?.takeIf { it.startsWith("https://") }
        val homepageUrl = localizedUrl(obj.opt("homepage"))
        val reviewUrl = obj.optString("ratings_url").takeIf { it.startsWith("https://") }
            ?: "https://addons.mozilla.org/en-US/android/addon/$slug/reviews/"

        return AmoAddonItem(
            id = id,
            guid = guid,
            slug = slug,
            name = name,
            summary = summary,
            description = description,
            version = version,
            developer = developer,
            iconUrl = iconUrl,
            xpiDownloadUrl = downloadUrl,
            ratingAverage = ratingAvg,
            ratingCount = ratingCount,
            reviewUrl = reviewUrl,
            homepageUrl = homepageUrl,
            isAndroidCompatible = isAndroidCompatible,
            isRecommended = isRecommended,
            weeklyUsers = weeklyUsers,
            permissions = permissions,
        )
    }

    private fun localizedString(value: Any?): String = when (value) {
        is String -> value.trim()
        is JSONObject -> value.optString("en-US")
            .ifBlank { value.optString("th") }
            .ifBlank {
                val keys = value.keys()
                if (keys.hasNext()) value.optString(keys.next()) else ""
            }.trim()
        else -> ""
    }

    private fun localizedUrl(value: Any?): String? {
        val raw = when (value) {
            is String -> value.trim()
            is JSONObject -> {
                val nested = value.optJSONObject("url")
                if (nested != null) localizedString(nested) else localizedString(value)
            }
            else -> ""
        }
        return raw.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }

    private fun jsonArrayToList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val list = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val s = array.optString(i)?.trim().orEmpty()
            if (s.isNotEmpty()) list.add(s)
        }
        return list
    }
}
