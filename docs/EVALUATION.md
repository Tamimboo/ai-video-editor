# Sample Evaluation (ধাপ ১৪)

প্রতিটা Style Pack-এর জন্য নমুনা scenario ও নম্বর দেওয়ার নিয়ম।
Tamim ফোনে পরীক্ষা করে প্রতিটা scenario-তে নম্বর দেবে; লক্ষ্য
গড়ে কমপক্ষে ৪/৫। এটা এখনো মাপা হয়নি—ফোন পরীক্ষা বাকি।

## নম্বর দেওয়ার নিয়ম (প্রতিটা বিষয়ে ০–৫)

| বিষয় | ৫ মানে | ০ মানে |
|---|---|---|
| গঠন (structure) | pack-এর গঠন ঠিকমতো এসেছে | গঠন নেই/ভুল |
| রং ও look | সব clip-এ একরকম, চোখে ভালো | রং এলোমেলো/বাজে |
| Transition | মসৃণ, জায়গামতো | ঝাঁকুনি/ভুল জায়গায় |
| লেখা (graphics/subtitle) | পড়া যায়, ঠিক জায়গায় | পড়া যায় না/ঢাকা |
| শব্দ | কথা পরিষ্কার, music নিচে | কথা ঢাকা |
| Export | ঠিক আকার, preview-এর মতো | আকার ভুল/আলাদা |

## Scenario

### YouTube (16:9)
১ মিনিটের কথা-ভিডিও import → নীরব অংশ কাটো → chapter title →
Lower Third নাম → Warm look → fade transition → 1280×720 export।
পাস: hook প্রথম ৩০ সেকেন্ডে, chapter title দেখা যায়, export ঠিক আকার।

### Shorts (9:16)
খাড়া ভিডিও → প্রথম ২ সেকেন্ডে hook → Word Highlight subtitle →
Vivid look → zoom transition → 720×1280 export।
পাস: subtitle বড় ও পড়া যায়, নিচের বোতামের জায়গা ফাঁকা।

### Documentary (16:9)
সাক্ষাৎকারের অংশ → নাম/পরিচিতি Lower Third → ধীর cut (অর্থ
বদলায় না) → Natural/Faded look → dip-to-black → export।
পাস: বক্তব্যের অর্থ অটুট, নাম ঠিক বানানে (তোমার লেখা থেকে)।

### Cinematic (2.39:1 বা 16:9)
কয়েকটা মুহূর্তের clip → Teal-Orange look সব clip-এ → Slow Zoom
effect → dissolve transition → Vignette → 1720×720 export।
পাস: letterbox frame, রং একরকম, cut beat/মুহূর্তে।

### Advertisement (16:9 / 1:1 / 9:16)
১৫–৬০ সেকেন্ড: Ad সমস্যা → Ad সমাধান → Ad CTA (সব লেখা তোমার
নিজের; দাম/দাবি app/AI বানাবে না) → Vivid look → wipe/slide
transition → বেছে নেওয়া অনুপাতে export।
পাস: দৈর্ঘ্য সীমায়, CTA আছে, দাবি তোমার লেখার সঙ্গে মেলে।

## জানা সীমাবদ্ধতা (সৎভাবে)

- Preview-তে একটাই video player, তাই dissolve/fade আসল দুই
  clip মেশানো নয়—কালো থেকে fade-এর কাছাকাছি দেখায়। Export-এ
  ধাপে ধাপে (stepped) overlay দিয়ে কাছাকাছি ফল আসে।
- Shake ও Film Grain শুধু Preview-তে; export-এ আসে না
  (ধাপ ১৫)। Slow Zoom ও Vignette export-এও আসে।
- Graphics animation export-এ স্থির (ধাপ ১৫-তে animated)।
- বাংলা ASR engine এখনো যুক্ত হয়নি (ধাপ ১০-এর খোলা ঝুঁকি)।
