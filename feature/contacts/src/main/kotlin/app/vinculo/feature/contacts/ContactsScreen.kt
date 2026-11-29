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

    Scaffold(
        topBar = {
            if (selection.isEmpty()) {
                ContactsHeader(state, onQueryChange, onTabChange, onOpenAppearance, onOpenGroups)
            } else {
                SelectionBar(
                    count = selection.size,
                    onClose = onClearSelection,
                    onSelectAll = onSelectAll,
                    onFavorite = onFavoriteSelected,
                    onShare = onShareSelected,
                    onDelete = onDeleteSelected,
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateContact,
                expanded = fabExpanded,
                icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
                text = { Text(stringResource(R.string.contacts_new)) },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> AnimatedContent(
                    targetState = state.tab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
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

@Composable
private fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.contacts_selection_close)) }
            Text(
                stringResource(R.string.contacts_selected, count),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onSelectAll) { Icon(Icons.Rounded.SelectAll, stringResource(R.string.contacts_select_all)) }
            IconButton(onClick = onFavorite) { Icon(Icons.Rounded.Star, stringResource(R.string.contacts_favorite_selected)) }
            IconButton(onClick = onShare) { Icon(Icons.Rounded.Share, stringResource(R.string.contacts_share_selected)) }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, stringResource(R.string.contacts_delete)) }
        }
    }
}

@Composable
private fun ContactsHeader(
    state: ContactsUiState,
    onQueryChange: (String) -> Unit,
    onTabChange: (ContactsTab) -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenGroups: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.contacts_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenGroups) {
                    Icon(Icons.Rounded.Groups, contentDescription = stringResource(R.string.contacts_groups))
                }
                IconButton(onClick = onOpenAppearance) {
                    Icon(Icons.Rounded.Palette, contentDescription = stringResource(R.string.contacts_appearance))
                }
            }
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
            contentPadding = PaddingValues(start = 8.dp, end = 4.dp, bottom = 96.dp),
        ) {
            state.sections.forEach { section ->
                stickyHeader(key = "letra-${section.letter}") {
                    LetterHeader(section.letter)
                }
                items(section.contacts, key = { it.id }) { contact ->
                    ContactRow(
                        contact = contact,
                        selected = contact.id in selection,
                        // Con selección activa, tocar marca o desmarca; si no, abre la ficha.
                        onClick = { if (selection.isEmpty()) onOpenContact(contact.id) else onToggleSelection(contact.id) },
                        onLongClick = { onToggleSelection(contact.id) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
        if (state.query.isBlank() && state.sections.size > 1) {
            AlphabetIndex(
                letters = state.sections.map { it.letter },
                onLetterSelected = { letter ->
                    letterIndex[letter]?.let { scope.launch { listState.scrollToItem(it) } }
                },
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun LetterHeader(letter: Char) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Text(
            letter.toString(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
        )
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
) {
    val phone = contact.primaryPhone
    ListItem(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = stringResource(R.string.contacts_select),
            )
            .semantics { this.selected = selected },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        ),
        leadingContent = {
            if (selected) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
            } else {
                ContactAvatar(contact.displayName, contact.photoThumbUri)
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
