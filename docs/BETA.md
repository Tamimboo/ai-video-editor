# Beta / MVP পরীক্ষা (ধাপ ১৩)

এই ধাপে YouTube ও Shorts—দুই ধরনের ভিডিওই শুরু থেকে export
পর্যন্ত করা যাওয়ার কথা। নিচের দুটো flow ফোনে (Oppo A95)
পরীক্ষা করে ফল জানাও। যা কাজ করে না, সেটা লিখে রাখো—দাবি
করা হচ্ছে না যে সব পরীক্ষিত।

## Flow A: YouTube ভিডিও (16:9)

1. **Project** tab: project বানাও, video import করো।
2. **Timeline** tab: Style Pack থেকে **YouTube 16:9** বেছে নাও।
3. দরকারমতো clip কাটো/সরাও (split, trim, speed, filter)।
4. **Chapter title যোগ করো** চাপো, Graphics panel-এ অধ্যায়ের
   নাম লিখে **Graphics যোগ করো**। Playhead যেখানে, title
   সেখানে বসবে।
5. নাম দেখাতে **Lower Third** template বেছে নাম ও পরিচিতি
   লিখে যোগ করো।
6. **Subtitle** tab: বিশ্লেষণ চালাও, নীরব অংশ কাটো; subtitle
   হাতে লিখে/ঠিক করে দাও (বাংলা ASR engine এখনো যুক্ত হয়নি)।
7. **AI** tab (ঐচ্ছিক): নিজের API key দিয়ে বা offline mode-এ
   লেখো `title দাও: আমার ভিডিও` → plan card → Accept।
8. **Preview** tab: 16:9 frame-এ title/lower third-এর
   fade/slide animation দেখো।
9. **Export** tab: **1280×720** বা **1920×1080** export করো।
   Gallery-র `Movies/AIVideoEditor` ফোল্ডারে ফাইল পাবে।
   Title/lower third export-এ স্থির ছবি হিসেবে থাকবে।

## Flow B: Shorts ভিডিও (9:16)

1. **Project** tab: project বানাও, video import করো।
2. **Timeline** tab: Style Pack থেকে **Shorts 9:16** বেছে নাও।
3. প্রথম ২ সেকেন্ডে hook রাখো (সবচেয়ে আকর্ষণীয় অংশ আগে)।
   মোট দৈর্ঘ্য ৬০ সেকেন্ডের মধ্যে রাখার চেষ্টা করো।
4. Graphics panel-এ **Word Highlight Subtitle** বেছে কথা
   লিখে যোগ করো—শব্দে শব্দে রং বদলাবে। লেখা নিচের ডানদিকের
   বোতামের জায়গা থেকে দূরে রাখো।
5. **Preview** tab: 9:16 frame ঠিক আছে কি না, লেখা পড়া যায়
   কি না দেখো।
6. **Export** tab: **720×1280** বা **1080×1920** export করো।
   ছবি মাঝখান থেকে crop হয়ে 9:16 frame ভরবে (face-aware
   reframe এখনো নেই)।

## জানা সীমাবদ্ধতা (সৎভাবে)

- Graphics-এর animation শুধু Preview-তে; export-এ স্থির ছবি
  (animation export ধাপ ১৫)। Word-highlight export-এ সাধারণ
  লেখা হিসেবে বসে।
- বাংলা ASR (কথা থেকে subtitle) engine এখনো যুক্ত হয়নি;
  model download হয়, subtitle হাতে লিখতে/ঠিক করতে হয়।
- Export-এ crop/ঘূর্ণন এখনো যায় না; speed, saturation, শব্দের
  volume/fade/ducking, text/graphics (স্থির) যায়।
- Documentary, Cinematic, Advertisement pack ধাপ ১৪-তে।
- 4 GB RAM / Android 8 ফোনে পরীক্ষা হয়নি।
- MVP মানদণ্ড (১০ মিনিটের ভিডিও crash ছাড়া export, ৩০টি
  নির্দেশের ৮০% গ্রহণযোগ্য) এখনো মাপা হয়নি।

## ফল জানানোর সময়

কোন flow, কোন ধাপে আটকালে, screen-এ কী লেখা এলো—এই তিনটা
জানালেই ঠিক করা সহজ হবে। App-এর log share বোতাম থাকলে
log পাঠিয়ে দিও।
