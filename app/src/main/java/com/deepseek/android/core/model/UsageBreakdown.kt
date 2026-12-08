package com.deepseek.android.core.model

import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * M509：用量明细（对齐参考版 的「本轮消耗额度」面板）。
 *
 * **官方怎么做的**：
 * 面板是**服务端数据驱动的通用容器** —— 消息 JSON 的第 20 个字段 `usage_breakdown`，
 * 客户端不做任何金额计算，所有文字/数量/单价/金额都是服务端格式化好的字符串；
 * 客户端只硬编码三个列标签（`usage_unit_price`「单价」/`usage_quantity`「用量」/`usage_amount`「金额」）
 * 和一堆样式常量。下发受服务端按 `x-client-version >= 当前版` 控制。
 *
 * **我们的做法**：官方那条链路是 `chat.deepseek.com`（本项目禁止直连），
 * 公开 API 只给 `usage`（计费用量）。所以这里保留**同一套 schema**，
 * 数据由 [UsageBreakdownFactory] 用「官方价目表 + 官方口径」本地计算。
 */
@Serializable
data class UsageBreakdown(
    val sections: List<UsageSection> = emptyList(),
    val title: String? = null,
    val description: String? = null,
    val badges: List<UsageBadge> = emptyList(),
    val cost: List<UsageCost> = emptyList(),
    val footer: UsageFooter? = null,
)

@Serializable
data class UsageSection(
    val items: List<UsageItem> = emptyList(),
    val title: String? = null,
)

/** 面板里的一个条目（官方 `Item`：5 个字段全是 String）。 */
@Serializable
data class UsageItem(
    val title: String = "",
    val quantity: String = "",
    val subtitle: String? = null,
    /** 官方字段名 `unit_price`，UI 标签「单价」。 */
    val unitPrice: String? = null,
    /** 金额（已格式化，含「元」）。 */
    val cost: String? = null,
)

/** 官方 `Badge`：`style` 只有 `primary` / `secondary`（线上实际下发小写）。 */
@Serializable
data class UsageBadge(
    val text: String = "",
    val style: String = "secondary",
)

/** 官方 `Cost`：右上角总金额。 */
@Serializable
data class UsageCost(
    val value: String = "",
    val label: String? = null,
    val currency: String? = null,
)

/** 官方 `Footer`：`progress` 为 0.0~1.0，喂 `LinearProgressIndicator`。 */
@Serializable
data class UsageFooter(
    val text: String? = null,
    val progress: Double? = null,
)

/**
 * M509：按官方价目表 + 官方口径，由公开 API 的 `usage` 生成面板数据。
 *
 * 价目（`api-docs.deepseek.com/zh-cn/quick_start/pricing/`，单位：元 / 百万 tokens）：
 *
 * | | 输入（缓存命中） | 输入（缓存未命中） | 输出 |
 * |---|---|---|---|
 * | deepseek-flash 空闲 | 0.02 | 1 | 4 |
 * | deepseek-flash 高峰 | 0.04 | 2 | 8 |
 * | deepseek-v4-pro 空闲 | 0.15 | 4.5 | 13.5 |
 * | deepseek-v4-pro 高峰 | 0.3 | 9 | 27 |
 *
 * 高峰时段 = 北京时间**周一至周五 9:00–12:00、14:00–18:00**，其余（含周末/法定节假日）为空闲；
 * 空闲价 = 高峰价的一半。（法定节假日我们拿不到日历，按工作日近似。）
 */
object UsageBreakdownFactory {

    /** 官方 `footer.progress` 分母：1Mi − 32Ki。 */
    const val CONTEXT_WINDOW = 1_015_808

    /** tokens 每「百万」的换算基数。 */
    private const val PER_MILLION = 1_000_000.0

    data class Price(val cacheHit: Double, val inputMiss: Double, val output: Double)

    fun price(model: String, peak: Boolean): Price {
        val pro = model.contains("pro", ignoreCase = true)
        return if (pro) {
            if (peak) Price(0.30, 9.0, 27.0) else Price(0.15, 4.5, 13.5)
        } else {
            if (peak) Price(0.04, 2.0, 8.0) else Price(0.02, 1.0, 4.0)
        }
    }

    /**
     * 北京时间是否处于高峰时段（周一至周五 9–12、14–18，**不含法定节假日**）。
     *
     * 节假日整天按空闲价 —— 依据 DeepSeek 价格页口径 + `CnHolidays` 里的国务院放假通知。
     */
    fun isPeak(nowMillis: Long): Boolean {
        // M515：法定节假日 = 整天空闲
        if (CnHolidays.isHoliday(nowMillis)) return false
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowMillis }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return false
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return hour in 9..11 || hour in 14..17
    }

    /** 官方金额格式：最多 6 位小数、去掉尾零（样本：0.00006 / 0.000672 / 0.000732）。 */
    fun money(value: Double): String {
        val text = String.format(java.util.Locale.US, "%.6f", value)
            .trimEnd('0')
            .trimEnd('.')
        return if (text.isEmpty()) "0" else text
    }

    fun unitPriceText(value: Double): String {
        val n = if (value == value.toLong().toDouble()) value.toLong().toString() else money(value)
        return "$n 元 / 百万 tokens"
    }

    /**
     * @param cumulativeOutputTokens 截止到本轮的累计输出 token（喂 `footer.progress`；
     *        官方用它自己的 `accumulated_token_usage`，这个值我们拿不到，用累计输出去近似）
     */
    fun build(
        usage: com.deepseek.android.core.backend.StreamChunk.Usage,
        model: String,
        nowMillis: Long = System.currentTimeMillis(),
        cumulativeOutputTokens: Long = usage.outputTokens,
    ): UsageBreakdown {
        val peak = isPeak(nowMillis)
        val price = price(model, peak)
        val items = mutableListOf<UsageItem>()

        if (usage.cacheReadTokens > 0) {
            val cost = usage.cacheReadTokens * price.cacheHit / PER_MILLION
            items += UsageItem(
                title = "输入",
                subtitle = "缓存命中",
                unitPrice = unitPriceText(price.cacheHit),
                quantity = "${usage.cacheReadTokens} tokens",
                // 官方在金额与货币之间插入 U+00A0（`append(160)`），保证不折行
                cost = "${money(cost)}\u00A0元",
            )
        }
        if (usage.inputTokens > 0) {
            val cost = usage.inputTokens * price.inputMiss / PER_MILLION
            items += UsageItem(
                title = "输入",
                // 官方样本只有「输入 / 缓存未命中」，没有缓存命中时 subtitle 就是它
                subtitle = "缓存未命中",
                unitPrice = unitPriceText(price.inputMiss),
                quantity = "${usage.inputTokens} tokens",
                // 官方在金额与货币之间插入 U+00A0（`append(160)`），保证不折行
                cost = "${money(cost)}\u00A0元",
            )
        }
        if (usage.outputTokens > 0) {
            val cost = usage.outputTokens * price.output / PER_MILLION
            items += UsageItem(
                title = "输出",
                subtitle = null,
                unitPrice = unitPriceText(price.output),
                quantity = "${usage.outputTokens} tokens",
                // 官方在金额与货币之间插入 U+00A0（`append(160)`），保证不折行
                cost = "${money(cost)}\u00A0元",
            )
        }

        val total = totalCost(usage, price)
        val progress = (cumulativeOutputTokens.toDouble() / CONTEXT_WINDOW).coerceIn(0.0, 1.0)
        val percent = (progress * 100).roundToInt()
        return UsageBreakdown(
            title = "本轮消耗额度",
            description = if (peak) "按「高峰时段」价格估算" else "按「空闲时段」价格估算",
            sections = listOf(UsageSection(items = items)),
            // 「免费」徽章由服务端按账号免费额度下发，我们拿不到余额接口 → 不显示
            badges = emptyList(),
            cost = listOf(UsageCost(value = "${money(total)}\u00A0元")),
            footer = UsageFooter(
                text = "截止到本轮，上下文已占用 $percent%",
                progress = progress,
            ),
        )
    }

    /**
     * M515：**第三方 Provider** 用的「只显示 token、不算钱」版本。
     *
     * 原因：第三方接口（如 TokenRhythm）的计价与 DeepSeek 官方价目表无关，
     * 套官方单价会显示**假金额**。用户已确认：第三方只显示 token 用量。
     *
     * 与 [build] 的差异：
     * - 没有 `unitPrice` / （对应三列表格里只剩「用量」）；
     * - 没有 （右上角金额不显示）；
     * - 标题改为「本轮 token 用量」、描述说明计价不适用；
     * - `footer` 与官方同口径（分母仍是 1,015,808）。
     */
    fun buildTokensOnly(
        usage: com.deepseek.android.core.backend.StreamChunk.Usage,
        cumulativeOutputTokens: Long = usage.outputTokens,
    ): UsageBreakdown {
        val items = mutableListOf<UsageItem>()
        if (usage.cacheReadTokens > 0) {
            items += UsageItem(title = "输入", subtitle = "缓存命中", quantity = "${usage.cacheReadTokens} tokens")
        }
        if (usage.inputTokens > 0) {
            items += UsageItem(title = "输入", subtitle = "缓存未命中", quantity = "${usage.inputTokens} tokens")
        }
        if (usage.outputTokens > 0) {
            items += UsageItem(title = "输出", subtitle = null, quantity = "${usage.outputTokens} tokens")
        }
        val progress = (cumulativeOutputTokens.toDouble() / CONTEXT_WINDOW).coerceIn(0.0, 1.0)
        val percent = (progress * 100).roundToInt()
        return UsageBreakdown(
            title = "本轮 token 用量",
            description = "第三方接口不套用 DeepSeek 价目，仅统计 token",
            sections = listOf(UsageSection(items = items)),
            badges = emptyList(),
            cost = emptyList(),
            footer = UsageFooter(
                text = "截止到本轮，上下文已占用 $percent%",
                progress = progress,
            ),
        )
    }
    /** 合计金额（元）。测试里直接用它核对官方样本。 */
    fun totalCost(usage: com.deepseek.android.core.backend.StreamChunk.Usage, price: Price): Double =
        (usage.cacheReadTokens * price.cacheHit +
            usage.inputTokens * price.inputMiss +
            usage.outputTokens * price.output) / PER_MILLION
}
