package app.cinekano

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ProfileAvatarImage(
    avatar: ProfileAvatar?,
    en: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
) {
    if (avatar != null) {
        Image(
            painter = painterResource(avatar.drawableRes),
            contentDescription = avatar.contentDescription(en),
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    } else {
        Box(
            modifier = modifier.clip(shape).background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = if (en) "Profile" else "Profil",
                tint = Turquoise,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun HeaderProfileAndNotificationButtons(
    m: PhoneModel,
    onOpenProfileMenu: () -> Unit,
    modifier: Modifier = Modifier,
    pillStyle: Boolean = true,
) {
    val active = m.activeProfile
    val unreadCount = m.unreadNotificationCount()
    val glassGradient =
        Brush.horizontalGradient(
            colors = listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.06f))
        )
    val borderColor =
        if (pillStyle) Turquoise.copy(alpha = 0.28f)
        else Color.White.copy(alpha = 0.2f)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(
            onClick = { m.navigate("notifications") },
            modifier = Modifier.size(48.dp).tvFocus(CircleShape).testTag("notifications_button"),
        ) {
            Box(
                modifier =
                    Modifier.size(42.dp)
                        .clip(CircleShape)
                        .background(glassGradient)
                        .border(1.dp, borderColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = m.tr("Benachrichtigungen", "Notifications"),
                    tint = if (pillStyle) Turquoise else Color.White,
                    modifier = Modifier.size(22.dp),
                )
                if (unreadCount > 0) {
                    Box(
                        modifier =
                            Modifier.align(Alignment.TopEnd)
                                .padding(7.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Ocean)
                                .border(1.dp, Color.Black, CircleShape)
                    )
                }
            }
        }

        IconButton(
            onClick = onOpenProfileMenu,
            modifier = Modifier.size(48.dp).tvFocus(CircleShape).testTag("profile_button"),
        ) {
            Box(
                modifier =
                    Modifier.size(42.dp)
                        .clip(CircleShape)
                        .background(glassGradient)
                        .border(1.5.dp, borderColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                ProfileAvatarImage(
                    avatar = active?.avatar,
                    en = m.en,
                    modifier = Modifier.fillMaxSize(),
                    shape = CircleShape,
                )
            }
        }
    }
}

@Composable
internal fun ProfileSetupScreen(
    m: PhoneModel,
    editingProfile: UserProfile?,
    isOnboarding: Boolean,
    extraTopPadding: Dp = 0.dp,
    onCancel: (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val initialName =
        remember(editingProfile?.id, isOnboarding) {
            editingProfile?.name ?: m.nextDefaultProfileName()
        }
    val initialAvatar =
        remember(editingProfile?.id, isOnboarding) {
            editingProfile?.avatar ?: m.nextDefaultProfileAvatar()
        }
    var name by remember(editingProfile?.id, isOnboarding) { mutableStateOf(initialName) }
    var selectedAvatar by remember(editingProfile?.id, isOnboarding) { mutableStateOf(initialAvatar) }

    val saveProfile = {
        focusManager.clearFocus()
        val resolvedName = name.trim().ifBlank { editingProfile?.name ?: m.nextDefaultProfileName() }
        if (editingProfile == null) {
            m.createProfile(resolvedName, selectedAvatar.id)
        } else {
            m.updateProfile(editingProfile.id, resolvedName, selectedAvatar.id)
        }
    }
    val saveAndAddAnother = {
        focusManager.clearFocus()
        val resolvedName = name.trim().ifBlank { editingProfile?.name ?: m.nextDefaultProfileName() }
        m.createProfileAndAddAnother(resolvedName, selectedAvatar.id)
    }
    val showAddAnotherTile = isOnboarding && editingProfile == null && m.profiles.isEmpty()

    val backgroundBrush =
        Brush.verticalGradient(
            colors =
                listOf(
                    Color(m.phoneBrand.top).copy(alpha = 0.45f),
                    MaterialTheme.colorScheme.background,
                    MaterialTheme.colorScheme.background,
                )
        )

    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(backgroundBrush)
                .then(
                    if (isOnboarding) Modifier.windowInsetsPadding(WindowInsets.statusBars)
                    else Modifier
                )
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("profile_setup_screen"),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (isOnboarding) 24.dp else (12.dp + extraTopPadding),
                    bottom = 32.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "profile_setup_header") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isOnboarding) {
                        PhoneBrandLogo(wide = true, modifier = Modifier.width(124.dp).height(30.dp))
                    }
                    Text(
                        text =
                            if (editingProfile != null) {
                                m.tr("Profil bearbeiten", "Edit profile")
                            } else {
                                m.tr("Profil erstellen", "Create profile")
                            },
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text =
                            if (isOnboarding) {
                                m.tr(
                                    "Wähle deinen Profilnamen und dein Profilbild, um zu starten.",
                                    "Choose your profile name and avatar to get started.",
                                )
                            } else if (editingProfile != null) {
                                m.tr(
                                    "Ändere deinen Namen oder wähle ein neues Profilbild.",
                                    "Change your profile name or choose a new avatar.",
                                )
                            } else {
                                m.tr(
                                    "Neues Profil mit eigenen Listen, Einstellungen und Logins.",
                                    "New profile with its own lists, settings, and logins.",
                                )
                            },
                        color = Muted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            item(key = "profile_preview_and_name") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (showAddAnotherTile) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier.size(96.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .border(2.5.dp, Ocean, RoundedCornerShape(24.dp))
                                            .background(Color.White.copy(alpha = 0.06f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ProfileAvatarImage(
                                        avatar = selectedAvatar,
                                        en = m.en,
                                        modifier = Modifier.fillMaxSize(),
                                        shape = RoundedCornerShape(24.dp),
                                    )
                                }
                                Text(
                                    text = name.trim().ifBlank { initialName },
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val addShape = RoundedCornerShape(24.dp)
                                val addInteraction =
                                    if (tvUi) {
                                        Modifier.tvFocus(addShape).tvFocusAction(saveAndAddAnother)
                                    } else {
                                        Modifier.clickable(onClick = saveAndAddAnother)
                                    }
                                Box(
                                    modifier =
                                        Modifier.minimumInteractiveComponentSize()
                                            .size(96.dp)
                                            .clip(addShape)
                                            .background(Ocean.copy(alpha = 0.12f))
                                            .border(1.5.dp, Ocean.copy(alpha = 0.45f), addShape)
                                            .then(addInteraction)
                                            .testTag("onboarding_add_another_profile"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription =
                                            m.tr("Weiteres Profil hinzufügen", "Add another profile"),
                                        tint = Ocean,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                                Text(
                                    text = m.tr("Weiteres Profil", "Add profile"),
                                    color = Turquoise,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier =
                                Modifier.size(96.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .border(2.5.dp, Ocean, RoundedCornerShape(24.dp))
                                    .background(Color.White.copy(alpha = 0.06f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            ProfileAvatarImage(
                                avatar = selectedAvatar,
                                en = m.en,
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(24.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 32) name = it },
                        singleLine = true,
                        label = { Text(m.tr("Profilname", "Profile name")) },
                        placeholder = { Text(editingProfile?.name ?: initialName) },
                        shape = RoundedCornerShape(16.dp),
                        colors =
                            OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Ocean,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                focusedLabelColor = Ocean,
                                unfocusedLabelColor = Muted,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = Ocean,
                                focusedContainerColor = Color.White.copy(alpha = 0.04f),
                                unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
                            ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
                    )
                }
            }

            avatarGridSection(
                avatars = ProfileAvatar.entries,
                selectedAvatar = selectedAvatar,
                en = m.en,
                onSelect = { selectedAvatar = it },
            )

            item(key = "profile_setup_actions") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = saveProfile,
                        shape = RoundedCornerShape(16.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = Ocean,
                                contentColor = Color.Black,
                            ),
                        modifier =
                            Modifier.fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .tvFocus(RoundedCornerShape(16.dp))
                                .testTag("profile_save_button"),
                    ) {
                        Text(
                            text =
                                if (editingProfile != null) {
                                    m.tr("Änderungen speichern", "Save changes")
                                } else {
                                    m.tr("Profil erstellen", "Create profile")
                                },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    if (onCancel != null && (!isOnboarding || m.profiles.isNotEmpty())) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            colors =
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.04f),
                                    contentColor = Color.White,
                                ),
                            modifier =
                                Modifier.fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .tvFocus(RoundedCornerShape(16.dp))
                                    .testTag("profile_cancel_button"),
                        ) {
                            Text(
                                text = m.tr("Abbrechen", "Cancel"),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    if (editingProfile != null) {
                        val errorColor = MaterialTheme.colorScheme.error
                        OutlinedButton(
                            onClick = { m.deleteProfile(editingProfile.id) },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, errorColor.copy(alpha = 0.45f)),
                            colors =
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = errorColor.copy(alpha = 0.1f),
                                    contentColor = errorColor,
                                ),
                            modifier =
                                Modifier.fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .tvFocus(RoundedCornerShape(16.dp))
                                    .testTag("profile_delete_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = m.tr("Profil löschen", "Delete profile"),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.avatarGridSection(
    avatars: List<ProfileAvatar>,
    selectedAvatar: ProfileAvatar,
    en: Boolean,
    onSelect: (ProfileAvatar) -> Unit,
) {
    val rows = avatars.chunked(6)
    items(
        count = rows.size,
        key = { idx -> "avatar_grid_row_$idx" },
    ) { rowIdx ->
        val rowItems = rows[rowIdx]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            rowItems.forEach { avatar ->
                val selected = avatar == selectedAvatar
                val tileShape = RoundedCornerShape(12.dp)
                val interaction =
                    if (tvUi) {
                        Modifier.tvFocus(tileShape).tvFocusAction { onSelect(avatar) }
                    } else {
                        Modifier.clickable { onSelect(avatar) }
                    }
                Box(
                    modifier =
                        Modifier.weight(1f)
                            .minimumInteractiveComponentSize()
                            .aspectRatio(1f)
                            .clip(tileShape)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Ocean else Color.White.copy(alpha = 0.12f),
                                shape = tileShape,
                            )
                            .then(interaction)
                            .testTag("avatar_${avatar.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    ProfileAvatarImage(
                        avatar = avatar,
                        en = en,
                        modifier = Modifier.fillMaxSize(),
                        shape = tileShape,
                    )
                    if (selected) {
                        Box(
                            modifier =
                                Modifier.align(Alignment.BottomEnd)
                                    .padding(3.dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Ocean),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
            repeat(6 - rowItems.size) {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun ProfilesManagementScreen(
    m: PhoneModel,
    extraTopPadding: Dp = 0.dp,
    isOnboardingChooser: Boolean = false,
) {
    val profiles = m.profiles
    val activeId = m.activeProfileId
    val columns = if (tvUi) 4 else 2
    val tiles: List<UserProfile?> = profiles + listOf<UserProfile?>(null)
    val rows = tiles.chunked(columns)

    Box(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier =
                Modifier.fillMaxSize()
                    .widthIn(max = 680.dp)
                    .testTag("profiles_screen"),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = when {
                        isOnboardingChooser -> 28.dp
                        tvUi -> 16.dp
                        else -> 12.dp + extraTopPadding
                    },
                    bottom = 36.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "profiles_header") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isOnboardingChooser) Alignment.CenterHorizontally else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isOnboardingChooser) {
                        PhoneBrandLogo(wide = true, modifier = Modifier.width(124.dp).height(30.dp))
                    }
                    Text(
                        text = m.tr("Profile", "Profiles"),
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = if (isOnboardingChooser) TextAlign.Center else TextAlign.Start,
                    )
                    Text(
                        text =
                            if (isOnboardingChooser) {
                                m.tr(
                                    "Wähle ein Profil zum Starten aus oder tippe auf +, um weitere Profile anzulegen.",
                                    "Choose a profile to start, or tap + to add more profiles.",
                                )
                            } else {
                                m.tr(
                                    "Wähle ein Profil aus, erstelle ein neues oder bearbeite bestehende Profile.",
                                    "Select a profile, create a new one, or edit existing profiles.",
                                )
                            },
                        color = Muted,
                        fontSize = 14.sp,
                        textAlign = if (isOnboardingChooser) TextAlign.Center else TextAlign.Start,
                    )
                }
            }

            items(
                count = rows.size,
                key = { idx -> "profile_row_$idx" },
            ) { rowIdx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    rows[rowIdx].forEach { item ->
                        if (item != null) {
                            ProfileGridCard(
                                profile = item,
                                isActive = !isOnboardingChooser && item.id == activeId,
                                en = m.en,
                                modifier = Modifier.weight(1f),
                                onSelect = {
                                    if (isOnboardingChooser) m.finishOnboardingWithProfile(item.id)
                                    else m.switchProfile(item.id)
                                },
                                onEdit = { m.openEditProfile(item.id, "profiles") },
                            )
                        } else {
                            AddProfileGridCard(
                                label = m.tr("Profil hinzufügen", "Add profile"),
                                modifier = Modifier.weight(1f),
                                onClick = { m.openCreateProfile("profiles") },
                            )
                        }
                    }
                    repeat(columns - rows[rowIdx].size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileGridCard(
    profile: UserProfile,
    isActive: Boolean,
    en: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
) {
    val cardShape = RoundedCornerShape(20.dp)
    val interaction =
        if (tvUi) {
            Modifier.tvFocus(cardShape).tvFocusAction(onSelect)
        } else {
            Modifier.clickable(onClick = onSelect)
        }

    Surface(
        modifier = modifier.clip(cardShape).then(interaction).testTag("profile_card_${profile.id}"),
        shape = cardShape,
        color = if (isActive) Ocean.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.05f),
        border =
            BorderStroke(
                width = if (isActive) 2.dp else 1.dp,
                color = if (isActive) Ocean else Color.White.copy(alpha = 0.12f),
            ),
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier.size(92.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ProfileAvatarImage(
                        avatar = profile.avatar,
                        en = en,
                        modifier =
                            Modifier.fillMaxSize()
                                .border(
                                    width = if (isActive) 2.dp else 1.dp,
                                    color = if (isActive) Ocean else Color.White.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(22.dp),
                                ),
                        shape = RoundedCornerShape(22.dp),
                    )
                }

                Text(
                    text = profile.name,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )

                if (isActive) {
                    Surface(
                        shape = CircleShape,
                        color = Ocean.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, Ocean.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = if (en) "Active" else "Aktiv",
                            color = Ocean,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                } else {
                    Spacer(Modifier.height(22.dp))
                }
            }

            IconButton(
                onClick = onEdit,
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .size(48.dp)
                        .tvFocus(CircleShape)
                        .testTag("edit_profile_${profile.id}"),
            ) {
                Box(
                    modifier =
                        Modifier.size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription =
                            if (en) "Edit ${profile.name}" else "${profile.name} bearbeiten",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AddProfileGridCard(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cardShape = RoundedCornerShape(20.dp)
    val interaction =
        if (tvUi) {
            Modifier.tvFocus(cardShape).tvFocusAction(onClick)
        } else {
            Modifier.clickable(onClick = onClick)
        }

    Surface(
        modifier = modifier.clip(cardShape).then(interaction).testTag("add_profile_button"),
        shape = cardShape,
        color = Color.White.copy(alpha = 0.03f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier =
                    Modifier.size(92.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Ocean.copy(alpha = 0.12f))
                        .border(1.dp, Ocean.copy(alpha = 0.4f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = label,
                    tint = Ocean,
                    modifier = Modifier.size(36.dp),
                )
            }
            Text(
                text = label,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
        }
    }
}
