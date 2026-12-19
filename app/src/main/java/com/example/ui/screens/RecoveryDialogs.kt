package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BlueBorder
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSurface
import com.example.ui.theme.RosePrimary
import com.example.ui.theme.RoyalNavy
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.util.KhataStrings
import kotlinx.coroutines.launch

/**
 * Identity verification modal for Forgot Password / Reset mPIN.
 * Strictly requires either:
 * 1) Matching connected Google Sign-In account via Chrome Custom Tabs OAuth, OR
 * 2) Matching local salted SHA-256 recovery answer / code configured in Settings.
 * Ledger data and backups are never deleted.
 */
@Composable
fun ForgotPasswordRecoveryDialog(
    strings: KhataStrings,
    signedInEmail: String,
    hasRecoverySet: Boolean,
    recoveryQuestion: String,
    onVerifyViaGoogle: () -> Unit,
    onVerifyRecoveryAnswer: suspend (String) -> Boolean,
    onRecoveryVerified: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hasGoogle = signedInEmail.isNotBlank()
    var showAnswerField by remember { mutableStateOf(hasRecoverySet && !hasGoogle) }
    var answerInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 400.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockReset,
                            contentDescription = null,
                            tint = RoyalNavy,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = strings.recoveryModalTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = RoyalNavy,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("recovery_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.cancel,
                            tint = SlateTextSecondary,
                        )
                    }
                }

                Text(
                    text = strings.recoveryModalSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                )

                if (!hasGoogle && !hasRecoverySet) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                    ) {
                        Text(
                            text = strings.recoveryNoMethodHint,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    if (hasGoogle) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BlueSurface,
                            border = BorderStroke(1.dp, BlueBorder),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "${strings.signedInAs} $signedInEmail",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RoyalNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onVerifyViaGoogle()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("recovery_google_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RoyalNavy,
                                        contentColor = AmberGold,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = strings.verifyViaGoogleButton,
                                        style = MaterialTheme.typography.labelMedium.copy(lineHeight = 16.sp),
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }

                    if (hasGoogle && hasRecoverySet) {
                        HorizontalDivider(color = SlateBorder)
                    }

                    if (hasRecoverySet) {
                        if (!showAnswerField) {
                            OutlinedButton(
                                onClick = { showAnswerField = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("recovery_open_question_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SlateBorder),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = RoyalNavy,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = strings.verifyViaRecoveryButton,
                                    color = RoyalNavy,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            if (recoveryQuestion.isNotBlank()) {
                                Text(
                                    text = recoveryQuestion,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary,
                                )
                            }
                            OutlinedTextField(
                                value = answerInput,
                                onValueChange = {
                                    answerInput = it
                                    errorText = null
                                },
                                placeholder = { Text(strings.recoveryAnswerInputHint) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("recovery_answer_input"),
                            )
                            if (!errorText.isNullOrBlank()) {
                                Text(
                                    text = errorText.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RosePrimary,
                                )
                            }
                            Button(
                                onClick = {
                                    if (checking) return@Button
                                    checking = true
                                    scope.launch {
                                        val ok = onVerifyRecoveryAnswer(answerInput)
                                        checking = false
                                        if (ok) {
                                            onDismiss()
                                            onRecoveryVerified()
                                        } else {
                                            errorText = strings.recoveryWrongAnswer
                                        }
                                    }
                                },
                                enabled = !checking && answerInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("recovery_verify_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BluePrimary,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Text(
                                    text = strings.recoveryVerifyButton,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }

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
 * Dialog in Settings to configure or update the optional security question and required recovery code/answer.
 */
@Composable
fun RecoverySetupDialog(
    strings: KhataStrings,
    currentQuestion: String,
    hasRecoverySet: Boolean,
    onSave: (question: String, answer: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var question by remember(currentQuestion) { mutableStateOf(currentQuestion) }
    var answer by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 400.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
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
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = RoyalNavy,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = strings.recoverySetupTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = RoyalNavy,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.cancel)
                    }
                }

                if (hasRecoverySet) {
                    Text(
                        text = strings.recoverySavedBadge,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF047857),
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text(strings.recoveryQuestionLabel) },
                    placeholder = { Text(strings.recoveryQuestionHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_question_input"),
                )

                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it },
                    label = { Text(strings.recoveryAnswerLabel) },
                    placeholder = { Text(strings.recoveryAnswerHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_secret_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(strings.cancel, color = SlateTextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (answer.trim().isNotEmpty()) {
                                onSave(question.trim(), answer.trim())
                                onDismiss()
                            }
                        },
                        enabled = answer.trim().isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalNavy,
                            contentColor = AmberGold,
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("recovery_save_button"),
                    ) {
                        Text(strings.recoverySaveButton, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
