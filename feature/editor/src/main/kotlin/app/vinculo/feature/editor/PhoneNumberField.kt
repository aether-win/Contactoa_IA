package app.vinculo.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vinculo.core.model.Country
import app.vinculo.core.model.NumberKind
import app.vinculo.core.model.PhoneNumbers
import app.vinculo.core.model.PhoneValidation
import java.util.Locale

private const val MAX_DIGITS = 17

/**
 * Formato nacional mientras se escribe, según el país. El campo guarda solo dígitos; el
 * formato es visual, así el cursor nunca salta: sus posiciones se traducen contando dígitos.
 */
private class NationalFormat(private val region: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val formatted = PhoneNumbers.formatAsYouType(region, text.text)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = PhoneNumbers.formattedOffset(formatted, offset)
            override fun transformedToOriginal(offset: Int) = PhoneNumbers.digitsBefore(formatted, offset).coerceAtMost(text.length)
        }
        return TransformedText(AnnotatedString(formatted), mapping)
    }
}

/** Valor que se guarda en el borrador: «+504» + dígitos, o vacío. */
private fun compose(region: String, digits: String): String =
    if (digits.isEmpty()) "" else "+" + PhoneNumbers.callingCode(region) + digits

/**
 * Campo de teléfono internacional: selector de país (Honduras por defecto) + número con
 * formato del país. Al pegar un número con prefijo (+52…, 0034…) detecta el país.
 * [value] y [onValueChange] usan «+prefijo dígitos» (E.164 si el número es válido).
 * Si el número guardado no es reconocible (códigos cortos, *611, #…), se edita tal cual.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InternationalPhoneField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val split = remember { if (value.isBlank()) null else PhoneNumbers.split(value) }
    // Números que no son de ningún país (códigos de operador): campo libre.
    val raw = remember { value.isNotBlank() && (split == null || value.any { it == '*' || it == '#' }) }
    if (raw) {
        OutlinedTextField(
            value = value, onValueChange = onValueChange, label = { Text(label) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = modifier.fillMaxWidth(),
        )
        return
    }
    var region by remember { mutableStateOf(split?.region ?: PhoneNumbers.DEFAULT_REGION) }
    var field by remember { mutableStateOf(TextFieldValue(split?.national.orEmpty(), TextRange(split?.national?.length ?: 0))) }
    var lastEmitted by remember { mutableStateOf(value) }
    var picking by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }

    // Si el valor cambia desde fuera (p. ej. «añadir este número»), se vuelve a separar.
    LaunchedEffect(value) {
        if (value != lastEmitted) {
            if (value.isBlank()) field = TextFieldValue("")
            else PhoneNumbers.split(value)?.let { region = it.region; field = TextFieldValue(it.national, TextRange(it.national.length)) }
            lastEmitted = value
        }
    }
    fun emit() {
        val out = compose(region, field.text)
        lastEmitted = out
        onValueChange(out)
    }

    val validation = PhoneNumbers.validate(region, field.text)
    val country = remember(region) { PhoneNumbers.country(region) }
    val countryName = country?.name ?: region
    val isError = validation == PhoneValidation.Invalid || validation == PhoneValidation.TooLong ||
        (!focused && validation == PhoneValidation.TooShort)
    val transformation = remember(region) { NationalFormat(region) }

    Column(modifier) {
        OutlinedTextField(
            value = field,
            onValueChange = { next ->
                val text = next.text
                if (text.any { !it.isDigit() }) {
                    // Pegado o escrito con «+», espacios o guiones.
                    val detected = PhoneNumbers.detect(text, region)
                    if (detected != null) {
                        region = detected.region
                        val digits = detected.national.take(MAX_DIGITS)
                        field = TextFieldValue(digits, TextRange(digits.length))
                    } else {
                        val digits = text.filter(Char::isDigit).take(MAX_DIGITS)
                        field = TextFieldValue(digits, TextRange(digits.length))
                    }
                } else {
                    val digits = text.take(MAX_DIGITS)
                    // Pegado sin «+» pero con el prefijo del país delante (50499643422).
                    val detected = if (digits.length - field.text.length > 3) PhoneNumbers.detect(digits, region) else null
                    field = if (detected != null) {
                        region = detected.region
                        TextFieldValue(detected.national, TextRange(detected.national.length))
                    } else {
                        next.copy(text = digits, selection = TextRange(next.selection.start.coerceAtMost(digits.length), next.selection.end.coerceAtMost(digits.length)))
                    }
                }
                emit()
            },
            label = { Text(label) },
            placeholder = { Text(PhoneNumbers.formatAsYouType(region, PhoneNumbers.exampleNational(region))) },
            singleLine = true,
            isError = isError,
            visualTransformation = transformation,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            leadingIcon = {
                Row(
                    Modifier
                        .padding(start = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { picking = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("selector_pais"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(PhoneNumbers.flag(region), fontSize = 20.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("+" + PhoneNumbers.callingCode(region), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.e_country_choose, countryName))
                }
            },
            trailingIcon = if (validation is PhoneValidation.Valid) {
                { Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) }
            } else null,
            supportingText = {
                Text(
                    when {
                        validation is PhoneValidation.Valid -> kindText(validation.kind) + " · " + countryName
                        isError -> stringResource(R.string.e_phone_invalid, countryName)
                        else -> countryName
                    },
                )
            },
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.testTag("campo_telefono"),
        )
    }

    if (picking) {
        CountryPicker(
            selected = region,
            onPick = {
                region = it.iso
                picking = false
                emit() // el número se conserva al cambiar de país
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun kindText(kind: NumberKind): String = stringResource(
    when (kind) {
        NumberKind.Mobile -> R.string.e_kind_mobile
        NumberKind.Fixed -> R.string.e_kind_fixed
        NumberKind.FixedOrMobile -> R.string.e_kind_fixed_mobile
        NumberKind.TollFree -> R.string.e_kind_toll_free
        NumberKind.Other -> R.string.e_kind_valid
    },
)

/** Lista de todos los países con búsqueda por nombre, prefijo o código ISO. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountryPicker(selected: String, onPick: (Country) -> Unit, onDismiss: () -> Unit) {
    val all = remember { PhoneNumbers.countries(Locale("es")) }
    var query by remember { mutableStateOf("") }
    val shown = remember(query) { PhoneNumbers.search(all, query) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (all.indexOfFirst { it.iso == selected } - 2).coerceAtLeast(0))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding()) {
            Text(
                stringResource(R.string.e_country_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text(stringResource(R.string.e_country_search)) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("buscar_pais"),
            )
            LaunchedEffect(query) { if (query.isNotEmpty()) state.scrollToItem(0) }
            LazyColumn(state = state, modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(shown, key = { it.iso }) { c ->
                    ListItem(
                        modifier = Modifier.clickable { onPick(c) },
                        colors = ListItemDefaults.colors(
                            containerColor = if (c.iso == selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        ),
                        leadingContent = { Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Text(c.flag, fontSize = 24.sp) } },
                        headlineContent = { Text(c.name) },
                        supportingContent = { Text(c.iso, style = MaterialTheme.typography.labelSmall) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("+" + c.callingCode, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                if (c.iso == selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                    )
                }
                if (shown.isEmpty()) {
                    item { Text(stringResource(R.string.e_country_none), modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}
