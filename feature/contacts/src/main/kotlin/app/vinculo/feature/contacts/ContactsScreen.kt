package app.vinculo.feature.contacts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    ContactsScreen(
        state = state,
        onQueryChange = viewModel::onQueryChange,
        onTabChange = viewModel::onTabChange,
        onOpenContact = onOpenContact,
        onCreateContact = onCreateContact,
        onOpenAppearance = onOpenAppearance,
        onOpenGroups = onOpenGroups,
    )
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
) {
    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    Scaffold(
        topBar = {
            ContactsHeader(state, onQueryChange, onTabChange, onOpenAppearance, onOpenGroups)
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
                        ContactsTab.All -> AllContacts(state, listState, onOpenContact)
                        ContactsTab.Favorites -> Favorites(state, onOpenContact)
                    }
                }
            }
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
                        onClick = { onOpenContact(contact.id) },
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

@Composable
private fun ContactRow(contact: ContactSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val phone = contact.primaryPhone
    ListItem(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        leadingContent = { ContactAvatar(contact.displayName, contact.photoThumbUri) },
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
