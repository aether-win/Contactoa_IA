package app.vinculo.feature.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.core.designsystem.component.SectionCard
import app.vinculo.core.model.ContactDetail
import app.vinculo.core.model.LabeledValue
import kotlinx.coroutines.launch

@Composable
fun DetailRoute(
    viewModel: DetailViewModel,
    onBack: () -> Unit,
    /** Abre la conversación con un número dentro de Vínculo. Si es null se usa la app de SMS del sistema. */
    onMessage: ((String) -> Unit)? = null,
    /** Abre el editor de Vínculo para este contacto. */
    onEdit: ((Long) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    LaunchedEffect(deleted) { if (deleted) onBack() }

    // Las acciones que modifican contactos piden WRITE_CONTACTS solo en el momento de usarlas.
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val writePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending?.invoke()
        else Toast.makeText(context, R.string.detail_write_denied, Toast.LENGTH_SHORT).show()
        pending = null
    }
    fun withWritePermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) action() else {
            pending = action
            writePermission.launch(Manifest.permission.WRITE_CONTACTS)
        }
    }

    DetailScreen(
        state = state,
        onBack = onBack,
        onToggleFavorite = { withWritePermission(viewModel::toggleFavorite) },
        onDelete = { withWritePermission(viewModel::delete) },
        onMessage = onMessage,
        onEdit = onEdit,
        onShare = {
            scope.launch {
                val text = viewModel.vcard() ?: return@launch
                val name = (state as? DetailUiState.Loaded)?.contact?.name?.display ?: "contacto"
                QuickActions.shareVcard(context, name, text)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    state: DetailUiState,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onMessage: ((String) -> Unit)? = null,
    onEdit: ((Long) -> Unit)? = null,
    onShare: () -> Unit = {},
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val loaded = state as? DetailUiState.Loaded

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.detail_back))
                    }
                },
                actions = {
                    if (loaded != null) {
                        val fav = loaded.contact.isFavorite
                        IconButton(onClick = onToggleFavorite) {
                            AnimatedContent(
                                targetState = fav,
                                transitionSpec = { scaleIn() togetherWith fadeOut() },
                                label = "favorito",
                            ) { isFav ->
                                Icon(
                                    if (isFav) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = stringResource(
                                        if (isFav) R.string.detail_remove_favorite else R.string.detail_add_favorite,
                                    ),
                                    tint = if (isFav) MaterialTheme.colorScheme.tertiary else Color.Unspecified,
                                )
                            }
                        }
                        if (onEdit != null) {
                            IconButton(onClick = { onEdit(loaded.contact.id) }) {
                                Icon(Icons.Rounded.Edit, stringResource(R.string.detail_edit))
                            }
                        }
                        IconButton(onClick = onShare) {
                            Icon(Icons.Rounded.Share, stringResource(R.string.detail_share))
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.detail_delete))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = state,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                contentKey = { it::class },
                label = "detalle",
            ) { s ->
                when (s) {
                    DetailUiState.Loading -> Box(Modifier.fillMaxSize()) {
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }
                    DetailUiState.Missing -> EmptyState(
                        icon = Icons.Rounded.PersonOff,
                        title = stringResource(R.string.detail_missing_title),
                        message = stringResource(R.string.detail_missing_message),
                    )
                    is DetailUiState.Loaded -> ContactContent(s.contact, onMessage)
                }
            }
        }
    }

    if (confirmDelete && loaded != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.detail_delete_title)) },
            text = { Text(stringResource(R.string.detail_delete_message, loaded.contact.name.display)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.detail_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.detail_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactContent(contact: ContactDetail, onMessage: ((String) -> Unit)?) {
    val context = LocalContext.current
    val message: (String) -> Unit = { number -> onMessage?.invoke(number) ?: QuickActions.sms(context, number) }
    val firstPhone = contact.phones.firstOrNull()?.value
    val firstEmail = contact.emails.firstOrNull()?.value

    LazyColumn(
        contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Header(contact) }
        item {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                QuickAction(Icons.Rounded.Call, stringResource(R.string.detail_call), firstPhone != null) {
                    firstPhone?.let { QuickActions.dial(context, it) }
                }
                QuickAction(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.detail_message), firstPhone != null) {
                    firstPhone?.let(message)
                }
                QuickAction(Icons.Rounded.Email, stringResource(R.string.detail_email), firstEmail != null) {
                    firstEmail?.let { QuickActions.email(context, it) }
                }
            }
        }
        if (contact.phones.isNotEmpty()) item {
            ValuesSection(stringResource(R.string.detail_section_phones), Icons.Rounded.Call, contact.phones,
                onClick = { QuickActions.dial(context, it) },
                trailing = { number ->
                    IconButton(onClick = { message(number) }) {
                        Icon(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.detail_message))
                    }
                })
        }
        if (contact.emails.isNotEmpty()) item {
            ValuesSection(stringResource(R.string.detail_section_emails), Icons.Rounded.Email, contact.emails,
                onClick = { QuickActions.email(context, it) })
        }
        if (contact.addresses.isNotEmpty()) item {
            ValuesSection(stringResource(R.string.detail_section_addresses), Icons.Rounded.Place, contact.addresses,
                onClick = { QuickActions.map(context, it) })
        }
        if (contact.websites.isNotEmpty()) item {
            ValuesSection(stringResource(R.string.detail_section_websites), Icons.Rounded.Language, contact.websites,
                onClick = { QuickActions.web(context, it) })
        }
        if (contact.events.isNotEmpty()) item {
            ValuesSection(stringResource(R.string.detail_section_events), Icons.Rounded.Event,
                contact.events.map { it.copy(value = formatEventDate(it.value)) },
                onClick = {})
        }
        if (contact.appActions.isNotEmpty()) item {
            SectionCard(stringResource(R.string.detail_section_apps)) {
                contact.appActions.forEach { action ->
                    ListItem(
                        modifier = Modifier.combinedClickable(onClick = { QuickActions.openAppAction(context, action) }),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Rounded.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(action.label) },
                        supportingContent = { Text(QuickActions.appName(context, action.packageName)) },
                    )
                }
            }
        }
        contact.name.nickname?.let { nick ->
            item { TextSection(stringResource(R.string.detail_section_nickname), Icons.Rounded.Person, nick) }
        }
        contact.note?.let { note ->
            item { TextSection(stringResource(R.string.detail_section_note), Icons.AutoMirrored.Rounded.Notes, note) }
        }
    }
}

@Composable
private fun Header(contact: ContactDetail) {
    // Entrada suave: la foto crece un poco y el nombre aparece.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(if (shown) 1f else 0.85f, tween(380), label = "foto")
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(320), label = "aparecer")
    val ring = Brush.sweepGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.primary))
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).graphicsLayer { this.alpha = alpha },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Foto con anillo en degradado (azul eléctrico → lavanda), como el icono de Nexora.
        Box(
            Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .border(3.dp, ring, CircleShape)
                .padding(6.dp),
        ) {
            ContactAvatar(contact.name.display, contact.photoUri, size = 136.dp)
        }
        Text(
            contact.name.display,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        contact.organization?.let { org ->
            Text(
                listOfNotNull(org.title, org.company).joinToString(" · "),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilledTonalIconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(56.dp)) {
            // Accesibilidad: el botón lleva su propia etiqueta para que TalkBack no lo anuncie vacío.
            Icon(icon, contentDescription = label)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ValuesSection(
    title: String,
    icon: ImageVector,
    values: List<LabeledValue>,
    onClick: (String) -> Unit,
    trailing: (@Composable (String) -> Unit)? = null,
) {
    val context = LocalContext.current
    SectionCard(title) {
        values.forEachIndexed { index, item ->
            ListItem(
                modifier = Modifier.combinedClickable(
                    onClick = { onClick(item.value) },
                    onLongClick = { QuickActions.copy(context, item.value) },
                ),
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = {
                    // Solo la primera fila lleva icono, para dar ritmo visual a la tarjeta.
                    Box(Modifier.size(24.dp)) {
                        if (index == 0) Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                },
                headlineContent = { Text(item.value) },
                supportingContent = { Text(labelText(item.label)) },
                trailingContent = if (trailing != null) {
                    { trailing(item.value) }
                } else null,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TextSection(title: String, icon: ImageVector, text: String) {
    val context = LocalContext.current
    SectionCard(title) {
        ListItem(
            modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { QuickActions.copy(context, text) }),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(text) },
        )
    }
}
