package com.mochyy.mochymusic.discord

data class DiscordProfile(
    val id: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    /** the banner's colour when there's no banner picture, as 0xRRGGBB */
    val bannerColor: Int? = null,
    val pronouns: String? = null,
    val bio: String? = null,
)