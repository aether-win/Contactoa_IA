package app.vinculo.feature.messaging.newchat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.designsystem.component.VinculoSearchField
import app.vinculo.feature.messaging.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NewChatRoute(viewModel: NewChatViewModel, onBack: () -> Unit, onOpenThread: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.opened.collect { onOpenThread(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.m_new_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.m_back)) }
                },
            )
        },
        floatingActionButton = {
            if (state.selected.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.startGroup() },
                    icon = { Icon(Icons.Rounded.Groups, null) },
                    text = { Text(stringResource(R.string.m_start_chat) + " (" + state.selected.size + ")") },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            VinculoSearchField(
                query = state.query,
                onQueryChange = viewModel::onQueryChange,
                placeholder = stringResource(R.string.m_new_hint),
                clearDescription = stringResource(R.string.m_clear),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (state.selected.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.selected, key = { it.address }) { r ->
                        InputChip(
                            selected = true,
                            onClick = { viewModel.toggle(r.address, r.name) },
                            label = { Text(r.name) },
                            trailingIcon = { Icon(Icons.Rounded.Close, stringResource(R.string.m_remove)) },
                        )
                    }
                }
            }
            LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 96.dp)) {
                state.typedNumber?.let { number ->
                    item(key = "numero") {
                        ListItem(
                            modifier = Modifier.clip(MaterialTheme.shapes.large).combinedClickable(
                                onClick = { viewModel.pick(number, number) },
                                onLongClick = { viewModel.toggle(number, number) },
                            ),
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            leadingContent = { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null) },
                            headlineContent = { Text(stringResource(R.string.m_send_to, number)) },
                        )
                    }
                }
                items(state.contacts, key = { it.id }) { contact ->
                    val phone = contact.primaryPhone.orEmpty()
                    val chosen = state.selected.any { it.address == phone }
                    ListItem(
                        modifier = Modifier.clip(MaterialTheme.shapes.large).combinedClickable(
                            onClick = { viewModel.pick(phone, contact.displayName) },
                            onLongClick = { viewModel.toggle(phone, contact.displayName) },
                        ),
                        colors = ListItemDefaults.colors(
                            containerColor = if (chosen) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                        ),
                        leadingContent = { ContactAvatar(contact.displayName, contact.photoThumbUri) },
                        headlineContent = { Text(contact.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(phone) },
                        trailingContent = if (chosen) {
                            { Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) }
                        } else null,
                    )
                }
            }
        }
    }
}
