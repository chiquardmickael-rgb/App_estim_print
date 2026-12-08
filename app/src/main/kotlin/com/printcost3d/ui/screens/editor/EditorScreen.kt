package com.printcost3d.ui.screens.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.printcost3d.R
import com.printcost3d.ui.components.*
import com.printcost3d.ui.theme.LocalHolo
import com.printcost3d.ui.theme.LocalReduceMotion
import com.printcost3d.ui.theme.NumberStyle
import com.printcost3d.ui.viewer.ModelViewer

private val MODEL_MIME_TYPES = arrayOf("*/*")

@Composable
fun EditorScreen(
    onBack: (() -> Unit)?,
    onSavedNavigate: ((Long) -> Unit)? = null,
    viewModel: EditorViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val haptic = rememberHaptic()
    val holo = LocalHolo.current
    val savedText = stringResource(R.string.msg_saved)
    var menuOpen by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { viewModel.importUri(it) }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            when (msg) {
                is EditorMessage.Text -> snackbar.showSnackbar(msg.text)
                is EditorMessage.Res -> snackbar.showSnackbar(context.getString(msg.resId, msg.arg ?: ""))
                is EditorMessage.Share -> context.sharePayload(msg.payload)
                is EditorMessage.Saved -> {
                    haptic(HapticFeedbackType.LongPress)
                    snackbar.showSnackbar(savedText)
                    if (viewModel.isQuick) onSavedNavigate?.invoke(msg.projectId)
                }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = holo.textPrimary),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                    }
                },
                title = {
                    if (viewModel.isQuick) {
                        Text("PRINTCOST 3D", style = MaterialTheme.typography.titleLarge.copy(brush = holo.neonBrush))
                    } else {
                        Text(state.project.name.ifBlank { stringResource(R.string.project_untitled) }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.save() }) { Icon(Icons.Filled.Save, stringResource(R.string.action_save), tint = holo.accent) }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more)) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_export_pdf)) }, leadingIcon = { Icon(Icons.Filled.PictureAsPdf, null) }, onClick = {
                            menuOpen = false
                            viewModel.exportPdf()
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_share_image)) }, leadingIcon = { Icon(Icons.Filled.Image, null) }, onClick = {
                            menuOpen = false
                            viewModel.shareImage()
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_share_text)) }, leadingIcon = { Icon(Icons.Filled.Share, null) }, onClick = {
                            menuOpen = false
                            viewModel.shareText()
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_consume_stock)) }, leadingIcon = { Icon(Icons.Filled.Inventory2, null) }, onClick = {
                            menuOpen = false
                            viewModel.consumeStock()
                        })
                        if (viewModel.isQuick) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_reset)) }, leadingIcon = { Icon(Icons.Filled.RestartAlt, null) }, onClick = {
                                menuOpen = false
                                viewModel.resetQuick()
                            })
                        }
                    }
                }
            )
        },
        bottomBar = { state.result?.let { StickySummary(it) } }
    ) { padding ->
        if (!state.loaded) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = holo.accent) }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "import") {
                ImportCard(
                    importing = state.importing,
                    quick = viewModel.isQuick,
                    onImport = { picker.launch(MODEL_MIME_TYPES) },
                    onManual = { viewModel.addManualPart() },
                    onCancel = { viewModel.cancelImport() },
                    onSample = { viewModel.importSample(context.packageName) }
                )
            }
            val selected = state.selectedPart
            if (selected?.modelPath != null) {
                item(key = "viewer") {
                    PreviewCard(state)
                }
            }
            if (state.importInfo != null || state.importWarnings.isNotEmpty()) {
                item(key = "import-info") { ImportInfoCard(state.importInfo, state.importWarnings) }
            }
            if (!viewModel.isQuick) {
                item(key = "project-info") {
                    GlassCard(Modifier.fillMaxWidth().parallaxTilt(0.4f)) {
                        SectionTitle(stringResource(R.string.project_info), icon = Icons.Filled.Folder)
                        Spacer(Modifier.height(10.dp))
                        TextInput(state.project.name, viewModel::setName, stringResource(R.string.project_name), Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        TextInput(state.project.client, viewModel::setClient, stringResource(R.string.project_client), Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        TextInput(state.project.notes, viewModel::setNotes, stringResource(R.string.project_notes), Modifier.fillMaxWidth(), singleLine = false)
                    }
                }
            }
            items(state.project.parts, key = { it.id }) { part ->
                PartCard(
                    part = part,
                    state = state,
                    selected = part.id == state.selectedPartId,
                    canDelete = state.project.parts.size > 1,
                    viewModel = viewModel
                )
            }
            item(key = "add-part") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeonButton(stringResource(R.string.action_add_part), onClick = { viewModel.addManualPart() }, icon = Icons.Filled.Add, filled = false, modifier = Modifier.weight(1f))
                    NeonButton(stringResource(R.string.action_import_short), onClick = { picker.launch(MODEL_MIME_TYPES) }, icon = Icons.Filled.FileOpen, filled = false, modifier = Modifier.weight(1f))
                }
            }
            state.result?.let { result ->
                item(key = "result") { ResultCard(result, state.settings) }
                item(key = "breakdown") { BreakdownCard(result) }
                item(key = "pricing") { PricingPanel(state, viewModel) }
                item(key = "tiers") { TiersCard(result) }
            }
            item(key = "advanced") { AdvancedCostPanel(state, viewModel) }
            if (viewModel.isQuick) {
                item(key = "save") {
                    NeonButton(stringResource(R.string.action_save_project), onClick = { viewModel.save() }, icon = Icons.Filled.Save, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ImportCard(importing: ImportProgress?, quick: Boolean, onImport: () -> Unit, onManual: () -> Unit, onCancel: () -> Unit, onSample: () -> Unit) {
    val holo = LocalHolo.current
    GlassCard(Modifier.fillMaxWidth().parallaxTilt(), glow = quick, strong = false) {
        if (quick) {
            Text(stringResource(R.string.quick_title).uppercase(), style = MaterialTheme.typography.titleMedium, color = holo.accent)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.quick_subtitle), style = MaterialTheme.typography.bodyMedium, color = holo.textMuted)
            Spacer(Modifier.height(14.dp))
        }
        AnimatedVisibility(importing != null) {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                val p = importing?.progress ?: 0f
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.import_in_progress, (p * 100).toInt()), style = MaterialTheme.typography.bodyMedium, color = holo.textPrimary, modifier = Modifier.weight(1f))
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                }
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)), color = holo.accent, trackColor = holo.accent.copy(alpha = 0.15f))
                Spacer(Modifier.height(12.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton(stringResource(R.string.action_import), onClick = onImport, icon = Icons.Filled.ViewInAr, modifier = Modifier.weight(1.3f), enabled = importing == null)
            if (quick) NeonButton(stringResource(R.string.action_manual), onClick = onManual, icon = Icons.Filled.Edit, filled = false, modifier = Modifier.weight(1f))
        }
        if (quick && importing == null) {
            TextButton(onClick = onSample, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_try_sample))
            }
        }
    }
}

@Composable
private fun ImportInfoCard(info: String?, warnings: List<String>) {
    val holo = LocalHolo.current
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        when {
            info?.startsWith("slicer:") == true -> {
                val slicer = info.removePrefix("slicer:").ifBlank { "slicer" }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Verified, null, tint = holo.positive, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.import_slicer_data, slicer), color = holo.textPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
            info == "estimate" -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Calculate, null, tint = holo.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.import_estimated), color = holo.textPrimary, style = MaterialTheme.typography.bodyMedium)
            }
        }
        warnings.forEach { w ->
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.WarningAmber, null, tint = holo.warning, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(w, color = holo.warning, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun PreviewCard(state: EditorUiState) {
    val holo = LocalHolo.current
    val part = state.selectedPart ?: return
    var wire by rememberSaveable { mutableStateOf(false) }
    val reduce = LocalReduceMotion.current
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
        Box(Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))) {
            if (state.preview != null) {
                ModelViewer(
                    mesh = state.preview,
                    color = parseHexColor(part.previewColor),
                    accent = holo.accent,
                    background = if (holo.isDark) Color(0xFF060B1A) else Color(0xFFE4EBF7),
                    wireframe = wire,
                    autoRotate = !reduce,
                    description = stringResource(R.string.viewer_description, part.name),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(Modifier.fillMaxSize().background(if (holo.isDark) Color(0xFF060B1A) else Color(0xFFE4EBF7)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = holo.accent)
                }
            }
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                FilterChip(
                    selected = !wire,
                    onClick = { wire = false },
                    label = { Text(stringResource(R.string.viewer_solid)) }
                )
                Spacer(Modifier.width(6.dp))
                FilterChip(
                    selected = wire,
                    onClick = { wire = true },
                    label = { Text(stringResource(R.string.viewer_wire)) }
                )
            }
        }
        part.meshInfo?.let { info ->
            Column(Modifier.padding(14.dp)) {
                Text(part.name, style = MaterialTheme.typography.titleSmall, color = holo.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    InfoStat(stringResource(R.string.mesh_volume), "${(info.volumeMm3 / 1000).fmt(2)} cm³")
                    InfoStat(stringResource(R.string.mesh_size), "${info.sizeX.fmt(0)}×${info.sizeY.fmt(0)}×${info.sizeZ.fmt(0)} mm")
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    InfoStat(stringResource(R.string.mesh_surface), "${(info.surfaceMm2 / 100).fmt(1)} cm²")
                    InfoStat(stringResource(R.string.mesh_triangles), info.triangleCount.toString())
                }
                if (info.closed == false) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.mesh_open_warning, info.boundaryEdges), color = holo.warning, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun InfoStat(label: String, value: String, modifier: Modifier = Modifier) {
    val holo = LocalHolo.current
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = holo.textMuted)
        Text(value, style = NumberStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize), color = holo.textPrimary)
    }
}

@Composable
private fun StickySummary(result: com.printcost3d.core.engine.QuoteResult) {
    val holo = LocalHolo.current
    val money = LocalMoney.current
    Surface(color = holo.glassFillStrong, tonalElevation = 0.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.cost_total), style = MaterialTheme.typography.labelSmall, color = holo.textMuted)
                AnimatedAmount(result.breakdown.total, { money.format(it) }, NumberStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize), holo.textPrimary)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.price_recommended), style = MaterialTheme.typography.labelSmall, color = holo.textMuted)
                AnimatedAmount(result.pricing.recommended.priceTtc, { money.format(it) }, NumberStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize), holo.accent)
            }
        }
    }
}
