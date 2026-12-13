package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object LibraryRoute

@Serializable
data class ScannerRoute(val initialMode: String = "DOCUMENT", val appendToScanId: Long = -1L)

@Serializable
object EditorRoute

@Serializable
data class DetailRoute(val scanId: Long)

@Serializable
object ConverterRoute

@Serializable
object QrStudioRoute

@Serializable
object SettingsRoute

@Serializable
data class LegalRoute(val documentType: String = "PRIVACY_POLICY")

