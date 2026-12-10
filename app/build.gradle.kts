import java.util.Properties

// M651：local.properties 在 android{} 之外读一次，debug/release 都能用
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.deepseek.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.deepseek.android"
        minSdk = 24
        targetSdk = 36
        // 版本号规则：major*10000 + minor*100 + patch（见 docs/VERSIONING.md）
        // 允许命令行覆盖版本号，用来产出「旧版本」包手测更新流程（包名/签名不变）：
        //   gradle assembleRelease -PversionCode=1 -PversionName=0.0.1
        // 不传时就是下面的正式版本号，正常构建不受影响。
        versionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 10112
        versionName = (project.findProperty("versionName") as String?) ?: "1.1.12"

        val localProps = Properties().apply {
            val file = rootProject.file("local.properties")
            if (file.exists()) file.inputStream().use { load(it) }
        }
        buildConfigField("String", "API_BASE_URL", "\"${localProps.getProperty("DEEPSEEK_BASE_URL") ?: "https://api.deepseek.com/v1"}\"")
    }

    // M627：正式签名。密钥与密码放在仓库外的 keystore.properties（已 .gitignore），
    // 文件缺失时跳过配置（不含密钥的机器仍能装配 debug）。
    signingConfigs {
        create("release") {
            val ksProps = Properties().apply {
                val f = rootProject.file("keystore.properties")
                if (f.exists()) f.inputStream().use { load(it) }
            }
            if (ksProps.getProperty("storeFile") != null) {
                storeFile = file(ksProps.getProperty("storeFile"))
                storePassword = ksProps.getProperty("storePassword")
                keyAlias = ksProps.getProperty("keyAlias")
                keyPassword = ksProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // M651：**只有 debug 构建**把本机 local.properties 里的 Key 编进去，方便自测。
            // release 绝不能带真 Key（否则 APK 一公开，所有人都能用我们的 Key 花钱）。
            buildConfigField("String", "API_KEY", "\"${localProps.getProperty("DEEPSEEK_API_KEY") ?: ""}\"")
            // M676：debug 也用 release 签名 —— 这样 debug 包可以**直接覆盖**已装的 release 包，
            // 便于用 `--es send_image <path>` 这类调试入口在真机上验证（正式发布不受影响）。
            if (rootProject.file("keystore.properties").exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            buildConfigField("String", "API_KEY", "\"\"")
            // M640：打开 R8（代码裁剪 + 混淆）与资源压缩。
            // 之前是 false：dex 43MB、APK 14.6MB、进程里 Code 段 28MB。
            // M645：给调试留一个开关 —— `gradle assembleRelease -Pminify=false`
            // 可以出"不裁剪"的 release 包（排查 R8 相关问题/需要可读栈时用），
            // 默认仍是裁剪版，不会被误改。
            val minify = (project.findProperty("minify") as String?)?.toBoolean() ?: true
            isMinifyEnabled = minify
            isShrinkResources = minify
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (rootProject.file("keystore.properties").exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// M494：本机 16GB 且常驻进程多，JUnit worker 默认堆太大时会撞上「页面文件太小」直接崩，
// 这里钉死测试 JVM 的堆上限（单测不需要大内存）。
tasks.withType<Test>().configureEach {
    maxHeapSize = "512m"
    jvmArgs("-XX:MaxMetaspaceSize=256m")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.airbnb.android:lottie-compose:6.4.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")   // M603：单测里能用真 JSON（不进 APK）
    debugImplementation("androidx.compose.ui:ui-tooling")
}