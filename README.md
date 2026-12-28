# FindMeTester Android SDK

Automatic check-in for [FindMeTester](https://findmetester.com) closed tests on Android. Your testers connect their phone once. From then on, opening the app is their check-in for the day.

## Install

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

// app/build.gradle.kts
dependencies {
    implementation("com.github.talhahasim:findmetester-android:2.1.0")
}
```

## Use

Get your key on the [Add app](https://findmetester.com/apps/new) page and start the SDK once, when your app starts.

```kotlin
class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FindMeTester.init(this, "fmt_your_sdk_key")
    }
}
```

Register the class with `android:name=".MyApp"` on `<application>` in your manifest.

Run a debug build once. The app then shows up on FindMeTester with its name, package and icon.

## What it does

- **Debug builds** report the app's name, package, version and icon each time they start.
- **Release builds** send, schedule and show nothing until a tester opens the connect link on FindMeTester and agrees in the dialog.
- After that the app checks in on each day the tester opens it, and stops when the test ends. Nothing runs in the background to keep a tester active.
- It sends the SDK key, the package name, the tester's token and the app details above. No device identifiers. The only thing it says about use is that the app was opened that day. Mention it in your Data safety form.

## Requirements

Android 5.0 (API 21) or higher.

## License

MIT
