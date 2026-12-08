package com.example.apexmail.core.designsystem

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.apexmail.core.common.ThemeMode

// Apex Mail signature palette
val ApexCobalt = Color(0xFF2563EB)
val ApexViolet = Color(0xFF7C3AED)
val ApexObsidianBg = Color(0xFF0B1120)
val ApexSurfaceDark = Color(0xFF111827)
val ApexElevatedDark = Color(0xFF1E293B)
val ApexTextPrimaryDark = Color(0xFFF8FAFC)
val ApexTextSecondaryDark = Color(0xFF94A3B8)
val ApexSuccess = Color(0xFF22C55E)
val ApexWarning = Color(0xFFF59E0B)
val ApexError = Color(0xFFEF4444)

val ApexLightBg = Color(0xFFF4F7FB)
val ApexLightSurface = Color(0xFFFFFFFF)
val ApexLightElevated = Color(0xFFE9EFF8)
val ApexTextPrimaryLight = Color(0xFF0F172A)
val ApexTextSecondaryLight = Color(0xFF475569)

val ApexAccentOptions = listOf(
    0xFF2563EB to "Cobalt",
    0xFF7C3AED to "Violet",
    0xFF0EA5E9 to "Sky",
    0xFF14B8A6 to "Teal",
    0xFF22C55E to "Emerald",
    0xFFF59E0B to "Amber",
    0xFFEC4899 to "Rose"
)

val SpaceGroteskFont = FontFamily(Font(R.font.space_grotesk, FontWeight.Normal))
val InterFont = FontFamily(Font(R.font.inter, FontWeight.Normal))
val JetBrainsMonoFont = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))

fun apexTypography(scale: Float = 1.0f): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = SpaceGroteskFont,
        fontWeight = FontWeight.Bold,
        fontSize = (32f * scale).sp,
        lineHeight = (38f * scale).sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGroteskFont,
        fontWeight = FontWeight.Bold,
        fontSize = (24f * scale).sp,
        lineHeight = (30f * scale).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = SpaceGroteskFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (20f * scale).sp,
        lineHeight = (26f * scale).sp
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGroteskFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (18f * scale).sp,
        lineHeight = (24f * scale).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (15f * scale).sp,
        lineHeight = (21f * scale).sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (13f * scale).sp,
        lineHeight = (18f * scale).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Normal,
        fontSize = (15f * scale).sp,
        lineHeight = (22f * scale).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Normal,
        fontSize = (14f * scale).sp,
        lineHeight = (20f * scale).sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Normal,
        fontSize = (12f * scale).sp,
        lineHeight = (16f * scale).sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (13f * scale).sp,
        lineHeight = (18f * scale).sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Medium,
        fontSize = (11f * scale).sp,
        lineHeight = (15f * scale).sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFont,
        fontWeight = FontWeight.Medium,
        fontSize = (10f * scale).sp,
        lineHeight = (14f * scale).sp
    )
)

@Composable
fun ApexMailTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    accentColorHex: Long = 0xFF2563EB,
    fontScale: Float = 1.0f,
    isSystemDark: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val primaryAccent = Color(accentColorHex)
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> isSystemDark
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        themeMode == ThemeMode.AMOLED -> darkColorScheme(
            primary = primaryAccent,
            onPrimary = Color.White,
            primaryContainer = primaryAccent.copy(alpha = 0.22f),
            onPrimaryContainer = ApexTextPrimaryDark,
            secondary = ApexViolet,
            onSecondary = Color.White,
            secondaryContainer = ApexViolet.copy(alpha = 0.22f),
            onSecondaryContainer = ApexTextPrimaryDark,
            background = Color.Black,
            onBackground = ApexTextPrimaryDark,
            surface = Color(0xFF060911),
            onSurface = ApexTextPrimaryDark,
            surfaceVariant = Color(0xFF111827),
            onSurfaceVariant = ApexTextSecondaryDark,
            surfaceContainerHigh = Color(0xFF151E2E),
            outline = Color(0xFF1F2937),
            error = ApexError,
            onError = Color.White
        )
        useDark -> darkColorScheme(
            primary = primaryAccent,
            onPrimary = Color.White,
            primaryContainer = primaryAccent.copy(alpha = 0.22f),
            onPrimaryContainer = ApexTextPrimaryDark,
            secondary = ApexViolet,
            onSecondary = Color.White,
            secondaryContainer = ApexViolet.copy(alpha = 0.22f),
            onSecondaryContainer = ApexTextPrimaryDark,
            background = ApexObsidianBg,
            onBackground = ApexTextPrimaryDark,
            surface = ApexSurfaceDark,
            onSurface = ApexTextPrimaryDark,
            surfaceVariant = ApexElevatedDark,
            onSurfaceVariant = ApexTextSecondaryDark,
            surfaceContainerHigh = ApexElevatedDark,
            outline = Color(0xFF2A364F),
            error = ApexError,
            onError = Color.White
        )
        else -> lightColorScheme(
            primary = primaryAccent,
            onPrimary = Color.White,
            primaryContainer = primaryAccent.copy(alpha = 0.14f),
            onPrimaryContainer = primaryAccent,
            secondary = ApexViolet,
            onSecondary = Color.White,
            secondaryContainer = ApexViolet.copy(alpha = 0.14f),
            onSecondaryContainer = ApexViolet,
            background = ApexLightBg,
            onBackground = ApexTextPrimaryLight,
            surface = ApexLightSurface,
            onSurface = ApexTextPrimaryLight,
            surfaceVariant = ApexLightElevated,
            onSurfaceVariant = ApexTextSecondaryLight,
            surfaceContainerHigh = ApexLightElevated,
            outline = Color(0xFFCBD5E1),
            error = ApexError,
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = apexTypography(fontScale),
        content = content
    )
}

@Composable
fun AccountAvatar(
    label: String,
    colorHex: Long,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val bg = Color(colorHex)
    val initials = label.trim()
        .split(" ", "@", ".")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "A" }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg.copy(alpha = 0.22f))
            .border(1.5.dp, bg.copy(alpha = 0.7f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = bg
        )
    }
}

@Composable
fun ApexStatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.15f),
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ApexSectionLabel(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 1.sp,
        modifier = modifier.padding(vertical = 8.dp)
    )
}

@Composable
fun ApexEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun ApexMetricTile(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
