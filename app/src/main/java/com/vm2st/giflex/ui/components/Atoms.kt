package com.vm2st.giflex.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vm2st.giflex.ui.theme.LocalGifPalette

@Composable
fun CheckerFill(modifier: Modifier = Modifier) {
    val p = LocalGifPalette.current
    Canvas(modifier.fillMaxSize()) {
        val cell = 14.dp.toPx()
        drawRect(p.checkerB)
        var row = 0
        var y = 0f
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else cell
            while (x < size.width) {
                drawRect(p.checkerA, Offset(x, y), Size(cell, cell))
                x += cell * 2
            }
            y += cell
            row++
        }
    }
}

@Composable
fun BrandTag(modifier: Modifier = Modifier) {
    val p = LocalGifPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(p.primarySoft)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(p.primary)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "vm2 studios",
            color = p.textSecondary,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        color = LocalGifPalette.current.textMuted,
        style = MaterialTheme.typography.labelSmall,
        modifier = modifier,
    )
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    glyph: Glyph? = null,
    compact: Boolean = false,
) {
    val p = LocalGifPalette.current
    val shape = RoundedCornerShape(50)
    val bg = when {
        !enabled -> p.surfaceHigh.copy(alpha = 0.5f)
        selected -> p.primary
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> p.textMuted.copy(alpha = 0.7f)
        selected -> p.onPrimary
        else -> p.textSecondary
    }
    Row(
        modifier = modifier
            .height(if (compact) 30.dp else 36.dp)
            .clip(shape)
            .background(bg)
            .then(
                if (!selected) Modifier.border(1.dp, if (enabled) p.outline else p.outline.copy(alpha = 0.5f), shape)
                else Modifier
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 11.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (glyph != null) {
            GlyphIcon(glyph, fg, Modifier.size(if (compact) 13.dp else 15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PrimaryPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glyph: Glyph? = null,
) {
    val p = LocalGifPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .height(52.dp)
            .clip(shape)
            .background(if (enabled) p.primary else p.surfaceHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (glyph != null) {
            GlyphIcon(glyph, if (enabled) p.onPrimary else p.textMuted, Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp))
        }
        Text(
            text,
            color = if (enabled) p.onPrimary else p.textMuted,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
        )
    }
}

@Composable
fun CircleGlyphButton(
    glyph: Glyph,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    val p = LocalGifPalette.current
    val bg = when {
        !enabled -> p.surfaceHigh.copy(alpha = 0.4f)
        selected -> p.primary
        else -> p.surface
    }
    val fg = when {
        !enabled -> p.textMuted.copy(alpha = 0.6f)
        selected -> p.onPrimary
        else -> p.text
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .then(if (!selected) Modifier.border(1.dp, p.outline, CircleShape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, fg, Modifier.size(size * 0.4f))
    }
}

@Composable
fun MetaChip(value: String, label: String, modifier: Modifier = Modifier) {
    val p = LocalGifPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(p.surface)
            .padding(horizontal = 11.dp, vertical = 7.dp),
    ) {
        Text(
            value,
            color = p.text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
        Text(
            label,
            color = p.textMuted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

@Composable
fun ThumbCell(
    bitmap: Bitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val p = LocalGifPalette.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(p.surfaceHigh)
            .then(if (selected) Modifier.border(2.dp, p.primary, shape) else Modifier)
            .clickable(onClick = onClick),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                GlyphIcon(Glyph.IMAGE, p.textMuted, Modifier.size(18.dp))
            }
        }
        if (label != null) {
            Text(
                label,
                color = p.text.copy(alpha = 0.9f),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 3.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
fun ThinDivider(modifier: Modifier = Modifier) {
    val p = LocalGifPalette.current
    Box(
        modifier
            .height(1.dp)
            .background(p.outline.copy(alpha = 0.6f))
    )
}
