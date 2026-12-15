plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.itzenn.harkgit"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.itzenn.harkgit"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "0.2.7"
    }

    // Una sola firma estable para debug y release: así el actualizador puede
    // instalar versiones nuevas encima. Si existen los secrets HARKGIT_* en CI se usan esos.
    signingConfigs {
        create("harkgit") {
            val envStore = System.getenv("HARKGIT_KEYSTORE_FILE")
            storeFile = if (!envStore.isNullOrBlank() && file(envStore).exists()) file(envStore)
                else rootProject.file("signing/harkgit.jks")
            storePassword = System.getenv("HARKGIT_KEYSTORE_PASSWORD")?.ifBlank { null } ?: "harkgit-release"
            keyAlias = System.getenv("HARKGIT_KEY_ALIAS")?.ifBlank { null } ?: "harkgit"
            keyPassword = System.getenv("HARKGIT_KEY_PASSWORD")?.ifBlank { null } ?: "harkgit-release"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("harkgit")
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("harkgit")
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
    packaging {
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Servidor HTTP embebido para sitios estáticos
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
