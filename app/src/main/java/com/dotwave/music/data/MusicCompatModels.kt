package com.dotwave.music.data

import java.io.Serializable

data class ServerLink(
    val label: String,
    val url: String
) : Serializable

data class SubtitleTrack(
    val label: String,
    val lang: String,
    val url: String
) : Serializable
