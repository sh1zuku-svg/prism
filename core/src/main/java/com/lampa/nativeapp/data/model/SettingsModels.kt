package com.lampa.nativeapp.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("Как в системе"),
    DARK("Тёмная"),
    LIGHT("Светлая"),
    AMOLED("AMOLED Чёрная")
}

@Serializable
enum class AccentPalette(val label: String, val seedColorHex: Long) {
    DYNAMIC("Material You (обои)", 0xFFF5B841),
    LAMPA_AMBER("Prism Золотой", 0xFFF5B841),
    CINEMA_CRIMSON("Кинотеатр", 0xFFD9383A),
    OCEAN_BLUE("Океан", 0xFF3A86FF),
    EMERALD("Изумруд", 0xFF2EC4B6),
    VIOLET("Аметист", 0xFF8338EC)
}

@Serializable
enum class ParserType(val key: String, val label: String) {
    JACKETT("jackett", "Jackett"),
    PROWLARR("prowlarr", "Prowlarr"),
    TORRSERVER("torrserver", "TorrServer")
}

@Serializable
enum class LinkUseMode(val key: String, val label: String) {
    ONE("one", "Основная ссылка"),
    TWO("two", "Дополнительная ссылка"),
    BOTH("both", "Обе ссылки")
}

@Serializable
enum class ResumeMode(val key: String, val label: String) {
    CONTINUE("continue", "Продолжать"),
    ASK("ask", "Спрашивать"),
    AGAIN("again", "С начала")
}

@Serializable
enum class StartPage(val key: String, val label: String) {
    MAIN("main", "Главная"),
    FEED("feed", "Лента"),
    BOOKMARKS("bookmarks", "Закладки"),
    HISTORY("history", "История"),
    MY_TORRENTS("mytorrents", "Мои торренты")
}

@Immutable
@Serializable
data class MenuItemConfig(
    val id: String,
    val title: String,
    val visible: Boolean = true,
    val order: Int = 0
)

@Immutable
@Serializable
data class TorrServerProfile(
    val id: String,
    val name: String,
    val url: String,
    val authEnabled: Boolean = false,
    val login: String = "",
    val password: String = ""
)

@Immutable
@Serializable
data class AppSettings(
    // Theme & Material You
    val themeMode: ThemeMode = ThemeMode.DARK,
    val useDynamicColor: Boolean = true,
    val accentPalette: AccentPalette = AccentPalette.DYNAMIC,

    // Interface & Language
    val appLanguage: String = "ru",
    val tmdbLanguage: String = "ru",
    val startPage: StartPage = StartPage.MAIN,
    val showCardQuality: Boolean = true,
    val showCardEpisodes: Boolean = true,
    val showCardReactions: Boolean = true,
    val showAdultContent: Boolean = false,
    val blockLgbtContent: Boolean = false,
    val onlyReleased: Boolean = false,

    // Source & Mirrors & Proxy
    val catalogSource: String = "tmdb", // tmdb | cub
    val posterSize: String = "w300",    // w200 | w300 | w500
    val cubDomain: String = "cub.best",
    val customCubMirrors: List<String> = emptyList(),
    val useTmdbProxy: Boolean = false,
    val tmdbProxyApi: String = "",
    val tmdbProxyImage: String = "",

    // Player
    val useExternalPlayer: Boolean = false,
    val externalPlayerPackage: String = "",
    val defaultQuality: String = "1080",
    val rewindSeconds: Int = 20,
    val introSkipSeconds: Int = 85,
    val autoSkipIntro: Boolean = false,
    val aniSkipEnabled: Boolean = true,
    val resumeMode: ResumeMode = ResumeMode.ASK,
    val autoPlayNextEpisode: Boolean = true,
    val subtitlesSizeSp: Int = 18,
    val subtitlesBackground: Boolean = false,
    val subtitlesColorHex: Long = 0xFFFFFFFFL,
    val subtitlesBottomPaddingDp: Int = 24,
    val nightModeAudio: Boolean = false,
    val openTrailersInYouTube: Boolean = false,
    val playerAutoLandscape: Boolean = true,
    val playerGesturesEnabled: Boolean = true,
    val playerAutoPip: Boolean = true,

    // Torrent Parser & Filters
    val parserType: ParserType = ParserType.JACKETT,
    val parserUseLink: LinkUseMode = LinkUseMode.ONE,
    val parserTimeoutSeconds: Int = 15,
    val parseInGlobalSearch: Boolean = true,
    val jackettUrl: String = "",
    val jackettKey: String = "",
    val jackettUrlTwo: String = "",
    val jackettKeyTwo: String = "",
    val jackettHealthyOnly: Boolean = false,
    val prowlarrUrl: String = "",
    val prowlarrKey: String = "",
    val prowlarrUrlTwo: String = "",
    val prowlarrKeyTwo: String = "",
    val torrserverSearchType: String = "both", // rutor | torznab | both
    val defaultTorrentSort: TorrentSort = TorrentSort.POPULAR,
    val preferredTorrentVoices: List<String> = emptyList(),
    val hideCamRipTorrents: Boolean = false,

    // TorrServer & Profiles
    val useExternalTorrServeApp: Boolean = false,
    val torrserverUrl: String = "",
    val torrserverUrlTwo: String = "",
    val torrserverUseLink: LinkUseMode = LinkUseMode.ONE,
    val torrserverAuthEnabled: Boolean = false,
    val torrserverLogin: String = "",
    val torrserverPassword: String = "",
    val torrserverSaveToDb: Boolean = false,
    val torrserverPreload: Boolean = true,
    val torrserverGstreamer: Boolean = false,
    val torrserverTrackTimecode: Boolean = true,
    val torrserverProfiles: List<TorrServerProfile> = emptyList(),
    val activeTorrServerProfileId: String = "",

    // Account, Trackers & Security
    val accountSyncEnabled: Boolean = true,
    val parentalPin: String = "",
    val lockSettingsWithPin: Boolean = false,
    val lockExtensionsWithPin: Boolean = false,
    val traktClientId: String = "",
    val traktClientSecret: String = "",
    val traktAccessToken: String = "",
    val traktRefreshToken: String = "",
    val traktUsername: String = "",
    val traktAutoScrobble: Boolean = true,
    val shikimoriClientId: String = "",
    val shikimoriAccessToken: String = "",
    val shikimoriUsername: String = "",
    val shikimoriAutoScrobble: Boolean = true,

    // Updates & Notifications
    val autoCheckUpdates: Boolean = true,
    val skippedUpdateTag: String = "",
    val episodeNotificationsEnabled: Boolean = true,

    // Downloads
    val wifiOnlyDownloads: Boolean = false,
    val maxConcurrentDownloads: Int = 2,
    val smartDownloadsEnabled: Boolean = false,

    // LAN Cast & Remote
    val lastLanDesktopIp: String = "",
    val lastLanDesktopPort: Int = 8195,
    val lastLanDesktopName: String = "",

    // Menu & Home Row Ordering
    val hiddenMenuIds: List<String> = emptyList(),
    val menuOrder: List<String> = defaultMenuOrder(),
    val homeRowOrder: List<String> = emptyList(),

    // Android TV Specific
    val afrEnabled: Boolean = false,
    val hdmiPassthroughEnabled: Boolean = false,
    val tvLanReceiverEnabled: Boolean = true,
    val tvChannelSyncEnabled: Boolean = true
) {
    val activeTorrServerProfile: TorrServerProfile?
        get() = torrserverProfiles.firstOrNull { it.id == activeTorrServerProfileId && it.url.isNotBlank() }

    val activeTorrServerUrl: String
        get() = (activeTorrServerProfile?.url ?: when (torrserverUseLink) {
            LinkUseMode.TWO -> torrserverUrlTwo.ifBlank { torrserverUrl }
            else -> torrserverUrl.ifBlank { torrserverUrlTwo }
        }).trim().trimEnd('/')

    fun effectiveTorrServerAuth(): Triple<Boolean, String, String> {
        val prof = activeTorrServerProfile
        return if (prof != null) {
            Triple(prof.authEnabled, prof.login, prof.password)
        } else {
            Triple(torrserverAuthEnabled, torrserverLogin, torrserverPassword)
        }
    }

    companion object {
        fun defaultMenuOrder(): List<String> = listOf(
            "main", "feed", "movie", "cartoon", "tv", "multtv",
            "anime", "relise", "myperson", "catalog", "filter",
            "favorite", "history", "subscribes", "timetable",
            "achievements", "mytorrents"
        )
    }
}
