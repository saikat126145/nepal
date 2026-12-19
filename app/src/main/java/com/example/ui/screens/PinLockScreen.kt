package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.AmberGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.NavyLight
import com.example.ui.theme.RosePrimary
import com.example.ui.theme.RoyalNavy
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.util.KhataStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * RailOne-inspired login screen featuring:
 * - Prominent app logo and title at the top
 * - Greeting + 6 separate square mPIN input boxes
 * - Side-by-side "Forgot Password?" and "Reset mPIN?" buttons
 * - Divider ("Or login using biometric")
 * - ONLY the Fingerprint icon (NO Face Lock) alongside a rounded "Login" button
 * - Compact on-screen numeric keypad
 */
@Composable
fun PinLockScreen(
    strings: KhataStrings,
    errorMessage: String?,
    fingerprintEnabled: Boolean,
    signedInEmail: String,
    hasRecoverySet: Boolean,
    recoveryQuestion: String,
    isResettingPinAfterRecovery: Boolean,
    onClearError: () -> Unit,
    onSubmitPin: (String) -> Unit,
    onFingerprintClick: () -> Unit,
    onVerifyViaGoogle: () -> Unit,
    onVerifyRecoveryAnswer: suspend (String) -> Boolean,
    onRecoveryVerified: () -> Unit,
    onCompleteRecoveryPinReset: (String) -> Unit,
    onCancelRecoveryPinReset: () -> Unit,
    onBackMinimize: () -> Unit,
) {
    BackHandler(onBack = onBackMinimize)

    var enteredPin by remember { mutableStateOf("") }
    var localHint by remember { mutableStateOf<String?>(null) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }

    val activeError = errorMessage ?: localHint

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            enteredPin = ""
            shakeOffset.snapTo(0f)
            val pattern = listOf(-16f, 16f, -12f, 12f, -6f, 6f, 0f)
            for (target in pattern) {
                shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 40))
            }
        }
    }

    LaunchedEffect(enteredPin) {
        if (enteredPin.length == 6) {
            delay(100L)
            localHint = null
            onSubmitPin(enteredPin)
        }
    }

    if (showRecoveryDialog) {
        ForgotPasswordRecoveryDialog(
            strings = strings,
            signedInEmail = signedInEmail,
            hasRecoverySet = hasRecoverySet,
            recoveryQuestion = recoveryQuestion,
            onVerifyViaGoogle = onVerifyViaGoogle,
            onVerifyRecoveryAnswer = onVerifyRecoveryAnswer,
            onRecoveryVerified = onRecoveryVerified,
            onDismiss = { showRecoveryDialog = false },
        )
    }

    if (isResettingPinAfterRecovery) {
        PinSetupDialog(
            mode = PinSetupMode.SET_NEW,
            strings = strings,
            onVerifyCurrentPin = { true },
            onPinConfirmed = onCompleteRecoveryPinReset,
            onDismiss = onCancelRecoveryPinReset,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(RoyalNavy, DeepNavy, Color(0xFF0A192F))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top Branding: Prominent Logo + App Name
            Surface(
                shape = CircleShape,
                color = NavyLight,
                border = BorderStroke(2.5.dp, AmberGold.copy(alpha = 0.85f)),
                shadowElevation = 8.dp,
                modifier = Modifier.size(72.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo),
                    contentDescription = strings.appTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = strings.appTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = AmberGold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = strings.pinUnlockTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = strings.pinUnlockSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                )
            }

            // 6 Separate Square mPIN Input Boxes
            MpinSquareBoxesRow(
                filledCount = enteredPin.length,
                isError = !activeError.isNullOrBlank(),
                darkTheme = true,
                modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            )

            Box(
                modifier = Modifier.defaultMinSize(minHeight = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(visible = !activeError.isNullOrBlank()) {
                    Text(
                        text = activeError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFDA4AF),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("pin_unlock_error"),
                    )
                }
            }

            // Two buttons side-by-side: Forgot Password? | Reset mPIN?
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { showRecoveryDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("forgot_password_button"),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = strings.forgotPasswordButton,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = AmberGold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(Color.White.copy(alpha = 0.25f))
                )
                TextButton(
                    onClick = { showRecoveryDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("reset_mpin_button"),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = strings.resetMpinButton,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Divider line: "Or login using biometric"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = Color.White.copy(alpha = 0.25f),
                )
                Text(
                    text = strings.biometricDivider,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = Color.White.copy(alpha = 0.25f),
                )
            }

            // ONLY Fingerprint icon (NO Face Lock) + rounded Login button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                if (fingerprintEnabled) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.5.dp, AmberGold.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onFingerprintClick)
                            .testTag("fingerprint_login_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = strings.fingerprintPromptTitle,
                                tint = AmberGold,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (enteredPin.length == 6) {
                            localHint = null
                            onSubmitPin(enteredPin)
                        } else {
                            localHint = strings.toastPinIncomplete
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("login_submit_button"),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberGold,
                        contentColor = RoyalNavy,
                    ),
                ) {
                    Text(
                        text = strings.loginButton,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            // Compact Numeric Keypad
            NumericPinKeypad(
                clearLabel = strings.pinClearKey,
                darkTheme = true,
                keySize = 62.dp,
                onDigit = { digit ->
                    if (enteredPin.length < 6) {
                        onClearError()
                        localHint = null
                        enteredPin += digit
                    }
                },
                onBackspace = {
                    if (enteredPin.isNotEmpty()) {
                        onClearError()
                        localHint = null
                        enteredPin = enteredPin.dropLast(1)
                    }
                },
                onClearAll = {
                    onClearError()
                    localHint = null
                    enteredPin = ""
                },
            )
        }
    }
}

enum class PinSetupMode {
    SET_NEW,
    CHANGE_EXISTING,
}

private enum class PinSetupStage {
    VERIFY_CURRENT,
    ENTER_NEW,
    CONFIRM_NEW,
}

@Composable
fun PinSetupDialog(
    mode: PinSetupMode,
    strings: KhataStrings,
    onVerifyCurrentPin: suspend (String) -> Boolean,
    onPinConfirmed: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var stage by remember {
        mutableStateOf(
            if (mode == PinSetupMode.CHANGE_EXISTING) PinSetupStage.VERIFY_CURRENT
            else PinSetupStage.ENTER_NEW
        )
    }
    var enteredPin by remember { mutableStateOf("") }
    var draftNewPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val titleText = when (stage) {
        PinSetupStage.VERIFY_CURRENT -> strings.pinEnterCurrentTitle
        PinSetupStage.ENTER_NEW -> strings.pinEnterNewTitle
        PinSetupStage.CONFIRM_NEW -> strings.pinConfirmNewTitle
    }

    LaunchedEffect(enteredPin, stage) {
        if (enteredPin.length == 6) {
            delay(80L)
            when (stage) {
                PinSetupStage.VERIFY_CURRENT -> {
                    scope.launch {
                        val valid = onVerifyCurrentPin(enteredPin)
                        if (valid) {
                            enteredPin = ""
                            errorMsg = null
                            stage = PinSetupStage.ENTER_NEW
                        } else {
                            enteredPin = ""
                            errorMsg = strings.pinWrongError
                        }
                    }
                }
                PinSetupStage.ENTER_NEW -> {
                    draftNewPin = enteredPin
                    enteredPin = ""
                    errorMsg = null
                    stage = PinSetupStage.CONFIRM_NEW
                }
                PinSetupStage.CONFIRM_NEW -> {
                    if (enteredPin == draftNewPin) {
                        val finalPin = enteredPin
                        enteredPin = ""
                        errorMsg = null
                        onPinConfirmed(finalPin)
                    } else {
                        enteredPin = ""
                        draftNewPin = ""
                        errorMsg = strings.pinMismatchError
                        stage = PinSetupStage.ENTER_NEW
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 390.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = RoyalNavy,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = strings.appLockSection,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = RoyalNavy,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("pin_setup_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.cancel,
                            tint = SlateTextSecondary,
                        )
                    }
                }

                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = SlateTextPrimary,
                    textAlign = TextAlign.Center,
                )

                MpinSquareBoxesRow(
                    filledCount = enteredPin.length,
                    isError = !errorMsg.isNullOrBlank(),
                    darkTheme = false,
                )

                Box(
                    modifier = Modifier.height(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = RosePrimary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                NumericPinKeypad(
                    clearLabel = strings.pinClearKey,
                    darkTheme = false,
                    keySize = 58.dp,
                    onDigit = { digit ->
                        if (enteredPin.length < 6) {
                            errorMsg = null
                            enteredPin += digit
                        }
                    },
                    onBackspace = {
                        if (enteredPin.isNotEmpty()) {
                            errorMsg = null
                            enteredPin = enteredPin.dropLast(1)
                        }
                    },
                    onClearAll = {
                        errorMsg = null
                        enteredPin = ""
                    },
                )

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(strings.cancel, color = SlateTextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * 6 separate square input boxes for entering the 6-digit mPIN.
 */
@Composable
private fun MpinSquareBoxesRow(
    filledCount: Int,
    isError: Boolean,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until 6) {
            val isFilled = i < filledCount
            val isCurrent = i == filledCount && filledCount < 6
            val scale by animateFloatAsState(
                targetValue = if (isFilled) 1.05f else 1.0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "mpin_box_scale_$i",
            )
            val bgColor = when {
                isError && darkTheme -> RosePrimary.copy(alpha = 0.22f)
                isError -> RosePrimary.copy(alpha = 0.12f)
                isFilled && darkTheme -> AmberGold.copy(alpha = 0.18f)
                isFilled -> RoyalNavy.copy(alpha = 0.08f)
                darkTheme -> Color.White.copy(alpha = 0.08f)
                else -> SlateSurfaceAlt
            }
            val borderColor = when {
                isError -> RosePrimary
                isCurrent && darkTheme -> AmberGold
                isFilled && darkTheme -> AmberGold
                isCurrent || isFilled -> RoyalNavy
                darkTheme -> Color.White.copy(alpha = 0.35f)
                else -> SlateBorder
            }
            val borderWidth = if (isCurrent || isError) 2.dp else 1.5.dp

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bgColor,
                border = BorderStroke(borderWidth, borderColor),
                modifier = Modifier
                    .size(46.dp)
                    .scale(scale)
                    .testTag("mpin_box_$i"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isFilled) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (darkTheme) AmberGold else RoyalNavy)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NumericPinKeypad(
    clearLabel: String,
    darkTheme: Boolean,
    keySize: Dp,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (row in rows) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (digit in row) {
                    PinDigitKey(
                        label = digit,
                        darkTheme = darkTheme,
                        keySize = keySize,
                        onClick = { onDigit(digit) },
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PinActionKey(
                label = clearLabel,
                darkTheme = darkTheme,
                keySize = keySize,
                testTag = "pin_key_clear",
                onClick = onClearAll,
            )
            PinDigitKey(
                label = "0",
                darkTheme = darkTheme,
                keySize = keySize,
                onClick = { onDigit("0") },
            )
            Surface(
                shape = CircleShape,
                color = if (darkTheme) Color.White.copy(alpha = 0.10f) else SlateSurfaceAlt,
                border = BorderStroke(
                    1.dp,
                    if (darkTheme) Color.White.copy(alpha = 0.22f) else SlateBorder,
                ),
                modifier = Modifier
                    .size(keySize)
                    .clip(CircleShape)
                    .clickable(onClick = onBackspace)
                    .testTag("pin_key_backspace"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace",
                        tint = if (darkTheme) AmberGold else RoyalNavy,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PinDigitKey(
    label: String,
    darkTheme: Boolean,
    keySize: Dp,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (darkTheme) Color.White.copy(alpha = 0.14f) else SlateSurfaceAlt,
        border = BorderStroke(
            1.dp,
            if (darkTheme) Color.White.copy(alpha = 0.28f) else SlateBorder,
        ),
        shadowElevation = if (darkTheme) 0.dp else 1.dp,
        modifier = Modifier
            .size(keySize)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("pin_key_$label"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = if (darkTheme) Color.White else RoyalNavy,
            )
        }
    }
}

@Composable
private fun PinActionKey(
    label: String,
    darkTheme: Boolean,
    keySize: Dp,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (darkTheme) Color.White.copy(alpha = 0.10f) else SlateSurfaceAlt,
        border = BorderStroke(
            1.dp,
            if (darkTheme) Color.White.copy(alpha = 0.22f) else SlateBorder,
        ),
        modifier = Modifier
            .size(keySize)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (darkTheme) AmberGold else RoyalNavy,
            )
        }
    }
}
