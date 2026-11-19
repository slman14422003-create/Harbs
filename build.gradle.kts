plugins {
    id("com.android.test")
    id("androidx.baselineprofile")
}

android {
    namespace = "com.salman.herbalencyclopedia.baselineprofile"
    compileSdk = 36

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"

    flavorDimensions += "edition"
    productFlavors {
        create("full") {
            dimension = "edition"
            testInstrumentationRunnerArguments["targetAppId"] = "com.salman.herbalencyclopedia"
        }
        create("public") {
            dimension = "edition"
            testInstrumentationRunnerArguments["targetAppId"] = "com.salman.herbalencyclopedia.user"
        }
    }
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation("androidx.test.ext:junit:1.3.0")
    implementation("androidx.test.espresso:espresso-core:3.7.0")
    implementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("androidx.benchmark:benchmark-macro-junit4:1.5.0")
}
