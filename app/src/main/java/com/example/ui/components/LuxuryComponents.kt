package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.media.IdentityCodeMatrix
import com.example.data.media.MediaHelper
import com.example.data.model.MessageStatus
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldMuted
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalRysalColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun RysalGoldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    val rysal = LocalRysalColors.current
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (enabled) rysal.accent else MaterialTheme.colorScheme.surfaceVariant,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = Color.White
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Color.White,
                strokeWidth = 2.dp
            )
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) Color.White else rysal.bubbleMeta
            )
        }
    }
}

@Composable
fun LuxuryAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    online: Boolean = false,
    isOwnerBadge: Boolean = false,
    hasStoryRing: Boolean = false,
    storyViewed: Boolean = false,
    avatarBase64: String? = null
) {
    val rysal = LocalRysalColors.current
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "R"
    val bitmap = remember(avatarBase64) { MediaHelper.decodeBase64Bitmap(avatarBase64) }
    val ringBrush = when {
        hasStoryRing && !storyViewed -> Brush.sweepGradient(listOf(GoldBright, GoldPrimary, GoldMuted, GoldBright))
        hasStoryRing && storyViewed -> SolidColor(rysal.bubbleMeta.copy(alpha = 0.45f))
        isOwnerBadge -> Brush.linearGradient(listOf(GoldBright, GoldPrimary))
        else -> SolidColor(rysal.accent.copy(alpha = if (rysal.isDark) 0.35f else 0.42f))
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .border(
                    width = if (hasStoryRing || isOwnerBadge) 2.3.dp else 1.dp,
                    brush = ringBrush,
                    shape = CircleShape
                )
                .padding(if (hasStoryRing) 3.dp else 0.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(rysal.avatarFallbackStart, rysal.avatarFallbackEnd))
                ),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                AsyncImage(
                    model = bitmap,
                    contentDescription = name,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    text = initial,
                    color = rysal.avatarFallbackText,
                    fontSize = (size.value * 0.40f).sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (online) {
            Box(
                modifier = Modifier
                    .size((size * 0.27f).coerceAtLeast(12.dp))
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(EmeraldOnline)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
            )
        } else if (isOwnerBadge) {
            Box(
                modifier = Modifier
                    .size((size * 0.34f).coerceAtLeast(16.dp))
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(GoldPrimary)
                    .border(1.5.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = "Verified",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.2f)
                )
            }
        }
    }
}

@Composable
fun MessageStatusTick(
    status: MessageStatus,
    modifier: Modifier = Modifier,
    onDarkScrim: Boolean = false
) {
    val rysal = LocalRysalColors.current
    val neutralTint = if (onDarkScrim) Color.White.copy(alpha = 0.88f) else rysal.bubbleMeta
    when (status) {
        MessageStatus.SENDING -> Icon(
            Icons.Rounded.Schedule, "Sending", modifier.size(13.dp),
            tint = neutralTint
        )
        MessageStatus.FAILED -> Icon(
            Icons.Rounded.ErrorOutline, "Failed", modifier.size(14.dp),
            tint = CrimsonDanger
        )
        MessageStatus.SENT -> Icon(
            Icons.Rounded.Done, "Sent", modifier.size(15.dp),
            tint = neutralTint
        )
        MessageStatus.DELIVERED -> Icon(
            Icons.Rounded.DoneAll, "Delivered", modifier.size(15.dp),
            tint = neutralTint
        )
        MessageStatus.READ -> Icon(
            Icons.Rounded.DoneAll, "Read", modifier.size(15.dp),
            tint = if (onDarkScrim) Color(0xFF53BDEB) else rysal.tickRead
        )
    }
}

@Composable
fun FilterPillChip(
    label: String,
    selected: Boolean,
    count: Int? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rysal = LocalRysalColors.current
    val bg by animateColorAsState(
        if (selected) rysal.accentSoftBg else rysal.searchPillBg,
        tween(180),
        label = "chipBg"
    )
    val fg by animateColorAsState(
        if (selected) rysal.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(180),
        label = "chipFg"
    )
    Surface(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) rysal.accent.copy(alpha = 0.55f) else Color.Transparent,
                shape = RoundedCornerShape(50)
            ),
        color = bg,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = fg,
                maxLines = 1
            )
            if (count != null && count > 0) {
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = fg.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
fun RysalSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null
) {
    val rysal = LocalRysalColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(rysal.searchPillBg)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            leadingIcon()
        } else {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = rysal.bubbleMeta,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = rysal.bubbleMeta,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(rysal.accentStrong),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") }
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = rysal.bubbleMeta,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun IdentityMatrixCard(
    data: String,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp
) {
    val grid = remember(data) { IdentityCodeMatrix.build(data) }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .border(2.dp, GoldPrimary, RoundedCornerShape(20.dp))
            .padding(14.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val count = grid.size
            val cell = this.size.width / count
            for (r in 0 until count) {
                for (c in 0 until count) {
                    if (grid[r][c]) {
                        drawRect(
                            color = Color(0xFF111B21),
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell + 0.5f, cell + 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RysalLogoBadge(size: Dp = 76.dp) {
    val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_rysal_icon_clean) else null
    AsyncImage(
        model = R.drawable.img_rysal_icon_clean,
        contentDescription = "RYSAL",
        placeholder = preview,
        error = preview,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
            .border(2.dp, Color.White, RoundedCornerShape(size * 0.24f)),
        contentScale = ContentScale.Crop
    )
}

@Composable
fun VerifiedBlueTick(
    modifier: Modifier = Modifier,
    size: Dp = 17.dp,
    contentDescription: String = "Verified"
) {
    Icon(
        imageVector = Icons.Rounded.VerifiedUser,
        contentDescription = contentDescription,
        tint = Color(0xFF1D9BF0),
        modifier = modifier.size(size)
    )
}

@Composable
fun OriginalOwnerLabel(
    label: String = "المالك الأصلي",
    onDarkHeader: Boolean = false
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (onDarkHeader) Color(0xFF005C4B) else Color(0xFFE7F7F1))
            .border(
                width = 0.9.dp,
                color = if (onDarkHeader) Color(0xFF25D366) else Color(0xFF008069),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.VerifiedUser,
            contentDescription = null,
            tint = if (onDarkHeader) Color(0xFF25D366) else Color(0xFF008069),
            modifier = Modifier.size(11.dp)
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = label,
            color = if (onDarkHeader) Color(0xFFD9FDD3) else Color(0xFF005C4B),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun OwnerBadgeChip(label: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF005C4B))
            .border(1.dp, Color(0xFF25D366), RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = Color(0xFFD9FDD3), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color(0xFFD9FDD3), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

fun formatTimeShort(date: Date?): String {
    if (date == null) return ""
    return SimpleDateFormat(if (Locale.getDefault().language == "ar") "hh:mm a" else "hh:mm a", Locale.getDefault()).format(date)
}

fun formatDateTimeFull(date: Date?): String {
    if (date == null) return ""
    return SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(date)
}

fun formatDateHeader(date: Date?, isArabic: Boolean): String {
    if (date == null) return if (isArabic) "اليوم" else "Today"
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    return when {
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) ->
            if (isArabic) "اليوم" else "Today"
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 ->
            if (isArabic) "أمس" else "Yesterday"
        else -> SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(date)
    }
}

fun formatChatTimestamp(date: Date?, isArabic: Boolean): String {
    if (date == null) return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    return when {
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) ->
            formatTimeShort(date)
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 ->
            if (isArabic) "أمس" else "Yesterday"
        else -> SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(date)
    }
}
