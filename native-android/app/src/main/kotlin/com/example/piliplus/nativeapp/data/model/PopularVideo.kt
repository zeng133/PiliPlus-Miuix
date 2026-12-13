package com.example.piliplus.nativeapp.data.model

data class PopularVideo(
    val aid: Long,
    val title: String,
    val owner: String,
    val playCount: Long,
    val durationSeconds: Int,
    val cover: String = "",
    val bvid: String = "",
) {
    val playCountText: String
        get() = when {
            playCount >= 100_000_000 -> "${"%.1f".format(playCount / 100_000_000.0)}亿播放"
            playCount >= 10_000 -> "${"%.1f".format(playCount / 10_000.0)}万播放"
            else -> "${playCount}播放"
        }

    val durationText: String
        get() = "%d:%02d".format(durationSeconds / 60, durationSeconds % 60)
}
