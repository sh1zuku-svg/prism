package com.lampa.nativeapp.tv.ui.navigation

import android.net.Uri
import com.lampa.nativeapp.data.model.MediaType

object TvRoutes {
    const val HOME = "tv_home"
    const val SEARCH = "tv_search"
    const val CATALOG = "tv_catalog"
    const val BOOKMARKS = "tv_bookmarks"
    const val HISTORY = "tv_history"
    const val TIMETABLE = "tv_timetable"
    const val ACCOUNT = "tv_account"
    const val SETTINGS = "tv_settings"

    const val DETAIL = "tv_detail/{mediaType}/{id}"
    const val TORRENTS = "tv_torrents/{mediaType}/{id}/{title}/{originalTitle}/{year}?season={season}&episode={episode}"
    const val PLAYER = "tv_player/{url}/{title}/{cardId}/{mediaType}/{season}/{episode}"

    fun detail(mediaType: MediaType, id: Int): String = "tv_detail/${mediaType.apiValue}/$id"

    fun torrents(
        mediaType: MediaType,
        id: Int,
        title: String,
        originalTitle: String,
        year: String,
        season: Int = 0,
        episode: Int = 0
    ): String =
        "tv_torrents/${mediaType.apiValue}/$id/${Uri.encode(title.ifBlank { " " })}/${Uri.encode(originalTitle.ifBlank { " " })}/${Uri.encode(year.ifBlank { " " })}?season=$season&episode=$episode"

    fun player(
        streamUrl: String,
        title: String,
        cardId: Int = 0,
        mediaType: MediaType = MediaType.MOVIE,
        season: Int = 0,
        episode: Int = 0
    ): String? {
        val trimmed = streamUrl.trim()
        if (trimmed.isBlank()) return null
        return "tv_player/${Uri.encode(trimmed)}/${Uri.encode(title.ifBlank { "Видео" })}/$cardId/${mediaType.apiValue}/$season/$episode"
    }
}
