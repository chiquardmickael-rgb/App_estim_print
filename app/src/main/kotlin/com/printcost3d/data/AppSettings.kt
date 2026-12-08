package com.printcost3d.data

import com.printcost3d.core.model.CostSettings
import com.printcost3d.core.model.PricingSettings
import com.printcost3d.core.model.SliceSettings
import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode { DARK, LIGHT, SYSTEM }

@Serializable
data class CompanyInfo(
    val name: String = "",
    val address: String = "",
    val email: String = "",
    val phone: String = "",
    val siret: String = "",
    val logoUri: String? = null,
    val quoteFooter: String = "Devis valable 30 jours."
)

@Serializable
data class AppSettings(
    val cost: CostSettings = CostSettings(),
    val pricing: PricingSettings = PricingSettings(),
    val defaultSlice: SliceSettings = SliceSettings(),
    val currencyCode: String = "EUR",
    val currencySymbol: String = "€",
    val theme: ThemeMode = ThemeMode.DARK,
    /** Réduire les animations, en plus du réglage système. */
    val reduceMotion: Boolean = false,
    val parallax: Boolean = true,
    val haptics: Boolean = true,
    /** Facteur de taille de texte supplémentaire (accessibilité). */
    val textScale: Float = 1f,
    val lastPrinterId: Long? = null,
    val lastFilamentId: Long? = null,
    val company: CompanyInfo = CompanyInfo(),
    val quoteCounter: Int = 1
)
