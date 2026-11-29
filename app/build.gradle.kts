plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.vinculo"
    compileSdk = libs.versions.sdk.compile.get().toInt()

    defaultConfig {
        applicationId = "app.vinculo.contactos"
        minSdk = libs.versions.sdk.min.get().toInt()
        targetSdk = libs.versions.sdk.target.get().toInt()
        versionName = providers.gradleProperty("VINCULO_VERSION_NAME").get()
        versionCode = providers.gradleProperty("VINCULO_VERSION_CODE").get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Firma fija SOLO para la variante de pruebas (ver herramientas/firma-pruebas/LEEME.md).
        create("pruebas") {
            storeFile = rootProject.file("herramientas/firma-pruebas/nexora-pruebas.jks")
            storePassword = "nexora-pruebas"
            keyAlias = "nexora"
            keyPassword = "nexora-pruebas"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        // APK para probar en el teléfono: sin depuración (mucho más fluido que debug), sin
        // reducir código (R8) para no arriesgar cierres, y con firma fija para actualizar encima.
        create("pruebas") {
            initWith(getByName("debug"))
            isDebuggable = false
            applicationIdSuffix = ".pruebas"
            signingConfig = signingConfigs.getByName("pruebas")
            matchingFallbacks += listOf("release")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Con Kotlin integrado en AGP 9, el jvmTarget de Kotlin sigue a targetCompatibility.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        @Suppress("UnstableApiUsage")
        generateLocaleConfig = true
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:contacts"))
    implementation(project(":feature:detail"))
    implementation(project(":core:messaging"))
    implementation(project(":feature:messaging"))
    implementation(project(":feature:editor"))
    implementation(project(":feature:groups"))
    implementation(project(":feature:phone"))
    implementation(project(":core:calls"))
    implementation(project(":feature:incall"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.biometric)
    // Versión actual de Fragment: la que trae Biometric 1.1.0 (1.2.x) rechaza los códigos de
    // petición de Activity 1.10 y la app se cerraba al pedir cualquier permiso.
    implementation(libs.androidx.fragment)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.compose.ui.tooling)

    // Pruebas instrumentadas y de interfaz (solo se usan al probar; no van en el APK).
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.kotlinx.coroutines.android)
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.ui.test.manifest)
}
