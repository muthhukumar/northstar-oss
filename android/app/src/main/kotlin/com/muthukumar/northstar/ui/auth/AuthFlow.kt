package com.muthukumar.northstar.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.data.AuthError
import com.muthukumar.northstar.design.components.NorthStarGlyph
import com.muthukumar.northstar.design.components.NsBanner
import com.muthukumar.northstar.design.components.NsBannerKind
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsTextField
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import kotlinx.coroutines.launch

private enum class AuthStep { SignIn, Create, Reset }

/** A1–A3: sign in, create account, reset password. Email + password only. */
@Composable
fun AuthFlow(model: AppModel) {
    var step by remember { mutableStateOf(AuthStep.SignIn) }
    var email by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().background(Ns.colors.canvas).statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(56.dp))
        NorthStarGlyph(size = 40.dp)
        Spacer(Modifier.height(12.dp))
        Text("northstar", style = Ns.type.title2, color = Ns.colors.text)
        Text("Know what's next.", style = Ns.type.callout, color = Ns.colors.textSecondary)
        Spacer(Modifier.height(40.dp))
        AnimatedContent(step, transitionSpec = {
            val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
            (slideInHorizontally { it / 6 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 * dir } + fadeOut())
        }, label = "auth", modifier = Modifier.widthIn(max = 420.dp)) { s ->
            when (s) {
                AuthStep.SignIn -> SignIn(model, email, { email = it }, { step = AuthStep.Create }, { step = AuthStep.Reset })
                AuthStep.Create -> Create(model, email, { email = it }) { step = AuthStep.SignIn }
                AuthStep.Reset -> Reset(model, email, { email = it }) { step = AuthStep.SignIn }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SignIn(model: AppModel, email: String, onEmail: (String) -> Unit, onCreate: () -> Unit, onReset: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AuthError?>(null) }
    var show by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = rememberNsHaptics()
    val submit = {
        if (!busy) {
            busy = true; error = null
            scope.launch {
                try { model.auth.signIn(email, password) } catch (e: AuthError) { error = e; haptics.reject() } catch (e: Exception) { error = AuthError(e.message ?: "Couldn't sign in."); haptics.reject() }
                busy = false
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        error?.takeIf { it.field == AuthError.Field.None }?.let { NsBanner(it.message ?: "", kind = NsBannerKind.Danger, icon = NsIcons.TriangleAlert) }
        NsTextField(email, onEmail, label = "Email", placeholder = "you@example.com", keyboardType = KeyboardType.Email,
            error = error?.takeIf { it.field == AuthError.Field.Email }?.message)
        NsTextField(password, { password = it }, label = "Password", password = !show, imeAction = ImeAction.Go, onIme = submit,
            error = error?.takeIf { it.field == AuthError.Field.Password }?.message,
            trailing = { NsIconButton(if (show) NsIcons.EyeOff else NsIcons.Eye, if (show) "Hide password" else "Show password", { show = !show }) })
        NsButton("Sign in", submit, Modifier.fillMaxWidth(), loading = busy, enabled = email.isNotBlank() && password.isNotEmpty())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            NsButton("Forgot password?", onReset, kind = NsButtonKind.Ghost, small = true)
            NsButton("Create account", onCreate, kind = NsButtonKind.Ghost, small = true)
        }
    }
}

@Composable
private fun Create(model: AppModel, email: String, onEmail: (String) -> Unit, onBack: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AuthError?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = rememberNsHaptics()
    val tooShort = password.isNotEmpty() && password.length < 8
    val submit = {
        if (!busy && password.length >= 8) {
            busy = true; error = null
            scope.launch {
                try { model.updateSettingsNow { it.copy(onboarded = false) }; model.auth.createAccount(email, password) } catch (e: AuthError) { error = e; haptics.reject() } catch (e: Exception) { error = AuthError(e.message ?: "Couldn't create the account."); haptics.reject() }
                busy = false
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Create your account", style = Ns.type.title3, color = Ns.colors.text)
        error?.takeIf { it.field == AuthError.Field.None }?.let { NsBanner(it.message ?: "", kind = NsBannerKind.Danger, icon = NsIcons.TriangleAlert) }
        NsTextField(email, onEmail, label = "Email", placeholder = "you@example.com", keyboardType = KeyboardType.Email,
            error = error?.takeIf { it.field == AuthError.Field.Email }?.message)
        NsTextField(password, { password = it }, label = "Password", password = true, imeAction = ImeAction.Go, onIme = submit,
            help = "At least 8 characters", error = error?.takeIf { it.field == AuthError.Field.Password }?.message ?: if (tooShort) "At least 8 characters" else null)
        NsButton("Create account", submit, Modifier.fillMaxWidth(), loading = busy, enabled = email.isNotBlank() && password.length >= 8)
        NsButton("I already have an account", onBack, Modifier.fillMaxWidth(), kind = NsButtonKind.Ghost, small = true)
    }
}

@Composable
private fun Reset(model: AppModel, email: String, onEmail: (String) -> Unit, onBack: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Reset your password", style = Ns.type.title3, color = Ns.colors.text)
        Text("We'll email you a link to choose a new one.", style = Ns.type.callout, color = Ns.colors.textSecondary)
        if (sent) NsBanner("Check $email for the link. It can take a minute.", kind = NsBannerKind.Info, icon = NsIcons.Mail)
        NsTextField(email, onEmail, label = "Email", keyboardType = KeyboardType.Email, imeAction = ImeAction.Go, error = error)
        NsButton(if (sent) "Send again" else "Send link", {
            busy = true; error = null
            scope.launch {
                try { model.auth.sendReset(email); sent = true } catch (e: Exception) { error = e.message }
                busy = false
            }
        }, Modifier.fillMaxWidth(), loading = busy, enabled = email.isNotBlank())
        NsButton("Back to sign in", onBack, Modifier.fillMaxWidth(), kind = NsButtonKind.Ghost, small = true)
    }
}
