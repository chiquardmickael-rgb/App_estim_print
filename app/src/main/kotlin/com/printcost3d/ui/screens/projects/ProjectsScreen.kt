package com.printcost3d.ui.screens.projects

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.printcost3d.R
import com.printcost3d.data.ProjectSummary
import com.printcost3d.ui.components.*
import com.printcost3d.ui.theme.LocalHolo
import com.printcost3d.ui.theme.NumberStyle
import java.text.DateFormat
import java.util.Date

@Composable
fun ProjectsScreen(onOpen: (Long) -> Unit, onNew: () -> Unit, viewModel: ProjectsViewModel = hiltViewModel()) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val holo = LocalHolo.current
    val context = LocalContext.current
    var toDelete by remember { mutableStateOf<ProjectSummary?>(null) }
    val copySuffix = stringResource(R.string.copy_suffix)

    LaunchedEffect(Unit) { viewModel.share.collect { context.sharePayload(it) } }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = holo.textPrimary),
                title = { Text(stringResource(R.string.nav_projects).uppercase(), style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { viewModel.exportCsv() }) { Icon(Icons.Filled.TableView, stringResource(R.string.action_export_csv)) }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew,
                containerColor = holo.accent,
                contentColor = Color(0xFF050814),
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text(stringResource(R.string.action_new_project)) }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                placeholder = { Text(stringResource(R.string.search_projects)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                colors = holoFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            val list = projects
            when {
                list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = holo.accent) }
                list.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) stringResource(R.string.projects_empty) else stringResource(R.string.projects_no_result),
                        color = holo.textMuted,
                        textAlign = TextAlign.Center
                    )
                }
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(list, key = { it.id }) { p ->
                        ProjectRow(p, onOpen = { onOpen(p.id) }, onDuplicate = { viewModel.duplicate(p.id, copySuffix) }, onDelete = { toDelete = p })
                    }
                }
            }
        }
    }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.delete_project_title)) },
            text = { Text(stringResource(R.string.delete_project_text, p.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(p.id)
                    toDelete = null
                }) { Text(stringResource(R.string.action_delete), color = holo.negative) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
private fun ProjectRow(p: ProjectSummary, onOpen: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    val holo = LocalHolo.current
    val money = LocalMoney.current
    var menu by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth().parallaxTilt(0.4f).clickable(onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, color = holo.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(
                    p.client.takeIf { it.isNotBlank() },
                    stringResource(R.string.project_parts_count, p.partCount, p.totalQuantity),
                    DateFormat.getDateInstance(DateFormat.SHORT).format(Date(p.updatedAt))
                ).joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodySmall, color = holo.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money.format(p.totalPrice), style = NumberStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize), color = holo.accent)
                Text(stringResource(R.string.cost_short, money.format(p.totalCost)), style = MaterialTheme.typography.labelSmall, color = holo.textMuted)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_open)) }, leadingIcon = { Icon(Icons.Filled.FolderOpen, null) }, onClick = {
                        menu = false
                        onOpen()
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_duplicate)) }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) }, onClick = {
                        menu = false
                        onDuplicate()
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, leadingIcon = { Icon(Icons.Filled.Delete, null) }, onClick = {
                        menu = false
                        onDelete()
                    })
                }
            }
        }
    }
}
