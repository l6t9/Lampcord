package me.lampu.lampcord.shared.model

import kotlinx.serialization.Serializable

@Serializable
data class OAuth2Authorization(
    val id: String,
    val scopes: List<String> = emptyList(),
    val application: OAuth2AuthorizedApplication? = null,
)

@Serializable
data class OAuth2AuthorizedApplication(
    val id: String,
    val name: String = "",
    val icon: String? = null,
    val description: String? = null,
    val bot: User? = null,
)
