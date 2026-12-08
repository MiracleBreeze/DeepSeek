package com.deepseek.android.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.R
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * 多选分享底部面板（官方实测，证据 `re/share-sheet-evidence.md`）。
 *
 * 真值：面板白底圆角顶；「已选 N 组」居中 + 右侧 ✕；4 个 **52dp** 圆钮，
 * 中心间距 **92dp**（254px），圆下 14sp 标签；整体贴手势条（navigationBarsPadding）。
 * 颜色：生成图片/复制链接 蓝 #3B82F6、分享到微信 绿 #07C160、更多分享 浅蓝 #DCE9FF。
 */
@Composable
fun ShareSelectionBar(
    selectedCount: Int,
    onClose: () -> Unit,
    onGenerateImage: () -> Unit,
    onCopyLink: () -> Unit,
    onWeChat: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = LocalDsColors.current
    Surface2(color = colors.inputCard) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 7.dp),
        ) {
            // M166：官方标题墨迹 y2013，clone 2009 → 下移 1.5dp
            Box(modifier = Modifier.fillMaxWidth().height(28.dp).padding(top = 1.5.dp)) {
                Text(
                    text = "已选 $selectedCount 组",
                    // M166：官方墨迹 151×35px ≈ 14sp（clone 16sp 偏大）
                    fontSize = 14.sp,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center),
                )
                // 官方关闭按钮是图标，无障碍标签为「返回」（实测 [984,1989][1050,2055]）
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.ic_close_outline_24),
                    contentDescription = "返回",
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        // 官方图标 [984,1989][1050,2055]：右侧留白约 11dp、向下 2dp
                        .padding(end = 11.dp, top = 2.dp)
                        // 官方该图标 clickable=false（语义节点 66px）。Modifier.clickable 会把节点扩容到 48dp，
                        // 所以用 pointerInput 响应点击，语义边界保持 24dp
                        .pointerInput(Unit) { detectTapGestures { onClose() } }
                        .size(24.dp),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(colors.textPrimary),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ShareCircle("生成图片", R.drawable.ic_share_genimg_20, Color(0xFF52A0FF), onGenerateImage)
                ShareCircle("复制链接", R.drawable.ic_link_outline_20, Color(0xFF4E77FF), onCopyLink)
                ShareCircle("分享到微信", R.drawable.ic_share_outline_20, Color(0xFF07C160), onWeChat)
                ShareCircle("更多分享", R.drawable.ic_ellipsis_outline, Color(0xFFE0EDFF), onMore, darkIcon = false)
            }
        }
    }
}

@Composable
private fun ShareCircle(
    label: String,
    icon: Int,
    bg: Color,
    onClick: () -> Unit,
    darkIcon: Boolean = true,
) {
    // M166：官方四项等宽 190px（69dp）→ SpaceEvenly 后中心间距正好 254px
    Column(
        modifier = Modifier.width(69.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(bg)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(icon),
                // 官方这些圆形按钮**没有** content-desc（靠下方文字标签），加了反而多出节点
                contentDescription = null,
                // M135：官方分享圆钮内图标 ≈16dp（orig_share.png 量测：图标 45×40px）
            modifier = Modifier.size(21.dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(
                    if (darkIcon) Color.White else Color(0xFF3B82F6)
                ),
            )
        }
        Spacer(Modifier.height(10.dp))
        // 官方 ShareActionButton = 13sp/400（docs3/text-style.tsv）
        Text(text = label, fontSize = 13.sp, color = LocalDsColors.current.textPrimary)
    }
}

/** 只负责白底 + 顶部圆角，避免与 M3 Surface 的 tonal elevation 相互影响。 */
@Composable
private fun Surface2(color: Color, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(color),
    ) {
        content()
    }
}
