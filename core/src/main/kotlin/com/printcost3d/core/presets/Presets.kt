package com.printcost3d.core.presets

import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.FilamentType
import com.printcost3d.core.model.MaintenanceItem
import com.printcost3d.core.model.Printer

/** Valeurs par défaut réalistes (prix public indicatifs en €, consommations moyennes mesurées). */
object Presets {

    fun defaultMaintenance(premium: Boolean = false): List<MaintenanceItem> = listOf(
        MaintenanceItem("Buse", if (premium) 15.0 else 8.0, 800.0),
        MaintenanceItem("Plateau / PEI", 30.0, 1500.0),
        MaintenanceItem("Courroies", 20.0, 3000.0),
        MaintenanceItem("Tube PTFE", 5.0, 1000.0),
        MaintenanceItem("Ventilateurs", 15.0, 3000.0),
        MaintenanceItem("Lubrifiant / graisse", 10.0, 2000.0),
        MaintenanceItem("Hotend", if (premium) 60.0 else 35.0, 3000.0),
    )

    val printers: List<Printer> = listOf(
        Printer(brand = "Bambu Lab", model = "A1 mini", averagePowerW = 75.0, preheatPowerW = 150.0, preheatMinutes = 3.0, purchasePrice = 219.0, resaleValue = 60.0, lifetimeHours = 4000.0, maintenance = defaultMaintenance(), volumetricFlowMm3s = 8.0, multiMaterial = true, purgePerChangeG = 0.8),
        Printer(brand = "Bambu Lab", model = "A1", averagePowerW = 100.0, preheatPowerW = 350.0, preheatMinutes = 3.0, purchasePrice = 339.0, resaleValue = 90.0, lifetimeHours = 5000.0, maintenance = defaultMaintenance(), volumetricFlowMm3s = 10.0, multiMaterial = true, purgePerChangeG = 0.9),
        Printer(brand = "Bambu Lab", model = "P1S", averagePowerW = 120.0, preheatPowerW = 400.0, preheatMinutes = 4.0, purchasePrice = 599.0, resaleValue = 150.0, lifetimeHours = 6000.0, maintenance = defaultMaintenance(), volumetricFlowMm3s = 12.0, multiMaterial = true, purgePerChangeG = 1.0, enclosed = true),
        Printer(brand = "Bambu Lab", model = "X1 Carbon", averagePowerW = 140.0, preheatPowerW = 450.0, preheatMinutes = 4.0, purchasePrice = 1199.0, resaleValue = 300.0, lifetimeHours = 7000.0, maintenance = defaultMaintenance(premium = true), volumetricFlowMm3s = 13.0, multiMaterial = true, purgePerChangeG = 1.0, enclosed = true),
        Printer(brand = "Prusa", model = "MK4S", averagePowerW = 90.0, preheatPowerW = 240.0, preheatMinutes = 4.0, purchasePrice = 1099.0, resaleValue = 400.0, lifetimeHours = 8000.0, maintenance = defaultMaintenance(premium = true), volumetricFlowMm3s = 9.0),
        Printer(brand = "Prusa", model = "Core One", averagePowerW = 110.0, preheatPowerW = 300.0, preheatMinutes = 4.0, purchasePrice = 1199.0, resaleValue = 450.0, lifetimeHours = 8000.0, maintenance = defaultMaintenance(premium = true), volumetricFlowMm3s = 11.0, enclosed = true),
        Printer(brand = "Prusa", model = "MINI+", averagePowerW = 55.0, preheatPowerW = 150.0, preheatMinutes = 3.0, purchasePrice = 459.0, resaleValue = 150.0, lifetimeHours = 6000.0, maintenance = defaultMaintenance(), volumetricFlowMm3s = 5.0),
        Printer(brand = "Creality", model = "K1C", averagePowerW = 140.0, preheatPowerW = 400.0, preheatMinutes = 4.0, purchasePrice = 449.0, resaleValue = 100.0, lifetimeHours = 4000.0, maintenance = defaultMaintenance(), volumetricFlowMm3s = 11.0, enclosed = true),
        Printer(brand = "Creality", model = "Ender-3 V3", averagePowerW = 110.0, preheatPowerW = 300.0, preheatMinutes = 4.0, purchasePrice = 299.0, resaleValue = 60.0, lifetimeHours = 3500.0, maintenance = defaultMaintenance(), volumetricFlowMm3s = 10.0),
        Printer(brand = "Elegoo", model = "Centauri Carbon", averagePowerW = 130.0, preheatPowerW = 400.0, preheatMinutes = 4.0, purchasePrice = 299.0, resaleValue = 70.0, lifetimeHours = 4000.0, maintenance = defaultMaintenance(), volumetricFlowMm3s = 11.0, enclosed = true),
        Printer(brand = "Elegoo", model = "Neptune 4 Pro", averagePowerW = 120.0, preheatPowerW = 350.0, preheatMinutes = 4.0, purchasePrice = 259.0, resaleValue = 50.0, lifetimeHours = 3500.0, maintenance = defaultMaintenance(), volumetricFlowMm3s = 9.0),
        Printer(brand = "Anycubic", model = "Kobra 3 Combo", averagePowerW = 120.0, preheatPowerW = 350.0, preheatMinutes = 4.0, purchasePrice = 379.0, resaleValue = 80.0, lifetimeHours = 3500.0, maintenance = defaultMaintenance(), volumetricFlowMm3s = 9.0, multiMaterial = true, purgePerChangeG = 1.2),
        Printer(brand = "Voron", model = "2.4 (350 mm)", averagePowerW = 220.0, preheatPowerW = 700.0, preheatMinutes = 10.0, purchasePrice = 1500.0, upgradesPrice = 200.0, resaleValue = 500.0, lifetimeHours = 8000.0, maintenance = defaultMaintenance(premium = true), volumetricFlowMm3s = 15.0, enclosed = true),
    )

    val filaments: List<Filament> = listOf(
        Filament(brand = "Bambu Lab", name = "PLA Basic Noir", type = FilamentType.PLA, colorHex = "#1A1A1A", spoolPrice = 19.99),
        Filament(brand = "Bambu Lab", name = "PLA Basic Blanc", type = FilamentType.PLA, colorHex = "#F2F2F2", spoolPrice = 19.99),
        Filament(brand = "Générique", name = "PLA", type = FilamentType.PLA, colorHex = "#00E5FF", spoolPrice = 16.99),
        Filament(brand = "Générique", name = "PLA Silk", type = FilamentType.PLA_SILK, colorHex = "#D4AF37", spoolPrice = 21.99),
        Filament(brand = "Générique", name = "PETG", type = FilamentType.PETG, colorHex = "#7C4DFF", spoolPrice = 18.99),
        Filament(brand = "Générique", name = "ABS", type = FilamentType.ABS, colorHex = "#FF5252", spoolPrice = 18.99),
        Filament(brand = "Générique", name = "ASA", type = FilamentType.ASA, colorHex = "#9E9E9E", spoolPrice = 24.99),
        Filament(brand = "Générique", name = "TPU 95A", type = FilamentType.TPU, colorHex = "#FF2BD6", spoolPrice = 29.99),
        Filament(brand = "Générique", name = "PLA-CF", type = FilamentType.PLA_CF, colorHex = "#2B2B2B", spoolPrice = 29.99),
        Filament(brand = "Générique", name = "PA-CF", type = FilamentType.PA_CF, colorHex = "#333333", spoolPrice = 59.99, spoolWeightG = 750.0),
        Filament(brand = "Générique", name = "PC", type = FilamentType.PC, colorHex = "#E0F7FA", spoolPrice = 34.99),
    )
}
