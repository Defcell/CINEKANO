// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package de.defcell.cinekano

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.relocation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import de.defcell.cinekano.core.Models.*
import kotlin.math.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LoginForm(m: PhoneModel) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val isLoading = m.actionBusy
    val isBusy = isLoading
    val onLogin = {
        val secret = password.toCharArray()
        password = ""
        m.login(username, secret)
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tvUi) Image(painterResource(R.drawable.brand_emblem), "CINEKANO", Modifier.size(132.dp))
        else PhoneBrandLogo(wide = false, modifier = Modifier.size(132.dp))
        Text("AniWorld", style = MaterialTheme.typography.headlineSmall)
        val usernameBringIntoView = remember { BringIntoViewRequester() }
        val passwordBringIntoView = remember { BringIntoViewRequester() }
        var isPasswordVisible by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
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
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    label = { Text(m.tr("E-Mail-Adresse", "Email address")) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Person, contentDescription = null)
                    },
                    modifier =
                        Modifier.fillMaxWidth()
                            .testTag("login-email")
                            .bringIntoViewRequester(usernameBringIntoView)
                            .onFocusEvent { state ->
                                if (state.isFocused) {
                                    scope.launch { usernameBringIntoView.bringIntoView() }
                                }
                            },
                    enabled = !isBusy,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(),
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    label = { Text(m.tr("Passwort", "Password")) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Lock, contentDescription = null)
                    },
                    visualTransformation =
                        if (isPasswordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                    trailingIcon = {
                        IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                            Icon(
                                imageVector =
                                    if (isPasswordVisible) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                contentDescription =
                                    if (isPasswordVisible) {
                                        m.tr("Passwort verbergen", "Hide password")
                                    } else {
                                        m.tr("Passwort zeigen", "Show password")
                                    },
                            )
                        }
                    },
                    modifier =
                        Modifier.fillMaxWidth()
                            .testTag("login-password")
                            .bringIntoViewRequester(passwordBringIntoView)
                            .onFocusEvent { state ->
                                if (state.isFocused) {
                                    scope.launch { passwordBringIntoView.bringIntoView() }
                                }
                            },
                    enabled = !isBusy,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(),
                )
                Button(
                    onClick = onLogin,
                    enabled = !isBusy && username.isNotBlank() && password.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = Ocean,
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF1E1E1E),
                            disabledContentColor = Color.White.copy(alpha = 0.4f),
                        ),
                ) {
                    if (isLoading) {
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
