plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.legends1m.island"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.legends1m.island"
        minSdk = 29
        targetSdk = 29
        versionCode = 3
        versionName = "3.0.0"
    }
    signingConfigs {
        create("release") {
            storeFile = file("legends.jks")
            storePassword = "legends123"
            keyAlias = "legends"
            keyPassword = "legends123"
        }
    }
    buildTypes {
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("release") }
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { implementation("androidx.dynamicanimation:dynamicanimation:1.0.0") }
