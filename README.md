# AI Video Editor

AI-assisted video editor Android app built with Kotlin and Jetpack Compose.

## Modules

- `:app` — Android application entry point (Jetpack Compose UI, edge-to-edge, predictive back)
- `:core-timeline` — Pure Kotlin timeline model and editing logic (no Android dependencies)
- `:models` — Shared data models (pure Kotlin)
- `:media` — Media decoding, playback, and export (Android library)
- `:analysis` — Video/audio analysis (Android library)
- `:agent` — AI agent orchestration (Android library)

## Build & Test (GitHub Actions)

এই প্রজেক্টটি **GitHub Actions**-এ cloud-এ build হয়।

1. GitHub repository-এর **Actions** ট্যাবে যান।
2. **Android CI** workflow-টি সিলেক্ট করুন।
3. সফলভাবে রান শেষ হলে নিচের **Artifacts** সেকশন থেকে `app-debug-apk` ডাউনলোড করুন।

### Local Build (ঐচ্ছিক)

```bash
gradle test lintDebug assembleDebug
```

## Install (Android মোবাইলে)

1. GitHub Actions থেকে ডাউনলোড করা `app-debug-apk.zip` ফাইলটি unzip করুন।
2. ভেতরের `app-debug.apk` ফাইলটিতে ট্যাপ করুন।
3. প্রথমবার হলে **Install unknown apps** অনুমতি দিন এবং **Install** চাপুন।
4. স্থায়ী debug keystore GitHub Secrets-এ যোগ করা থাকলে প্রতিবার নতুন build-ও আগের অ্যাপের ওপর সরাসরি update/install হবে।
