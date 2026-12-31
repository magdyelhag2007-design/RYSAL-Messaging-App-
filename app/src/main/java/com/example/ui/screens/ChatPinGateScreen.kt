package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun ChatPinGateScreen(
    isArabic: Boolean,
    onBack: () -> Unit,
    onSubmitPin: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (isArabic) "المحادثة مقفولة" else "Chat locked",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.height(12.dp))
        Text(if (isArabic) "أدخل رمز PIN لفتح المحادثة" else "Enter your PIN to open this chat")
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { value -> if (value.length <= 8 && value.all { it in '0'..'9' }) pin = value },
            label = { Text("PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = { onSubmitPin(pin) }, enabled = pin.length in 4..8) {
            Text(if (isArabic) "فتح المحادثة" else "Unlock chat")
        }
        TextButton(onClick = onBack) {
            Text(if (isArabic) "رجوع" else "Back")
        }
    }
}

@Composable
fun ChatPinSetupDialog(
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val valid = pin.matches(Regex("^[0-9]{4,8}$")) && pin == confirm

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "إنشاء رمز PIN" else "Create PIN") },
        text = {
            Column {
                Text(if (isArabic) "أنشئ رمزًا من 4 إلى 8 أرقام لقفل محادثاتك." else "Create a 4–8 digit PIN to lock your chats.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 8 && it.all { ch -> ch in '0'..'9' }) pin = it },
                    label = { Text(if (isArabic) "رمز PIN" else "PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { if (it.length <= 8 && it.all { ch -> ch in '0'..'9' }) confirm = it },
                    label = { Text(if (isArabic) "تأكيد PIN" else "Confirm PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                if (confirm.isNotEmpty() && pin != confirm) {
                    Text(
                        if (isArabic) "الرقمان غير متطابقين" else "PINs do not match",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(pin) }, enabled = valid) {
                Text(if (isArabic) "حفظ وقفل" else "Save and lock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isArabic) "إلغاء" else "Cancel")
            }
        }
    )
}
