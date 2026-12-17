package ru.posttrack.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

internal val Ink = Color(0xFF142D49)
internal val Blue = Color(0xFF2059C4)
internal val Muted = Color(0xFF486078)
internal val Sky = Color(0xFFE1EDFF)
internal val Mint = Color(0xFFBBF4DA)
private val palette = lightColorScheme(
    primary = Blue, secondary = Muted, onSurface = Ink, onSurfaceVariant = Muted,
    surface = Color.White, background = Color(0xFFF1F5FA), onBackground = Ink,
    secondaryContainer = Sky, onSecondaryContainer = Blue, outline = Color(0xFF7C8FA4),
)

internal val LocalCompact = staticCompositionLocalOf { false }
private val LocalInputs = staticCompositionLocalOf<Map<Field, FocusRequester>> { emptyMap() }

@Composable
internal fun PostTrack(model: PostViewModel) {
    MaterialTheme(colorScheme = palette) {
        val focus = LocalFocusManager.current
        val busy = model.busy
        LaunchedEffect(busy, model.screen) { focus.clearFocus() }
        val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val targets = remember { Field.entries.associateWith { FocusRequester() } }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxWidth < 360.dp || maxHeight < 640.dp || LocalDensity.current.fontScale > 1.2f
            CompositionLocalProvider(LocalInputs provides targets, LocalCompact provides compact) {
                Column(
                    Modifier.fillMaxSize().background(palette.background).safeDrawingPadding().imePadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Page(model, keyboardOpen)
                }
            }
        }
        model.confirmation?.let { action ->
            AlertDialog(
                onDismissRequest = model::dismiss,
                title = { Text(action.title + "?") },
                text = {
                    Text(model.summary(action) + "\n\n" + action.warning, Modifier.verticalScroll(rememberScrollState()))
                },
                confirmButton = { Button(onClick = model::confirm) { Text(action.title) } },
                dismissButton = { TextButton(onClick = model::dismiss) { Text("Отмена") } },
            )
        }
    }
}

@Composable
private fun Header(model: PostViewModel) {
    val compact = LocalCompact.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (compact) 54.dp else 68.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (model.screen != Screen.Home) {
            IconButton(onClick = model::back, enabled = model.busy == null) {
                Canvas(Modifier.size(24.dp).semantics { contentDescription = "Назад" }) {
                    val center = Offset(3.dp.toPx(), size.height / 2)
                    listOf(Offset(20f, 0f), Offset(8f, -8f), Offset(8f, 8f)).forEach {
                        drawLine(Ink, center, center + it * density, 2.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
        } else if (!compact) {
            ParcelMark(Modifier.size(32.dp), Blue)
        }
        Text(
            model.screen.title, Modifier.weight(1f),
            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        if (model.screen == Screen.Home) {
            TextButton(onClick = model::settings, enabled = model.busy == null) { Text("Настройки") }
        }
    }
}

@Composable
private fun Page(model: PostViewModel, keyboardOpen: Boolean) {
    val compact = LocalCompact.current
    val focus = LocalFocusManager.current
    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = if (compact) 12.dp else 18.dp)) {
        if (!keyboardOpen) Header(model)
        model.busy?.let {
            Text(it, color = Blue, modifier = Modifier.padding(bottom = 8.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (!keyboardOpen) model.error?.let { message ->
            Banner(message, palette.errorContainer, palette.onErrorContainer, model.retry)
        }
        if (!keyboardOpen) model.notice?.let { Banner(it, Mint, Ink) }
        key(model.screen) {
            val scroll = rememberScrollState()
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(top = 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp),
            ) {
                with(model) {
                    when (screen) {
                        Screen.Home -> Home()
                        Screen.Settings -> Settings()
                        Screen.Tariff -> TariffScreen()
                        Screen.Origin -> OriginScreen()
                        Screen.Order -> OrderScreen()
                        Screen.Details -> Details(requireNotNull(shipment))
                    }
                }
            }
            if (keyboardOpen) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { focus.clearFocus() }) { Text("Скрыть клавиатуру") }
                }
            } else {
                model.Footer()
            }
            LaunchedEffect(model.quote, model.timeline, model.results, model.shipment?.status) {
                if (model.screen == Screen.Tariff && model.quote != null ||
                    model.screen == Screen.Details && model.timeline != null ||
                    model.screen == Screen.Home && model.results?.size == 0
                ) {
                    withFrameNanos { }
                    scroll.animateScrollTo(scroll.maxValue)
                } else if (model.screen == Screen.Details && model.notice != null) {
                    scroll.scrollTo(0)
                }
            }
        }
    }
}

@Composable
internal fun ParcelMark(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        fun point(x: Int, y: Int) = Offset(size.width * x / 24, size.height * y / 24)
        fun edge(a: Offset, b: Offset) = drawLine(color, a, b, size.width * 0.075f, StrokeCap.Round)
        val corners = listOf(point(12, 2), point(21, 7), point(21, 17), point(12, 22), point(3, 17), point(3, 7))
        corners.forEachIndexed { index, corner -> edge(corner, corners[(index + 1) % 6]) }
        listOf(1, 3, 5).forEach { edge(corners[it], point(12, 12)) }
        edge(point(8, 4), point(17, 9))
        edge(point(17, 9), point(17, 13))
    }
}

@Composable
private fun Banner(text: String, background: Color, color: Color, retry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().background(background, RoundedCornerShape(14.dp))
            .heightIn(max = 156.dp).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
    ) {
        Text(text, Modifier.padding(vertical = 12.dp), color = color, style = MaterialTheme.typography.bodyMedium)
        if (retry != null) TextButton(onClick = retry) { Text("Повторить", color = color) }
    }
}

@Composable
internal fun Panel(background: Color = Color.White, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().background(background, RoundedCornerShape(22.dp)).padding(if (LocalCompact.current) 12.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(if (LocalCompact.current) 8.dp else 12.dp),
        content = content,
    )
}

@Composable
internal fun Heading(text: String, color: Color = Ink) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted)
}

@Composable
internal fun PostViewModel.Input(field: Field, modifier: Modifier = Modifier) {
    val problem = form.error(field)
    val requester = remember { BringIntoViewRequester() }
    val focus = LocalFocusManager.current
    LaunchedEffect(form.validationAttempt) {
        if (problem != null && form.firstInvalid == field) {
            focus.clearFocus()
            withFrameNanos { }
            requester.bringIntoView()
        }
    }
    val targets = LocalInputs.current
    val sequence = when (screen) {
        Screen.Tariff -> tariffFields
        Screen.Origin -> originFields
        Screen.Order -> destinationFields
        Screen.Settings -> listOf(Field.Server, Field.User)
        Screen.Details -> listOf(Field.Actual, Field.Location)
        else -> emptyList()
    }
    val next = sequence.indexOf(field).takeIf { it >= 0 }?.let { sequence.getOrNull(it + 1) }
    val action = when {
        next != null -> ImeAction.Next
        screen == Screen.Home -> ImeAction.Search
        else -> ImeAction.Done
    }
    val keyboard = when (field) {
        Field.Actual, Field.Weight, Field.Length, Field.Width, Field.Height, Field.Code, Field.From, Field.To -> KeyboardType.Number
        Field.Phone, Field.SearchPhone -> KeyboardType.Phone
        Field.Server -> KeyboardType.Uri
        else -> KeyboardType.Text
    }
    OutlinedTextField(
        value = form[field], onValueChange = { edit(field, it) }, enabled = busy == null,
        label = { Text(field.label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = action),
        keyboardActions = KeyboardActions(
            onNext = { next?.let { targets.getValue(it).requestFocus() } },
            onSearch = {
                focus.clearFocus()
                search()
            },
            onDone = { focus.clearFocus() },
        ),
        modifier = modifier.fillMaxWidth().focusRequester(targets.getValue(field)).bringIntoViewRequester(requester), shape = RoundedCornerShape(12.dp),
        isError = problem != null,
        supportingText = if (problem == null) null else ({ Text(problem) }),
    )
}

internal val buttonSize = Modifier.fillMaxWidth().heightIn(min = 50.dp)
internal val buttonShape = RoundedCornerShape(14.dp)

@Composable
internal fun PostViewModel.Primary(label: String, onClick: () -> Unit) {
    Button(onClick, buttonSize, enabled = busy == null, shape = buttonShape) { Text(label) }
}

@Composable
internal fun PostViewModel.Secondary(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick, buttonSize, enabled = busy == null, shape = buttonShape) { Text(label) }
}
