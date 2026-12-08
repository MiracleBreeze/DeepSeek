package com.deepseek.android.ui.chat

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deepseek.android.R
import com.deepseek.android.ui.theme.LocalDsColors
import java.io.File

/**
 * 分享图片预览页。
 *
 * 官方实测（`re/r67_official_share_image.png`）：点「生成图片」后不直接拉起分享，
 * 而是先弹出**预览层**：白色圆角面板 + 顶部拖拽条 + 图片卡片，
 * 底部两个胶囊按钮：「分享」（描边）/「保存图片」（品牌蓝实心）。
 */
@Composable
fun ShareImagePreview(
    file: File,
    onShare: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalDsColors.current
    val context = LocalContext.current
    val bitmap = remember(file) {
        runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // 官方预览遮罩 #ADADAD（≈0.32 黑）。Compose Dialog 自带 dim 是 0.6，需关掉后自己画
        val dialogView = LocalView.current
        SideEffect {
            (dialogView.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        }
        Box(modifier = Modifier.fillMaxSize()) {
            // 官方预览层的遮罩是**可点击且带 desc=关闭**的节点（[0,0][1080,903]），点空白处关闭
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(onClick = onClose)
                    .semantics { contentDescription = "关闭" },
            )
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = colors.settingsPageBg,
                modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 拖拽条
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .background(colors.hairline, CircleShape),
                    )
                    Spacer(Modifier.height(12.dp))

                    // 图片卡片
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(max = 400.dp),
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                            )
                        } else {
                            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                                Text("图片生成失败", color = colors.textSecondary)
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(
                        // M175：官方按钮行边距 55px(20dp)、间距 28px(10dp)；分享 296px(108dp)、保存 646px(235dp)
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // 分享（描边胶囊）
                        Surface(
                            shape = RoundedCornerShape(percent = 50),
                            color = Color.Transparent,
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.hairline),
                            modifier = Modifier.width(98.dp).height(48.dp).clickable(onClick = onShare),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_share_outline_20),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    colorFilter = ColorFilter.tint(colors.textPrimary),
                                )
                                Spacer(Modifier.width(8.dp))
                                // 官方按钮文字节点 92x40（2 字）→ 约 15sp，17sp 时宽高都偏大
                                Text("分享", fontSize = 15.sp, color = colors.textPrimary)
                            }
                        }
                        // 保存图片（品牌蓝实心）
                        Surface(
                            shape = RoundedCornerShape(percent = 50),
                            color = colors.brandPrimary,
                            modifier = Modifier.weight(1f).height(48.dp).clickable {
                                if (saveToGallery(context, file)) {
                                    com.deepseek.android.ui.components.DsToast.show("已保存到相册")
                                } else {
                                    com.deepseek.android.ui.components.DsToast.show("保存失败")
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_download_outline_20),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    colorFilter = ColorFilter.tint(Color.White),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("保存图片", fontSize = 15.sp, color = Color.White)
                            }
                        }
                    }

                    // 官方预览层只有「分享 / 保存图片」两个胶囊，没有额外关闭按钮（点遮罩关闭）
                }
            }
        }
    }
}

/** 把分享图写入系统相册（Pictures/DeepSeek）。 */
private fun saveToGallery(context: Context, file: File): Boolean = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/DeepSeek")
        }
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: return false
    context.contentResolver.openOutputStream(uri)?.use { out ->
        file.inputStream().use { input -> input.copyTo(out) }
    }
    true
}.getOrDefault(false)
