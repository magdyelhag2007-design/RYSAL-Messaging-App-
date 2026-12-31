package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.core.LocalAppStrings
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.onGoogleSignInClicked
import com.example.data.model.OwnerLock
import com.example.data.model.isValidUsernameFormat
import com.example.ui.components.OwnerBadgeChip
import com.example.ui.components.RysalGoldButton
import com.example.ui.components.RysalLogoBadge
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import kotlinx.coroutines.delay

@Composable
fun SplashOverlay(onFinished: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(650), label = "splashAlpha")
    val scale by animateFloatAsState(if (visible) 1f else 0.88f, tween(700), label = "splashScale")

    LaunchedEffect(Unit) {
        visible = true
        delay(1200)
        onFinished()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_rysal_splash) else null
        AsyncImage(
            model = R.drawable.img_rysal_splash,
            contentDescription = null,
            placeholder = preview,
            error = preview,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .alpha(alpha)
                .scale(scale),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RysalLogoBadge(size = 112.dp)
            Spacer(Modifier.height(22.dp))
            Text(
                text = "RYSAL - ريسال",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "مراسلة مجانية",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = Color(0xFFD9FDD3),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun AuthScreen(
    language: String,
    onToggleLanguage: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {}
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_rysal_splash) else null
        AsyncImage(
            model = R.drawable.img_rysal_splash,
            contentDescription = null,
            placeholder = preview,
            error = preview,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xB30B141A), Color(0xD90B141A), Color(0xF50B141A))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onToggleLanguage,
                    modifier = Modifier.testTag("auth_language_toggle")
                ) {
                    Icon(Icons.Rounded.Language, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (language == "ar") "EN" else "العربية", color = GoldBright)
                }
            }

            Spacer(Modifier.weight(1f))

            RysalLogoBadge(size = 96.dp)
            Spacer(Modifier.height(20.dp))
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.displayLarge,
                color = GoldBright
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = strings.appTagline,
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFD9FDD3),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.weight(1f))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .border(1.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xEC111B21))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (strings.isArabic) "دخول آمن ومجاني بالكامل" else "Secure & 100% Free Access",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFE9EDEF)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = strings.authSecurityNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFAEBAC1),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(20.dp))

                    RysalGoldButton(
                        text = strings.signInWithGoogle,
                        loading = loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("google_sign_in_button"),
                        onClick = {
                            loading = true
                            errorMsg = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = {
                                    loading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    loading = false
                                    errorMsg = msg
                                },
                                onAuthCancelled = {
                                    loading = false
                                }
                            )
                        }
                    )

                    if (!errorMsg.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = errorMsg.orEmpty(),
                            color = CrimsonDanger,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun OnboardingScreen(
    email: String,
    defaultDisplayName: String,
    emailVerified: Boolean,
    ownerLock: OwnerLock?,
    busy: Boolean,
    errorText: String?,
    onSubmit: (username: String, displayName: String, bio: String) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isDesignatedEmail = emailVerified && email.equals(
        com.example.data.firebase.RysalRepository.DESIGNATED_OWNER_EMAIL,
        ignoreCase = true
    )
    // Public registration is strictly closed until the designated owner completes bootstrap
    // AND explicitly opens registration later from inside the Owner Panel.
    val registrationClosed = if (ownerLock == null) !isDesignatedEmail else !ownerLock.registrationOpen

    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf(defaultDisplayName.ifBlank { "" }) }
    var bio by remember { mutableStateOf("") }

    val validUsername = isValidUsernameFormat(username)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(20.dp))
            RysalLogoBadge(size = 72.dp)
            Spacer(Modifier.height(16.dp))

            if (registrationClosed) {
                Icon(Icons.Rounded.Block, null, tint = GoldPrimary, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (strings.isArabic) "التسجيل العام مغلق حاليًا" else "Registration is currently closed",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (strings.isArabic) "التسجيل مغلق مؤقتًا. يرجى المحاولة لاحقًا."
                    else "New registrations are temporarily paused. Please try again later.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(28.dp))
                OutlinedButton(onClick = onSignOut) {
                    Text(strings.signOut)
                }
                return@Column
            }

            Text(
                text = if (strings.isArabic) "إكمال ملفك في RYSAL" else "Complete your RYSAL profile",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (strings.isArabic) "اختر اسم مستخدم فريد (@username) ليتمكن أصدقاؤك من إضافتك بالبحث الدقيق فقط."
                else "Choose a unique @username so friends can find you by exact search only.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(24.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = GoldPrimary
                    )
                    Spacer(Modifier.height(14.dp))

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(24) },
                        label = { Text(if (strings.isArabic) "اسم المستخدم الفريد (إنجليزي صغير)" else "Unique @username") },
                        leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null, tint = GoldPrimary) },
                        singleLine = true,
                        isError = username.isNotEmpty() && !validUsername,
                        supportingText = {
                            Text(if (strings.isArabic) "3–24 حرفًا: a-z أو 0-9 أو _" else "3-24 chars: a-z, 0-9, or _")
                        },
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_username_input")
                    )

                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(60) },
                        label = { Text(if (strings.isArabic) "الاسم الظاهر" else "Display Name") },
                        leadingIcon = { Icon(Icons.Rounded.Person, null, tint = GoldPrimary) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_display_name_input")
                    )

                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(200) },
                        label = { Text(if (strings.isArabic) "نبذة تعريفية (اختياري)" else "Bio (optional)") },
                        leadingIcon = { Icon(Icons.Rounded.Badge, null, tint = GoldPrimary) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_bio_input")
                    )

                    if (!errorText.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(errorText, color = CrimsonDanger, style = MaterialTheme.typography.bodyMedium)
                    }

                    Spacer(Modifier.height(20.dp))

                    RysalGoldButton(
                        text = if (strings.isArabic) "إنشاء الحساب والمتابعة" else "Create Account",
                        enabled = validUsername && displayName.isNotBlank(),
                        loading = busy,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_submit_button"),
                        onClick = { onSubmit(username, displayName, bio) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onSignOut) {
                Text(strings.signOut, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SuspendedAccountScreen(reason: String, onSignOut: () -> Unit) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.VerifiedUser, null, tint = CrimsonDanger, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (strings.isArabic) "الحساب موقوف مؤقتًا" else "Account Restricted",
            style = MaterialTheme.typography.headlineMedium,
            color = CrimsonDanger
        )
        Spacer(Modifier.height(8.dp))
        Text(reason, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onSignOut,
            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = Color.White)
        ) {
            Text(strings.signOut, fontWeight = FontWeight.Bold)
        }
    }
}
