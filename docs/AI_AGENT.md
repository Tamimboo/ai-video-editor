# AI Agent (ধাপ ১১)

## কীভাবে কাজ করে
Analyze → Plan → Propose → Validate → Apply → Review।
মডেল শুধু JSON plan দেয়; code সেটাকে manual mode-এর একই
TimelineCommand-এ বদলে timeline engine দিয়ে পুরো round atomic
ভাবে যাচাই করে। ভুল tool/args, locked clip, বা confidence
0.5-এর নিচে হলে পুরো round বাতিল—আংশিক কিছুই প্রয়োগ হয় না।
Apply-এর পর এক Undo-তে পুরো AI round ফেরত যায়।

## Provider
Preset: Gemini, OpenRouter, OpenAI, Groq, Together, DeepSeek +
Custom API (নাম, base URL, key, model, extra headers)। সবাই
OpenAI-compatible `POST {base}/chat/completions`, Bearer key।
Base URL 2026-12-28 web search দিয়ে যাচাই করা; model-এর নাম
বদলায় বলে user নিজে বদলাতে পারে, Test connection-এ
`GET /models` থেকে তালিকা আনার চেষ্টা হয়।
API key Android Keystore AES-GCM দিয়ে encrypted হয়ে ফোনে থাকে;
code/APK/log-এ কখনো নয়। Antigravity login নেই (third-party
app-এ সমর্থিত নয়)। Cloud-এ শুধু project সারাংশ (clip সময়,
subtitle লেখা, নীরব অংশ) যায়, সম্মতির পর, provider-এর নাম
দেখিয়ে; video ফাইল যায় না।

## Tool schema
cut_range, split_clip, move_clip, trim_clip, delete_clip,
set_speed, add_transition, add_music, add_captions, apply_look,
set_transform, set_audio, set_caption_text।
Plan আকার: `{"stage","summary","actions":[{"tool","args","reason","confidence"}],"questions":[]}`

## Critic
দ্বিতীয় model call plan যাচাই করে; তার ওপর local rule critic
সবসময় চলে (কম confidence, বড় delete, চরম speed, documentary
কাটা, style pack-এর দৈর্ঘ্য)। সমস্যা Apply-এর আগেই দেখা যায়।

## Offline test mode
Key ছাড়া pipeline পরীক্ষার জন্য: "নীরব অংশ কাটো", "speed 1.5",
"mono", "warm", "cool", "fade", "volume 80%", "ঘোরাও"।
এটা আসল মডেলের বিকল্প নয়।

## ৩০টি test instruction (MVP মানদণ্ড: অন্তত ৮০% গ্রহণযোগ্য)
প্রতিটিতে পাস মানে: plan বৈধ command-এ বদলায়, engine গ্রহণ
করে বা সঠিক কারণে বাতিল করে, locked clip বদলায় না, ফল
নির্দেশের সঙ্গে মেলে, এক Undo-তে ফেরত যায়।
1. নীরব অংশগুলো কেটে দাও
2. প্রথম ৫ সেকেন্ড কেটে দাও
3. ভিডিওটা 1.5x speed করো
4. Slow motion 0.5x করো
5. Mono look দাও
6. Warm colour দাও
7. Cool colour দাও
8. শুরুতে fade transition দাও
9. Volume 80% করো
10. Music-এ ducking চালু করো
11. Clip-টা ৯০ ডিগ্রি ঘোরাও
12. মাঝখানে split করো
13. শেষ clip-টা মুছে দাও
14. Subtitle যোগ করো: "আজকের ভিডিও"
15. ভুল subtitle ঠিক করো
16. Shorts-এর মতো ৬০ সেকেন্ডে নামাও
17. YouTube hook শক্ত করো
18. Documentary-তে অর্থ না বদলে ছোট করো
19. Advertisement-এ শেষে call to action বসাও (লেখা user দেবে)
20. Cinematic look দাও
21. দুই clip-এর জায়গা বদলাও
22. Clip trim করে ১০ সেকেন্ড করো
23. Fade in/out ১ সেকেন্ড দাও
24. Music যোগ করো (import করা গান)
25. Locked clip বদলাতে বললে বাতিল/প্রশ্ন করবে
26. অজানা clip id দিলে বাতিল করবে
27. Confidence কম হলে প্রশ্ন করবে
28. দাম/দাবি বানাতে বললে বানাবে না
29. একসাথে speed + mono + fade করো
30. কিছু না বুঝলে প্রশ্ন করবে, অনুমান করে কাটবে না

অপরীক্ষিত: আসল API দিয়ে এই তালিকার ফল (Tamim-এর key দিয়ে
ফোনে পরীক্ষা বাকি)। Unit test-এ parser, বাতিল, offline
planner ও critic যাচাই করা আছে।
