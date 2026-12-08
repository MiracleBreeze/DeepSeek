package com.deepseek.android.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 原版 `text-style.tsv` 里 clone 当前 `DsType`/`DsEmphasized` 未覆盖的组件级样式（P1 的 51 行 none）。
 *
 * 值来自 docs3/text-style.tsv；只收 P1 审计里出现次数/优先级最高的组件样式，
 * 供 AppAlert/AppButton/AppChip/AppContextMenu/CupertinoPicker/Citation/SelectionToolbar/auth 等新页面使用。
 * lineHeight=0 表示原版没有显式设置 lineHeight（用行高默认）。
 */
object DsComponentType {
    /** AppAlertDefaults.titleTextStyle：18/0/500。 */
    val appAlertTitle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium)
    /** AppAlertDefaults.descriptionTextStyle：15/0/400。 */
    val appAlertDescription = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal)

    /** AppButtonDefaults.mediumTextStyle：16/0/500。 */
    val buttonMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium)
    /** AppButtonDefaults.smallTextStyle：14/0/500。 */
    val buttonSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)

    /** AppChipDefaults.textStyle：14/-/500。 */
    val chip = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)

    /** AppContextMenuDefaults.textStyle：16/-/400。 */
    val contextMenu = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal)

    /** CupertinoPickerDefaults.textStyle：20/35/400。 */
    val cupertinoPicker = TextStyle(fontSize = 20.sp, lineHeight = 35.sp, fontWeight = FontWeight.Normal)

    /** brandBadgeTextStyle：8/11/400。 */
    val brandBadge = TextStyle(fontSize = 8.sp, lineHeight = 11.sp, fontWeight = FontWeight.Normal)
    /** citationItemTextStyle：9/12/500。 */
    val citationItem = TextStyle(fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium)
    /** markdownTypographyV2：26/39/700（Markdown 大标题）。 */
    val markdownH1 = TextStyle(fontSize = 26.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold)

    /** SelectionToolbarItem：15/-/400。 */
    val selectionToolbar = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal)

    /** authv2 输入框 placeholder：16/-/400；prefix：16/-/500。 */
    val authPlaceholder = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal)
    val authPrefix = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium)

    /** OneTapLoginPhoneInfo：12/0/500。 */
    val oneTapInfo = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
    /** OnboardingUI：14/-/400。 */
    val onboarding = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal)
    /** VerifyDisabledMobileUI：15/-/400。 */
    val verifyDisabled = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal)
}
