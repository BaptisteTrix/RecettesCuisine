plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Fourni par GitHub Actions ; sert à comparer les versions pour la mise à jour.
val build = (System.getenv("BUILD_NUMBER") ?: "1").toInt()

android {
    namespace = "fr.recettes.cuisine"
    compileSdk = 36

    defaultConfig {
        applicationId = "fr.recettes.cuisine"
        minSdk = 28
        targetSdk = 36
        versionCode = build
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionName = "1.$build"
        // Programme « drive/envoi.gs ». Inutilisable sans l'identifiant du dossier, qui ne doit jamais figurer dans ce dépôt public.
        buildConfigField("String", "SEND_LINK", "\"https://script.google.com/macros/s/AKfycbzHFtLPROkFa0DZVYz8CukScGDjzB4w2FuYgUtsH9o8WpW54dr7oMu5KPHV2auejZ1tjQ/exec\"")
        buildConfigField("String", "GITHUB_REPO", "\"BaptisteTrix/RecettesCuisine\"")
    }
    signingConfigs {
        // Clé fixe : Android n'installe une mise à jour que si la signature est identique.
        create("app") {
            storeFile = rootProject.file("signing/recettes.p12")
            storePassword = "recettes"
            keyAlias = "recettes"
            keyPassword = "recettes"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("app") }
        release { signingConfig = signingConfigs.getByName("app") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.12.00")
    implementation(bom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")

    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation(bom)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.50.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.50.0")
    androidTestImplementation(bom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
