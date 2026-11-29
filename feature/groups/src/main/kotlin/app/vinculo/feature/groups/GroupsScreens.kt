package app.vinculo.feature.groups

import app.vinculo.core.designsystem.component.NexoraScreen
import androidx.compose.material3.ScaffoldDefaults
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.core.designsystem.component.VinculoSearchField
import app.vinculo.core.model.ContactGroup
import app.vinculo.core.model.ContactSearch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsRoute(viewModel: GroupsViewModel, onBack: () -> Unit, onOpenGroup: (Long) -> Unit) {
    val groups by viewModel.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }

    // Cabecera de Nexora que se pliega al desplazar (barra de sistema incluida en el contenido).
    NexoraScreen(
        title = stringResource(R.string.g_title),
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.g_back)) } },
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text(stringResource(R.string.g_new)) },
            )
        },
    ) { padding ->
        val list = groups
        when {
            list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> EmptyState(
                icon = Icons.Rounded.Groups,
                title = stringResource(R.string.g_empty_title),
                message = stringResource(R.string.g_empty_message),
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 96.dp),
            ) {
                items(list, key = { it.id }) { group ->
                    ListItem(
                        modifier = Modifier.clip(MaterialTheme.shapes.large).clickable { onOpenGroup(group.id) }.animateItem(),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                        leadingContent = { ContactAvatar(group.title, null) },
                        headlineContent = { Text(group.title) },
                        supportingContent = {
                            Text(
                                stringResource(R.string.g_members, group.memberCount) +
                                    (group.account.name?.let { " · $it" } ?: "") +
                                    (if (group.readOnly) " · " + stringResource(R.string.g_read_only) else ""),
                            )
                        },
                    )
                }
            }
        }
    }

    if (creating) {
        NameDialog(title = stringResource(R.string.g_new), initial = "", confirm = stringResource(R.string.g_create),
            onDismiss = { creating = false }, onConfirm = { viewModel.create(it); creating = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailRoute(
    viewModel: GroupDetailViewModel,
    onBack: () -> Unit,
    onOpenContact: (Long) -> Unit,
    /** Abre una conversación de grupo en Mensajes con estos números. */
    onMessageAll: (List<String>) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val group = state.group
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }

    // Cabecera de Nexora que se pliega al desplazar (barra de sistema incluida en el contenido).
    NexoraScreen(
        title = group?.title.orEmpty(),
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.g_back)) } },
        actions = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.g_more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.g_rename)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = { menu = false; renaming = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.g_delete)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = { menu = false; deleting = true })
                }
            }
        },
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
        floatingActionButton = {
            if (group?.readOnly == false) {
                ExtendedFloatingActionButton(
                    onClick = { adding = true },
                    icon = { Icon(Icons.Rounded.PersonAdd, null) },
                    text = { Text(stringResource(R.string.g_add_members)) },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val phones = state.members.mapNotNull { it.primaryPhone }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { onMessageAll(phones) }, enabled = phones.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Rounded.Message, null)
                    Text(" " + stringResource(R.string.g_message_all))
                }
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            val emails = viewModel.memberEmails()
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + emails.joinToString(",")))
                                        .putExtra(Intent.EXTRA_SUBJECT, group?.title),
                                )
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, R.string.g_no_app, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = state.members.isNotEmpty(),
                ) {
                    Icon(Icons.Rounded.Email, null)
                    Text(" " + stringResource(R.string.g_email_all))
                }
            }
            if (state.members.isEmpty()) {
                Text(
                    stringResource(R.string.g_members_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 96.dp)) {
                items(state.members, key = { it.id }) { c ->
                    ListItem(
                        modifier = Modifier.clip(MaterialTheme.shapes.large).clickable { onOpenContact(c.id) }.animateItem(),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                        leadingContent = { ContactAvatar(c.displayName, c.photoThumbUri) },
                        headlineContent = { Text(c.displayName) },
                        supportingContent = { Text(c.primaryPhone.orEmpty()) },
                        trailingContent = {
                            if (group?.readOnly == false) {
                                IconButton(onClick = { viewModel.remove(c.id) }) {
                                    Icon(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.g_remove))
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    if (renaming && group != null) {
        NameDialog(stringResource(R.string.g_rename), group.title, stringResource(R.string.g_ok),
            onDismiss = { renaming = false }, onConfirm = { viewModel.rename(it); renaming = false })
    }
    if (deleting && group != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.g_delete)) },
            text = { Text(stringResource(R.string.g_delete_message, group.title)) },
            confirmButton = { TextButton(onClick = { deleting = false; viewModel.delete(); onBack() }) { Text(stringResource(R.string.g_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.g_cancel)) } },
        )
    }
    if (adding && group != null) {
        AddMembersDialog(state, group, onDismiss = { adding = false }) { ids -> viewModel.add(ids); adding = false }
    }
}

@Composable
private fun AddMembersDialog(state: GroupDetailState, group: ContactGroup, onDismiss: () -> Unit, onConfirm: (Set<Long>) -> Unit) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(setOf<Long>()) }
    val memberIds = remember(state.members) { state.members.map { it.id }.toSet() }
    val candidates = ContactSearch.filter(state.allContacts.filterNot { it.id in memberIds }, query)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.g_add_members) + " · " + group.title) },
        text = {
            Column {
                VinculoSearchField(query, { query = it }, stringResource(R.string.g_search), stringResource(R.string.g_cancel))
                LazyColumn(Modifier.heightIn(max = 360.dp).fillMaxWidth()) {
                    items(candidates, key = { it.id }) { c ->
                        val checked = c.id in chosen
                        ListItem(
                            modifier = Modifier.clickable { chosen = if (checked) chosen - c.id else chosen + c.id },
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            leadingContent = { Checkbox(checked = checked, onCheckedChange = null) },
                            headlineContent = { Text(c.displayName) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = chosen.isNotEmpty(), onClick = { onConfirm(chosen) }) { Text(stringResource(R.string.g_add, chosen.size)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.g_cancel)) } },
    )
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.g_name)) }, singleLine = true) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.g_cancel)) } },
    )
}
