package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.auth.BiometricAuthHelper
import com.example.auth.BiometricOutcome
import com.example.data.entities.UserEntity
import com.example.domain.models.UserRole
import com.example.ui.theme.BrandYellow
import com.example.ui.theme.BrandYellowSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.ExpenseCoralSoft
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import com.example.utils.PasswordHasher
import com.example.utils.ShopSettingsState
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val strings = LocalAppStrings.current
    val scale = remember { Animatable(0.85f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = tween(500))
        alpha.animateTo(1f, animationSpec = tween(400))
        delay(800)
        onFinished()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BrandYellow, BrandYellowSoft, Color.White)
                )
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .scale(scale.value)
                .padding(32.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                shadowElevation = 8.dp,
                color = Color.White,
                modifier = Modifier.size(116.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_mr_shop_logo),
                    contentDescription = strings.appName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .clip(RoundedCornerShape(22.dp))
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.displayLarge,
                color = NavyInk,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.appTagline,
                style = MaterialTheme.typography.titleMedium,
                color = NavyInk.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(alpha.value)
            )
        }
    }
}

@Composable
fun LoginScreen(
    isOnline: Boolean,
    isLoading: Boolean,
    authErrorKey: String?,
    settings: ShopSettingsState,
    users: List<UserEntity>,
    onLogin: (String, String, Boolean) -> Unit,
    onGoogleLogin: (Activity) -> Unit,
    onBiometricLogin: (String) -> Unit,
    onPinLogin: (String, String) -> Unit,
    onBiometricInvalidated: (List<String>) -> Unit,
    onVerifyGmailForForgotPin: (Activity, String, (Result<String>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onResetPinAfterGmailVerify: (String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onClearError: () -> Unit,
    onToggleLanguage: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val fragmentActivity = activity as? FragmentActivity
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current

    val hardwareBiometricReady = remember { BiometricAuthHelper.canPrompt(context) }
    val bioEnrolledUsers = remember(users) {
        users.filter { it.isActive && it.biometricEnabled }
    }
    val pinConfiguredUsers = remember(users) {
        users.filter { it.isActive && it.pinHash.isNotBlank() }
    }
    val showPinOption = settings.pinLoginEnabled && pinConfiguredUsers.isNotEmpty()
    val showBiometricOption = settings.globalBiometricEnabled && hardwareBiometricReady && bioEnrolledUsers.isNotEmpty()

    var authMode by remember(showPinOption) { mutableStateOf(if (showPinOption) 1 else 0) } // 0 = Password, 1 = PIN
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var pinCode by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showForgotDialog by remember { mutableStateOf(false) }
    var showForgotPinDialog by remember { mutableStateOf(false) }
    var localBioError by remember { mutableStateOf<String?>(null) }

    var selectedBioUserUuid by remember(bioEnrolledUsers, settings.lastBiometricUserUuid) {
        mutableStateOf(
            bioEnrolledUsers.firstOrNull { it.uuid == settings.lastBiometricUserUuid }?.uuid
                ?: bioEnrolledUsers.firstOrNull()?.uuid
                ?: ""
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = BrandYellow,
            shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = if (isOnline) ProfitEmeraldSoft else ExpenseCoralSoft,
                        shape = CircleShape
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            if (!isOnline) {
                                Icon(
                                    imageVector = Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = ExpenseCoral,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = if (isOnline) strings.online else strings.offline,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOnline) ProfitEmerald else ExpenseCoral,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onToggleLanguage() }
                            .testTag("login_language_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = strings.languageLabel,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (language == AppLanguage.BANGLA) "English" else "বাংলা",
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(62.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_mr_shop_logo),
                            contentDescription = strings.appName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = NavyInk,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = strings.appTagline,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NavyInk.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(top = 175.dp, start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            ) {
                Column(modifier = Modifier.padding(22.dp)) {
                    Text(
                        text = strings.loginTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = strings.loginSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (showPinOption) {
                        Spacer(modifier = Modifier.height(12.dp))
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = authMode == 0,
                                onClick = { authMode = 0; onClearError() },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                            ) {
                                Text(strings.password)
                            }
                            SegmentedButton(
                                selected = authMode == 1,
                                onClick = { authMode = 1; onClearError() },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                modifier = Modifier.testTag("login_pin_tab")
                            ) {
                                Text(strings.pinLogin)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it
                            localBioError = null
                            onClearError()
                        },
                        label = { Text(strings.username) },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_username_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (authMode == 0 || !showPinOption) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                localBioError = null
                                onClearError()
                            },
                            label = { Text(strings.password) },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_password_input")
                        )
                    } else {
                        OutlinedTextField(
                            value = pinCode,
                            onValueChange = { input ->
                                if (input.length <= 8 && input.all { it.isDigit() }) {
                                    pinCode = input
                                    onClearError()
                                }
                            },
                            label = { Text(strings.pinCodeHint) },
                            leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_pin_input")
                        )
                    }

                    val displayedError = localBioError ?: authErrorKey?.let { key ->
                        when {
                            key == "ACCOUNT_DISABLED" -> strings.accountDisabled
                            key == "BIOMETRIC_CHANGED" || key == "BIOMETRIC_REVOKED" -> strings.biometricChangedMsg
                            key == "INVALID_PIN" -> strings.invalidCredentials
                            key == "GOOGLE_LOGIN_OFFLINE" -> strings.googleLoginOfflineMsg
                            key.startsWith("GOOGLE_LOGIN_FAILED") -> {
                                val detail = key.substringAfter(":", "").trim()
                                if (detail.isNotBlank()) "${strings.googleLoginFailedMsg} ($detail)"
                                else strings.googleLoginFailedMsg
                            }
                            else -> strings.invalidCredentials
                        }
                    }

                    if (!displayedError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = displayedError,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = {
                            if (authMode == 1 && showPinOption) {
                                onPinLogin(username, pinCode)
                            } else {
                                onLogin(username, password, hardwareBiometricReady)
                            }
                        },
                        enabled = !isLoading && (
                            if (authMode == 1 && showPinOption) {
                                pinCode.length in 4..8 && (pinConfiguredUsers.size <= 1 || username.isNotBlank() || pinCode.length >= 6)
                            } else {
                                username.isNotBlank() && password.isNotBlank()
                            }
                        ),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("login_submit_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = strings.signIn,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = strings.orContinueWith,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = {
                            localBioError = null
                            onClearError()
                            if (activity != null) {
                                onGoogleLogin(activity)
                            }
                        },
                        enabled = !isLoading && activity != null,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("login_google_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = PrimaryBlue,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        } else {
                            GoogleGMarkIcon(modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            text = strings.continueWithGoogle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = strings.gmailOnlyOnboardingHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (showBiometricOption && fragmentActivity != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        if (bioEnrolledUsers.size > 1) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                bioEnrolledUsers.forEach { bu ->
                                    FilterChip(
                                        selected = selectedBioUserUuid == bu.uuid,
                                        onClick = { selectedBioUserUuid = bu.uuid },
                                        label = { Text("@${bu.username}") }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        val targetBioUser = bioEnrolledUsers.firstOrNull { it.uuid == selectedBioUserUuid }
                            ?: bioEnrolledUsers.first()

                        OutlinedButton(
                            onClick = {
                                localBioError = null
                                BiometricAuthHelper.authenticate(
                                    activity = fragmentActivity,
                                    title = strings.fingerprintLogin,
                                    subtitle = "${targetBioUser.fullName} (@${targetBioUser.username})",
                                    negativeButtonText = strings.cancel
                                ) { outcome ->
                                    when (outcome) {
                                        BiometricOutcome.Success -> onBiometricLogin(targetBioUser.uuid)
                                        BiometricOutcome.BiometricChangedInvalidated -> {
                                            BiometricAuthHelper.recreateStrongKey()
                                            onBiometricInvalidated(bioEnrolledUsers.map { it.uuid })
                                        }
                                        is BiometricOutcome.CancelledOrFailed -> {
                                            localBioError = outcome.message
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("login_fingerprint_button")
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, tint = PrimaryBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${strings.fingerprintLogin} (@${targetBioUser.username})",
                                color = PrimaryBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (pinConfiguredUsers.isNotEmpty() || settings.firebaseConnectedEmail.isNotBlank()) {
                            TextButton(onClick = { showForgotPinDialog = true }) {
                                Text(strings.forgotPin, style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }
                        TextButton(onClick = { showForgotDialog = true }) {
                            Text(strings.forgotPassword, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Surface(
                        color = BrandYellowSoft,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (showPinOption) strings.pinUnlockHint else strings.gmailOnlyOnboardingHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = NavyInk,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = { Text(strings.forgotPassword, fontWeight = FontWeight.Bold) },
            text = { Text(strings.forgotPasswordHelp) },
            confirmButton = {
                TextButton(onClick = { showForgotDialog = false }) { Text(strings.close) }
            }
        )
    }

    if (showForgotPinDialog) {
        val matchedByInput = remember(username, users) {
            val clean = username.trim()
            if (clean.isBlank()) null
            else users.firstOrNull { it.username.equals(clean, ignoreCase = true) }
        }
        ForgotPinViaGmailDialog(
            targetUser = matchedByInput,
            users = users,
            connectedEmailHint = settings.firebaseConnectedEmail,
            activity = activity,
            isOnline = isOnline,
            onVerifyGmail = onVerifyGmailForForgotPin,
            onResetPin = onResetPinAfterGmailVerify,
            onDismiss = { showForgotPinDialog = false }
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun GoogleGMarkIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 215f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 140f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 42f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -5f,
            sweepAngle = 52f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.52f, size.height * 0.5f),
            end = Offset(size.width - inset, size.height * 0.5f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}

@Composable
fun BiometricOptInDialog(
    user: UserEntity,
    onEnable: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val strings = LocalAppStrings.current
    var errMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Fingerprint, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(36.dp)) },
        title = { Text(strings.biometricEnrollTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.biometricEnrollMsg)
                errMsg?.takeIf { it.isNotBlank() }?.let { msg ->
                    Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (activity == null) {
                        onDismiss()
                        return@Button
                    }
                    BiometricAuthHelper.authenticate(
                        activity = activity,
                        title = strings.biometricEnrollTitle,
                        subtitle = "${user.fullName} (@${user.username})",
                        negativeButtonText = strings.cancel
                    ) { outcome ->
                        when (outcome) {
                            BiometricOutcome.Success -> onEnable()
                            BiometricOutcome.BiometricChangedInvalidated -> {
                                BiometricAuthHelper.recreateStrongKey()
                                onEnable()
                            }
                            is BiometricOutcome.CancelledOrFailed -> errMsg = outcome.message
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text(strings.biometricEnableNow)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun SessionLockScreen(
    user: UserEntity,
    settings: ShopSettingsState,
    isOnline: Boolean = true,
    onBiometricUnlocked: () -> Unit,
    onUnlockWithPassword: (String, (Boolean) -> Unit) -> Unit,
    onUnlockWithPin: (String, (Boolean) -> Unit) -> Unit,
    onVerifyGmailForForgotPin: (Activity, String, (Result<String>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onResetPinAfterGmailVerify: (String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val strings = LocalAppStrings.current

    var password by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var usePinMode by remember { mutableStateOf(settings.pinLoginEnabled && user.pinHash.isNotBlank()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showForgotPinDialog by remember { mutableStateOf(false) }

    val canUseBio = settings.globalBiometricEnabled &&
        user.biometricEnabled &&
        BiometricAuthHelper.canPrompt(context)

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(strings.sessionLockedTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text("${user.fullName} (@${user.username})", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(strings.sessionLockedSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Spacer(modifier = Modifier.height(22.dp))

            if (canUseBio && activity != null) {
                Button(
                    onClick = {
                        errorMsg = null
                        BiometricAuthHelper.authenticate(
                            activity = activity,
                            title = strings.unlockWithFingerprint,
                            subtitle = "@${user.username}",
                            negativeButtonText = strings.cancel
                        ) { outcome ->
                            when (outcome) {
                                BiometricOutcome.Success -> onBiometricUnlocked()
                                BiometricOutcome.BiometricChangedInvalidated -> errorMsg = strings.biometricChangedMsg
                                is BiometricOutcome.CancelledOrFailed -> errorMsg = outcome.message
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.unlockWithFingerprint)
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            if (usePinMode && user.pinHash.isNotBlank()) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) { pin = it; errorMsg = null } },
                    label = { Text(strings.pinCodeHint) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        onUnlockWithPin(pin) { ok -> if (!ok) errorMsg = strings.invalidCredentials }
                    },
                    enabled = pin.length >= 4,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp)
                ) { Text(strings.pinLogin) }

                TextButton(onClick = { usePinMode = false; errorMsg = null }) {
                    Text(strings.unlockWithPassword)
                }
            } else {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; errorMsg = null },
                    label = { Text(strings.password) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        onUnlockWithPassword(password) { ok -> if (!ok) errorMsg = strings.invalidCredentials }
                    },
                    enabled = password.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp)
                ) { Text(strings.unlockWithPassword) }

                if (settings.pinLoginEnabled && user.pinHash.isNotBlank()) {
                    TextButton(onClick = { usePinMode = true; errorMsg = null }) {
                        Text(strings.pinLogin)
                    }
                }
            }

            errorMsg?.takeIf { it.isNotBlank() }?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
            }

            if (user.pinHash.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(onClick = { showForgotPinDialog = true }) {
                    Text(strings.forgotPin)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            TextButton(onClick = onLogout) {
                Text(strings.logout, color = ExpenseCoral)
            }
        }
    }

    if (showForgotPinDialog) {
        ForgotPinViaGmailDialog(
            targetUser = user,
            connectedEmailHint = settings.firebaseConnectedEmail,
            activity = activity,
            isOnline = isOnline,
            onVerifyGmail = onVerifyGmailForForgotPin,
            onResetPin = onResetPinAfterGmailVerify,
            onDismiss = { showForgotPinDialog = false }
        )
    }
}

@Composable
fun AdminAuthorizationDialog(
    title: String? = null,
    message: String? = null,
    users: List<UserEntity>,
    currentUser: UserEntity,
    onAuthorized: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val strings = LocalAppStrings.current

    val adminUsers = remember(users) {
        users.filter { it.isActive && UserRole.fromName(it.role) == UserRole.ADMINISTRATOR }
    }
    var adminPassword by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val canBioAdmin = UserRole.fromName(currentUser.role) == UserRole.ADMINISTRATOR &&
        currentUser.biometricEnabled &&
        BiometricAuthHelper.canPrompt(context)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title ?: strings.adminVerifyTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(message ?: strings.adminVerifyMsg, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = adminPassword,
                    onValueChange = { adminPassword = it; errorText = null },
                    label = { Text(strings.password) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (canBioAdmin && activity != null) {
                    OutlinedButton(
                        onClick = {
                            BiometricAuthHelper.authenticate(
                                activity = activity,
                                title = strings.adminVerifyTitle,
                                subtitle = "@${currentUser.username}",
                                negativeButtonText = strings.cancel
                            ) { outcome ->
                                when (outcome) {
                                    BiometricOutcome.Success -> onAuthorized()
                                    BiometricOutcome.BiometricChangedInvalidated -> errorText = strings.biometricChangedMsg
                                    is BiometricOutcome.CancelledOrFailed -> errorText = outcome.message
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.unlockWithFingerprint)
                    }
                }
                errorText?.takeIf { it.isNotBlank() }?.let { msg ->
                    Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val matched = adminUsers.any { PasswordHasher.verifyPassword(adminPassword, it.passwordHash) }
                    if (matched) onAuthorized() else errorText = strings.invalidCredentials
                },
                enabled = adminPassword.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text(strings.confirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun ForcePasswordChangeDialog(
    onUpdatePassword: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { /* Mandatory on first login */ },
        title = {
            Text(
                text = strings.forcePasswordChangeTitle,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.forcePasswordChangeMsg,
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        errorMsg = null
                    },
                    label = { Text(strings.newPassword) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("force_new_password_input")
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorMsg = null
                    },
                    label = { Text(strings.confirmPassword) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("force_confirm_password_input")
                )
                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        newPassword.length < 8 -> errorMsg = strings.passwordTooShort
                        newPassword == "ChangeMe123!" -> errorMsg = strings.passwordSameAsDefault
                        newPassword != confirmPassword -> errorMsg = strings.passwordMismatch
                        else -> onUpdatePassword(newPassword)
                    }
                },
                modifier = Modifier.testTag("force_update_password_button")
            ) {
                Text(strings.updatePassword)
            }
        }
    )
}

@Composable
fun MandatoryPinSetupDialog(
    user: UserEntity,
    onSetPin: (String, (Result<Unit>) -> Unit) -> Unit,
    onLogout: () -> Unit
) {
    val strings = LocalAppStrings.current
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { /* Mandatory PIN setup after first login */ },
        icon = {
            Icon(
                imageVector = Icons.Default.Pin,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Text(
                text = strings.mandatoryPinTitle,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${user.fullName} (@${user.username})\n${strings.mandatoryPinSubtitle}",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        if (input.length <= 8 && input.all(Char::isDigit)) {
                            pin = input
                            errorMsg = null
                        }
                    },
                    label = { Text(strings.pinCodeHint) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mandatory_pin_input")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { input ->
                        if (input.length <= 8 && input.all(Char::isDigit)) {
                            confirmPin = input
                            errorMsg = null
                        }
                    },
                    label = { Text(strings.confirmPinLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mandatory_confirm_pin_input")
                )
                errorMsg?.takeIf { it.isNotBlank() }?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = pin.trim()
                    when {
                        !PasswordHasher.isValidPinFormat(clean) -> errorMsg = strings.pinLengthError
                        clean != confirmPin.trim() -> errorMsg = strings.pinMismatchError
                        else -> {
                            isSaving = true
                            onSetPin(clean) { res ->
                                isSaving = false
                                res.onFailure { err ->
                                    errorMsg = err.message ?: strings.pinLengthError
                                }
                            }
                        }
                    }
                },
                enabled = !isSaving && pin.isNotBlank() && confirmPin.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.testTag("mandatory_pin_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onLogout, enabled = !isSaving) {
                Text(strings.logout, color = ExpenseCoral)
            }
        }
    )
}

@Composable
fun ForgotPinViaGmailDialog(
    targetUser: UserEntity?,
    users: List<UserEntity> = emptyList(),
    connectedEmailHint: String = "",
    activity: Activity?,
    isOnline: Boolean,
    onVerifyGmail: (Activity, String, (Result<String>) -> Unit) -> Unit,
    onResetPin: (String, String, (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var verifiedEmail by remember { mutableStateOf<String?>(null) }
    var resolvedUser by remember(targetUser) { mutableStateOf(targetUser) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isWorking by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val expectedEmail = remember(targetUser, connectedEmailHint) {
        when {
            targetUser != null && targetUser.username.contains("@") -> targetUser.username.trim()
            connectedEmailHint.contains("@") -> connectedEmailHint.trim()
            else -> ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Pin,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (verifiedEmail == null) strings.forgotPin else strings.setNewPinTitle,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (verifiedEmail == null) {
                    Text(
                        text = strings.forgotPinSubtitle,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (expectedEmail.isNotBlank()) {
                        Surface(
                            color = BrandYellowSoft,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = expectedEmail,
                                style = MaterialTheme.typography.labelMedium,
                                color = NavyInk,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    if (!isOnline) {
                        Text(
                            text = strings.googleLoginOfflineMsg,
                            color = ExpenseCoral,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    Surface(
                        color = ProfitEmeraldSoft,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Gmail: $verifiedEmail",
                            style = MaterialTheme.typography.labelMedium,
                            color = ProfitEmerald,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { input ->
                            if (input.length <= 8 && input.all(Char::isDigit)) {
                                newPin = input
                                errorMsg = null
                            }
                        },
                        label = { Text(strings.pinCodeHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { input ->
                            if (input.length <= 8 && input.all(Char::isDigit)) {
                                confirmPin = input
                                errorMsg = null
                            }
                        },
                        label = { Text(strings.confirmPinLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                errorMsg?.takeIf { it.isNotBlank() }?.let { msg ->
                    Text(
                        text = msg,
                        color = ExpenseCoral,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            if (verifiedEmail == null) {
                Button(
                    onClick = {
                        if (activity == null) {
                            errorMsg = strings.googleLoginFailedMsg
                            return@Button
                        }
                        isWorking = true
                        errorMsg = null
                        onVerifyGmail(activity, expectedEmail) { res ->
                            isWorking = false
                            res.onSuccess { email ->
                                val cleanEmail = email.trim().lowercase()
                                val foundUser = resolvedUser
                                    ?: users.firstOrNull { it.isActive && it.username.trim().lowercase() == cleanEmail }
                                    ?: users.firstOrNull {
                                        it.isActive &&
                                            cleanEmail.isNotBlank() &&
                                            cleanEmail == connectedEmailHint.trim().lowercase() &&
                                            UserRole.fromName(it.role) == UserRole.ADMINISTRATOR
                                    }
                                    ?: if (connectedEmailHint.isBlank() && users.none { it.isActive && it.username.contains("@") }) {
                                        users.firstOrNull { it.isActive && UserRole.fromName(it.role) == UserRole.ADMINISTRATOR }
                                    } else {
                                        null
                                    }
                                if (foundUser == null) {
                                    errorMsg = strings.invalidCredentials
                                } else {
                                    resolvedUser = foundUser
                                    verifiedEmail = email
                                }
                            }.onFailure { err ->
                                errorMsg = err.message ?: strings.googleLoginFailedMsg
                            }
                        }
                    },
                    enabled = isOnline && !isWorking && activity != null,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(strings.verifyWithGmail)
                }
            } else {
                Button(
                    onClick = {
                        val userToReset = resolvedUser
                        val clean = newPin.trim()
                        when {
                            userToReset == null -> errorMsg = strings.invalidCredentials
                            !PasswordHasher.isValidPinFormat(clean) -> errorMsg = strings.pinLengthError
                            clean != confirmPin.trim() -> errorMsg = strings.pinMismatchError
                            else -> {
                                isWorking = true
                                errorMsg = null
                                onResetPin(userToReset.uuid, clean) { res ->
                                    isWorking = false
                                    res.onSuccess { onDismiss() }
                                        .onFailure { err -> errorMsg = err.message ?: strings.pinLengthError }
                                }
                            }
                        }
                    },
                    enabled = !isWorking && newPin.isNotBlank() && confirmPin.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text(strings.confirm)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isWorking) {
                Text(strings.cancel)
            }
        }
    )
}
