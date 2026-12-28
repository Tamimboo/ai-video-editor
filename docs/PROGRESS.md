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

## ধাপ ২ — চলছে, ফোন পরীক্ষা বাকি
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
- PR #2-এর CI সফল (cloud build)।

অপরীক্ষিত:
- Oppo A95-এ preview মসৃণ কি না, music sync, pre-render।
- 720p/1080p export সফল হয় কি না, সময় ও RAM কত লাগে।
- বাংলা ASR-এর কোন পদ্ধতি চলবে।

## ফোনে পরীক্ষার checklist (ধাপ ২)
১. PR #2-এর সর্বশেষ CI artifact থেকে APK install করো
   (আগের অ্যাপের ওপর update না হলে আগে uninstall করো)।
২. Preview tab: নিজের ২–৩টি ছোট video clip বেছে play করো;
   আটকায় কি না, text overlay ও music শোনা যায় কি না দেখো।
৩. Preview-তে partial pre-render চালিয়ে সফল/ব্যর্থ লেখা দেখো।
৪. Export tab: একই clip 720p, তারপর 1080p export করো;
   সফল হলে gallery/file-এ video খুলে দেখো।
৫. ASR tab: শুধু screen খোলে কি না দেখো; এটা এখনো পরীক্ষা হয়নি।
৬. Log share দিয়ে ফলাফল Muse-কে পাঠাও, সঙ্গে কোনটা আটকালো বলো।

