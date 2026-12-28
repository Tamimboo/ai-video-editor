# মাস্টার প্রম্পট: AI Agent ভিডিও এডিটর (Android) — v2 + সিদ্ধান্ত

মূল প্রম্পট Tamim দিয়েছেন 2026-12-27। নিচে মূল পরিকল্পনা ও পরে নেওয়া
সিদ্ধান্ত একসাথে লেখা আছে। সিদ্ধান্ত মূল প্রম্পটের সঙ্গে সাংঘর্ষিক হলে
সিদ্ধান্তই চলবে।

## কাজের নিয়ম
- Tamim-এর সাথে সহজ বাংলায় কথা বলবে।
- অনুমতি ছাড়া কোড লিখবে না। যে ধাপ বলা হবে শুধু সেটি করবে।
- যা চালিয়ে দেখা হয়নি, তা কাজ করে বলে দাবি করবে না।
  পরীক্ষিত ও অপরীক্ষিত আলাদা করে লিখবে।
- Version, license ও দাম ব্যবহারের আগে আবার যাচাই করবে।
- ধাপ ৩-এর চুক্তির ফাইল তৈরি হলে তা মানবে; বদল দরকার হলে আগে জানাবে।
- অগ্রগতি ও সিদ্ধান্ত `docs/PROGRESS.md`-তে, licence `docs/LICENSES.md`-তে।
- প্রতি ধাপে আলাদা branch, GitHub Actions-এ test/lint/APK build,
  pull request, আর ফোনে পরীক্ষার সহজ checklist।
- Key, keystore বা token কোডে নয়। Model ফাইল repo-তে নয়।
- অ্যাপে "Log share" বোতাম থাকবে।

## সিদ্ধান্ত (2026-12-27)
- প্রধান test ফোন: Oppo A95, Android 13, RAM 8 GB।
- সবচেয়ে দুর্বল ফোন: RAM 4 GB, Android 8+ (minSdk 26)।
  ওই ফোনে অন্তত basic editing চলতে হবে।
- Repo: আগের `Tamimboo/ai-video-editor` দিয়েই এগোনো হবে (2026-12-28-এর সিদ্ধান্ত)। Repo এখন public; private করা Tamim চাইলে Settings থেকে নিজে করতে পারবেন।
- Cloud বাধ্যতামূলক নয়; মূল editing ফোনে। Cloud AI ঐচ্ছিক।
- ধাপ ৩, ৪, ৬, ১১ Claude-এর জন্য আলাদা রাখা হবে না; Muse নিজে করবে।
- Google Antigravity login অ্যাপে দেওয়া হবে না: personal Antigravity
  login শুধু Google-এর official Antigravity surface-এর জন্য, third-party
  অ্যাপে ব্যবহার নিয়মের বাইরে ও account suspend-এর ঝুঁকি আছে।
- AI provider শুধু Gemini নয়: Gemini, OpenRouterসহ অনেক API এবং
  Custom API অপশন থাকবে, যাতে নতুন website/model ব্যবহারকারী নিজে
  যোগ করতে পারে (provider নাম, base URL, API key, model নাম)।
  সম্ভব হলে model তালিকা আনা, test connection, capability যাচাই
  (vision/tool calling), key ফোনে encrypted, পাঠানোর আগে সম্মতি।
  OpenAI-compatible API সহজে যোগ হবে; আলাদা protocol-এর API-র
  জন্য আলাদা adapter লাগতে পারে।

## অ্যাপটি কী
ভিডিও import করে সাধারণ ভাষায় নির্দেশ দিলে AI professional editor-এর
মতো edit করবে: অপ্রয়োজনীয় অংশ বাদ, কাট, transition, effect, audio,
background music, subtitle, color grading, motion graphics ও preview।
- ফল শুধু final video নয়; cut, clip, audio, subtitle, effect ও
  transition-এর আলাদা layerসহ পুরো editable timeline।
- AI-এর editing process preview-তে দৃশ্যমান হবে।
- AI mode ও manual mode দুটোই; manual edit-এর পর আবার AI নির্দেশ চলবে।
- YouTube, Shorts, Documentary, Cinematic ও Advertisement সম্পূর্ণ edit।
- যতটা সম্ভব free ও open source; অপ্রয়োজনীয় paid API নয়।
- ভবিষ্যতে professional editing software হয়ে উঠবে।

## Architecture
- Native Kotlin + Jetpack Compose।
- Module: `:app`, `:core-timeline` (pure Kotlin), `:media`,
  `:analysis`, `:agent`, `:models`।
- UI: Chat | Preview | Timeline | AI Activity।
- AI Orchestrator: Log > Story > Rough > Fine > Polish > QC।
- AI ভিডিও ফাইল বদলায় না, শুধু Timeline বদলায়। AI ও ব্যবহারকারী
  একই Command ব্যবহার করে। Timeline Engine থেকে engine-নিরপেক্ষ
  RenderPlan; আলাদা PreviewEngine ও ExportEngine; Motion Graphics
  Renderer preview/export দুটোতেই একই।
- Room: project/history; cache: proxy, thumbnail, waveform।
- লম্বা কাজ WorkManager/foreground service-এ।
- Model Manager: download, checksum, RAM অনুযায়ী model বাছাই।
- FFmpeg মূল engine নয়, শুধু fallback।

## Timeline
- Project > Tracks (video, overlay, voice, music, subtitle, effect) > Clips।
- প্রতি clip: স্থায়ী id, source, in/out, start, speed, effects,
  createdBy, locked। Project-এর version থাকবে।
- ব্যবহারকারীর edit করা clip locked; অনুমতি ছাড়া AI বদলাবে না।
- এক round AI কাজ একবারে বা আলাদা করে undo করা যাবে।

## AI Agent
- এক Orchestrator + নির্দিষ্ট tool; QC-র জন্য আলাদা Critic prompt।
  শুরুতে multi-agent নয়।
- ধারা: Analyze > Plan > Propose > Validate > Apply > Review।
- Tool উদাহরণ: cut_range, move_clip, add_transition, add_music,
  add_captions, apply_look। কোড clip id, সময় ও overlap যাচাই করবে;
  ভুল command প্রয়োগ হবে না।
- কাটের সময় transcript/detector থেকে; LLM ঠিক করবে কী থাকবে।
- Cloud-এ শুধু transcript, summary ও কিছু keyframe, সম্মতির পর।
- API key APK/কোডে নয়; ব্যবহারকারীর নিজের key বা backend proxy।

## Professional ধাপ ও Style Pack
Footage log, brief, story, rough cut, fine cut, polish, QC।
প্রতি সিদ্ধান্তে কারণ, confidence ও বিকল্প take; confidence কম হলে
ব্যবহারকারীকে জিজ্ঞেস করবে। মান বিচার মানুষের rating-এ।
Style Pack: প্রতি video type-এর সম্পাদনাযোগ্য নিয়ম ফাইল
(aspect ratio, rhythm, structure, subtitle, music, graphics, QC)।
YouTube 16:9, Shorts 9:16 (প্রথম ২ সেকেন্ডে hook, বড় subtitle),
Documentary ধীর (বক্তব্যের অর্থ বদলায় এমন কাট নয়),
Cinematic 16:9/2.39:1, Advertisement 15–60s problem/solution/CTA
(দাবি ও দাম শুধু ব্যবহারকারীর কাছ থেকে)।
Music শুধু নিজের বা স্পষ্ট licence-এর (যেমন CC0) উৎস থেকে।

## Motion Graphics ও দৃশ্যমান AI editing
JSON scene: text, shape, image, Lottie layer; keyframe, easing,
anchor, safe area। একই renderer preview/export-এ। AI শুধু
template/parameter বাছবে, নিজের shader/code চালাবে না।
বাংলা text Android text layout-এ; word/grapheme অনুযায়ী animation,
যাতে যুক্তাক্ষর না ভাঙে।
MG1: title, lower third, word-highlight subtitle, fade, slide।
MG2: keyframe editor, shape, mask, Lottie, brand kit।
MG3: tracking, chart animation, 2.5D camera।
প্রতি বদলে event: type, clip id, before, after, কারণ, confidence,
status। আগে plan তালিকা; বাদ যাওয়া অংশ লাল, নতুন clip আধা-স্বচ্ছ।
Mode: step-by-step, automatic, direct result। Pause, Stop, একটি
বদল বাতিল, manual control, before/after তুলনা, history।

## Preview/export ও analysis
PreviewEngine interface: load, play, seek, update, capabilities।
পরিকল্পনা: আগে ExoPlayer-ভিত্তি (B) ও আংশিক pre-render (C),
পরে feature flag-এর পেছনে CompositionPlayer (A, experimental)।
Export: Media3 Transformer, version pin করা; LiTr বিকল্প হিসেবে পরীক্ষা।
Analysis প্রার্থী (যাচাই বাকি): Silero VAD, sherpa-onnx/whisper.cpp
বাংলা ASR, histogram পরে TransNetV2, MediaPipe/ML Kit face,
multimodal LLM API, ঐচ্ছিক offline Gemma + LiteRT-LM।
বাংলা subtitle নিখুঁত হবে না; সহজ correction UI বাধ্যতামূলক।

## ১৬ ধাপ
১ Repo, খালি project, cloud build, signing — APK install হয়।
২ ঝুঁকি যাচাই: preview, বাংলা ASR, export — ফোনে কোন পদ্ধতি চলে।
৩ Data model, module contract, JSON, RenderPlan, PreviewEngine,
  event, Style Pack ও graphics format — contract চূড়ান্ত।
৪ Timeline engine: add, cut, split, move, trim, delete, speed,
  undo/redo, lock, version, test — সব test pass।
৫ Import, metadata, thumbnail, Room, autosave — project টিকে থাকে।
৬ Preview (B, C, পরে A) ও export, progress, cancel — ফল মেলে।
৭ Timeline UI: layer, zoom, drag, trim, waveform — 50 clip মসৃণ।
৮ Split, reorder, crop, rotate, speed, text, sticker, filter —
  AI ছাড়া সম্পূর্ণ video।
৯ Volume, fade, voice-over, music, ducking — কথা স্পষ্ট।
১০ Silence/shot detection, subtitle, model download, Footage Index —
  সময়সহ সম্পাদনাযোগ্য subtitle।
১১ AI Agent: prompt, tool schema, ধাপে ধাপে editing, Critic, proxy,
  test নির্দেশ — ভুল command প্রয়োগ হয় না।
১২ Chat, AI Activity, তুলনা, Accept, Pause, Stop — বদল দৃশ্যমান ও ফেরতযোগ্য।
১৩ MG1, YouTube ও Shorts Style Pack, beta/MVP — শুরু থেকে export।
১৪ Advertisement, Documentary, Cinematic, transition, color —
  নমুনা মূল্যায়ন pass।
১৫ MG2–MG3 — preview ও export মেলে।
১৬ Optimization, নানা ফোনে পরীক্ষা, privacy policy, licence তালিকা,
  release — স্থিতিশীল signed build।

MVP গ্রহণযোগ্যতা: ১০ মিনিটের video crash ছাড়া edit/export;
৩০টি test নির্দেশের অন্তত ৮০% গ্রহণযোগ্য ফল।

মূল ঝুঁকি: ফোনভেদে codec, HDR/variable frame rate, কম RAM-এ
preview আটকানো, AI ভালো অংশ কেটে ফেলা, cloud খরচ/privacy, licence।
