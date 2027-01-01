package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.extractFirestoreErrorMessage
import com.example.data.model.formatUnreadBadge
import com.example.data.model.isValidUsernameFormat
import com.example.data.model.normalizeUsername
import kotlinx.coroutines.launch

/**
 * WhatsApp-style green unread message counter pill (caps at "99+").
 */
@Composable
fun UnreadBadgePill(
    count: Long,
    modifier: Modifier = Modifier
) {
    val label = formatUnreadBadge(count)
    if (label.isEmpty()) return
    val isDark = isSystemInDarkTheme()
    val badgeBg = if (isDark) Color(0xFF25D366) else Color(0xFF00A884)
    val badgeFg = if (isDark) Color(0xFF0B141A) else Color.White
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(RoundedCornerShape(50))
            .background(badgeBg)
            .padding(horizontal = if (label.length > 1) 6.dp else 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = badgeFg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

/**
 * Reusable dialog for atomically changing the signed-in user's @username.
 * Closes and confirms ONLY after Firestore commits successfully.
 */
@Composable
fun ChangeUsernameDialog(
    currentUsername: String,
    onDismiss: () -> Unit,
    onSubmit: suspend (String) -> Result<String>
) {
    val scope = rememberCoroutineScope()
    var rawInput by remember(currentUsername) { mutableStateOf(currentUsername) }
    var saving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val cleaned = normalizeUsername(rawInput)
    val isUnchanged = cleaned == normalizeUsername(currentUsername)
    val isFormatValid = isValidUsernameFormat(cleaned)
    val canSubmit = !saving && isFormatValid && !isUnchanged

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        icon = {
            Icon(
                Icons.Rounded.AlternateEmail,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                "تعديل اسم المستخدم",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "الاسم الحالي: @$currentUsername",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = {
                        rawInput = it.take(25)
                        errorMsg = null
                    },
                    label = { Text("اسم المستخدم الجديد") },
                    prefix = { Text("@") },
                    singleLine = true,
                    enabled = !saving,
                    isError = errorMsg != null || (rawInput.isNotBlank() && !isFormatValid),
                    supportingText = {
                        when {
                            errorMsg != null -> Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
                            rawInput.isNotBlank() && !isFormatValid -> Text(
                                "3 إلى 24 حرفًا إنجليزيًا صغيرًا أو أرقامًا أو _ فقط",
                                color = MaterialTheme.colorScheme.error
                            )
                            isUnchanged -> Text("أدخل اسمًا مختلفًا عن الحالي")
                            else -> Text("المعرّف المعتمد: @$cleaned")
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_username_input")
                )
                if (errorMsg != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else if (isFormatValid && !isUnchanged && !saving) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "صيغة صالحة — سيتم التحقق من التوفر عند الحفظ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    "عند التغيير، سيتحدث اسم المستخدم في حسابك ومحادثاتك وقوائم أصدقائك، ويصبح الاسم القديم متاحًا بعد الحذف.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!canSubmit) return@Button
                    saving = true
                    errorMsg = null
                    scope.launch {
                        val result = onSubmit(cleaned)
                        saving = false
                        result.onSuccess {
                            onDismiss()
                        }.onFailure { err ->
                            errorMsg = extractFirestoreErrorMessage(err, "تعذّر تغيير اسم المستخدم")
                        }
                    }
                },
                enabled = canSubmit,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_username_button")
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("جارٍ الحفظ...")
                } else {
                    Text("حفظ")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = { if (!saving) onDismiss() },
                enabled = !saving,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_username_dialog_button")
            ) {
                Text("إلغاء")
            }
        }
    )
}
