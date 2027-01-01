package com.lampa.nativeapp.ui.navigation

import android.net.Uri
import com.lampa.nativeapp.data.model.MediaType

object LampaRoutes {
    const val HOME = "home"
    const val CATALOG = "catalog"
    const val SEARCH = "search"
    const val BOOKMARKS = "bookmarks"
    const val MORE = "more"

    const val FEED = "feed"
    const val RELEASES = "releases"
    const val PERSONS = "persons"
    const val COLLECTIONS = "collections"
    const val FILTER = "filter"
    const val HISTORY = "history"
    const val SUBSCRIBES = "subscribes"
    const val TIMETABLE = "timetable"
    const val NOTICES = "notices"
    const val ACHIEVEMENTS = "achievements"
    const val MY_TORRENTS = "mytorrents"
    const val DOWNLOADS = "downloads"
    const val ACCOUNT = "account"
    const val EXTENSIONS = "extensions"
    const val SETTINGS = "settings"

    const val CATEGORY = "category/{category}"
    const val COLLECTION_ITEMS = "collection/{id}/{title}"
    const val LIST = "list/{source}/{path}/{title}/{mediaType}"
    const val DETAIL = "detail/{mediaType}/{id}"
    const val PERSON = "person/{id}"
    const val TORRENTS = "torrents/{mediaType}/{id}/{title}/{originalTitle}/{year}"
    const val PLAYER = "player/{url}/{title}/{cardId}/{mediaType}/{season}/{episode}"

    fun category(cat: String): String = "category/${Uri.encode(cat)}"

    fun collectionItems(id: String, title: String): String =
        "collection/${Uri.encode(id)}/${Uri.encode(title.ifBlank { "Подборка" })}"

    fun list(source: String, path: String, title: String, mediaType: MediaType): String =
        "list/${Uri.encode(source.ifBlank { "tmdb" })}/${Uri.encode(path)}/${Uri.encode(title.ifBlank { "Список" })}/${mediaType.apiValue}"

    fun detail(mediaType: MediaType, id: Int): String =
        "detail/${mediaType.apiValue}/$id"

    fun person(id: Int): String = "person/$id"

    fun torrents(
        mediaType: MediaType,
        id: Int,
        title: String,
        originalTitle: String,
        year: String
    ): String =
        "torrents/${mediaType.apiValue}/$id/${Uri.encode(title.ifBlank { " " })}/${Uri.encode(originalTitle.ifBlank { " " })}/${Uri.encode(year.ifBlank { " " })}"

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
        return "player/${Uri.encode(trimmed)}/${Uri.encode(title.ifBlank { "Видео" })}/$cardId/${mediaType.apiValue}/$season/$episode"
    }
}
