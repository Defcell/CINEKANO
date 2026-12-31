package app.cinekano

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ModernCollectionPickerDialog(
    m: PhoneModel,
    dialog: PhoneDialog.CollectionPicker,
    onDismiss: () -> Unit,
) {
    val tv = tvUi
    val rowShape = RoundedCornerShape(14.dp)
    CinekanoDialogShell(
        title = m.tr("Sammlungen", "Collections"),
        subtitle = m.displayTitle(dialog.anime),
        icon = Icons.Rounded.Bookmarks,
        onDismiss = onDismiss,
        headerAction = {
            RoundIcon("plus", m.tr("Neue Sammlung", "New collection")) {
                if (!m.actionBusy) m.editCollection(null)
            }
        },
        buttons = {
            ModernDialogPrimaryButton(m.tr("Fertig", "Done"), onClick = onDismiss)
        },
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(max = if (tv) 260.dp else 380.dp)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (dialog.collections.isEmpty()) {
                Text(
                    text = m.tr("Noch keine Sammlungen vorhanden.", "No collections yet."),
                    color = Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }

            dialog.collections.forEach { collection ->
                val checked = collection.id in dialog.checked
                val toggle = {
                    if (!m.actionBusy) m.collectionMembership(dialog, collection.id, !checked)
                }
                Surface(
                    shape = rowShape,
                    color =
                        if (checked) Ocean.copy(alpha = 0.14f)
                        else Color.White.copy(alpha = 0.04f),
                    border =
                        BorderStroke(
                            width = 1.dp,
                            color =
                                if (checked) Ocean.copy(alpha = 0.55f)
                                else Color.White.copy(alpha = 0.08f),
                        ),
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = if (tvUi) 42.dp else 52.dp)
                            .clip(rowShape)
                            .then(
                                if (tv) Modifier.tvFocus(rowShape).tvFocusAction(toggle)
                                else Modifier.clickable(enabled = !m.actionBusy, onClick = toggle)
                            ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = if (tvUi) 8.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = collection.title + " · " + if (collection.id < 0) m.tr("Lokal", "Local") else m.tr("Konto", "Account"),
                            color = if (checked) Color.White else Color.White.copy(alpha = 0.88f),
                            fontSize = 15.sp,
                            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = if (tv) 1 else Int.MAX_VALUE,
                            overflow = if (tv) TextOverflow.Ellipsis else TextOverflow.Clip,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector =
                                if (checked) Icons.Rounded.CheckCircle
                                else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (checked) Ocean else Muted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModernEditCollectionDialog(
    m: PhoneModel,
    dialog: PhoneDialog.EditCollection,
    onDismiss: () -> Unit,
) {
    var name by remember(dialog.collection?.id) { mutableStateOf(dialog.details?.title ?: "") }
    var description by remember(dialog.collection?.id) {
        mutableStateOf(dialog.details?.description ?: "")
    }
    var public by remember(dialog.collection?.id) {
        mutableStateOf(dialog.details?.isPublic ?: false)
    }

    val nameFocus = remember { FocusRequester() }
    val focusName = tvUi

    CinekanoDialogShell(
        title =
            if (dialog.collection == null) m.tr("Neue Sammlung", "New collection")
            else m.tr("Sammlung bearbeiten", "Edit collection"),
        icon = Icons.Rounded.Edit,
        dismissible = !m.actionBusy,
        onDismiss = onDismiss,
        buttons = {
            ModernDialogSecondaryButton(
                label = m.tr("Abbrechen", "Cancel"),
                enabled = !m.actionBusy,
                onClick = onDismiss,
            )
            ModernDialogPrimaryButton(
                label = m.tr("Speichern", "Save"),
                enabled = !m.actionBusy && name.trim().length >= 2,
            ) {
                m.saveCollection(
                    dialog.collection,
                    name.trim(),
                    description.trim(),
                    public,
                )
            }
        },
    ) {
        if (focusName) {
            LaunchedEffect(Unit) {
                withFrameNanos { }
                nameFocus.requestFocus()
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            dialog.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            ConfirmedTextInput("collection-name", m.tr("Name der Sammlung", "Collection name"), name, modifier = Modifier.fillMaxWidth().then(if (focusName) Modifier.focusRequester(nameFocus) else Modifier)) { field, finishEditing ->
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(160) },
                    label = { Text(m.tr("Name der Sammlung", "Collection name")) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { finishEditing() }),
                    modifier = field,
                )
            }
            if (m.media != "series" || !m.accountActive || dialog.initial == null) {
                ConfirmedTextInput("collection-description", m.tr("Beschreibung (optional)", "Description (optional)"), description) { field, _ ->
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(500) },
                        label = { Text(m.tr("Beschreibung (optional)", "Description (optional)")) },
                        minLines = if (tvUi) 1 else 2,
                        maxLines = if (tvUi) 2 else 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = field,
                    )
                }
            }
            if (m.accountAnime && dialog.collection?.id?.let { it > 0 } != false) {
                val toggleShape = RoundedCornerShape(14.dp)
                val togglePublic = { public = !public }
                Surface(
                    shape = toggleShape,
                    color = Color.White.copy(alpha = 0.04f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = if (tvUi) 42.dp else 52.dp)
                            .clip(toggleShape)
                            .then(
                                if (tvUi) Modifier.tvFocus(toggleShape).tvFocusAction(togglePublic)
                                else Modifier.clickable(onClick = togglePublic)
                            ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = m.tr("Öffentlich sichtbar", "Publicly visible"),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = m.tr("Andere Nutzer können diese Liste sehen", "Others can view this list"),
                                color = Muted,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = public,
                            onCheckedChange = if (tvUi) null else { value -> public = value },
                        )
                    }
                }
            }
            dialog.collection?.let { collection ->
                val errorColor = MaterialTheme.colorScheme.error
                val delShape = RoundedCornerShape(14.dp)
                OutlinedButton(
                    onClick = { m.deleteCollection(collection) },
                    enabled = !m.actionBusy,
                    shape = delShape,
                    border = BorderStroke(1.dp, errorColor.copy(alpha = 0.45f)),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            containerColor = errorColor.copy(alpha = 0.1f),
                            contentColor = errorColor,
                        ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).tvFocus(delShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = m.tr("Sammlung löschen", "Delete collection"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
