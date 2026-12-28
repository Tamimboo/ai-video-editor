# অগ্রগতি ও সিদ্ধান্ত

## সিদ্ধান্ত
- প্রধান test ফোন: Oppo A95, Android 13, RAM 8 GB।
- সবচেয়ে দুর্বল ফোন: RAM 4 GB, Android 8+ (minSdk 26)।
- Repo: আগের `Tamimboo/ai-video-editor` দিয়েই এগোনো হবে
  (Tamim-এর সিদ্ধান্ত, 2026-12-28)। Repo এখন public; private করা
  Tamim চাইলে Settings থেকে নিজে করতে পারবেন।
- Cloud বাধ্যতামূলক নয়; মূল editing ফোনে, cloud AI ঐচ্ছিক।
- ধাপ ৩, ৪, ৬, ১১ Muse নিজে করবে।
- Antigravity login নয় (official surface ছাড়া নিয়মের বাইরে)।
- AI provider: Gemini, OpenRouterসহ অনেক API + Custom API অপশন
  (provider নাম, base URL, API key, model; key ফোনে encrypted,
  কোড/APK/log-এ নয়, পাঠানোর আগে সম্মতি)।

## ধাপ ১ — সম্পন্ন
- PR #1 merge হয়েছে: `:app`, `:core-timeline`, `:media`,
  `:analysis`, `:agent`, `:models` module, Jetpack Compose,
  minSdk 26, GitHub Actions CI (test, lint, debug APK, artifact)।
- Stable debug signing-এর ব্যবস্থা GitHub Secrets দিয়ে আছে;
  secret আসলে বসানো আছে কি না যাচাই হয়নি। না থাকলে পরের APK
  আগেরটির ওপর update হিসেবে install নাও হতে পারে।

পরীক্ষিত:
- Main-এর Android CI সফল, `app-debug-apk` artifact তৈরি হয়েছে।
- Tamim Oppo A95-এ APK install করেছেন, অ্যাপ খুলে শুধু
  "AI Video Editor" দেখা গেছে (2026-12-28)।

অপরীক্ষিত:
- 4 GB RAM / Android 8 ফোনে চলা।

## ধাপ ২ — preview/export প্রমাণিত, ASR বাকি
- Tamim ধাপ ২ শুরু করার অনুমতি দিয়েছেন (2026-12-28), শর্ত:
  কোড master prompt-এর সঙ্গে মিলতে হবে।
- Preview spike: Media3 ExoPlayer-এ একাধিক clip, text overlay,
  আলাদা music player ও Transformer partial pre-render-এর কোড আছে।
- Export spike: Transformer দিয়ে 720p/1080p export-এর কোড আছে।
- বাংলা ASR spike: শুধু model তথ্য ও file বাছাই; inference
  যুক্ত হয়নি, screen-এ "পরীক্ষা হয়নি" লেখা আছে।
- অব্যবহৃত whisper-android dependency সরানো হয়েছে
  (licence যাচাই হয়নি বলে)।

পরীক্ষিত:
- PR #2-এর CI সফল (cloud build), PR #2 main-এ merge হয়েছে।
- Oppo A95-এ Preview-তে video upload করে দেখা গেছে।
- Oppo A95-এ Export 720p ও 1080p দুটোই সফল (Tamim, 2026-12-28)।

অপরীক্ষিত:
- Music sync, partial pre-render-এর বিস্তারিত ফল, export-এর সময়/RAM।
- বাংলা ASR ফোনে চলা। যাচাই করা পথ: sherpa-onnx v2.0.4
  (Apache 2.0, Android AAR) + SayedShaun/bangla-zipformer-onnx
  int8 model প্রায় 73.6 MB (CC BY-SA 4.0, credit লাগবে, model
  APK-তে নয়, আলাদা download, checksum যাচাই)। Model একবারে
  প্রায় 20 সেকেন্ডের বেশি audio নেয় না, streaming নয়। Desktop-এ
  test WER প্রায় 14.4%, কিন্তু Android-এ পরীক্ষা হয়নি; 4 GB
  RAM ফোনে ঝুঁকি আছে। ধাপ ১০-এর আগে ফোনে পরীক্ষা করতে হবে।


## ধাপ ৩ — সম্পন্ন
- Tamim ধাপ ৩-তে যাওয়ার অনুমতি দিয়েছেন (2026-12-28)।
- `core-timeline`-এ data model, Command, Event, RenderPlan,
  PreviewEngine/ExportEngine, Style Pack, Motion Graphics format
  ও AI provider চুক্তি লেখা হয়েছে; বিস্তারিত `docs/CONTRACTS.md`।
- নতুন কোনো library যোগ হয়নি, তাই licence তালিকা বদলায়নি।

পরীক্ষিত:
- Cloud CI-তে unit test ও APK build সফল; PR #4 merge হয়েছে
  (Tamim-এর অনুমতিতে, 2026-12-28)।

## ধাপ ৪ — সম্পন্ন
- Tamim ধাপ ৪ শুরু করার অনুমতি দিয়েছেন (2026-12-28)।
- Timeline engine: add, cut (ripple), split, move, trim, delete,
  speed, transition, music, captions, look, lock; validation
  (overlap, locked clip/track, ভুল সময়, কম confidence-এ AI
  আটকানো); এক round AI কাজ atomic ও একবারে undo, redo।
- RenderPlan builder যোগ হয়েছে।
- নতুন library নেই।

পরীক্ষিত:
- Cloud CI-তে সব unit test পাস; PR #5 merge হয়েছে
  (Tamim-এর অনুমতিতে, 2026-12-28)।

## ধাপ ৫ — সম্পন্ন
- Tamim ধাপ ৫ শুরু করার অনুমতি দিয়েছেন (2026-12-28)।
- Project tab: নতুন project, video import (metadata: duration,
  resolution, rotation, bitrate, mime), thumbnail তৈরি ও সংরক্ষণ।
- Room 2.8.5 (Apache 2.0) + KSP 2.3.15; project timeline JSON
  (format version 1) Room-এ autosave হয় প্রতিটি বদলে।
- Media ফাইল copy/modify হয় না; content Uri ও persistable read
  permission সংরক্ষণ হয়।

পরীক্ষিত:
- Cloud CI সফল; PR #6 merge হয়েছে (Tamim-এর অনুমতিতে)।
- Oppo A95-এ video import কাজ করেছে (Tamim, 2026-12-28)।
  Preview/Export tab-এ তখন project দেখাত না, কারণ ওগুলো ছিল
  ধাপ ২-এর আলাদা পরীক্ষার screen।

অপরীক্ষিত:
- অ্যাপ বন্ধ করে আবার খুললে project থেকে যাওয়া (আলাদা করে
  নিশ্চিত করা হয়নি)।
- HDR/VFR video-র metadata।

## ধাপ ৬ — সম্পন্ন
- Tamim ধাপ ৬ শুরু করার অনুমতি দিয়েছেন (2026-12-28)।
- Preview tab এখন saved project-এর timeline চালায়
  (ExoPlayer playlist, play/pause/seek, আলাদা music player)।
- Export tab একই RenderPlan থেকে 720p/1080p export করে,
  progress ও cancelসহ; ফল gallery-র Movies/AIVideoEditor-এ যায়।
- নতুন library নেই (Media3 আগেরটাই)।

পরীক্ষিত:
- Cloud CI সফল; PR #7 merge হয়েছে (Tamim-এর স্থায়ী অনুমতিতে,
  2026-12-28: এখন থেকে প্রতি ধাপে আলাদা অনুমতি লাগবে না, ধাপগুলো
  একে একে চলবে, Tamim export/test করে ফল জানাবেন)।

অপরীক্ষিত:
- Oppo A95-এ project preview চলা ও export ফল preview-র সঙ্গে মেলা
  (Tamim-এর ফোন পরীক্ষা বাকি)।
- একাধিক clip পরপর মসৃণ চলা, music sync।

## ধাপ ৭ — চলছে
- নতুন Timeline tab (Project | Timeline | Preview | Export | Bangla ASR):
  ছয়টি track row-তে clip block, horizontal scroll, zoom in/out,
  ruler-এ tap/drag করে playhead, clip tap করে select, clip টেনে
  সরানো (MoveClip command), শুরু/শেষ ±0.5s trim button (TrimClip),
  undo/redo, সফল বদলে autosave। ভুল command (যেমন overlap) engine
  আটকে দেয় ও বার্তা দেখায়।
- Waveform এখন deterministic placeholder bar; আসল waveform
  extraction পরে। নতুন library নেই।

পরীক্ষিত:
- Cloud CI-তে test ও APK build (PR-এর CI ফল দেখো)।

অপরীক্ষিত:
- Oppo A95-এ timeline drag/trim/zoom মসৃণ চলা।
- ৫০টি clip নিয়ে মসৃণ চলা (ধাপের সমাপ্তি শর্ত)।
