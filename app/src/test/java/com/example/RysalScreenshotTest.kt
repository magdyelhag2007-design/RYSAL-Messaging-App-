package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.ArabicStrings
import com.example.core.LocalAppStrings
import com.example.data.local.AppPreferences
import com.example.data.local.ThemeMode
import com.example.data.model.AccountStatus
import com.example.data.model.ContactEntry
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.MessageType
import com.example.data.model.OwnerDashboardStats
import com.example.data.model.OwnerLock
import com.example.data.model.ReportItem
import com.example.data.model.SystemConfig
import com.example.data.model.UserProfile
import com.example.data.model.VerifiedRegistry
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.OwnerAdminDashboardContent
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalRysalColors
import com.example.ui.theme.RysalTheme
import com.google.firebase.Timestamp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class RysalScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val outputDir = File("build/outputs/screenshots").apply { mkdirs() }

    private fun saveDecorView(fileName: String) {
        composeRule.waitForIdle()
        var captured: Bitmap? = null
        composeRule.runOnUiThread {
            val view: View = composeRule.activity.window.decorView
            val w = view.width.coerceAtLeast(1080)
            val h = view.height.coerceAtLeast(2400)
            if (view.width == 0 || view.height == 0) {
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, w, h)
            }
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            view.draw(canvas)
            captured = bmp
        }
        val bmp = requireNotNull(captured) { "Failed to capture bitmap for $fileName" }
        val file = File(outputDir, fileName)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertTrue("Screenshot $fileName must be non-empty", file.exists() && file.length() > 10_000)
        bmp.recycle()
    }

    private fun sampleOwner() = UserProfile(
        uid = "owner_uid_magdy_01",
        username = "magdyelhaj",
        displayName = "MaGdY El-Hajj",
        bio = "RYSAL Founder & Owner",
        role = "OWNER",
        accountStatus = AccountStatus.ACTIVE.name,
        online = true
    )

    private fun sampleConversations(): List<Conversation> {
        val now = Date()
        return listOf(
            Conversation(
                id = "dm_1",
                type = ConversationType.DIRECT.name,
                memberUids = listOf("owner_uid_magdy_01", "u_ahmed"),
                participantNames = mapOf("owner_uid_magdy_01" to "MaGdY El-Hajj", "u_ahmed" to "أحمد محمود"),
                participantUsernames = mapOf("owner_uid_magdy_01" to "magdyelhaj", "u_ahmed" to "ahmed_dev"),
                lastMessageText = "تم استلام النسخة الجديدة v2.1.0 والتصميم الأخضر ممتاز جداً!",
                lastMessageType = MessageType.TEXT.name,
                lastMessageSenderUid = "u_ahmed",
                lastMessageAt = Timestamp(Date(now.time - 60_000L)),
                pinnedBy = listOf("owner_uid_magdy_01")
            ),
            Conversation(
                id = "grp_1",
                type = ConversationType.GROUP.name,
                memberUids = listOf("owner_uid_magdy_01", "u_ahmed", "u_sara"),
                adminUids = listOf("owner_uid_magdy_01"),
                ownerUid = "owner_uid_magdy_01",
                title = "فريق تطوير RYSAL",
                lastMessageText = "رسالة صوتية (0:24)",
                lastMessageType = MessageType.VOICE.name,
                lastMessageSenderUid = "u_sara",
                lastMessageAt = Timestamp(Date(now.time - 600_000L))
            ),
            Conversation(
                id = "dm_2",
                type = ConversationType.DIRECT.name,
                memberUids = listOf("owner_uid_magdy_01", "u_omar"),
                participantNames = mapOf("owner_uid_magdy_01" to "MaGdY El-Hajj", "u_omar" to "عمر حسن"),
                participantUsernames = mapOf("owner_uid_magdy_01" to "magdyelhaj", "u_omar" to "omar_h"),
                lastMessageText = "صورة مرفقة",
                lastMessageType = MessageType.IMAGE.name,
                lastMessageSenderUid = "owner_uid_magdy_01",
                lastMessageAt = Timestamp(Date(now.time - 3_600_000L))
            )
        )
    }

    @Composable
    private fun ChatsWithNavChrome(themeMode: ThemeMode) {
        CompositionLocalProvider(
            LocalAppStrings provides ArabicStrings,
            LocalInspectionMode provides true
        ) {
            RysalTheme(themeMode = themeMode, language = "ar") {
                val rysal = LocalRysalColors.current
                Scaffold(
                    bottomBar = {
                        Column(modifier = Modifier.background(rysal.headerBarBg)) {
                            HorizontalDivider(thickness = 0.6.dp, color = rysal.dividerSubtle)
                            NavigationBar(containerColor = rysal.headerBarBg, tonalElevation = 0.dp) {
                                val items = listOf(
                                    Triple("المحادثات", Icons.Rounded.ChatBubble, true),
                                    Triple("القصص", Icons.Rounded.AutoAwesome, false),
                                    Triple("المكالمات", Icons.Outlined.Call, false),
                                    Triple("الأصدقاء", Icons.Outlined.PeopleOutline, false),
                                    Triple("الإعدادات", Icons.Outlined.Settings, false)
                                )
                                items.forEach { (label, icon, selected) ->
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {},
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = {
                                            Text(
                                                label,
                                                maxLines = 1,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = rysal.accentStrong,
                                            selectedTextColor = rysal.accentStrong,
                                            unselectedIconColor = rysal.bubbleMeta,
                                            unselectedTextColor = rysal.bubbleMeta,
                                            indicatorColor = rysal.accentSoftBg
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        ChatsListScreen(
                            me = sampleOwner(),
                            conversations = sampleConversations(),
                            contacts = emptyList(),
                            systemConfig = SystemConfig(latestVersionCode = 2L),
                            isVerifiedOwner = true,
                            onOpenConversation = {},
                            onToggleFlag = { _, _ -> },
                            onCreateGroup = { _, _, _ -> },
                            onFlushQueue = {},
                            onGoToContacts = {},
                            onQuickToggleTheme = {}
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun OwnerDashboardPreview(themeMode: ThemeMode) {
        CompositionLocalProvider(
            LocalAppStrings provides ArabicStrings,
            LocalInspectionMode provides true
        ) {
            RysalTheme(themeMode = themeMode, language = "ar") {
                OwnerAdminDashboardContent(
                    stats = OwnerDashboardStats(
                        totalUsers = 42,
                        activeUsers = 38,
                        newToday = 3,
                        newWeek = 12,
                        newMonth = 27,
                        totalConversations = 64,
                        totalGroups = 9,
                        totalMessages = 1840,
                        totalVoice = 195,
                        totalMedia = 264,
                        totalFiles = 48,
                        totalStories = 31,
                        sendErrors = 0,
                        openReports = 2,
                        totalReleases = 2
                    ),
                    users = listOf(
                        sampleOwner(),
                        UserProfile(uid = "u_ahmed", username = "ahmed_dev", displayName = "أحمد محمود", role = "USER")
                    ),
                    reports = listOf(ReportItem(id = "r1", reporterUid = "u_ahmed", targetUsername = "spammer_test", reason = "SPAM", status = "OPEN")),
                    releases = emptyList(),
                    auditLogs = emptyList(),
                    verifiedRegistry = VerifiedRegistry(verifiedUids = listOf("owner_uid_magdy_01")),
                    ownerLock = OwnerLock(ownerUid = "owner_uid_magdy_01", ownerUsername = "magdyelhaj", registrationOpen = false),
                    systemConfig = SystemConfig(latestVersionCode = 2L, minSupportedVersionCode = 1L)
                )
            }
        }
    }

    @Test
    fun render_01_chats_light() {
        composeRule.setContent { ChatsWithNavChrome(ThemeMode.WARM_LIGHT) }
        saveDecorView("01_chats_light.png")
    }

    @Test
    fun render_02_chats_dark() {
        composeRule.setContent { ChatsWithNavChrome(ThemeMode.OBSIDIAN_GOLD) }
        saveDecorView("02_chats_dark.png")
    }

    @Test
    fun render_03_owner_dashboard_light() {
        composeRule.setContent { OwnerDashboardPreview(ThemeMode.WARM_LIGHT) }
        saveDecorView("03_owner_dashboard_light.png")
    }

    @Test
    fun render_04_owner_dashboard_dark() {
        composeRule.setContent { OwnerDashboardPreview(ThemeMode.OBSIDIAN_GOLD) }
        saveDecorView("04_owner_dashboard_dark.png")
    }

    @Test
    fun render_05_settings_owner_light() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppStrings provides ArabicStrings,
                LocalInspectionMode provides true
            ) {
                RysalTheme(themeMode = ThemeMode.WARM_LIGHT, language = "ar") {
                    SettingsScreen(
                        me = sampleOwner(),
                        isVerifiedOwner = true,
                        isBlueVerified = true,
                        prefs = AppPreferences(themeMode = ThemeMode.WARM_LIGHT),
                        sessions = emptyList(),
                        activeReleases = emptyList(),
                        currentVersionCode = 2L,
                        onUpdateProfile = { _, _, _, _, onComplete -> onComplete(true) },
                        onUpdatePrivacy = { _, _, _ -> },
                        onChangeTheme = {},
                        onChangeLanguage = {},
                        onRevokeOtherSessions = {},
                        onOpenOwnerPanel = {},
                        onSignOut = {}
                    )
                }
            }
        }
        saveDecorView("05_settings_owner_light.png")
    }

    @Test
    fun render_06_contacts_light() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppStrings provides ArabicStrings,
                LocalInspectionMode provides true
            ) {
                RysalTheme(themeMode = ThemeMode.WARM_LIGHT, language = "ar") {
                    ContactsScreen(
                        me = sampleOwner(),
                        contacts = listOf(
                            ContactEntry(
                                id = "c1",
                                ownerUid = "owner_uid_magdy_01",
                                friendUid = "u_ahmed",
                                friendUsername = "ahmed_dev",
                                friendDisplayName = "أحمد محمود"
                            )
                        ),
                        requests = emptyList(),
                        searchLoading = false,
                        searchResult = null,
                        searchMessage = null,
                        onSearchExact = {},
                        onSendRequest = {},
                        onRespondRequest = { _, _ -> },
                        onOpenChat = {},
                        onToggleBlock = {},
                        onUnfriend = {}
                    )
                }
            }
        }
        saveDecorView("06_contacts_light.png")
    }
}
