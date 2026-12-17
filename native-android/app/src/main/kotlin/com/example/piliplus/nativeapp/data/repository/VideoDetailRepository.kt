package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class VideoPart(
    val cid: Long,
    val page: Int,
    val title: String,
    val durationSeconds: Int,
)

data class VideoDetail(
    val aid: Long,
    val bvid: String,
    val cid: Long,
    val title: String,
    val description: String,
    val cover: String,
    val owner: String,
    val ownerFace: String,
    val views: Long,
    val likes: Long,
    val coins: Long,
    val favorites: Long,
    val durationSeconds: Int,
    val parts: List<VideoPart>,
    val replyCount: Long = 0L,
    val danmakuCount: Long = 0L,
    val shareCount: Long = 0L,
    val pubdateSeconds: Long = 0L,
    val category: String = "",
)

data class RelatedVideo(
    val aid: Long,
    val bvid: String,
    val title: String,
    val cover: String,
    val owner: String,
    val views: Long,
    val durationSeconds: Int,
)

data class PlayQualityOption(
    val id: Int,
    val label: String,
)

data class PlayAudioOption(
    val id: Int,
    val label: String,
)

data class PlaySource(
    /** Primary CDN URL followed by Bilibili's backup_url values. */
    val videoUrls: List<String>,
    /** DASH audio URL followed by its backup_url values; empty for durl. */
    val audioUrls: List<String>,
    val durationMs: Long,
    val quality: Int,
    val qualityLabel: String,
    val audioQuality: Int?,
    val audioQualityLabel: String,
    val availableQualities: List<PlayQualityOption>,
    val availableAudio: List<PlayAudioOption>,
    val videoCodec: String?,
)

class VideoDetailRepository {
    suspend fun load(aid: Long = 0L, bvid: String = ""): VideoDetail = withContext(Dispatchers.IO) {
        require(aid > 0L || bvid.isNotBlank()) { "缺少视频编号" }
        val id = if (bvid.isNotBlank()) "bvid=$bvid" else "aid=$aid"
        val root = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/view?$id"))
        check(root.optInt("code", -1) == 0) { root.optString("message").ifBlank { "视频信息加载失败" } }
        val data = root.optJSONObject("data") ?: error("视频信息为空")
        val owner = data.optJSONObject("owner") ?: JSONObject()
        val stat = data.optJSONObject("stat") ?: JSONObject()
        val pages = data.optJSONArray("pages") ?: JSONArray()
        val parts = buildList {
            for (i in 0 until pages.length()) {
                val p = pages.optJSONObject(i) ?: continue
                add(VideoPart(p.optLong("cid"), p.optInt("page", i + 1), p.optString("part"), p.optInt("duration")))
            }
        }
        val firstCid = data.optLong("cid").takeIf { it > 0L } ?: parts.firstOrNull()?.cid ?: 0L
        VideoDetail(
            aid = data.optLong("aid"),
            bvid = data.optString("bvid"),
            cid = firstCid,
            title = data.optString("title"),
            description = data.optString("desc"),
            cover = data.optString("pic"),
            owner = owner.optString("name"),
            ownerFace = owner.optString("face"),
            views = stat.optLong("view"),
            likes = stat.optLong("like"),
            coins = stat.optLong("coin"),
            favorites = stat.optLong("favorite"),
            durationSeconds = data.optInt("duration"),
            parts = parts,
            replyCount = stat.optLong("reply"),
            danmakuCount = stat.optLong("danmaku"),
            shareCount = stat.optLong("share"),
            pubdateSeconds = data.optLong("pubdate"),
            category = data.optString("tname"),
        )
    }

    /** Related archive cards shown below the original detail action row. */
    suspend fun loadRelated(bvid: String): List<RelatedVideo> = withContext(Dispatchers.IO) {
        if (bvid.isBlank()) return@withContext emptyList()
        val url = "https://api.bilibili.com/x/web-interface/archive/related?bvid=${URLEncoder.encode(bvid, Charsets.UTF_8.name())}"
        val root = JSONObject(BiliApiClient.get(url, "https://www.bilibili.com/video/$bvid/"))
        if (root.optInt("code", -1) != 0) return@withContext emptyList()
        val array = root.optJSONArray("data") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val stat = item.optJSONObject("stat") ?: JSONObject()
                val owner = item.optJSONObject("owner") ?: JSONObject()
                val itemBvid = item.optString("bvid")
                val itemAid = item.optLong("aid")
                if (itemBvid.isBlank() || itemAid <= 0L) continue
                add(
                    RelatedVideo(
                        aid = itemAid,
                        bvid = itemBvid,
                        title = item.optString("title"),
                        cover = item.optString("pic"),
                        owner = owner.optString("name"),
                        views = stat.optLong("view"),
                        durationSeconds = item.optInt("duration"),
                    ),
                )
            }
        }
    }

    /**
     * Fetch the same DASH-capable playurl response used by original PiliPlus.
     * fnval=4048 requests DASH, Dolby/FLAC and newer stream formats; fnval=0
     * only exposed legacy durl in the old native implementation.
     */
    suspend fun loadPlaySource(
        aid: Long,
        cid: Long,
        bvid: String,
        quality: Int = 80,
        audioQuality: Int? = null,
    ): PlaySource = withContext(Dispatchers.IO) {
        require(aid > 0L && cid > 0L) { "视频编号无效" }
        val mixinKey = loadWbiMixinKey()
        val referer = "https://www.bilibili.com/video/$bvid/"
        val baseParams = linkedMapOf(
            "avid" to aid.toString(),
            "bvid" to bvid,
            "cid" to cid.toString(),
            "qn" to quality.toString(),
            "fnver" to "0",
            "fnval" to "4048",
            "fourk" to "1",
            "voice_balance" to "0",
            "gaia_source" to "pre-load",
            "isGaiaAvoided" to "true",
            "web_location" to "1315873",
            // These anti-Gaia fields are part of PiliPlus' original videoUrl request.
            "dm_img_list" to "[]",
            "dm_img_str" to base64EncodeRandomString(16, 64),
            "dm_cover_img_str" to base64EncodeRandomString(32, 128),
            "dm_img_inter" to """{"ds":[],"wh":[0,0,0],"of":[0,0,0]}""",
            "otype" to "json",
        )
        val wts = System.currentTimeMillis() / 1000L
        val queryParams = baseParams.toMutableMap().apply {
            this["wts"] = wts.toString()
        }
        val query = queryParams.toSortedMap().entries.joinToString("&") { (key, value) ->
            "${encodeWbi(key)}=${encodeWbi(value.replace(Regex("[!'()*]"), ""))}"
        }
        val wRid = md5(query + mixinKey)
        val url = "https://api.bilibili.com/x/player/wbi/playurl?$query&w_rid=$wRid"
        val root = JSONObject(BiliApiClient.get(url, referer))
        val code = root.optInt("code", -1)
        check(code == 0) {
            val message = root.optString("message").ifBlank { "播放地址请求失败（$code）" }
            if (code == -10403 || code == -403 || code == -352) "$message（B站风控或播放权限限制）" else message
        }
        val data = root.optJSONObject("data") ?: error("B站未返回播放信息")

        val supportFormats = data.optJSONArray("support_formats") ?: JSONArray()
        val seenQualityIds = mutableSetOf<Int>()
        val qualityOptions = buildList {
            for (index in 0 until supportFormats.length()) {
                val item = supportFormats.optJSONObject(index) ?: continue
                val id = item.optInt("quality")
                if (id > 0 && seenQualityIds.add(id)) {
                    add(PlayQualityOption(
                        id = id,
                        label = item.optString("new_description")
                            .ifBlank { item.optString("display_desc") }
                            .ifBlank { qualityName(id) },
                    ))
                }
            }
        }.ifEmpty { listOf(PlayQualityOption(80, "1080P")) }

        val dash = data.optJSONObject("dash")
        if (dash != null) {
            val videos = dash.optJSONArray("video") ?: JSONArray()
            check(videos.length() > 0) { "B站返回了 DASH，但没有可用的视频轨道" }
            val videoObjects = (0 until videos.length()).mapNotNull { videos.optJSONObject(it) }
            // Match original PiliPlus VideoUtils.findTargetVideo(): the default
            // preference order is AVC, then AV1. Do not blindly take the first
            // DASH track; Bilibili may return HEVC/AV1 before AVC at the same qn.
            val selectedQuality = videoObjects.firstOrNull { it.optInt("id") == quality }?.optInt("id")
                ?: videoObjects.filter { it.optInt("id") < quality }.maxOfOrNull { it.optInt("id") }
                ?: videoObjects.maxOf { it.optInt("id") }
            val qualityVideos = videoObjects.filter { it.optInt("id") == selectedQuality }
            val preferredCodecPrefix = listOf("avc1", "av01").firstOrNull { prefix ->
                qualityVideos.any { it.optString("codecs").startsWith(prefix, ignoreCase = true) }
            }
            val selectedVideo = preferredCodecPrefix?.let { prefix ->
                qualityVideos.firstOrNull {
                    it.optString("codecs").startsWith(prefix, ignoreCase = true)
                }
            } ?: qualityVideos.firstOrNull() ?: videoObjects.first()
            val videoUrls = streamUrls(selectedVideo)
            check(videoUrls.isNotEmpty()) { "B站视频轨道没有可用 CDN 地址" }

            val audioObjects = buildList {
                dash.optJSONObject("flac")?.optJSONObject("audio")?.let { add(it) }
                val dolby = dash.optJSONObject("dolby")?.optJSONArray("audio") ?: JSONArray()
                for (index in 0 until dolby.length()) dolby.optJSONObject(index)?.let { add(it) }
                val normal = dash.optJSONArray("audio") ?: JSONArray()
                for (index in 0 until normal.length()) normal.optJSONObject(index)?.let { add(it) }
            }
            val audioOptions = audioObjects.map { item ->
                val id = item.optInt("id")
                PlayAudioOption(id, audioName(id, item))
            }.distinctBy { it.id }
            // Original PiliPlus defaults to Hi-Res (30251), then falls back
            // to the first available DASH audio stream.
            val requestedAudioQuality = audioQuality ?: 30251
            val selectedAudio = audioObjects.firstOrNull { it.optInt("id") == requestedAudioQuality }
                ?: audioObjects.firstOrNull()
            val audioUrls = selectedAudio?.let(::streamUrls).orEmpty()
            check(audioObjects.isEmpty() || audioUrls.isNotEmpty()) { "B站音频轨道没有可用 CDN 地址" }

            return@withContext PlaySource(
                videoUrls = videoUrls,
                audioUrls = audioUrls,
                durationMs = dash.optLong("duration").takeIf { it > 0L }?.times(1000L)
                    ?: data.optLong("timelength"),
                quality = selectedVideo.optInt("id"),
                qualityLabel = qualityOptions.firstOrNull { it.id == selectedVideo.optInt("id") }?.label
                    ?: qualityName(selectedVideo.optInt("id")),
                audioQuality = selectedAudio?.optInt("id"),
                audioQualityLabel = selectedAudio?.let { audioName(it.optInt("id"), it) }.orEmpty(),
                availableQualities = qualityOptions,
                availableAudio = audioOptions,
                videoCodec = selectedVideo.optString("codecs").takeIf { it.isNotBlank() },
            )
        }

        // Legacy durl is also handled like original PLPlayer: multiple durl
        // fragments become one sequential EDL playlist instead of silently
        // dropping every segment after the first one.
        val durl = data.optJSONArray("durl") ?: JSONArray()
        val segments = (0 until durl.length()).mapNotNull { durl.optJSONObject(it) }
        check(segments.isNotEmpty()) { "B站没有返回可播放的视频流" }
        val segmentUrlOptions = segments.map(::streamUrls)
        check(segmentUrlOptions.all { it.isNotEmpty() }) { "B站返回的 durl 地址为空" }
        val variantCount = segmentUrlOptions.maxOf { it.size }.coerceAtLeast(1)
        val durlUrls = (0 until variantCount).map { variant ->
            buildString {
                append("edl://!no_chapters;")
                segments.forEachIndexed { index, segment ->
                    val urls = segmentUrlOptions[index]
                    val segmentUrl = urls.getOrElse(variant) { urls.first() }
                    val lengthSeconds = segment.optLong("length").coerceAtLeast(0L) / 1000.0
                    append('%').append(segmentUrl.length).append('%').append(segmentUrl)
                    if (lengthSeconds > 0.0) {
                        append(",length=").append("%.3f".format(java.util.Locale.US, lengthSeconds))
                    }
                    append(';')
                }
            }
        }
        val actualQuality = data.optInt("quality", quality)
        PlaySource(
            videoUrls = durlUrls,
            audioUrls = emptyList(),
            durationMs = data.optLong("timelength"),
            quality = actualQuality,
            qualityLabel = data.optString("format").ifBlank { qualityName(actualQuality) },
            audioQuality = null,
            audioQualityLabel = "",
            availableQualities = qualityOptions,
            availableAudio = emptyList(),
            videoCodec = null,
        )
    }

    /**
     * Match PiliPlus VideoUtils.getCdnUrl's URL handling:
     * - preserve the API's primary URL and backupUrl order by default;
     * - never rewrite Akamai URLs because their hdnts signature is host-bound;
     * - keep the signed path and query byte-for-byte when trying alternate
     *   Bilibili mirror hosts after the API-provided URLs fail.
     *
     * The original app allows choosing a CDN in settings. This native build
     * does not have that setting yet, so the two common mirror fallbacks are
     * appended after the original URLs instead of replacing the default URL.
     */
    private fun streamUrls(stream: JSONObject): List<String> {
        val primary = stream.optString("baseUrl")
            .ifBlank { stream.optString("base_url") }
            .ifBlank { stream.optString("url") }
        val urls = linkedSetOf<String>()
        if (primary.startsWith("https://") || primary.startsWith("http://")) {
            urls += primary
        }
        val backups = stream.optJSONArray("backupUrl")
            ?: stream.optJSONArray("backup_url")
        if (backups != null) {
            for (index in 0 until backups.length()) {
                val backup = backups.optString(index)
                if (backup.startsWith("https://") || backup.startsWith("http://")) {
                    urls += backup
                }
            }
        }

        // Bilibili VideoUtils keeps Akamai signatures intact. Only the
        // ordinary upos mirror host is eligible for host substitution.
        val alternateHosts = listOf(
            "upos-sz-mirrorali.bilivideo.com",
            "upos-sz-mirrorhw.bilivideo.com",
        )
        alternateHosts.forEach { host ->
            rewriteUposMirrorHost(primary, host)?.let(urls::add)
        }
        return urls.toList()
    }

    private fun rewriteUposMirrorHost(url: String, replacementHost: String): String? {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd <= 0) return null
        val authorityStart = schemeEnd + 3
        val pathStart = url.indexOf('/', authorityStart)
        if (pathStart <= authorityStart) return null
        val authority = url.substring(authorityStart, pathStart)
        val originalHost = authority.substringAfterLast('@').substringBefore(':')
        if (!originalHost.startsWith("upos-") ||
            !originalHost.endsWith(".bilivideo.com") ||
            url.substring(pathStart).substringBefore('?') .startsWith("/upgcxcode/").not()
        ) return null
        if (originalHost == replacementHost) return null

        // Replace only the authority's host. Do not parse/re-serialize the
        // query, because every signed parameter must remain unchanged.
        return url.substring(0, authorityStart) +
            replacementHost +
            url.substring(pathStart)
    }

    private fun base64EncodeRandomString(minLength: Int, maxLength: Int): String {
        require(minLength > 0 && maxLength >= minLength)
        val size = minLength + secureRandom.nextInt(maxLength - minLength + 1)
        // PiliPlus generates bytes in 0x26..0x7e so '%' never appears in the
        // anti-Gaia query fields before Base64 encoding.
        val bytes = ByteArray(size) { (0x26 + secureRandom.nextInt(0x59)).toByte() }
        return Base64.getEncoder().encodeToString(bytes).dropLast(2)
    }

    private fun qualityName(id: Int): String = when (id) {
        127 -> "8K"
        126 -> "杜比视界"
        125 -> "HDR"
        120 -> "4K"
        116 -> "1080P 60帧"
        112 -> "1080P 高码率"
        80 -> "1080P"
        74 -> "720P 60帧"
        64 -> "720P"
        32 -> "480P"
        16 -> "360P"
        else -> "画质$id"
    }

    private fun audioName(id: Int, item: JSONObject): String = when (id) {
        30251 -> "杜比全景声"
        30250 -> "杜比全景声"
        30280 -> "无损 FLAC"
        30232 -> "高音质"
        30216 -> "普通音质"
        else -> item.optString("mime_type").ifBlank { "音质$id" }
    }

    private suspend fun loadWbiMixinKey(): String {
        val root = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/nav"))
        val data = root.optJSONObject("data") ?: error("无法获取 B 站 WBI 密钥")
        val wbi = data.optJSONObject("wbi_img") ?: error("B 站未返回 WBI 密钥")
        fun keyFrom(url: String): String =
            url.substringAfterLast('/').substringBeforeLast('.').takeIf { it.length == 32 }
                ?: error("B 站 WBI 密钥格式无效")
        val raw = keyFrom(wbi.optString("img_url")) + keyFrom(wbi.optString("sub_url"))
        val table = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52,
        )
        return table.take(32).map { raw[it] }.joinToString("")
    }

    private fun encodeWbi(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun md5(value: String): String =
        MessageDigest.getInstance("MD5")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    companion object {
        private val secureRandom = SecureRandom()
    }
}
