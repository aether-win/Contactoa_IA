package app.vinculo.feature.contacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.designsystem.component.VinculoSearchField
import app.vinculo.core.model.ContactSummary

/**
 * Selector de contactos para otras apps ("elegir contacto") y para "añadir a un contacto".
 * @param onCreateNew si no es null, se muestra la opción "Crear contacto nuevo" arriba.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactPickerScreen(
    viewModel: ContactsViewModel,
    title: String,
    onPick: (ContactSummary) -> Unit,
    onClose: () -> Unit,
    onlyWithPhone: Boolean = false,
    onCreateNew: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val contacts = state.sections.flatMap { it.contacts }.let { list -> if (onlyWithPhone) list.filter { it.primaryPhone != null } else list }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.picker_close)) } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            VinculoSearchField(
                query = state.query,
                onQueryChange = viewModel::onQueryChange,
                placeholder = stringResource(R.string.contacts_search_hint),
                clearDescription = stringResource(R.string.contacts_clear_search),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
                if (onCreateNew != null) {
                    item(key = "nuevo") {
                        ListItem(
                            modifier = Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onCreateNew),
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            leadingContent = { Icon(Icons.Rounded.PersonAdd, null) },
                            headlineContent = { Text(stringResource(R.string.picker_new)) },
                        )
                    }
                }
                items(contacts, key = { it.id }) { c ->
                    ListItem(
                        modifier = Modifier.clip(MaterialTheme.shapes.large).clickable { onPick(c) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                        leadingContent = { ContactAvatar(c.displayName, c.photoThumbUri) },
                        headlineContent = { Text(c.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(c.primaryPhone.orEmpty()) },
                    )
                }
            }
        }
    }
}
