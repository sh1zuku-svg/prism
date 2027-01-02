package com.lampa.nativeapp.data.model

import kotlinx.serialization.Serializable

enum class BookmarkType(val key: String, val labelRu: String) {
    BOOK("book", "Избранное"),
    LIKE("like", "Нравится"),
    WATCH_LATER("wath", "Смотреть позже"),
    LOOK("look", "Смотрю"),
    VIEWED("viewed", "Просмотрено"),
    SCHEDULED("scheduled", "Запланировано"),
    CONTINUED("continued", "Отложено"),
    THROWN("thrown", "Брошено"),
    HISTORY("history", "История")
}

@Serializable
data class CubProfile(
    val id: Int = 0,
    val name: String = "Основной",
    val icon: String = "",
    val child: Boolean = false,
    val age: Int = 18
)

@Serializable
data class CubAccount(
    val email: String = "",
    val token: String = "",
    val profile: CubProfile = CubProfile(),
    val userId: Int = 0,
    val premiumDays: Int = 0
) {
    val isLoggedIn: Boolean get() = token.isNotBlank()
}

data class DeviceCodeSession(
    val deviceCode: String,
    val userCode: String,
    val expiresInSeconds: Int,
    val intervalSeconds: Int,
    val verificationUrl: String
)

data class CubNotice(
    val id: String,
    val title: String,
    val description: String,
    val time: String,
    val card: MediaItem? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val voice: String? = null
)

data class CubAchievement(
    val id: String,
    val title: String,
    val description: String,
    val iconUrl: String? = null,
    val unlocked: Boolean = false,
    val progress: Int = 0,
    val target: Int = 1
)

data class CubExtension(
    val id: String,
    val name: String,
    val description: String,
    val instruction: String = "",
    val author: String = "",
    val url: String,
    val iconUrl: String? = null,
    val colorHex: String? = null,
    val installsCount: Int = 0,
    val category: String = "",
    val price: String = ""
)

@Serializable
data class InstalledPlugin(
    val url: String,
    val name: String = "",
    val enabled: Boolean = true,
    val isFromCub: Boolean = false
)

data class MirrorStatus(
    val domain: String,
    val url: String,
    val score: Int,
    val isAlive: Boolean
)
