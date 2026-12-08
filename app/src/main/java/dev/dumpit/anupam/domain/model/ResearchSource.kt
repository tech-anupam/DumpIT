package dev.dumpit.anupam.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class ResearchSource(
    val title: String,
    val url: String
)
