import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

android {
    namespace = "com.gondroid.quoteanime"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.gondroid.quoteanime"
        minSdk = 24
        targetSdk = 36
        versionCode = 12
        versionName = "1.2.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets {
        getByName("androidTest") {
            assets.srcDirs("$projectDir/schemas")
        }
    }

    // Release signing, read from ~/.gradle/gradle.properties (outside the repo, which is public).
    // Without those properties the release build is left unsigned instead of failing.
    fun gradleText(name: String) = providers.gradleProperty(name).orNull.orEmpty()
    fun signingProperty(name: String) = providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }
    val releaseKeystore = signingProperty("QUOTEANIME_KEYSTORE_PATH")
    val releaseStorePassword = signingProperty("QUOTEANIME_KEYSTORE_PASSWORD")
    val releaseSigning = if (releaseKeystore != null && releaseStorePassword != null) {
        signingConfigs.create("release") {
            storeFile = file(releaseKeystore)
            storePassword = releaseStorePassword
            keyAlias = signingProperty("QUOTEANIME_KEY_ALIAS")
            keyPassword = signingProperty("QUOTEANIME_KEY_PASSWORD")
        }
    } else null

    buildTypes {
        debug {
            // Google's public test units. Serving live ads to our own device is invalid
            // traffic and gets AdMob accounts suspended.
            buildConfigField("String", "AD_UNIT_BANNER", "\"ca-app-pub-3940256099942544/6300978111\"")
            buildConfigField("String", "AD_UNIT_INTERSTITIAL", "\"ca-app-pub-3940256099942544/1033173712\"")
            // `-PquoteAnime.showAds=false` hides every ad (store screenshots): no SDK, no consent form.
            val showAds = providers.gradleProperty("quoteAnime.showAds").orNull != "false"
            buildConfigField("boolean", "SHOW_ADS", showAds.toString())
            // Crashlytics collects in release only; `-PquoteAnime.crashlytics=true` turns it on
            // in debug to send a test crash.
            manifestPlaceholders["crashlyticsCollectionEnabled"] =
                providers.gradleProperty("quoteAnime.crashlytics").orNull == "true"
            // RevenueCat Test Store key (test_…), from ~/.gradle/gradle.properties: fake purchases
            // without Play. `-PquoteAnime.payments=true` turns the paywall on in debug to use it.
            buildConfigField("String", "REVENUECAT_KEY", "\"${gradleText("QUOTEANIME_REVENUECAT_TEST_KEY")}\"")
            buildConfigField(
                "boolean", "PAYMENTS_DEBUG",
                (providers.gradleProperty("quoteAnime.payments").orNull == "true").toString()
            )
        }
        release {
            signingConfig = releaseSigning
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("String", "AD_UNIT_BANNER", "\"ca-app-pub-1427341798923689/4873365993\"")
            buildConfigField("String", "AD_UNIT_INTERSTITIAL", "\"ca-app-pub-1427341798923689/1127716194\"")
            buildConfigField("boolean", "SHOW_ADS", "true") // release always shows ads
            manifestPlaceholders["crashlyticsCollectionEnabled"] = true
            // The Play key (goog_…). A Test Store key makes the SDK crash release builds on purpose.
            val releaseKey = gradleText("QUOTEANIME_REVENUECAT_KEY")
            require(!releaseKey.startsWith("test_")) { "QUOTEANIME_REVENUECAT_KEY is a Test Store key" }
            buildConfigField("String", "REVENUECAT_KEY", "\"$releaseKey\"")
            buildConfigField("boolean", "PAYMENTS_DEBUG", "false")
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.coroutines.android)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.navigation.compose)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    androidTestImplementation(libs.room.testing)

    // DataStore
    implementation(libs.datastore.preferences)

    // WorkManager
    implementation(libs.work.runtime.ktx)

    // Glance Widget
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.database)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.analytics)

    // AdMob
    implementation(libs.google.admob)
    implementation(libs.google.ump)

    // Play In-App Review
    implementation(libs.play.review)
    implementation(libs.play.review.ktx)

    // Play In-App Update
    implementation(libs.play.update)

    // SplashScreen
    implementation(libs.core.splashscreen)

    // Coil (image loading)
    implementation(libs.coil.compose)

    // Subscriptions (brings Play Billing)
    implementation(libs.revenuecat.purchases)

    // Test
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.turbine)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.coroutines.test)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
