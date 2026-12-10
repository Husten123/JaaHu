package de.jaahu.mail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jaahu.mail.res.Res
import de.jaahu.mail.res.jaahu_icon
import org.jetbrains.compose.resources.painterResource

@Composable
fun AppIcon(size: Dp, corner: Dp = size * 0.22f) {
    Image(
        painter = painterResource(Res.drawable.jaahu_icon),
        contentDescription = "JaaHu",
        modifier = Modifier.size(size).clip(RoundedCornerShape(corner)),
    )
}

/** Abgerundete Karte wie im Entwurf. */
@Composable
fun JCard(
    modifier: Modifier = Modifier,
    radius: Dp = 16.dp,
    color: Color = LocalJ.current.card,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.clip(RoundedCornerShape(radius)).background(color), content = content)
}

/** Kleiner Symbol-Knopf (Werkzeugleiste, Seitenleiste). */
@Composable
fun ToolIcon(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalJ.current.text,
    background: Color = Color.Transparent,
    size: Dp = 38.dp,
    corner: Dp = 10.dp,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(20.dp))
    }
}

/** Gefüllter Akzent-Knopf, z. B. „Schreiben“. */
@Composable
fun AccentButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    height: Dp = 36.dp,
    corner: Dp = 10.dp,
    onClick: () -> Unit,
) {
    val j = LocalJ.current
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(if (enabled) j.accent else j.accent.copy(alpha = 0.45f))
            .clickable(enabled = enabled && !busy, onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (busy) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

/** Heller Knopf ohne Akzent (Antworten, Weiterleiten …). */
@Composable
fun SoftButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 36.dp,
    corner: Dp = 10.dp,
    onClick: () -> Unit,
) {
    val j = LocalJ.current
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(j.soft)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = j.text, modifier = Modifier.size(18.dp))
        Text(text, color = j.text, fontSize = 14.sp)
    }
}

/** Filter-Pille („Ungelesen“, „Gmail“ …). */
@Composable
fun Pill(
    text: String,
    active: Boolean,
    dot: Color? = null,
    height: Dp = 26.dp,
    fontSize: Int = 12,
    strongActive: Boolean = false,
    onClick: () -> Unit,
) {
    val j = LocalJ.current
    val bg = when {
        active && strongActive -> j.text
        active -> j.soft
        else -> Color.Transparent
    }
    val fg = if (active && strongActive) j.surface else j.text
    Row(
        Modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(bg)
            .border(BorderStroke(1.dp, if (active) bg else j.line), RoundedCornerShape(height / 2))
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot != null) Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        Text(text, color = fg, fontSize = fontSize.sp, fontWeight = if (active) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
    corner: Dp = 12.dp,
) {
    val j = LocalJ.current
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(j.card)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = j.muted, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("In allen Konten suchen …", color = j.muted, fontSize = 14.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = j.text, fontSize = 14.sp),
                cursorBrush = SolidColor(j.accent),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Mails durchsuchen" },
            )
        }
    }
}

@Composable
fun CountBadge(count: Int) {
    if (count <= 0) return
    val j = LocalJ.current
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).background(j.soft).padding(horizontal = 7.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 999) "999+" else count.toString(), fontSize = 12.sp, color = j.text)
    }
}

/** Farbe für Absender-Bildchen auf dem Handy. */
fun avatarColor(seed: String): Color {
    val palette = listOf(0xFFF2C27A, 0xFF9CC3F5, 0xFF8FDBBE, 0xFFD2B3F5, 0xFFF5AFAF, 0xFFA8E0F5, 0xFFF5D38F)
    val index = (seed.lowercase().hashCode() and 0x7FFFFFFF) % palette.size
    return Color(palette[index])
}
