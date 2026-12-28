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

## ধাপ ১ — main-এ merge করা, ফোন পরীক্ষা বাকি
- PR #1 merge হয়েছে: `:app`, `:core-timeline`, `:media`,
  `:analysis`, `:agent`, `:models` module, Jetpack Compose,
  minSdk 26, GitHub Actions CI (test, lint, debug APK, artifact)।
- Stable debug signing-এর ব্যবস্থা GitHub Secrets দিয়ে আছে;
  secret আসলে বসানো আছে কি না যাচাই হয়নি। না থাকলে পরের APK
  আগেরটির ওপর update হিসেবে install নাও হতে পারে।

পরীক্ষিত:
- Main-এর Android CI সফল, `app-debug-apk` artifact তৈরি হয়েছে।

অপরীক্ষিত:
- APK Oppo A95-এ install ও খোলে কি না।
- 4 GB RAM / Android 8 ফোনে চলা।

## ধাপ ২ — PR #2 খোলা, merge হয়নি
- Preview/export/বাংলা ASR risk spike-এর PR #2 খোলা আছে,
  সর্বশেষ CI সফল। Tamim-এর অনুমতি ছাড়া merge করা হবে না,
  আর ফোনে পরীক্ষা ছাড়া spike-এর ফল নিশ্চিত বলা যাবে না।

## ফোনে পরীক্ষার checklist (ধাপ ১)
১. Repo-র Actions ট্যাবে Android CI-র সফল run খোলো।
২. Artifacts থেকে `app-debug-apk` নামাও, zip খোলো।
৩. `app-debug.apk` install করো (Install unknown apps অনুমতি লাগতে পারে)।
৪. অ্যাপ খুললে নাম ও version দেখানোর কথা।
৫. Muse-কে জানাও: install হলো কি না, স্ক্রিনে কী দেখালে,
   error এলে তার লেখা।
