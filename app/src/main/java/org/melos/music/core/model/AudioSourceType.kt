package org.melos.music.core.model

enum class AudioSourceType {
    LOCAL_STORAGE,
    PUBLIC_DOMAIN,
    CREATIVE_COMMONS,
    INTERNET_RADIO,
    DOWNLOADED,
    ONLINE_STREAM;

    val displayName: String
        get() = when (this) {
            LOCAL_STORAGE -> "Local Storage"
            PUBLIC_DOMAIN -> "Public Domain"
            CREATIVE_COMMONS -> "Creative Commons"
            INTERNET_RADIO -> "Internet Radio"
            DOWNLOADED -> "Downloaded"
            ONLINE_STREAM -> "Online Stream"
        }
}
