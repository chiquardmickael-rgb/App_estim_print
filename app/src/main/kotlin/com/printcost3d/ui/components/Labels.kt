package com.printcost3d.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.printcost3d.R
import com.printcost3d.core.engine.CostCategory
import com.printcost3d.core.model.AdhesionType
import com.printcost3d.core.model.FiscalStatus
import com.printcost3d.core.model.MarginType
import com.printcost3d.core.model.PricingMode
import com.printcost3d.core.model.RoundingMode
import com.printcost3d.core.model.SupportLevel
import com.printcost3d.data.ThemeMode

@Composable
fun CostCategory.label(): String = stringResource(
    when (this) {
        CostCategory.FILAMENT -> R.string.cat_filament
        CostCategory.ELECTRICITY -> R.string.cat_electricity
        CostCategory.DEPRECIATION -> R.string.cat_depreciation
        CostCategory.MAINTENANCE -> R.string.cat_maintenance
        CostCategory.CONSUMABLES -> R.string.cat_consumables
        CostCategory.LABOR -> R.string.cat_labor
        CostCategory.FAILURE -> R.string.cat_failure
        CostCategory.PACKAGING -> R.string.cat_packaging
        CostCategory.FIXED -> R.string.cat_fixed
    }
)

@Composable
fun SupportLevel.label(): String = stringResource(
    when (this) {
        SupportLevel.NONE -> R.string.support_none
        SupportLevel.LIGHT -> R.string.support_light
        SupportLevel.HEAVY -> R.string.support_heavy
    }
)

@Composable
fun AdhesionType.label(): String = stringResource(
    when (this) {
        AdhesionType.NONE -> R.string.adhesion_none
        AdhesionType.SKIRT -> R.string.adhesion_skirt
        AdhesionType.BRIM -> R.string.adhesion_brim
        AdhesionType.RAFT -> R.string.adhesion_raft
    }
)

@Composable
fun PricingMode.label(): String = stringResource(
    when (this) {
        PricingMode.COST_PLUS_MARGIN -> R.string.mode_cost_plus
        PricingMode.MACHINE_HOURLY -> R.string.mode_machine_rate
        PricingMode.TIERS -> R.string.mode_tiers
    }
)

@Composable
fun MarginType.label(): String = stringResource(
    when (this) {
        MarginType.MARKUP -> R.string.margin_markup
        MarginType.TARGET_MARGIN -> R.string.margin_target
    }
)

@Composable
fun FiscalStatus.label(): String = stringResource(
    when (this) {
        FiscalStatus.PARTICULIER -> R.string.fiscal_individual
        FiscalStatus.MICRO_ENTREPRENEUR -> R.string.fiscal_micro
        FiscalStatus.SOCIETE -> R.string.fiscal_company
    }
)

@Composable
fun RoundingMode.label(): String = when (this) {
    RoundingMode.NONE -> stringResource(R.string.rounding_none)
    RoundingMode.X90 -> "x,90"
    RoundingMode.X99 -> "x,99"
    RoundingMode.INTEGER -> stringResource(R.string.rounding_integer)
}

@Composable
fun ThemeMode.label(): String = stringResource(
    when (this) {
        ThemeMode.DARK -> R.string.theme_dark
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.SYSTEM -> R.string.theme_system
    }
)
