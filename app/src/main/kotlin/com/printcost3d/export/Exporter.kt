package com.printcost3d.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.printcost3d.R
import com.printcost3d.core.engine.CostCategory
import com.printcost3d.core.engine.QuoteResult
import com.printcost3d.core.model.Project
import com.printcost3d.data.AppSettings
import com.printcost3d.data.ProjectSummary
import com.printcost3d.ui.components.MoneyFormat
import com.printcost3d.ui.components.fmt
import com.printcost3d.ui.components.formatHours
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SharePayload(val uri: Uri?, val mime: String, val text: String? = null, val title: String)

/** Génère le devis PDF, l'image de partage, le texte et le CSV de l'historique. */
@Singleton
class Exporter @Inject constructor(@ApplicationContext private val context: Context) {

    private val dir: File get() = File(context.cacheDir, "exports").apply { mkdirs() }
    private val dateFormat get() = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)

    private fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    private fun safeName(name: String) = name.replace(Regex("[^A-Za-z0-9À-ÿ _-]"), "_").trim().ifBlank { "devis" }.take(60)

    fun categoryLabel(c: CostCategory): String = context.getString(
        when (c) {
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

    fun shareText(project: Project, result: QuoteResult, settings: AppSettings): String {
        val m = MoneyFormat(settings.currencySymbol)
        val r = result.pricing.recommended
        val b = result.breakdown
        return buildString {
            appendLine("🧊 ${project.name.ifBlank { context.getString(R.string.quick_title) }} — PrintCost 3D")
            project.parts.forEach { p -> appendLine("• ${p.name} × ${p.quantity}") }
            appendLine()
            appendLine("${context.getString(R.string.cost_total)} : ${m.format(b.total)} (${m.format(b.perUnit)} / ${context.getString(R.string.unit_piece)})")
            appendLine("${context.getString(R.string.price_recommended)} : ${m.format(r.priceTtc)}${if (result.pricing.showVat) " TTC" else ""}")
            appendLine("${context.getString(R.string.net_profit)} : ${m.format(r.netProfit)} (${r.realMarginPct.fmt(1)} %)")
            appendLine("${context.getString(R.string.stat_print_time)} : ${formatHours(b.printHours)} · ${b.filamentGrams.fmt(1)} g")
            appendLine()
            CostCategory.entries.forEach { c ->
                val v = b.amounts[c] ?: 0.0
                if (v > 0.0) appendLine("  ${categoryLabel(c)} : ${m.format(v)} (${(b.share(c) * 100).fmt(1)} %)")
            }
        }
    }

    suspend fun pdfQuote(project: Project, result: QuoteResult, settings: AppSettings, quoteNumber: Int): SharePayload = withContext(Dispatchers.IO) {
        val m = MoneyFormat(settings.currencySymbol)
        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
        val c = page.canvas
        val accent = 0xFF00A5B8.toInt()
        val dark = 0xFF0B1430.toInt()
        val muted = 0xFF5A6788.toInt()
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dark
            textSize = 22f
            typeface = font(R.font.orbitron_bold) ?: Typeface.DEFAULT_BOLD
        }
        val h2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dark
            textSize = 12f
            typeface = font(R.font.inter_semibold) ?: Typeface.DEFAULT_BOLD
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dark
            textSize = 10.5f
            typeface = font(R.font.inter_regular) ?: Typeface.DEFAULT
        }
        val small = Paint(body).apply {
            color = muted
            textSize = 9f
        }
        val right = Paint(body).apply { textAlign = Paint.Align.RIGHT }
        val rightBold = Paint(h2).apply { textAlign = Paint.Align.RIGHT }

        // Bandeau dégradé
        val band = Paint().apply { shader = LinearGradient(0f, 0f, pageW.toFloat(), 0f, intArrayOf(0xFF00E5FF.toInt(), 0xFF7C4DFF.toInt(), 0xFFFF2BD6.toInt()), null, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, pageW.toFloat(), 6f, band)

        var y = 50f
        val left = 40f
        val rightX = pageW - 40f
        // Logo
        val company = settings.company
        var textLeft = left
        company.logoUri?.let { uri ->
            loadLogo(Uri.parse(uri))?.let { bmp ->
                val hh = 54f
                val ww = hh * bmp.width / bmp.height.coerceAtLeast(1)
                c.drawBitmap(bmp, null, RectF(left, y - 28f, left + ww, y - 28f + hh), null)
                textLeft = left + ww + 12f
            }
        }
        if (company.name.isNotBlank()) {
            c.drawText(company.name, textLeft, y, h2)
        }
        var cy = y + 14f
        listOf(company.address, company.email, company.phone, if (company.siret.isNotBlank()) "SIRET ${company.siret}" else "")
            .flatMap { it.lines() }
            .filter { it.isNotBlank() }
            .forEach {
                c.drawText(it, textLeft, cy, small)
                cy += 12f
            }
        val quoteTitle = Paint(title).apply { textAlign = Paint.Align.RIGHT }
        c.drawText(context.getString(R.string.pdf_quote).uppercase(), rightX, y, quoteTitle)
        c.drawText("N° ${String.format(Locale.FRANCE, "%05d", quoteNumber)}", rightX, y + 18f, right)
        c.drawText(dateFormat.format(Date()), rightX, y + 32f, right)

        y = maxOf(cy, y + 50f) + 24f
        if (project.client.isNotBlank()) {
            c.drawText(context.getString(R.string.pdf_client), left, y, small)
            c.drawText(project.client, left, y + 14f, h2)
            y += 34f
        }
        c.drawText(project.name.ifBlank { context.getString(R.string.quick_title) }, left, y, h2)
        y += 18f

        // Tableau des pièces : prix réparti au prorata du coût de chaque pièce.
        val price = result.pricing.recommended
        val showVat = result.pricing.showVat
        val totalCost = result.breakdown.total.takeIf { it > 0 } ?: 1.0
        val headerBg = Paint().apply { color = 0xFFEAF6F9.toInt() }
        c.drawRect(left, y, rightX, y + 22f, headerBg)
        c.drawText(context.getString(R.string.pdf_designation), left + 8f, y + 15f, h2)
        c.drawText(context.getString(R.string.pdf_qty), 360f, y + 15f, rightBold)
        c.drawText(context.getString(R.string.pdf_unit_price) + if (showVat) " HT" else "", 460f, y + 15f, rightBold)
        c.drawText(context.getString(R.string.pdf_total) + if (showVat) " HT" else "", rightX - 8f, y + 15f, rightBold)
        y += 22f
        val line = Paint().apply {
            color = 0xFFD5DEEA.toInt()
            strokeWidth = 0.7f
        }
        result.breakdown.parts.forEach { pc ->
            val partHt = price.priceHt * (pc.total / totalCost)
            val part = project.parts.firstOrNull { it.id == pc.partId }
            y += 18f
            c.drawText(pc.name.take(48), left + 8f, y, body)
            c.drawText(pc.quantity.toString(), 360f, y, right)
            c.drawText(m.format(if (pc.quantity > 0) partHt / pc.quantity else partHt), 460f, y, right)
            c.drawText(m.format(partHt), rightX - 8f, y, right)
            val detail = buildString {
                part?.filamentLines?.sumOf { it.grams }?.let { append("${it.fmt(1)} g") }
                if ((part?.printMinutes ?: 0.0) > 0) append(" · ${formatHours(part!!.printMinutes / 60)}")
            }
            if (detail.isNotBlank()) {
                y += 12f
                c.drawText(detail, left + 8f, y, small)
            }
            y += 8f
            c.drawLine(left, y, rightX, y, line)
            if (y > pageH - 200) return@forEach
        }

        // Totaux
        y += 26f
        fun totalLine(label: String, value: String, bold: Boolean = false) {
            c.drawText(label, 380f, y, if (bold) h2 else body)
            c.drawText(value, rightX - 8f, y, if (bold) rightBold else right)
            y += 18f
        }
        if (showVat) {
            totalLine(context.getString(R.string.pdf_total_ht), m.format(price.priceHt))
            totalLine("${context.getString(R.string.vat)} ${settings.pricing.vatPct.fmt(1)} %", m.format(price.vat))
            totalLine(context.getString(R.string.pdf_total_ttc), m.format(price.priceTtc), bold = true)
        } else {
            totalLine(context.getString(R.string.pdf_total), m.format(price.priceTtc), bold = true)
            if (settings.pricing.fiscalStatus == com.printcost3d.core.model.FiscalStatus.MICRO_ENTREPRENEUR) {
                c.drawText(context.getString(R.string.pdf_vat_exempt), left, y, small)
                y += 14f
            }
        }
        val accentPaint = Paint().apply { color = accent }
        c.drawRect(380f, y - 4f, rightX, y - 2f, accentPaint)

        // Pied de page
        val footer = company.quoteFooter
        if (footer.isNotBlank()) {
            var fy = pageH - 60f
            footer.lines().forEach {
                c.drawText(it, left, fy, small)
                fy += 12f
            }
        }
        c.drawText(context.getString(R.string.pdf_generated), left, pageH - 24f, small)
        doc.finishPage(page)
        val file = File(dir, "Devis_${safeName(project.name)}_$quoteNumber.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        SharePayload(uriFor(file), "application/pdf", title = file.name)
    }

    private fun font(res: Int): Typeface? = try {
        ResourcesCompat.getFont(context, res)
    } catch (_: Exception) {
        null
    }

    private fun loadLogo(uri: Uri): Bitmap? = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeStream(input, null, opts)
        }
    } catch (_: Exception) {
        null
    }

    /** Image récapitulative au style holographique, pour les réseaux / messageries. */
    suspend fun shareImage(project: Project, result: QuoteResult, settings: AppSettings): SharePayload = withContext(Dispatchers.Default) {
        val m = MoneyFormat(settings.currencySymbol)
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF04060E.toInt())
        // Grille
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x3300E5FF
            strokeWidth = 2f
        }
        val horizon = h * 0.62f
        for (i in -10..10) c.drawLine(w / 2f, horizon, w / 2f + i * 160f, h.toFloat(), grid)
        for (k in 1..14) {
            val yy = horizon + (h - horizon) / k
            c.drawLine(0f, yy, w.toFloat(), yy, grid)
        }
        val orb = font(R.font.orbitron_bold) ?: Typeface.DEFAULT_BOLD
        val inter = font(R.font.inter_medium) ?: Typeface.DEFAULT
        val neon = LinearGradient(0f, 0f, w.toFloat(), 0f, intArrayOf(0xFF00E5FF.toInt(), 0xFF7C4DFF.toInt(), 0xFFFF2BD6.toInt()), null, Shader.TileMode.CLAMP)
        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = orb
            textSize = 54f
            shader = neon
        }
        val bigP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = orb
            textSize = 120f
            color = 0xFFE8F3FF.toInt()
            setShadowLayer(30f, 0f, 0f, 0xFF00E5FF.toInt())
        }
        val labelP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = inter
            textSize = 38f
            color = 0xFF93A6C9.toInt()
        }
        val valueP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = orb
            textSize = 46f
            color = 0xFFE8F3FF.toInt()
        }
        c.drawText("PRINTCOST 3D", 80f, 140f, titleP)
        c.drawText(project.name.ifBlank { context.getString(R.string.quick_title) }.take(34), 80f, 210f, labelP)
        c.drawText(context.getString(R.string.price_recommended).uppercase(), 80f, 360f, labelP)
        c.drawText(m.format(result.pricing.recommended.priceTtc), 80f, 500f, bigP)
        var yy = 640f
        listOf(
            context.getString(R.string.cost_total) to m.format(result.breakdown.total),
            context.getString(R.string.cost_per_piece) to m.format(result.breakdown.perUnit),
            context.getString(R.string.net_profit) to m.format(result.pricing.recommended.netProfit),
            context.getString(R.string.stat_print_time) to formatHours(result.breakdown.printHours),
            context.getString(R.string.stat_filament) to "${result.breakdown.filamentGrams.fmt(1)} g"
        ).forEach { (k, v) ->
            c.drawText(k, 80f, yy, labelP)
            c.drawText(v, w - 80f - valueP.measureText(v), yy, valueP)
            yy += 92f
        }
        val file = File(dir, "PrintCost_${safeName(project.name)}.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        SharePayload(uriFor(file), "image/png", title = file.name)
    }

    fun historyCsv(items: List<ProjectSummary>, currency: String): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.FRANCE)
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        fun n(v: Double) = String.format(Locale.FRANCE, "%.2f", v)
        return buildString {
            appendLine("id;nom;client;pieces;quantite;cout_revient_$currency;prix_vente_$currency;benefice_net_$currency;cree_le;modifie_le")
            items.forEach {
                appendLine(listOf(it.id.toString(), q(it.name), q(it.client), it.partCount.toString(), it.totalQuantity.toString(), n(it.totalCost), n(it.totalPrice), n(it.netProfit), df.format(Date(it.createdAt)), df.format(Date(it.updatedAt))).joinToString(";"))
            }
        }
    }

    suspend fun historyCsvFile(items: List<ProjectSummary>, currency: String): SharePayload = withContext(Dispatchers.IO) {
        val file = File(dir, "PrintCost_historique.csv")
        file.writeText("" + historyCsv(items, currency))
        SharePayload(uriFor(file), "text/csv", title = file.name)
    }
}
