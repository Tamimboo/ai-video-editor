# AI Video Editor

বাংলা-প্রথম Android AI-agent video editor: ফোনেই manual edit,
আর Gemini/OpenRouter/Custom API দিয়ে নির্দেশ লিখলে AI timeline
edit-এর plan বানায় — তুমি Accept করলেই প্রয়োগ হয়, এক Undo-তে
ফেরত নেওয়া যায়। Native Kotlin + Jetpack Compose, minSdk 26
(Android 8+), দুর্বল ফোনের জন্য Low-RAM mode।

## যা আছে (ধাপ ১–১৬)

- Project import, thumbnail, Room autosave; layered timeline
  (video/overlay/voice/music/subtitle/effect), drag/trim/split/
  speed/rotate/crop/filter/text/sticker, volume/fade/ducking,
  music ও voice-over।
- Preview (ExoPlayer) ও export (Media3 Transformer) একই
  RenderPlan থেকে; 720p/1080p, style pack অনুযায়ী মাপ
  (YouTube 16:9, Shorts 9:16, Documentary, Cinematic 2.39:1,
  Advertisement 16:9/1:1/9:16), export মান বেছে নেওয়া যায়।
- নীরব অংশ/shot বিশ্লেষণ, Footage Index, subtitle editor,
  বাংলা model download (ASR inference এখনো যুক্ত হয়নি)।
- AI agent: provider preset + Custom API, key ফোনে encrypted,
  সম্মতি ছাড়া কিছু পাঠানো হয় না, ভুল/locked/কম-confidence
  plan বাতিল, Critic, chat plan card, Pause/Stop, AI Activity,
  আগে/পরে তুলনা, offline test mode।
- Motion graphics: Title/Lower Third/Word Highlight, shape,
  mask, bar chart, keyframe+easing (Bounceসহ), manual tracking,
  beat marker, brand kit, transition, colour look, effect preset।
  (AbsentMotion থেকে শুধু আইডিয়া; সব code নিজের।)
- "আরও" tab: Low-RAM mode, preview মাপ, cache পরিষ্কার,
  Log Share, privacy ও licence তালিকা।

## Modules

- `:app` — Compose UI, preview/export engine, settings
- `:core-timeline` — pure-Kotlin model, commands, engine, MG
- `:agent` — AI prompt/plan parser/critic (pure Kotlin)
- `:media`, `:analysis`, `:models` — সহায়ক module

## Build ও install

GitHub Actions-এ cloud build হয়: repo-র **Actions** tab →
সফল **Android CI** run → Artifacts থেকে `app-debug-apk` নামাও,
unzip করে APK ফোনে install করো। Local build (ঐচ্ছিক):
`gradle test lintDebug assembleDebug` (JDK 17)।

নথি: `docs/MASTER_PROMPT.md`, `docs/PROGRESS.md`,
`docs/CONTRACTS.md`, `docs/LICENSES.md`, `docs/PRIVACY.md`,
`docs/TESTING.md`, `docs/BETA.md`, `docs/AI_AGENT.md`,
`docs/EVALUATION.md`।
