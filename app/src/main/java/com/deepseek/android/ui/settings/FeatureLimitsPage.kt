package com.deepseek.android.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.data.FeatureCatalog
import com.deepseek.android.data.FeatureStatus
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * M546：**功能与限制**（只读说明页）。
 *
 * 内容来自 `FeatureCatalog`。
 * 目的：让用户一眼看清"哪些能用、哪些有限制、哪些没做"，也方便我们对外说明。
 */
@Composable
fun FeatureLimitsPage(onBack: () -> Unit) {
    val colors = LocalDsColors.current
    SettingsSubScaffold(title = "功能与限制", onBack = onBack) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = "本页列出当前版本的完整能力与已知限制。状态只有三档：可用 / 有限制 / 暂未支持。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        FeatureCatalog.grouped().forEach { (status, items) ->
            if (items.isEmpty()) return@forEach
            Spacer(Modifier.height(12.dp))
            SubSectionLabel("${status.label}（${items.size}）")
            SubCard {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            StatusChip(status)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = item.note,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "版本 ${com.deepseek.android.BuildConfig.VERSION_NAME} · 开源 AGPL-3.0 · 本地运行、不收集数据",
            fontSize = 12.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** 状态小标签：可用=淡绿、有限制=淡黄、暂未支持=淡灰。 */
@Composable
private fun StatusChip(status: FeatureStatus) {
    val colors = LocalDsColors.current
    val (bg, fg) = when (status) {
        FeatureStatus.FULL -> colors.chipSelectedBg to colors.textPrimary
        FeatureStatus.LIMITED -> colors.surfaceMuted to colors.textSecondary
        FeatureStatus.PLANNED -> colors.surfaceMuted to colors.textSecondary
    }
    Text(
        text = when (status) {
            FeatureStatus.FULL -> "✓"
            FeatureStatus.LIMITED -> "◐"
            FeatureStatus.PLANNED -> "—"
        },
        fontSize = 11.sp,
        color = fg,
        modifier = Modifier
            .width(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(vertical = 2.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}
