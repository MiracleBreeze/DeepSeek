package com.deepseek.android.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.R
import com.deepseek.android.ui.theme.DsSize
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * 设置子页通用骨架（官方包实测：返回圆钮 32dp、标题 16sp 居中、行高 48dp、
 * 行标题左 32dp、数值右 24dp、卡片间距 28dp）。
 */
@Composable
fun SettingsSubScaffold(
    title: String,
    onBack: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = LocalDsColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.settingsPageBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(DsSize.settingsTopBarHeight)) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = colors.backCircle,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 13.dp)
                    .size(DsSize.settingsBackCircle),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(R.drawable.ic_chevron_left_outline_20),
                        contentDescription = "返回",
                        // 官方返回图标节点 55px = 20dp
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(colors.textPrimary),
                    )
                }
            }
            Text(
                text = title,
                fontSize = 16.sp,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            content()
        }
        footer?.invoke()
    }
}

/** 子页里的小节标题（13sp/18sp，同主设置页）。 */
@Composable
fun SubSectionLabel(text: String) {
    Text(
        text = text,
        style = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
        color = LocalDsColors.current.textSecondary,
        modifier = Modifier
            .padding(start = 32.dp, bottom = 8.dp)
            .heightIn(min = 18.dp),
    )
}

/** 子页卡片：白底、16dp 圆角、左右 16dp 外边距。 */
@Composable
fun SubCard(content: @Composable () -> Unit) {
    Surface(
        color = LocalDsColors.current.surfaceSettings,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Column { content() }
    }
}

/** 子页行：高 48dp；可带 20dp 图标、右侧数值与 chevron；点击生效。 */
@Composable
fun SubRow(
    title: String,
    value: String? = null,
    icon: Int? = null,
    chevron: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(colors.textPrimary),
            )
            Spacer(Modifier.width(14.dp))
        }
        Text(text = title, fontSize = 16.sp, color = colors.textPrimary)
        Spacer(Modifier.weight(1f))
        if (value != null) {
            Text(text = value, fontSize = 14.sp, color = colors.textSecondary)
        }
        if (chevron) {
            Spacer(Modifier.width(4.dp))
            Image(
                painter = painterResource(R.drawable.ic_chevron_right_outline_20),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(colors.textTertiary),
            )
        }
    }
}

/** 数据管理页顶部的说明段落（官方在 y411，左右 32dp）。 */
@Composable
fun SubParagraph(text: String) {
    Text(
        text = text,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        color = LocalDsColors.current.textPrimary,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 12.dp),
    )
}
