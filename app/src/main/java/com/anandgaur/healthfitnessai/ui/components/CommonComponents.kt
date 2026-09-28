package com.anandgaur.healthfitnessai.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anandgaur.healthfitnessai.ui.theme.Amber
import com.anandgaur.healthfitnessai.ui.theme.Coral
import com.anandgaur.healthfitnessai.ui.theme.Hairline
import com.anandgaur.healthfitnessai.ui.theme.InkMuted
import com.anandgaur.healthfitnessai.ui.theme.InkStrong
import com.anandgaur.healthfitnessai.ui.theme.LimeDeep
import com.anandgaur.healthfitnessai.ui.theme.Orange
import com.anandgaur.healthfitnessai.ui.theme.OrangeSoft
import com.anandgaur.healthfitnessai.ui.theme.Success
import com.anandgaur.healthfitnessai.ui.theme.SurfaceWhite
import com.anandgaur.healthfitnessai.ui.theme.VitalGradients

/**
 * Premium, reusable UI primitives for the whole app. They enforce the two non-negotiable design
 * principles (confidence always shown, disclaimers on health output) while giving every screen the
 * energetic orange→lime identity.
 */

/** A soft-shadowed rounded white card — the base surface for content sections. */
@Composable
fun PremiumCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    content: ColumnScopeContent,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(14.dp, MaterialTheme.shapes.large, spotColor = Color(0x22000000), ambientColor = Color(0x11000000))
            .clip(MaterialTheme.shapes.large)
            .background(SurfaceWhite)
            .border(1.dp, Hairline, MaterialTheme.shapes.large)
            .padding(padding),
        content = content,
    )
}

// Alias so the trailing-lambda content type reads cleanly.
private typealias ColumnScopeContent = @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit

/** A titled premium card with a gradient accent bar before the title. */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    PremiumCard(modifier = modifier) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(width = 4.dp, height = 18.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(VitalGradients.brandVertical),
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = InkStrong,
                )
            }
            trailing?.invoke()
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

/**
 * A prominent confidence pill. Colour scales green→amber→coral with confidence so an AI number is
 * never shown without immediately signalling how sure the model is.
 * @param confidence 0f..1f
 */
@Composable
fun ConfidenceBadge(
    confidence: Float,
    modifier: Modifier = Modifier,
    label: String = "confidence",
) {
    val pct = (confidence.coerceIn(0f, 1f) * 100).toInt()
    val color = when {
        confidence >= 0.80f -> Success
        confidence >= 0.60f -> Amber
        else -> Coral
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
        ) {
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(color))
            Spacer(Modifier.size(6.dp))
            Text(
                text = "$pct% $label",
                color = color,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Full-width gradient CTA button with the brand gradient. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val gradient = if (enabled) VitalGradients.brand
    else Brush.linearGradient(listOf(Hairline, Hairline))
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .shadow(if (enabled) 10.dp else 0.dp, RoundedCornerShape(16.dp), spotColor = Orange.copy(alpha = 0.5f))
            .clip(RoundedCornerShape(16.dp))
            .background(gradient)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (enabled) Color.White else InkMuted)
                Spacer(Modifier.size(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (enabled) Color.White else InkMuted,
            )
        }
    }
}

/** A compact stat tile: tinted icon chip, big value, small label. Great for dashboards. */
@Composable
fun StatTile(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    accent: Color = Orange,
) {
    PremiumCard(modifier = modifier, padding = PaddingValues(14.dp)) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = InkStrong)
        Text(label, style = MaterialTheme.typography.bodySmall, color = InkMuted)
    }
}

/** Soft tinted disclaimer strip, surfaced under any health-significant AI output. */
@Composable
fun MedicalDisclaimerCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(OrangeSoft)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Default.Info, contentDescription = null, tint = Orange, modifier = Modifier.size(18.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = InkStrong.copy(alpha = 0.75f),
        )
    }
}

/** Graceful "feature unavailable" notice (design principle #8). */
@Composable
fun UnavailableNotice(message: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(SurfaceWhite)
            .border(1.dp, Hairline, MaterialTheme.shapes.large)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Default.Info, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = InkMuted,
        )
    }
}

/** A small pill chip used for priorities/tags. */
@Composable
fun PillTag(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(color = color.copy(alpha = 0.14f), shape = RoundedCornerShape(50), modifier = modifier) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

/** Convenience colour lookups so screens don't import theme colours individually. */
object AccentColors {
    val orange = Orange
    val lime = LimeDeep
    val coral = Coral
    val amber = Amber
    val success = Success
}
