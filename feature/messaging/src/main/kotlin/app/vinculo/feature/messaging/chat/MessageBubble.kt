package app.vinculo.feature.messaging.chat

import android.util.Patterns
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import app.vinculo.core.designsystem.component.LocalPhotoProvider
import app.vinculo.core.messaging.model.DeliveryStatus
import app.vinculo.core.messaging.model.Message
import app.vinculo.core.messaging.model.MmsPart
import app.vinculo.feature.messaging.R
import app.vinculo.feature.messaging.common.formatTime

/** Posición del mensaje dentro de un grupo de mensajes seguidos del mismo lado. */
internal data class BubbleGroup(val first: Boolean, val last: Boolean)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MessageBubble(
    message: Message,
    group: BubbleGroup,
    onLongPress: () -> Unit,
    onRetry: () -> Unit,
    onOpenMedia: (MmsPart) -> Unit,
    modifier: Modifier = Modifier,
    senderName: String? = null,
) {
    val outgoing = !message.isIncoming
    val failed = message.status == DeliveryStatus.Failed
    val big = 22.dp
    val small = 6.dp
    // Las esquinas del lado del remitente se estrechan entre mensajes seguidos: forma de "cola".
    val shape = if (outgoing) {
        // (arriba-inicio, arriba-fin, abajo-fin, abajo-inicio)
        RoundedCornerShape(big, if (group.first) big else small, small, big)
    } else {
        RoundedCornerShape(if (group.first) big else small, big, big, small)
    }
    val container = when {
        failed -> MaterialTheme.colorScheme.errorContainer
        outgoing -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = when {
        failed -> MaterialTheme.colorScheme.onErrorContainer
        outgoing -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = if (group.first) 8.dp else 2.dp, start = 12.dp, end = 12.dp),
        horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
    ) {
        if (senderName != null && group.first && !outgoing) {
            Text(
                senderName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
            )
        }
        Surface(
            shape = shape,
            color = container,
            contentColor = content,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .combinedClickable(onClick = { if (failed) onRetry() }, onLongClick = onLongPress)
                .animateContentSize(),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                message.parts.filterNot { it.isText }.forEach { part -> Attachment(part, onOpenMedia) }
                if (message.body.isNotBlank()) {
                    Text(linkified(message.body), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (group.last) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 3.dp, start = 6.dp, end = 6.dp),
            ) {
                Text(
                    formatTime(message.date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (outgoing) StatusIndicator(message.status)
            }
        }
    }
}

@Composable
private fun StatusIndicator(status: DeliveryStatus) {
    val (icon, label) = when (status) {
        DeliveryStatus.Sending -> Icons.Rounded.Schedule to R.string.m_status_sending
        DeliveryStatus.Sent -> Icons.Rounded.Done to R.string.m_status_sent
        DeliveryStatus.Delivered -> Icons.Rounded.DoneAll to R.string.m_status_delivered
        DeliveryStatus.Failed -> Icons.Rounded.ErrorOutline to R.string.m_status_failed
        DeliveryStatus.None -> return
    }
    val tint = if (status == DeliveryStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Icon(icon, contentDescription = stringResource(label), modifier = Modifier.size(14.dp), tint = tint)
    if (status == DeliveryStatus.Failed) {
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun Attachment(part: MmsPart, onOpen: (MmsPart) -> Unit) {
    if (part.isImage) {
        val provider = LocalPhotoProvider.current
        val px = with(LocalDensity.current) { 280.dp.roundToPx() }
        val bitmap by produceState<ImageBitmap?>(null, part.uri) { value = provider.load(part.uri, px) }
        Box(
            Modifier
                .heightIn(min = 80.dp, max = 320.dp)
                .clip(RoundedCornerShape(16.dp))
                .combinedClickableOpen { onOpen(part) },
        ) {
            bitmap?.let {
                Image(it, contentDescription = part.name, contentScale = ContentScale.Fit, modifier = Modifier.widthIn(max = 280.dp))
            }
        }
    } else {
        val (icon, label) = when {
            part.isVideo -> Icons.Rounded.Movie to stringResource(R.string.m_attachment_video)
            part.isAudio -> Icons.Rounded.AudioFile to stringResource(R.string.m_attachment_audio)
            else -> Icons.Rounded.AttachFile to (part.name ?: stringResource(R.string.m_attachment))
        }
        AssistChip(
            onClick = { onOpen(part) },
            label = { Text(label) },
            leadingIcon = { Icon(icon, contentDescription = null) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableOpen(onClick: () -> Unit) = combinedClickable(onClick = onClick)

/** Convierte las direcciones web del texto en enlaces que se pueden tocar. */
@Composable
private fun linkified(text: String): AnnotatedString {
    return remember(text) {
        val matcher = Patterns.WEB_URL.matcher(text)
        buildAnnotatedString {
            var last = 0
            while (matcher.find()) {
                append(text.substring(last, matcher.start()))
                val raw = matcher.group()
                val url = if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw"
                withLink(
                    LinkAnnotation.Url(
                        url,
                        TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)),
                    ),
                ) { append(raw) }
                last = matcher.end()
            }
            append(text.substring(last))
        }
    }
}
