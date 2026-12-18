package com.kioskremote.bthid.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kioskremote.bthid.R
import com.kioskremote.bthid.ui.theme.Soda
import com.kioskremote.bthid.ui.theme.SodaDimens
import com.kioskremote.bthid.ui.theme.SodaShapes
import com.kioskremote.bthid.ui.theme.SodaType

/**
 * 按下立即回報、手指離開才放開。
 * 手勢被系統取消、切換分頁或畫面消失時也一定會呼叫 onUp，電腦端不會卡鍵。
 */
fun Modifier.holdGesture(onDown: () -> Unit, onUp: () -> Unit): Modifier = composed {
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    pointerInput(Unit) {
        awaitEachGesture {
            val first = awaitFirstDown()
            first.consume()
            down()
            try {
                do {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id }
                    change?.consume()
                } while (change?.pressed == true)
            } finally {
                up()
            }
        }
    }
}

/** 全畫面唯一的黃色按鈕，只給最重要的連線操作。 */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val c = Soda.colors
    Box(
        modifier = modifier
            .heightIn(min = SodaDimens.minTouch)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = SodaType.key,
            color = c.onPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(SodaShapes.button)
                .background(if (pressed) Color(0xFFE6CF00) else c.primary)
                .border(2.dp, if (focused) c.textPrimary else Color.Transparent, SodaShapes.button)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

/** 綠色文字動作，觸控高度至少 48dp。 */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    chevron: Boolean = false,
    enabled: Boolean = true,
    description: String? = null,
) {
    val c = Soda.colors
    Row(
        modifier = modifier
            .heightIn(min = SodaDimens.minTouch)
            .clip(SodaShapes.smallKey)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text, style = SodaType.link, color = c.action)
        if (chevron) SodaIcon(R.drawable.ic_chevron_right, c.action, 14)
    }
}

@Composable
fun SodaIcon(@DrawableRes id: Int, tint: Color, sizeDp: Int, modifier: Modifier = Modifier) {
    Icon(painterResource(id), contentDescription = null, tint = tint, modifier = modifier.size(sizeDp.dp))
}

/**
 * 一般鍵帽：視覺高度 43dp，觸控範圍含四周間距（共 50dp），相鄰鍵不重疊。
 */
@Composable
fun SodaKey(
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    iconAtEnd: Boolean = false,
    description: String? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val c = Soda.colors
    Box(
        modifier = modifier
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .padding(SodaDimens.keyGap / 2),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SodaDimens.keyHeight)
                .clip(SodaShapes.key)
                .background(if (pressed) c.pressed else c.surface)
                .border(if (focused) 2.dp else 1.dp, if (focused) c.action else c.border, SodaShapes.key)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val glyph = @Composable { if (icon != null) SodaIcon(icon, c.textPrimary, 18) }
            if (!iconAtEnd) glyph()
            if (label != null) {
                // 放大字體時自動縮到放得下，鍵名不截斷
                BasicText(
                    label,
                    style = SodaType.key.copy(color = c.textPrimary),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = SodaType.key.fontSize),
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (iconAtEnd) glyph()
        }
    }
}
