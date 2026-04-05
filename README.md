# FindMeTester Android SDK

Integrate your Android app with the [FindMeTester](https://findmetester.com) testing platform.

## Features

- Auto-registers app metadata (name, icon, package name) on first init
- Sends daily heartbeat via WorkManager — even when app is in background
- No extra permissions required

## Installation

Add the dependency to your `build.gradle`:

```gradle
dependencies {
    implementation 'dev.findmetester:sdk:1.0.0'
}
```

## Usage

Initialize the SDK in your `Application.onCreate()`:

```kotlin
class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FindMeTester.init(this, "fmt_your_sdk_key")
    }
}
```

That's it! The SDK will automatically:
1. Register your app with FindMeTester
2. Schedule a daily heartbeat to confirm the app is still installed

## Get Your SDK Key

1. Go to [findmetester.com](https://findmetester.com)
2. Add your app in the dashboard
3. Copy the SDK key from the app settings

## Requirements

- Android 5.0 (API 21) or higher
- AndroidX WorkManager

## License

MIT
