# পরীক্ষার পরিকল্পনা / Multi-phone Testing

_ধাপ ১৬, 2026-12-28। Tamim পুরো app শেষে একবারে পরীক্ষা করে
ফল জানাবে বলে ঠিক হয়েছে; এই তালিকা সেই পরীক্ষার জন্য।_

## A. Oppo A95 (Android 13, 8 GB) — পুরো app checklist

1. **Install:** APK install হয়, প্রথমবার help dialog আসে,
   উপরে "AI Video Editor v1.0.0" দেখা যায়, icon ঠিক আছে।
2. **Project (ধাপ ৫):** video import, thumbnail, app পুরো বন্ধ
   করে আবার খুললে project/clip থাকে।
3. **Timeline (ধাপ ৭–৯):** zoom, drag, trim, split, delete,
   reorder, speed, rotate, crop, filter, text, sticker; volume,
   fade, music যোগ, voice-over record, ducking শোনা যায়।
4. **Preview/Export (ধাপ ৬):** preview মসৃণ, seek ঠিক জায়গায়;
   export 720p ও 1080p gallery-তে আসে, preview-র সঙ্গে মেলে।
5. **Subtitle (ধাপ ১০):** বিশ্লেষণে নীরব অংশ/shot আসে,
   "নীরব অংশ কাটো" এক Undo-তে ফেরত; model download (সম্মতি,
   প্রায় 74 MB) শেষ হয়; subtitle হাতে লেখা/ঠিক করা যায়।
   (Auto subtitle engine এখনো যুক্ত হয়নি — stub বার্তা আসবে।)
6. **AI (ধাপ ১১–১২):** offline mode-এ "speed 1.5",
   "নীরব অংশ কাটো", "title দাও: …" plan card, Accept/Reject,
   একটা কাজ বাদ দেওয়া, Pause/Stop, Activity, History,
   আগে/পরে তুলনা। নিজের API key দিয়ে Test connection ও
   আসল plan; সম্মতি dialog-এ provider-এর নাম।
7. **Graphics (ধাপ ১৩–১৫):** Title/Lower Third/Word Highlight,
   shape, mask, bar chart, keyframe + Bounce, manual tracking,
   beat marker, brand kit; export-এ animation ধাপে ধাপে আসে।
8. **Style Pack (ধাপ ১৩–১৪):** YouTube 16:9, Shorts 9:16,
   Documentary, Cinematic 2.39:1, Ad 1:1 — preview frame ও
   export আকার; transition, look, effect preset।
9. **আরও tab (ধাপ ১৬):** Low-RAM toggle, preview মাপ বদলে
   Preview আবার খুলে দেখা, export মান বদলে file-এর মাপ,
   cache পরিষ্কার, Log Share, privacy/licence লেখা।

## B. দুর্বল ফোন (4 GB RAM, Android 8+) — এখনো পরীক্ষা হয়নি

- APK install ও app খোলা (minSdk 26)।
- Low-RAM mode নিজে থেকে চালু হয় কি না (RAM ≤4.5 GB হলে)।
- 480/540p preview-তে basic edit: import, split, trim, text।
- 720p export শেষ হয় কি না, কত সময় লাগে, গরম হয় কি না।
- Model download-এর পর RAM চাপ (ASR engine যুক্ত হলে আবার মাপতে হবে)।
- 50 clip-এর timeline scroll/zoom মসৃণ কি না।

## C. MVP মানদণ্ড (master prompt)

- **১০ মিনিটের video** edit + export crash ছাড়া শেষ করা।
  সময়, ফোনের তাপ ও file মাপ লিখে রাখো।
- **৩০টি AI নির্দেশ** (`docs/AI_AGENT.md`-এর তালিকা) চালিয়ে
  প্রতিটায় পাস/ফেল; লক্ষ্য অন্তত ৮০% গ্রহণযোগ্য।
- Style pack মূল্যায়ন `docs/EVALUATION.md` অনুযায়ী (গড় ≥৪/৫)।

## সমস্যা জানানোর নিয়ম

কোন ধাপে, কী করলে, কী হলো — সঙ্গে screenshot বা "আরও" tab থেকে
**Log Share** পাঠাও। Log-এ API key থাকে না।
