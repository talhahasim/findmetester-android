plugins {
    id("com.android.library") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    `maven-publish`
}

group = "com.github.talhahasim"
version = "2.0.0"

android {
    namespace = "dev.findmetester.sdk"
    compileSdk = 35
    defaultConfig { minSdk = 21 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    publishing { singleVariant("release") { withSourcesJar() } }
}

dependencies { implementation("androidx.work:work-runtime-ktx:2.9.1") }

publishing {
    publications {
        register<MavenPublication>("release") {
            artifactId = "findmetester-android"
            afterEvaluate { from(components["release"]) }
        }
    }
}
