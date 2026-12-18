// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun LoginForm(
    m: PhoneModel,
    provider: String = "AniWorld",
    submit: (String, CharArray) -> Unit = m::login,
) {
    val username = remember { TextFieldState() }
    val password = remember { TextFieldState() }
    val isBusy = m.actionBusy
    val onLogin = {
        val secret = CharArray(password.text.length) { password.text[it] }
        password.clearText()
        submit(username.text.toString(), secret)
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tvUi) Image(painterResource(R.drawable.brand_emblem), "CINEKANO", Modifier.size(132.dp))
        else PhoneBrandLogo(wide = false, modifier = Modifier.size(132.dp))
        Text(provider, style = MaterialTheme.typography.headlineSmall)
        var isPasswordVisible by remember { mutableStateOf(false) }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0A0A)),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                LoginTextInput("login-email") { fieldModifier, showKeyboard ->
                    OutlinedTextField(
                        state = username,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            showKeyboardOnFocus = showKeyboard,
                        ),
                        label = { Text(m.tr("E-Mail-Adresse", "Email address")) },
                        leadingIcon = {
                            Icon(imageVector = Icons.Rounded.Person, contentDescription = null)
                        },
                        modifier = fieldModifier,
                        enabled = !isBusy,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(),
                    )
                }

                LoginTextInput("login-password") { fieldModifier, showKeyboard ->
                    OutlinedSecureTextField(
                        state = password,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            showKeyboardOnFocus = showKeyboard,
                        ),
                        label = { Text(m.tr("Passwort", "Password")) },
                        leadingIcon = {
                            Icon(imageVector = Icons.Rounded.Lock, contentDescription = null)
                        },
                        textObfuscationMode =
                            if (isPasswordVisible) TextObfuscationMode.Visible
                            else TextObfuscationMode.Hidden,
                        trailingIcon = {
                            IconButton(
                                onClick = { isPasswordVisible = !isPasswordVisible },
                                modifier = Modifier.tvFocus(CircleShape),
                            ) {
                                Icon(
                                    imageVector =
                                        if (isPasswordVisible) Icons.Rounded.VisibilityOff
                                        else Icons.Rounded.Visibility,
                                    contentDescription =
                                        if (isPasswordVisible) m.tr("Passwort verbergen", "Hide password")
                                        else m.tr("Passwort zeigen", "Show password"),
                                )
                            }
                        },
                        modifier = fieldModifier,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(),
                    )
                }
                m.loginFailure?.let { message ->
                    Text(message, Modifier.testTag("login-error"), color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = onLogin,
                    enabled = !isBusy && username.text.isNotBlank() && password.text.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(50.dp).tvFocus(RoundedCornerShape(14.dp)),
                    shape = RoundedCornerShape(14.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = Ocean,
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF1E1E1E),
                            disabledContentColor = Color.White.copy(alpha = 0.4f),
                        ),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(m.tr("Anmelden", "Sign in"))
                    }
                }

                Text(
                    m.tr(
                        "Deine Sitzung wird verschlüsselt auf diesem Gerät gespeichert.",
                        "Your session is encrypted on this device.",
                    ),
                    fontSize = 12.sp,
                    color = Muted,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LoginTextInput(
    tag: String,
    width: Modifier = Modifier.fillMaxWidth(),
    field: @Composable (Modifier, Boolean) -> Unit,
) {
    val tv = tvUi
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    val openKeyboard = !tv || editing

    // Attach a fresh text input target on OK so the IME has a new input session.
    key(openKeyboard) {
        var focused by remember { mutableStateOf(false) }
        val modifier = width.testTag(tag)
            .bringIntoViewRequester(bringIntoView)
            .focusRequester(requester)
            .onFocusChanged { state ->
                if (state.isFocused) scope.launch { bringIntoView.bringIntoView() }
                if (tv && openKeyboard && focused && !state.isFocused) {
                    editing = false
                    keyboard?.hide()
                }
                focused = state.isFocused
            }
            .then(if (tv) Modifier.onPreviewKeyEvent { event ->
                if (!focused) return@onPreviewKeyEvent false
                if (event.key.isTvConfirmKey) {
                    if (event.type == KeyEventType.KeyUp && !event.nativeKeyEvent.isCanceled) {
                        if (openKeyboard) keyboard?.show() else editing = true
                    }
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> focus.moveFocus(FocusDirection.Up)
                    Key.DirectionDown -> focus.moveFocus(FocusDirection.Down)
                    else -> false
                }
            } else Modifier)
        field(modifier, openKeyboard)
        if (tv && openKeyboard) {
            LaunchedEffect(Unit) {
                requester.requestFocus()
                withFrameNanos { }
                if (focused) keyboard?.show()
            }
        }
    }
}

@Composable
internal fun ConfirmedTextInput(
    tag: String,
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    field: @Composable (Modifier, () -> Unit) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    if (!tvUi) {
        field(modifier.testTag(tag)) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
        return
    }

    var editing by remember { mutableStateOf(false) }
    var restoreFocus by remember { mutableStateOf(false) }
    var editorFocused by remember { mutableStateOf(false) }
    var sawKeyboard by remember { mutableStateOf(false) }
    val restingFocus = remember { FocusRequester() }
    val editingFocus = remember { FocusRequester() }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    fun finishEditing(restore: Boolean) {
        keyboard?.hide()
        editorFocused = false
        sawKeyboard = false
        restoreFocus = restore
        editing = false
    }

    LaunchedEffect(editing) {
        withFrameNanos { }
        if (editing) {
            editingFocus.requestFocus()
            withFrameNanos { }
            if (editorFocused) keyboard?.show()
        } else if (restoreFocus) {
            restingFocus.requestFocus()
            restoreFocus = false
        }
    }
    LaunchedEffect(editing, keyboardVisible) {
        if (editing && keyboardVisible) sawKeyboard = true
        if (editing && !keyboardVisible && sawKeyboard) finishEditing(restore = true)
    }
    BackHandler(enabled = editing) { finishEditing(restore = true) }

    if (editing) {
        field(
            modifier.testTag(tag).focusRequester(editingFocus).onFocusChanged {
                if (editorFocused && !it.isFocused) finishEditing(restore = false)
                editorFocused = it.isFocused
            },
        ) { finishEditing(restore = true) }
    } else {
        val shape = RoundedCornerShape(14.dp)
        Surface(
            modifier = modifier.testTag(tag).focusRequester(restingFocus)
                .tvFocus(shape).tvFocusAction { editing = true },
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(Modifier.heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 7.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
                Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
