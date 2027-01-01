package com.quickride.ime.data

import kotlinx.serialization.Serializable

@Serializable
data class QuickTemplate(
    val id: String,
    val label: String,
    val message: String,
)
