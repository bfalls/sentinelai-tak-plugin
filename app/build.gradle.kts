plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Use the locally downloaded official SDK for the 5.9 developer host.
val atak59SdkJar = providers.gradleProperty("atak59SdkJar")
val atakApiVersion = if (atak59SdkJar.isPresent) "5.9.0" else "5.6.0"

android {
    namespace = "com.sentinelai.tak.plugin"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.sentinelai.tak.plugin"
        minSdk = 26
        targetSdk = 34
        versionCode = 7
        manifestPlaceholders["atakApiVersion"] = "com.atakmap.app@$atakApiVersion.CIV"
        versionName = "0.1.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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
        viewBinding = true
    }
}

dependencies {
    implementation("com.google.android.material:material:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.moshi:moshi:1.15.1")
    implementation("com.squareup.moshi:moshi-kotlin:1.15.1")
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.5.0")
    testImplementation("org.robolectric:robolectric:4.11.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    compileOnly(files(atak59SdkJar.orElse("libs/main.jar")))
}
