package app.cinekano

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal val dialogShape = RoundedCornerShape(24.dp)
internal val dialogSurface: Color
    @Composable get() = if (tvUi) Color.Black else Color(0xFF111318)

@Composable
private fun DialogMessage(text: String, scroll: androidx.compose.foundation.ScrollState, modifier: Modifier = Modifier) {
    Text(
        text, color = Color.White.copy(alpha = .88f), fontSize = 14.sp, lineHeight = 20.sp,
        modifier = Modifier.fillMaxWidth().heightIn(max = if (tvUi) 230.dp else 320.dp)
            .verticalScroll(scroll).then(modifier),
    )
}

@Composable
internal fun CinekanoDialogShell(
    title: String,
    subtitle: String? = null,
    icon: ImageVector = Icons.Rounded.Info,
    iconTint: Color = Ocean,
    dismissible: Boolean = true,
    headerAction: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit,
    buttons: (@Composable RowScope.() -> Unit)? = null,
    wideOnTv: Boolean = false,
    immersive: Boolean = false,
    messageScroll: androidx.compose.foundation.ScrollState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tv = tvUi
    val scope = rememberCoroutineScope()
    Dialog(
        onDismissRequest = { if (dismissible) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = !immersive),
    ) {
        if (immersive) HideSystemBarsForDialogWindow()
        Surface(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = if (tv) 16.dp else 8.dp)
                .widthIn(max = if (tv && wideOnTv) 760.dp else if (tv) 370.dp else 440.dp)
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    val scroll = messageScroll ?: return@onPreviewKeyEvent false
                    if (!tv || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val direction = when (event.key) {
                        Key.DirectionDown -> 1
                        Key.DirectionUp -> -1
                        else -> return@onPreviewKeyEvent false
                    }
                    if (scroll.maxValue == 0) return@onPreviewKeyEvent false
                    scope.launch { scroll.scrollBy(direction * scroll.viewportSize * .65f) }
                    true
                }
                // A dialog opened by a long press must not take the rest of that press as a confirmation.
                .onPreviewKeyEvent { tv && TvHeldConfirmKey.consume(it) },
            shape = dialogShape,
            color = dialogSurface,
            border =
                BorderStroke(
                    width = 1.dp,
                    color = if (tv) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                ),
            tonalElevation = 0.dp,
            shadowElevation = 18.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(if (tv) 14.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (tv) 10.dp else 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.size(if (tv) 32.dp else 36.dp)
                                .background(iconTint.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = if (tv) 17.sp else 18.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                color = Muted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    headerAction?.invoke()
                }

                Column(modifier = Modifier.fillMaxWidth().weight(1f, fill = false), content = content)

                if (buttons != null) Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = buttons,
                )
            }
        }
    }
}

@Composable
internal fun RowScope.ModernDialogPrimaryButton(
    label: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    focusOnOpen: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val focusFirst = tvUi && focusOnOpen
    val initialFocus = remember { FocusRequester() }
    if (focusFirst && enabled) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { initialFocus.requestFocus() }
        }
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = Ocean,
                contentColor = Color.Black,
                disabledContainerColor = Color.White.copy(alpha = 0.08f),
                disabledContentColor = Color.White.copy(alpha = 0.35f),
            ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = if (tvUi) 7.dp else 12.dp),
        modifier = modifier.then(if (focusFirst && enabled) Modifier.focusRequester(initialFocus) else Modifier).weight(1f).heightIn(min = if (tvUi) 40.dp else 48.dp).tvFocus(shape),
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun RowScope.ModernDialogSecondaryButton(
    label: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White.copy(alpha = 0.04f),
                contentColor = Color.White.copy(alpha = 0.9f),
            ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = if (tvUi) 7.dp else 12.dp),
        modifier = modifier.weight(1f).heightIn(min = if (tvUi) 40.dp else 48.dp).tvFocus(shape),
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun ModernPhoneDialogs(m: PhoneModel, play: PlayEpisode) {
    when (val dialog = m.dialog) {
        null -> Unit
        PhoneDialog.Notifications -> TvNotifications(m, play)
        PhoneDialog.ReleaseNotes -> WhatsNew(m, fromSettings = true) { m.dialog = null }
        is PhoneDialog.Info -> ModernInfoDialog(dialog) { m.dialog = null }
        is PhoneDialog.Confirm -> ModernConfirmDialog(m, dialog) { m.dialog = null }
        is PhoneDialog.Choices -> ModernChoicesDialog(m, dialog) { m.dialog = null }
        is PhoneDialog.CollectionPicker -> ModernCollectionPickerDialog(m, dialog) { m.dialog = null }
        is PhoneDialog.EditCollection -> ModernEditCollectionDialog(m, dialog, m::dismissCollectionEditor)
        is PhoneDialog.HomeCollectionPicker -> {
            val title = when (dialog.catalog) {
                "anime" -> m.tr("Sammlungen für Anime", "Anime collections")
                "series" -> m.tr("Sammlungen für Serien", "Series collections")
                else -> m.tr("Sammlungen für Filme", "Movie collections")
            }
            val subtitle =
                m.tr(
                    "Tippe auf eine Sammlung, um sie auf der Startseite ein- oder auszublenden.",
                    "Tap a collection to show or hide it on your home screen.",
                )
            CinekanoDialogShell(
                title = title,
                subtitle = subtitle,
                icon = Icons.Rounded.Bookmarks,
                onDismiss = { m.dialog = null },
                buttons = {
                    ModernDialogPrimaryButton(
                        label = m.tr("Fertig", "Done"),
                        modifier = Modifier.testTag("home_collection_picker_done"),
                    ) {
                        m.dialog = null
                    }
                },
            ) {
                HomeCollectionPickerContent(m, dialog.catalog)
            }
        }
    }
}

@Composable
private fun ModernInfoDialog(dialog: PhoneDialog.Info, onDismiss: () -> Unit) {
    val scroll = rememberScrollState()
    CinekanoDialogShell(
        messageScroll = scroll,
        title = dialog.title,
        icon = Icons.Rounded.Info,
        onDismiss = onDismiss,
        buttons = { ModernDialogPrimaryButton("OK", focusOnOpen = true, onClick = onDismiss) },
    ) {
        Surface(
            color = Color.White.copy(alpha = 0.04f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            DialogMessage(dialog.message, scroll, Modifier.padding(14.dp))
        }
    }
}

@Composable
private fun ModernConfirmDialog(
    m: PhoneModel,
    dialog: PhoneDialog.Confirm,
    onDismiss: () -> Unit,
) {
    val scroll = rememberScrollState()
    CinekanoDialogShell(
        messageScroll = scroll,
        title = dialog.title,
        icon = Icons.Rounded.HelpOutline,
        onDismiss = onDismiss,
        buttons = {
            ModernDialogSecondaryButton(m.tr("Abbrechen", "Cancel"), onClick = onDismiss)
            ModernDialogPrimaryButton(m.tr("Bestätigen", "Confirm")) {
                onDismiss()
                dialog.accept()
            }
        },
    ) {
        DialogMessage(dialog.message, scroll)
    }
}

@Composable
private fun ModernChoicesDialog(
    m: PhoneModel,
    dialog: PhoneDialog.Choices,
    onDismiss: () -> Unit,
) {
    val tv = tvUi
    val initialFocus = remember { FocusRequester() }
    val initialIndex = dialog.selected.coerceIn(0, dialog.labels.lastIndex.coerceAtLeast(0))
    val brandLabels = remember(AppLanguage.code) { PhoneBrand.entries.map { it.label(m.en) } }
    val isBrandChoices = dialog.labels == brandLabels
    val headerIcon =
        when {
            isBrandChoices -> Icons.Rounded.Palette
            dialog.labels == AppLanguage.names || dialog.title.contains("Sprache", ignoreCase = true) ||
                dialog.title.contains("language", ignoreCase = true) -> Icons.Rounded.Translate
            else -> Icons.Rounded.Tune
        }

    CinekanoDialogShell(
        title = dialog.title,
        icon = headerIcon,
        onDismiss = onDismiss,
        buttons = { ModernDialogSecondaryButton(m.tr("Schließen", "Close"), onClick = onDismiss) },
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(max = if (tv) 260.dp else 380.dp)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            dialog.labels.forEachIndexed { index, label ->
                val selected = index == dialog.selected
                val shape = RoundedCornerShape(14.dp)
                val select = {
                    onDismiss()
                    dialog.choose(index)
                }
                val brand = if (isBrandChoices) PhoneBrand.entries.getOrNull(index) else null
                val interactive =
                    if (tv) {
                        Modifier
                            .then(if (index == initialIndex) Modifier.focusRequester(initialFocus) else Modifier)
                            .tvFocus(shape)
                            .tvFocusAction(select)
                    } else {
                        Modifier.clickable(onClick = select)
                    }

                Surface(
                    shape = shape,
                    color =
                        if (selected) Ocean.copy(alpha = 0.14f)
                        else Color.White.copy(alpha = 0.04f),
                    border =
                        BorderStroke(
                            width = 1.dp,
                            color =
                                if (selected) Ocean.copy(alpha = 0.6f)
                                else Color.White.copy(alpha = 0.08f),
                        ),
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = if (tvUi) 42.dp else 52.dp)
                            .clip(shape)
                            .then(interactive),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = if (tvUi) 8.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (brand != null) {
                            Box(
                                modifier =
                                    Modifier.size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(brand.accent))
                                        .border(2.dp, Color(brand.top), CircleShape),
                            )
                        }
                        Text(
                            text = label,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.88f),
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = if (tv) 1 else Int.MAX_VALUE,
                            overflow = if (tv) TextOverflow.Ellipsis else TextOverflow.Clip,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector =
                                if (selected) Icons.Rounded.CheckCircle
                                else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selected) Ocean else Muted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        if (tv && dialog.labels.isNotEmpty()) {
            LaunchedEffect(dialog) { initialFocus.requestFocus() }
        }
    }
}
