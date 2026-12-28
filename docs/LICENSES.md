# Licences

ব্যবহারের আগে প্রতিটি library/model/font/music-এর licence আবার যাচাই করতে হবে।

## main-এ এখন ব্যবহৃত (gradle/libs.versions.toml অনুযায়ী)
| জিনিস | Version | Licence |
|---|---|---|
| Android Gradle Plugin | 9.0.1 | Apache 2.0 |
| Kotlin | 2.3.0 | Apache 2.0 |
| AndroidX Core KTX | 1.16.0 | Apache 2.0 |
| AndroidX Activity Compose | 1.10.1 | Apache 2.0 |
| Jetpack Compose BOM | 2025.12.00 | Apache 2.0 |
| JUnit 4 | 4.13.2 | EPL 1.0 |

## ধাপ ২ PR #2-তে ব্যবহৃত
| জিনিস | Version | Licence |
|---|---|---|
| AndroidX Media3 (ExoPlayer, Transformer, Effect, Common, UI) | 1.11.2 | Apache 2.0 |

## ধাপ ৫-এ ব্যবহৃত
| জিনিস | Version | Licence |
|---|---|---|
| AndroidX Room (runtime ও compiler) | 2.8.5 | Apache 2.0 |
| KSP (build-time code generation) | 2.3.15 | Apache 2.0 |

আগে থাকা অব্যবহৃত whisper-android dependency সরিয়ে দেওয়া হয়েছে,
কারণ তার licence যাচাই হয়নি।

## ধাপ ১০-এ ব্যবহৃত (2026-12-28 যাচাই)
| জিনিস | Version | Licence |
|---|---|---|
| sherpa-onnx (পরিকল্পিত ASR engine, এখনো যুক্ত হয়নি—CI AAR পথ fail) | 2.0.4 | Apache 2.0 |
| SayedShaun/bangla-zipformer-onnx int8 model (user download, APK-তে নয়) | revision d3698b7 | CC BY-SA 4.0 |

Model-এর কৃতিত্ব: SayedShaun। CC BY-SA 4.0 মানে কৃতিত্ব দিতে হবে
এবং বদলানো model ছড়ালে একই licence রাখতে হবে। Base model-এর
licence অস্পষ্ট থাকার ঝুঁকি model card-এই উল্লেখ আছে।

## পরে বিবেচনার জন্য (এখনো যোগ হয়নি, যাচাই বাকি)
Koog, LiteRT, MediaPipe, Lottie, Silero VAD, TransNetV2, LiTr,
gl-transitions। GPL/AGPL project থেকে কোড নেওয়া হবে না; শুধু
ধারণা নেওয়া যেতে পারে। FFmpeg লাগলে শুধু LGPL tier।
