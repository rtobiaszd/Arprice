package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object ScannerRoute

@Serializable
data object RadarRoute

@Serializable
data class NfceRoute(val initialUrl: String? = null)

@Serializable
data object RulesRoute
