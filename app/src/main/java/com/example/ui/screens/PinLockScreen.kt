package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.util.I18n
import com.example.util.KhataStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Full-screen Bengali 4-digit PIN unlock screen shown when App Lock is active.
 */
@Composable
fun PinLockScreen(
    errorMessage: String?,
    onClearError: () -> Unit,
    onSubmitPin: (String) -> Unit,
    onBackMinimize: () -> Unit,
) {
    BackHandler(onBack = onBackMinimize)

    val bn = I18n.bn
    var enteredPin by remember { mutableStateOf("") }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            enteredPin = ""
            shakeTrigger++
            shakeOffset.snapTo(0f)
            val pattern = listOf(-18f, 18f, -14f, 14f, -8f, 8f, 0f)
            for (target in pattern) {
                shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 42))
            }
        }
    }

    LaunchedEffect(enteredPin) {
        if (enteredPin.length == 4) {
            delay(80L)
            onSubmitPin(enteredPin)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(RoyalNavy, DeepNavy, Color(0xFF0A192F))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Logo + lock badge
            Box(contentAlignment = Alignment.BottomEnd) {
                Surface(
                    shape = CircleShape,
                    color = NavyLight,
                    border = BorderStroke(2.dp, AmberGold.copy(alpha = 0.7f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.size(84.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo),
                        contentDescription = bn.appTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = AmberGold,
                    border = BorderStroke(2.dp, RoyalNavy),
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = bn.pinUnlockTitle,
                            tint = RoyalNavy,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = bn.appTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = AmberGold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = bn.pinUnlockSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(4.dp))

            // 4-dot PIN indicator
            PinDotsRow(
                filledCount = enteredPin.length,
                isError = !errorMessage.isNullOrBlank(),
                darkTheme = true,
                modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            )

            Box(
                modifier = Modifier.height(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFDA4AF),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("pin_unlock_error"),
                    )
                }
            }

            // Simple Numeric Keypad
            NumericPinKeypad(
                clearLabel = bn.pinClearKey,
                darkTheme = true,
                keySize = 72.dp,
                onDigit = { digit ->
                    if (enteredPin.length < 4) {
                        onClearError()
                        enteredPin += digit
                    }
                },
                onBackspace = {
                    if (enteredPin.isNotEmpty()) {
                        onClearError()
                        enteredPin = enteredPin.dropLast(1)
                    }
                },
                onClearAll = {
                    onClearError()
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
        if (enteredPin.length == 4) {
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
                .widthIn(max = 380.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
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

                PinDotsRow(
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
                    keySize = 60.dp,
                    onDigit = { digit ->
                        if (enteredPin.length < 4) {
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

@Composable
private fun PinDotsRow(
    filledCount: Int,
    isError: Boolean,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until 4) {
            val isFilled = i < filledCount
            val scale by animateFloatAsState(
                targetValue = if (isFilled) 1.18f else 1.0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "pin_dot_scale_$i",
            )
            val fillColor = when {
                isError -> RosePrimary
                isFilled && darkTheme -> AmberGold
                isFilled && !darkTheme -> RoyalNavy
                darkTheme -> Color.White.copy(alpha = 0.14f)
                else -> SlateSurfaceAlt
            }
            val borderColor = when {
                isError -> RosePrimary
                isFilled && darkTheme -> AmberGold
                isFilled && !darkTheme -> RoyalNavy
                darkTheme -> Color.White.copy(alpha = 0.45f)
                else -> SlateBorder
            }
            Surface(
                shape = CircleShape,
                color = fillColor,
                border = BorderStroke(2.dp, borderColor),
                modifier = Modifier
                    .size(20.dp)
                    .scale(scale),
            ) {}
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                fontSize = 24.sp,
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
