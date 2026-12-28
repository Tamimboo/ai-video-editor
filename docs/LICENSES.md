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

## ধাপ ২ PR #2-তে প্রস্তাবিত (merge হয়নি, যাচাই বাকি)
Media3/ExoPlayer/Transformer, sherpa-onnx, whisper.cpp ও বাংলা
ASR model — merge-এর আগে প্রতিটির version, licence ও আকার যাচাই
করে এই তালিকায় যোগ করতে হবে।

## পরে বিবেচনার জন্য (এখনো যোগ হয়নি, যাচাই বাকি)
Koog, LiteRT, MediaPipe, Lottie, Silero VAD, TransNetV2, LiTr,
gl-transitions। GPL/AGPL project থেকে কোড নেওয়া হবে না; শুধু
ধারণা নেওয়া যেতে পারে। FFmpeg লাগলে শুধু LGPL tier।
