package app.vinculo.feature.contacts

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import app.vinculo.core.designsystem.component.NexoraGroupDivider
import app.vinculo.core.designsystem.component.NexoraGroupHeader
import app.vinculo.core.designsystem.component.NexoraScreen
import app.vinculo.core.designsystem.component.nexoraGroupItem
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.data.VinculoFileProvider
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.core.designsystem.component.VinculoSearchField
import app.vinculo.core.model.ContactSummary
import kotlinx.coroutines.launch

/** Punto de entrada con estado: conecta el ViewModel con la UI sin estado. */
@Composable
fun ContactsRoute(
    viewModel: ContactsViewModel,
    onOpenContact: (Long) -> Unit,
    onCreateContact: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenGroups: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    // El permiso de escritura se pide solo al confirmar una eliminación.
    val writePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.deleteSelected()
        else Toast.makeText(context, R.string.contacts_write_denied, Toast.LENGTH_LONG).show()
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ContactsEvent.Deleted -> {
                    val text = if (event.failed == 0) context.getString(R.string.contacts_deleted, event.count)
                    else context.getString(R.string.contacts_deleted_partial, event.count, event.failed)
                    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                }
                is ContactsEvent.ShareVcard -> shareVcard(context, event.vcard)
            }
        }
    }
    BackHandler(enabled = selection.isNotEmpty()) { viewModel.clearSelection() }

    ContactsScreen(
        state = state,
        onQueryChange = viewModel::onQueryChange,
        onTabChange = viewModel::onTabChange,
        onOpenContact = onOpenContact,
        onCreateContact = onCreateContact,
        onOpenAppearance = onOpenAppearance,
        onOpenGroups = onOpenGroups,
        selection = selection,
        onToggleSelection = viewModel::toggleSelection,
        onClearSelection = viewModel::clearSelection,
        onSelectAll = viewModel::selectAllVisible,
        onFavoriteSelected = { viewModel.toggleFavoriteSelected() },
        onShareSelected = { viewModel.shareSelected() },
        onDeleteSelected = { confirmDelete = true },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.contacts_delete_title, selection.size)) },
            text = { Text(stringResource(R.string.contacts_delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) viewModel.deleteSelected() else writePermission.launch(Manifest.permission.WRITE_CONTACTS)
                }) { Text(stringResource(R.string.contacts_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.contacts_cancel)) } },
        )
    }
}

/** Comparte varios contactos en un único archivo .vcf mediante el proveedor de archivos propio. */
private fun shareVcard(context: Context, vcard: String) {
    runCatching {
        val dir = VinculoFileProvider.dir(context, "compartir")
        dir.listFiles()?.forEach { it.delete() }
        val file = java.io.File(dir, "contactos.vcf")
        file.writeText(vcard)
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/x-vcard")
            .putExtra(Intent.EXTRA_STREAM, VinculoFileProvider.uriFor(context, file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, null))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    state: ContactsUiState,
    onQueryChange: (String) -> Unit,
    onTabChange: (ContactsTab) -> Unit,
    onOpenContact: (Long) -> Unit,
    onCreateContact: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenGroups: () -> Unit = {},
    selection: Set<Long> = emptySet(),
    onToggleSelection: (Long) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onSelectAll: () -> Unit = {},
    onFavoriteSelected: () -> Unit = {},
    onShareSelected: () -> Unit = {},
    onDeleteSelected: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val selecting = selection.isNotEmpty()

    // Misma cabecera en modo normal y en selección: solo cambian el texto y las acciones,
    // así la lista no se mueve al seleccionar.
    NexoraScreen(
        title = stringResource(R.string.contacts_screen_title),
        selectionTitle = if (selecting) stringResource(R.string.contacts_selected, selection.size) else null,
        navigationIcon = {
            AnimatedVisibility(visible = selecting, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                IconButton(onClick = onClearSelection) { Icon(Icons.Rounded.Close, stringResource(R.string.contacts_selection_close)) }
            }
        },
        actions = {
            AnimatedContent(
                targetState = selecting,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "acciones",
            ) { inSelection ->
                Row {
                    if (inSelection) {
                        IconButton(onClick = onSelectAll) { Icon(Icons.Rounded.SelectAll, stringResource(R.string.contacts_select_all)) }
                        IconButton(onClick = onFavoriteSelected) { Icon(Icons.Rounded.Star, stringResource(R.string.contacts_favorite_selected)) }
                        IconButton(onClick = onShareSelected) { Icon(Icons.Rounded.Share, stringResource(R.string.contacts_share_selected)) }
                        IconButton(onClick = onDeleteSelected) { Icon(Icons.Rounded.Delete, stringResource(R.string.contacts_delete)) }
                    } else {
                        IconButton(onClick = onOpenGroups) { Icon(Icons.Rounded.Groups, stringResource(R.string.contacts_groups)) }
                        IconButton(onClick = onOpenAppearance) { Icon(Icons.Rounded.Palette, stringResource(R.string.contacts_appearance)) }
                    }
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(visible = !selecting, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                ExtendedFloatingActionButton(
                    onClick = onCreateContact,
                    expanded = fabExpanded,
                    icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
                    text = { Text(stringResource(R.string.contacts_new)) },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Búsqueda y pestañas: fijas bajo la cabecera, también durante la selección.
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                VinculoSearchField(
                    query = state.query,
                    onQueryChange = onQueryChange,
                    placeholder = stringResource(R.string.contacts_search_hint),
                    clearDescription = stringResource(R.string.contacts_clear_search),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val tabs = listOf(
                        ContactsTab.All to stringResource(R.string.contacts_tab_all, state.totalCount),
                        ContactsTab.Favorites to stringResource(R.string.contacts_tab_favorites, state.favoriteCount),
                    )
                    tabs.forEachIndexed { index, (tab, label) ->
                        SegmentedButton(
                            selected = state.tab == tab,
                            onClick = { onTabChange(tab) },
                            shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                        ) { Text(label, maxLines = 1) }
                    }
                }
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> AnimatedContent(
                        targetState = state.tab,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                        label = "pestaña",
                    ) { tab ->
                        when (tab) {
                            ContactsTab.All -> AllContacts(state, listState, onOpenContact, selection, onToggleSelection)
                            ContactsTab.Favorites -> Favorites(state, onOpenContact)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AllContacts(
    state: ContactsUiState,
    listState: LazyListState,
    onOpenContact: (Long) -> Unit,
    selection: Set<Long> = emptySet(),
    onToggleSelection: (Long) -> Unit = {},
) {
    if (state.sections.isEmpty()) {
        if (state.query.isBlank()) {
            EmptyState(
                icon = Icons.Rounded.PersonAdd,
                title = stringResource(R.string.contacts_empty_title),
                message = stringResource(R.string.contacts_empty_message),
            )
        } else {
            EmptyState(
                icon = Icons.Rounded.SearchOff,
                title = stringResource(R.string.contacts_no_results_title),
                message = stringResource(R.string.contacts_no_results_message, state.query),
            )
        }
        return
    }

    // Índice de cada letra dentro de la lista (cabecera + filas de las secciones anteriores).
    val letterIndex = remember(state.sections) {
        var position = 0
        state.sections.associate { section ->
            (section.letter to position).also { position += 1 + section.contacts.size }
        }
    }
    val scope = rememberCoroutineScope()

    Row(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
        ) {
            state.sections.forEach { section ->
                item(key = "letra-${section.letter}") {
                    NexoraGroupHeader(section.letter.toString(), Modifier.animateItem())
                }
                itemsIndexed(section.contacts, key = { _, c -> c.id }) { index, contact ->
                    ContactRow(
                        contact = contact,
                        selected = contact.id in selection,
                        // Con selección activa, tocar marca o desmarca; si no, abre la ficha.
                        onClick = { if (selection.isEmpty()) onOpenContact(contact.id) else onToggleSelection(contact.id) },
                        onLongClick = { onToggleSelection(contact.id) },
                        index = index,
                        count = section.contacts.size,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
        if (state.query.isBlank() && state.sections.size > 1) {
            AlphabetIndex(
                letters = state.sections.map { it.letter },
                onLetterSelected = { letter ->
                    letterIndex[letter]?.let { scope.launch { listState.animateScrollToItem(it) } }
                },
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactRow(
    contact: ContactSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: () -> Unit = {},
    index: Int = 0,
    count: Int = 1,
) {
    val phone = contact.primaryPhone
    val haptics = LocalHapticFeedback.current
    Column(
        modifier
            .nexoraGroupItem(index, count, selected)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
                onLongClickLabel = stringResource(R.string.contacts_select),
            )
            .semantics { this.selected = selected },
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = {
                // El avatar gira suavemente a la marca de selección.
                AnimatedContent(
                    targetState = selected,
                    transitionSpec = { (scaleIn(tween(180)) + fadeIn()) togetherWith (scaleOut(tween(120)) + fadeOut()) },
                    label = "seleccion",
                ) { isSelected ->
                    if (isSelected) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                    } else {
                        ContactAvatar(contact.displayName, contact.photoThumbUri)
                    }
                }
            },
            headlineContent = { Text(contact.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = if (phone != null) {
                { Text(phone, maxLines = 1) }
            } else null,
            trailingContent = if (contact.isFavorite) {
                {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = stringResource(R.string.contacts_favorite),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else null,
        )
        NexoraGroupDivider(index, count)
    }
}

@Composable
private fun Favorites(state: ContactsUiState, onOpenContact: (Long) -> Unit) {
    if (state.favorites.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.StarOutline,
            title = stringResource(R.string.favorites_empty_title),
            message = stringResource(R.string.favorites_empty_message),
        )
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.favorites, key = { it.id }) { contact ->
            Surface(
                onClick = { onOpenContact(contact.id) },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.animateItem(),
            ) {
                Column(
                    Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ContactAvatar(contact.displayName, contact.photoThumbUri, size = 72.dp)
                    Text(
                        contact.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
