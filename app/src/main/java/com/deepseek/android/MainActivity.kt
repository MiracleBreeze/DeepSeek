package com.deepseek.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.deepseek.android.data.SettingsStore
import com.deepseek.android.ui.chat.ChatScreen
import com.deepseek.android.ui.theme.DsgoogTheme
import com.deepseek.android.ui.theme.LocalDsColors
import com.deepseek.android.ui.theme.applyWindowTheme
import com.deepseek.android.ui.theme.fontStepToScale
import com.deepseek.android.ui.theme.isSystemDark
import com.deepseek.android.ui.theme.resolveColorMode

class MainActivity : ComponentActivity() {
    private lateinit var settings: SettingsStore
    private var themeMode by mutableStateOf("system")
    private var fontSizeStep by mutableStateOf(2)
    private var fontFollowSystem by mutableStateOf(true)
    /** M545：首启向导是否走完（走完后置 true 触发重组，进入聊天页）。 */
    private var onboardingDone by mutableStateOf(true)
    /** M650：首次进入的引导 + 免责声明 */
    private var introDone by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 多进程 WebView：本进程先隔离数据目录（否则 :web 进程活着时主进程一建 WebView 就崩）
        com.deepseek.android.util.WebViewProcess.ensure()
        settings = SettingsStore(this)
        // M545：老用户迁移 —— 已经有 Key / 预设 / 会话的人直接是「高级模式」且跳过首启向导
        settings.migrateAdvancedModeOnce(
            hasLegacyUsage = com.deepseek.android.data.ApiKeyStore(this).officialKey != null ||
                com.deepseek.android.data.TonePresetStore(this).load().size > 1 ||
                com.deepseek.android.data.SessionStore(this).load().isNotEmpty(),
        )
        // M548：调试开关 —— `adb shell am start -n com.deepseek.android/.MainActivity --ez force_onboarding true`
        // 只在 debug 构建生效，用来真机验证首启向导（不会改动已保存的状态，除非走完向导）。
        val forceOnboarding = BuildConfig.DEBUG && intent?.getBooleanExtra("force_onboarding", false) == true
        // M550：慢动作调试 —— 让设置页转场慢 N 倍，便于抓帧核对（只 DEBUG）
        if (BuildConfig.DEBUG) {
            intent?.getIntExtra("anim_slowdown", 0)?.takeIf { it > 0 }?.let {
                com.deepseek.android.ui.settings.SettingsPageTransition.slowMotionScale = it.toFloat()
            }
        }
        val forceIntro = BuildConfig.DEBUG && intent?.getBooleanExtra("force_intro", false) == true
        introDone = settings.introAccepted && !forceIntro
        onboardingDone = settings.onboardingDone && !forceOnboarding
        themeMode = settings.themeMode
        fontSizeStep = settings.fontSizeStep
        fontFollowSystem = settings.fontFollowSystem
        enableEdgeToEdge()
        // M672：让内容**真正**画进状态栏区域 —— 否则设置聊天背景后，状态栏那条永远是窗口底色（白条）。
        // 聊天页自己用 statusBarsPadding 把控件让开，所以不会压到状态栏。
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        // M672：部分 ROM（如 ColorOS）会给状态栏强制加对比度底色，关掉它才能透出背景图
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        val dark = resolveColorMode(themeMode, isSystemDark(this))
        // M670：设置过聊天背景时，状态栏/窗口底色取背景图顶部平均色，避免出现一条白条
        val bgTop = com.deepseek.android.data.ChatBackgroundStore(this).topColor()
        applyWindowTheme(
            this,
            dark,
            background = bgTop?.let { androidx.compose.ui.graphics.Color(it) },
        )
        setContent {
            // themeMode 是 mutableState：设置页返回后 onResume 更新它会触发重组/窗口外观刷新。
            DsgoogTheme(
                darkTheme = resolveColorMode(themeMode, isSystemDark(this@MainActivity)),
                uiScale = if (fontFollowSystem) 1f else fontStepToScale(fontSizeStep),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = LocalDsColors.current.pageBg,
                ) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                        if (!introDone) {
                            // M650：首次进入 —— 说明 + 免责声明，必须勾选同意才继续
                            com.deepseek.android.ui.onboarding.IntroScreen {
                                settings.introAccepted = true
                                introDone = true
                            }
                        } else if (onboardingDone) {
                            ChatScreen()
                        } else {
                            // M545：普通模式首启向导（只填 API Key；页尾可勾「启用高级功能」）
                            com.deepseek.android.ui.onboarding.OnboardingScreen { advanced ->
                                settings.advancedMode = advanced
                                settings.onboardingDone = true
                                onboardingDone = true
                            }
                        }
                        com.deepseek.android.ui.components.DsToastHost()
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // M680：聊天页可见 = 用户正看着回答 → 收尾时不再额外弹「回答完成」通知
        com.deepseek.android.notify.AppForeground.visible = true
    }

    override fun onStop() {
        com.deepseek.android.notify.AppForeground.visible = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // M670：从设置页改完背景回来时，同步刷新状态栏颜色
        runCatching {
            val bgTop = com.deepseek.android.data.ChatBackgroundStore(this).topColor()
            applyWindowTheme(
                this,
                resolveColorMode(themeMode, isSystemDark(this)),
                background = bgTop?.let { androidx.compose.ui.graphics.Color(it) },
            )
        }
        themeMode = settings.themeMode
        fontSizeStep = settings.fontSizeStep
        fontFollowSystem = settings.fontFollowSystem
    }
}
