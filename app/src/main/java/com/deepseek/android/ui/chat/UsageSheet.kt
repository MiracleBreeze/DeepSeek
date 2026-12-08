package com.deepseek.android.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.R
import com.deepseek.android.core.model.UsageBreakdown
import com.deepseek.android.ui.components.DsOverrideFontScale
import com.deepseek.android.ui.components.LocalDsFontRatio
import com.deepseek.android.ui.components.dsSp
import com.deepseek.android.core.model.UsageItem
import com.deepseek.android.core.model.UsageSection
import com.deepseek.android.ui.components.DsModalBottomSheet
import com.deepseek.android.ui.theme.DsColors
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * M536：上下文压缩状态（从 `ChatUiState` 传进用量面板）。
 *
 * `covered` 是**消息条数**（一问一答 = 2），不是对话轮数 —— M532 的横条文案写的是「轮」，
 * 与实际不符，本轮改成「条」。
 */
data class UsageCompaction(
    val summary: String? = null,
    val covered: Int = 0,
    val trimmed: Boolean = false,
    val running: Boolean = false,
    /** 手动压缩的一次性结果说明（没有可压缩的 / 失败）。 */
    val note: String? = null,
    /** M540：上下文窗口（tokens，设置里可调；压缩就是按它触发的）。 */
    val windowTokens: Int = 64_000,
    /** M540：当前估算占用（`max(字符估算, 上一轮 usage.inputTokens)`）。 */
    val usedTokens: Int = 0,
    /** M545：是否处于高级模式 —— 只控制「查看摘要 / 立即压缩」是否显示，用量行始终显示。 */
    val advanced: Boolean = true,
    /** M540：预设里的「带给模型的历史条数」，0 = 不限（与自动压缩是两套裁剪）。 */
    val limitMessages: Int = 0,
) {
    val hasSummary: Boolean get() = !summary.isNullOrBlank()
}

/**
 * M505–M512：用量明细弹层（参考版「本轮消耗额度」）。
 *
 * 结构照官方截图逐项对齐（用户要求「一模一样」，不是「看起来像」）：
 * ```
 * [拖拽条 36×4]
 * [图标20] 本轮消耗额度 [徽章] ……………………………… 0.000564 元     ← 金额 28sp、货币 13.6sp
 * 按「空闲时段」价格估算                                        ← 13sp 次要色
 * ┌──────────────────────────────────────────────┐            ← 浅灰卡：圆角20、内边距28/32
 * │ 输入           单价      1 元 / 百万 tokens   │            ← 左列自适应；右表两列：
 * │ 缓存未命中      用量           60 tokens      │              标签列固定 44dp（左对齐）
 * │ ────────────────────────────────────────────  │              数值列右对齐；分隔线只跨表格
 * │ 输出           单价      4 元 / 百万 tokens   │
 * │                用量          126 tokens       │
 * │                金额        0.000504 元        │
 * └──────────────────────────────────────────────┘
 * ◎ 截止到本轮，上下文已占用 0%                                 ← 圆环 + 13sp 文案
 * ─────────────────────────────────────────────                 ← M536：压缩区（自加，非官方）
 * 上下文   早期 6 条已摘要                       查看摘要 立即压缩
 * ```
 *
 * M536：上下文压缩状态原来在消息列表顶部是一条**永久**横条（用户反馈「一直存在」），
 * 本轮去掉横条，状态与入口都收进这个面板。注意 `covered` 是**消息条数**，不是对话轮数。
 */
@Composable
fun UsageSheetContent(
    breakdown: UsageBreakdown,
    onDismiss: () -> Unit,
    /** M536：上下文压缩状态与入口（默认不显示这一区） */
    compaction: UsageCompaction = UsageCompaction(),
    onCompactNow: (() -> Unit)? = null,
    onShowSummary: (() -> Unit)? = null,
) {
    val colors = LocalDsColors.current
    // 官方截图实测：卡片左右各内缩 16.0dp（我们原来是 20dp）
    val hPad = 16.dp
    val sectionGap = 10.dp
    // 右表宽度：官方实测表格区约占内容宽 55%（标签列 + 数值列），这里用固定宽度保证对齐
    // 表格列宽随非线性倍率放大（否则大字号下数值会被挤断行）
    val tableWidth = 196.dp * LocalDsFontRatio.current

    // 官方实测（截图像素）：sheet 底色 #F8F8F8（248），卡片纯白（255）—— 我们是反的，这里换过来
    // 官方实测（截图像素）：sheet 底 #F8F8F8（248）、卡片 #FFFFFF（255）
    val dark = colors.codeBg.luminance() < 0.5f
    // 官方 LIGHT 背景色组 d[0] = #F5F5F5、卡片 d[1] = #FFFFFF（第二版取证 ）
    val sheetContainer = if (dark) colors.sheetBg else Color(0xFFF5F5F5)
    // M518：官方这个面板在 OverrideFontScale 里（`Lj40;->q()` case 2 / `Lld;->case 1`）——
    // 即 sp→px 走平台非线性曲线，系统字号调大时与官方一致
    DsOverrideFontScale {
    DsModalBottomSheet(onDismissRequest = onDismiss, containerColor = sheetContainer) {
        // ---- 官方 sheet 顶部有 36×4 的拖拽条 ----
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .padding(top = 5.dp, bottom = 9.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.textSecondary.copy(alpha = 0.25f)),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = hPad, end = hPad),
        ) {
            // ---- 标题行：图标 + 标题 + 徽章 …… 合计金额 ----
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.ic_usage_outline_20),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colors.textPrimary),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                // 官方 Title = Caption(13/20) + fontWeight（§P0-2 的 8 个 getter）
                Text(
                    text = breakdown.title.orEmpty(),
                    // 官方 Title = Caption(13/20) + weight 500（第二版取证 ）
                    fontSize = dsSp(13f),
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                )
                breakdown.badges.forEach { badge ->
                    Spacer(Modifier.width(6.dp))
                    UsageBadgeChip(badge.text)
                }
                Spacer(Modifier.weight(1f))
                breakdown.cost.firstOrNull()?.let { cost ->
                    UsageCostText(value = cost.value, currency = cost.currency)
                }
            }
            breakdown.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Spacer(Modifier.height(6.dp))
                // 官方 Note = 12/18
                // 官方 Caption = 13sp / 20sp
                Text(text = desc, fontSize = dsSp(13f), lineHeight = dsSp(20f), color = colors.textSecondary)
            }
            Spacer(Modifier.height(14.dp))

            // ---- Sections ----
            breakdown.sections.forEach { section ->
                if (section.items.isEmpty()) return@forEach
                UsageSectionCard(section = section, colors = colors, tableWidth = tableWidth)
                Spacer(Modifier.height(sectionGap))
            }

            // ---- Footer：圆环 + 文案 ----
            breakdown.footer?.let { footer ->
                // 官方底部是**居中**的（实测整组中心 545 ≈ 屏幕中心 540；我们原来左对齐）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    footer.progress?.let { p ->
                        UsageRing(
                            progress = p.toFloat(),
                            base = colors.textSecondary,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    // 官方 FooterText = Note(12/18).copy(fontSize = 8.sp)
                    Text(
                        text = footer.text.orEmpty(),
                        // 官方 FooterText = 12sp / 18sp / weight 500（第二版取证推翻了 8sp）
                        fontSize = dsSp(12f),
                        lineHeight = dsSp(18f),
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                    )
                }
            }
            // ---- M536：上下文压缩（查看摘要 / 立即压缩）----
            // M545：这两个入口属于「高级功能」；普通模式下不显示（下面的用量行仍然显示）
            if (compaction.advanced && (onCompactNow != null || onShowSummary != null || compaction.hasSummary)) {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(thickness = 1.dp, color = colors.hairline.copy(alpha = 0.7f))
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "上下文", fontSize = dsSp(13f), color = colors.textSecondary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = when {
                            compaction.running -> "正在压缩…"
                            compaction.note != null -> compaction.note
                            !compaction.hasSummary && !compaction.trimmed -> "未压缩"
                            compaction.trimmed -> "早期 ${compaction.covered} 条已丢弃"
                            else -> "早期 ${compaction.covered} 条已摘要"
                        },
                        fontSize = dsSp(13f),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (compaction.hasSummary && onShowSummary != null) {
                        CompactAction(text = "查看摘要", enabled = true, onClick = onShowSummary)
                        Spacer(Modifier.width(2.dp))
                    }
                    if (onCompactNow != null) {
                        CompactAction(
                            text = if (compaction.running) "压缩中…" else "立即压缩",
                            enabled = !compaction.running,
                            onClick = onCompactNow,
                        )
                    }
                }
                // M540：口径说明 —— 窗口是可调的那个数（压缩按它触发），与上面官方那行「已占用 x%」
                // （分母是服务端的 1,015,808）不是同一个数；预设的「历史条数」是另一套裁剪。
                Text(
                    text = buildString {
                        val pct = if (compaction.windowTokens > 0) {
                            (compaction.usedTokens * 100.0 / compaction.windowTokens).toInt().coerceIn(0, 999)
                        } else 0
                        append("已用约 ${formatTokens(compaction.usedTokens)} / ${formatTokens(compaction.windowTokens)}（$pct%）")
                        if (compaction.limitMessages > 0) {
                            append(" · 预设只带最近 ${compaction.limitMessages} 条")
                        }
                    },
                    fontSize = dsSp(11f),
                    lineHeight = dsSp(16f),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(40.dp))
        }
    }
    }
}

/** M540：token 数缩写（1234 → 1.2k，1234567 → 1.2M），面板里别把长的原始数摊出来。 */
private fun formatTokens(n: Int): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format(java.util.Locale.US, "%.1fk", n / 1_000.0)
    else -> n.toString()
}

/** M536：压缩区的文字按钮（13sp Medium，品牌蓝；禁用时半透明灰）。 */
@Composable
private fun CompactAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    Text(
        text = text,
        fontSize = dsSp(13f),
        fontWeight = FontWeight.Medium,
        color = if (enabled) colors.brand else colors.textSecondary.copy(alpha = 0.5f),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** 官方徽章：描边小胶囊（不是实心块），12sp 次要色。 */
@Composable
private fun UsageBadgeChip(text: String) {
    val colors = LocalDsColors.current
    // 官方 Badge：圆角 5dp、描边 1dp、内边距横 6 / 纵 1、字号 12sp SemiBold（§P1-8）
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .border(1.dp, colors.pillBorder, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(
            text = text,
            fontSize = dsSp(12f),
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary,
        )
    }
}

/**
 * 合计金额：金额 28sp + 货币 13.6sp Medium，中间 **U+00A0**（官方 `append(160)`）。
 * `value` 里已带 NBSP+元时不再重复拼。
 */
@Composable
private fun UsageCostText(value: String, currency: String?) {
    val colors = LocalDsColors.current
    val annotated = buildAnnotatedString {
        append(value)
        if (!currency.isNullOrEmpty()) {
            withStyle(SpanStyle(fontSize = dsSp(13.6f), fontWeight = FontWeight.Medium)) {
                append('\u00A0')
                append(currency)
            }
        }
    }
    // 官方合计 = HeaderCost 派生 28sp / weight 700 / Monospace（像素实测 49px 与 28sp Monospace 吻合）
    Text(
        text = annotated,
        // 官方 HeaderCost = 20sp / weight 700 / Monospace / lineHeight 23（28 是 RowCost 覆盖值，不是表头合计）
        fontSize = dsSp(20f),
        lineHeight = dsSp(23f),
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        color = colors.textPrimary,
    )
}

@Composable
private fun UsageSectionCard(section: UsageSection, colors: DsColors, tableWidth: androidx.compose.ui.unit.Dp) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .padding(horizontal = 28.dp, vertical = 32.dp),
    ) {
        section.title?.takeIf { it.isNotBlank() }?.let {
            // 官方 SectionTitle = Caption.copy(fontWeight, lineHeight = 19sp) → 字号仍是 13sp
            // 官方 SectionTitle = 13sp / 19sp / weight 500
            Text(text = it, fontSize = dsSp(13f), lineHeight = dsSp(19f), fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Spacer(Modifier.height(10.dp))
        }
        section.items.forEachIndexed { index, item ->
            if (index > 0) {
                // 官方分隔线只跨右侧表格区（不是整卡宽）
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = colors.hairline.copy(alpha = 0.7f),
                        modifier = (if (LocalDsFontRatio.current > 1.05f) Modifier.fillMaxWidth() else Modifier.width(tableWidth))
                            .padding(vertical = 1.dp),
                    )
                }
            }
            UsageItemRow(item = item, colors = colors, tableWidth = tableWidth)
        }
    }
}

/**
 * 一个条目：左边 title + subtitle（自适应）；右边表格 3 行 —— 标签列固定 44dp 左对齐、数值右对齐。
 * 官方截图里「单价/用量/金额」三列是**严格对齐**的，不是紧跟在标题后面。
 */
@Composable
private fun UsageItemRow(item: UsageItem, colors: DsColors, tableWidth: androidx.compose.ui.unit.Dp) {
    // 官方在系统字号放大后会**整体重排**（`取证2/定标截图/p02_panel_scale130.png` 实测）：
    // 标题与副标题并到一行，三个字段变成「标签左 / 数值右」的整行，分隔线占满卡片宽。
    if (LocalDsFontRatio.current > 1.05f) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = item.title, fontSize = dsSp(14f), lineHeight = dsSp(22f), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                item.subtitle?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(text = it, fontSize = dsSp(12f), lineHeight = dsSp(18f), color = colors.textSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                UsageField(colors, "单价", item.unitPrice)
                UsageField(colors, "用量", item.quantity)
                UsageField(colors, "金额", item.cost)
            }
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // 官方 ItemTitle = Detail(14/22) + weight 500
            Text(text = item.title, fontSize = dsSp(14f), lineHeight = dsSp(22f), fontWeight = FontWeight.Medium, color = colors.textPrimary)
            item.subtitle?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(2.dp))
                Text(text = it, fontSize = dsSp(12f), lineHeight = dsSp(18f), color = colors.textSecondary)
            }
        }
        Column(
            modifier = Modifier.width(tableWidth),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            UsageField(colors, "单价", item.unitPrice)
            UsageField(colors, "用量", item.quantity)
            UsageField(colors, "金额", item.cost)
        }
    }
}
@Composable
private fun UsageField(colors: DsColors, label: String, value: String?) {
    if (value.isNullOrBlank()) return
    // 必须 fillMaxWidth：否则 Row 只按内容宽包裹，数值不会右对齐到卡片右边（官方是右对齐到 955px）
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            // 官方 label 列 = Detail(14/22)，默认字体
            fontSize = dsSp(14f),
            lineHeight = dsSp(22f),
            color = colors.textSecondary,
            modifier = Modifier.width(46.dp),
        )
        Text(
            text = value,
            // 官方 value 列 = FieldValue = Detail + FontFamily.Monospace（等宽）
            fontSize = dsSp(14f),
            lineHeight = dsSp(22f),
            fontFamily = FontFamily.Monospace,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 官方底部指示器：**Material3 `CircularProgressIndicator` 的 determinate 重载**（§P0-1 已确认，
 * 不是我先前自绘的 Canvas，也不是线性条）。参数来自 `Li57;->l`：
 * 容器 18dp 宽 / 17dp 高、环厚  = **2.5dp**、前景 = 基础色 **35%**、轨道 = 基础色 **15%**。
 */
@Composable
private fun UsageRing(progress: Float, base: Color, modifier: Modifier = Modifier) {
    CircularProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier.width(18.dp).height(17.dp),
        color = base.copy(alpha = 0.35f),
        strokeWidth = 2.5.dp,
        trackColor = base.copy(alpha = 0.15f),
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
    )
}
