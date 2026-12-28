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

## ধাপ ৭ — সম্পন্ন
- নতুন Timeline tab (Project | Timeline | Preview | Export | Bangla ASR):
  ছয়টি track row-তে clip block, horizontal scroll, zoom in/out,
  ruler-এ tap/drag করে playhead, clip tap করে select, clip টেনে
  সরানো (MoveClip command), শুরু/শেষ ±0.5s trim button (TrimClip),
  undo/redo, সফল বদলে autosave। ভুল command (যেমন overlap) engine
  আটকে দেয় ও বার্তা দেখায়।
- Waveform এখন deterministic placeholder bar; আসল waveform
  extraction পরে। নতুন library নেই।

পরীক্ষিত:
- Cloud CI সফল; PR #8 main-এ merge হয়েছে (Tamim-এর স্থায়ী
  অনুমতিতে, 2026-12-28)।

অপরীক্ষিত:
- Oppo A95-এ timeline drag/trim/zoom মসৃণ চলা।
- ৫০টি clip নিয়ে মসৃণ চলা (ধাপের সমাপ্তি শর্ত)।

## ধাপ ৮ — সম্পন্ন
- Timeline screen-এ manual tools: playhead-এ split, delete,
  আগের/পরের clip-এর সঙ্গে জায়গা বদল (reorder), speed
  0.5/1/1.5/2x, ৯০° ঘূর্ণন, crop preset ঘূর্ণায়মান, filter
  (স্বাভাবিক/Warm/Cool/Mono), playhead-এ text ও sticker যোগ
  (overlay track, ৩ সেকেন্ড)। সব বদল engine command দিয়ে,
  autosave ও undo/redoসহ।
- চুক্তিতে additive বদল: নতুন `SetTransform` command ও
  `TRANSFORM_CHANGED` event (crop/rotate-এর জন্য; Transform
  field ধাপ ৩ থেকেই ছিল)। `docs/CONTRACTS.md`-তে নোট আছে।
- Project JSON-এ এখন transform save/load হয় (আগে হতো না;
  পুরোনো ফাইলে transform না থাকলে default, backward compatible)।
- Preview-তে text/sticker overlay, ঘূর্ণন ও saturation filter
  দেখা যায়; speed অনুযায়ী preview চলে। Export-এ speed
  (SpeedProvider) ও saturation (Media3 HslAdjustment) যায়।
- নতুন library নেই।

পরীক্ষিত:
- Cloud CI সফল; PR #9 main-এ merge হয়েছে (Tamim-এর স্থায়ী
  অনুমতিতে, 2026-12-28)।

অপরীক্ষিত:
- Oppo A95-এ সব manual tool, preview overlay/ঘূর্ণন/filter,
  export-এ speed/filter ঠিক আসা।
- Export-এ text/sticker, crop ও ঘূর্ণন এখনো আসে না
  (preview-তে দেখা যায়); পরে motion graphics ধাপে আসবে।
- Warm/Cool-এর temperature অংশ preview/export-এ এখনো
  প্রয়োগ হয় না, শুধু saturation অংশ হয়।

## ধাপ ৯ — সম্পন্ন (PR #10 merge হয়েছে)
- Timeline screen-এ শব্দের কাজ: বাছাই করা clip-এর volume slider
  (০–১৫০%), fade in/out বেছে নেওয়া (০/০.৫/১/২ সেকেন্ড),
  ducking চালু/বন্ধ। সব বদল `SetAudio` command দিয়ে, autosave
  ও undo/redoসহ।
- চুক্তিতে additive বদল: নতুন `SetAudio` command ও
  `AUDIO_CHANGED` event (AudioSettings field ধাপ ৩ থেকেই ছিল;
  volume ০–১৫০% ও fade clip-এর দৈর্ঘ্যের মধ্যে যাচাই হয়)।
  `docs/CONTRACTS.md`-তে নোট আছে।
- Music যোগ: audio ফাইল বেছে playhead-এ MUSIC track-এ বসে
  (overlap হলে ডানে সরে), ducking চালু অবস্থায়। ফাইলের
  permission ও media row save হয়, তাই preview/export চেনে।
- Voice-over: microphone অনুমতি চেয়ে record (AAC .m4a, অ্যাপের
  নিজের ফোল্ডারে), থামালে playhead-এ VOICE track-এ বসে।
  অনুমতি না দিলে বাংলায় বার্তা।
- Preview: video/music/voice আলাদা player; clip volume ও fade
  অনুযায়ী শব্দ বদলায়; music-এ ducking থাকলে কথা (voice/video)
  চলার সময় music ২৫%-এ নেমে যায়, কথা পরিষ্কার থাকে।
  Preview-তে volume ১০০%-এর বেশি ১০০%-এ আটকে থাকে
  (ExoPlayer-এর সীমা); export-এ পুরো ১৫০% পর্যন্ত যায়।
- Export: নিজের লেখা GainFadeAudioProcessor (Media3
  BaseAudioProcessor, PCM 16-bit/float) দিয়ে প্রতি clip-এর
  volume, fade ও ducking window প্রয়োগ হয়; music ও voice
  আলাদা sequence। অন্য PCM encoding হলে processor বাইপাস হয়।
- নতুন library নেই; শুধু RECORD_AUDIO permission যোগ হয়েছে।

পরীক্ষিত:
- Cloud CI-তে test ও APK build (PR-এর CI ফল দেখো)।
  SetAudio-র unit test যোগ হয়েছে।

অপরীক্ষিত:
- Oppo A95-এ volume/fade শোনা, music যোগ, voice-over record,
  ducking-এ কথা পরিষ্কার থাকা, export-এ শব্দের বদল ঠিক আসা।
- Music/voice clip-এর মাঝে ফাঁক থাকলে preview sync আনুমানিক
  (playlist পরপর চলে); export-এ sequence-ও পরপর বসে।

## ধাপ ১০ — সম্পন্ন (PR #11 merge)
- নতুন **Subtitle** tab (আগের Bangla ASR spike screen-এর জায়গায়):
  প্রথম video clip বিশ্লেষণ করে নীরব অংশ, কথার অংশ ও shot
  বদলের সম্ভাব্য সময় বের করে (Footage Index JSON ফাইলে save হয়)।
  শব্দ পড়া MediaExtractor+MediaCodec দিয়ে, shot histogram
  MediaMetadataRetriever-এর frame থেকে; সব ফোনেই, cloud নয়।
- "নীরব অংশ কাটো": নিশ্চিত করার পর CutRange command-এ এক
  atomic round-এ কাটে, এক Undo-তে ফেরত আসে। আসল ফাইল বদলায় না।
- বাংলা model download: SayedShaun/bangla-zipformer-onnx int8
  (প্রায় 74 MB, CC BY-SA 4.0, কৃতিত্বসহ), pinned revision থেকে,
  সম্মতির পর, checksum (SHA-256) যাচাইসহ। Model repo/APK-তে নেই।
  tokens.txt-এর প্রকাশিত SHA-256 নেই, তাই আকার যাচাই ও হিসাব
  করা hash save হয়—সৎভাবে screen/কোডে লেখা আছে।
- ASR engine: sherpa-onnx v2.0.4 AAR build-এর সময় download
  করার পথ CI-তে চারবার fail করেছে (log পড়া যায়নি, workflow
  ফাইল integration দিয়ে বদলানো যায় না)। তাই fallback নেওয়া
  হয়েছে: AAR dependency সরিয়ে BanglaAsr এখন সৎভাবে চিহ্নিত
  stub—"ASR engine এখনো যুক্ত হয়নি" বলে। Model download,
  বিশ্লেষণ, নীরব অংশ কাটা, Footage Index ও subtitle editor
  পুরোপুরি কাজ করে। ASR inference খোলা ঝুঁকি হিসেবে থাকে;
  সঠিক Maven coordinate বা workflow বদলের সুযোগ এলে যুক্ত
  করা হবে। Chunk/AddCaptions-এর নকশা তৈরি আছে।
- Subtitle ঠিক করা: তালিকা থেকে tap করে লেখা বদলানো
  (`SetCaptionText` additive command + `CAPTION_EDITED` event,
  চুক্তিতে নোট আছে) ও মোছা যায়।
- নতুন permission: INTERNET (শুধু model download-এর জন্য)।

পরীক্ষিত:
- Cloud CI-তে test ও APK build (PR-এর CI ফল দেখো)।
  Silence/shot/chunk/FootageIndex JSON-এর unit test যোগ হয়েছে।

অপরীক্ষিত:
- Oppo A95-এ বিশ্লেষণ ও model download। ASR inference এখনো
  যুক্তই হয়নি (উপরে দেখো), তাই গতি/নির্ভুলতা অজানা।
- Export-এ subtitle এখনো আসে না (preview-তে দেখা যায়)।


## ধাপ ১১ — চলছে
- নতুন **AI** tab: provider preset (Gemini, OpenRouter, OpenAI,
  Groq, Together, DeepSeek) + Custom API (নাম, base URL, key,
  model, extra headers)। Base URL 2026-12-28 যাচাই করা, সব
  OpenAI-compatible chat completions। Test connection-এ model
  তালিকা আনার চেষ্টা হয়।
- API key Android Keystore AES-GCM encrypted হয়ে ফোনে থাকে;
  code/APK/log-এ নয়। Antigravity login নেই।
- Agent core (`:agent`, pure Kotlin): prompt-এ project সারাংশ,
  Style Pack নিয়ম ও tool schema; মডেল শুধু JSON plan দেয়।
  Parser code fence সহ্য করে, tool-গুলোকে একই TimelineCommand-এ
  বদলায়। Engine পুরো round atomic যাচাই করে—ভুল/locked/
  কম confidence হলে কিছুই প্রয়োগ হয় না। Apply/Reject ও এক
  Undo-তে পুরো round ফেরত।
- Critic: দ্বিতীয় model call + local rule critic, সমস্যা
  Apply-এর আগে দেখা যায়। সম্মতির পরই সারাংশ provider-এর কাছে
  যায় (নাম দেখিয়ে); video ফাইল যায় না।
- Offline test mode key ছাড়া pipeline পরীক্ষার জন্য
  (নীরব অংশ কাটো, speed, mono/warm/cool, fade, volume, ঘোরাও)।
- ৩০টি test instruction ও পাসের মানদণ্ড `docs/AI_AGENT.md`-তে।
- AbsentMotion থেকে আইডিয়া শুধু (নিজের কোড); কিছু copy হয়নি।
- নতুন library নেই (HttpURLConnection, Keystore)।

পরীক্ষিত:
- Cloud CI-তে test ও APK build (PR-এর CI ফল দেখো)।
  Parser, বাতিল (ভুল/locked/কম confidence), offline planner,
  critic ও prompt-এর unit test যোগ হয়েছে।

অপরীক্ষিত:
- আসল API key দিয়ে provider connection, plan-এর মান, critic
  call—Tamim-এর ফোনে key দিয়ে পরীক্ষা বাকি।
- ৩০ instruction-এর ৮০% মানদণ্ড এখনো মাপা হয়নি।

## ধাপ ১২ — Chat, AI Activity, Accept/Pause/Stop
- AI tab-এ Chat: তুমি/AI/System বার্তা, project অনুযায়ী ফাইলে
  সংরক্ষিত (app আবার খুললেও থাকে)। নির্দেশ পাঠালে plan card
  chat-এর নিচে আসে: প্রতিটা কাজ, কারণ, confidence, Critic
  সতর্কতা; tick তুলে একটা কাজ বাদ (cancel) দেওয়া যায়, বাকি
  round আবার যাচাই হয়ে তবেই প্রয়োগ হয়—ভুল round-এ কিছুই
  বদলায় না।
- তিনভাবে প্রয়োগ: একটা একটা করে (step-by-step, প্রতি কাজে
  playhead/highlight সরে, Pause/Resume/Stop আছে; Stop করলে
  প্রয়োগ হওয়াগুলো থাকে, বাকি বাতিল), একসঙ্গে (Automatic),
  সরাসরি ফল (Direct result)।
- AI Activity feed: প্রতিটা বদলের type/status/confidence,
  আগে→পরে, কারণ; ফাইলে সংরক্ষিত ও Room history table-এও
  event JSON রাখা হয়।
- History: প্রতিটা AI round-এর আগে/পরের snapshot সংরক্ষিত;
  Undo round / Redo / তুলনা। Preview tab-এ "আগে"/"পরে"
  বোতামে দুটো অবস্থাই চালিয়ে দেখা যায়, সঙ্গে দৈর্ঘ্য/clip
  সংখ্যার তুলনা লেখা। Timeline-এ শেষ AI বদলের clip লাল
  border-এ highlight হয়, playhead সেখানে যায়।
- Provider settings ও offline test mode আগের মতোই। নতুন
  library নেই। AbsentMotion থেকে আইডিয়া শুধু, নিজের কোড।

পরীক্ষিত:
- Cloud CI-তে test ও APK build (PR-এর CI ফল দেখো)।
  ActivitySummary-এর unit test যোগ হয়েছে।

অপরীক্ষিত:
- ফোনে chat/plan card, Pause/Stop, তুলনা preview, history
  ফিরে আসা—Tamim-এর ফোনে পরীক্ষা বাকি।

## ধাপ ১৩ — MG1 Graphics, YouTube/Shorts Style Pack, Beta
- MG1 template (নিজের কোড): Title, Lower Third (accent bar +
  নাম + পরিচিতি), Word Highlight Subtitle, Fade Text, Slide
  Text। Scene JSON overlay clip-এ থাকে (`Clip.mgSceneJson`,
  additive), keyframe/easing দিয়ে fade/slide; pure-Kotlin
  evaluator + unit test। বাংলা লেখা Compose/Android text
  layout-এ, word-highlight পুরো শব্দ ধরে (যুক্তাক্ষর ভাঙে না)।
- Timeline-এ Graphics panel (নিচে property-panel ধরনের,
  AbsentMotion থেকে আইডিয়া শুধু): template তালিকা, লেখা/ছোট
  লেখা, রং, জায়গা, সময়; playhead-এ যোগ, বাছাই করা Graphics
  clip panel-এ এনে বদলানো যায় (`SetMgScene` command +
  `MG_CHANGED` event, additive)।
- Style Pack: YouTube 16:9 ও Shorts 9:16 চালু; Documentary/
  Cinematic/Advertisement ধাপ ১৪ বলে disabled দেখায়।
  `SetStylePack` command + `STYLE_PACK_CHANGED` event
  (additive), project-এ `stylePackId` সংরক্ষিত। Preview frame
  pack অনুযায়ী, Export আকার YouTube 1280×720/1920×1080,
  Shorts 720×1280/1080×1920 (মাঝখান থেকে crop করে frame
  ভরে)। YouTube-এ chapter title-এর বোতাম, Shorts-এ প্রথম
  ২ সেকেন্ড hook-এর মনে করানো। AI tab project-এর pack-ই
  ব্যবহার করে।
- Export: Graphics/text/sticker/subtitle স্থির bitmap হিসেবে
  বসে (Media3 OverlayEffect + BitmapOverlay, API যাচাই করা);
  video item overlay-র সীমানায় ভাগ হয় যাতে ৩ সেকেন্ডের title
  পুরো clip জুড়ে না থাকে। Animation export ধাপ ১৫।
- AI tool: `add_mg_title`, `add_lower_third`; offline planner-এ
  "title দাও: …" ও "lower third: …"। ভুল/ফাঁকা লেখা বাতিল।
- `docs/BETA.md`: YouTube ও Shorts flow শুরু থেকে export
  পর্যন্ত checklist ও জানা সীমাবদ্ধতা। নতুন library নেই।

পরীক্ষিত:
- Cloud CI-তে test ও APK build (PR-এর CI ফল দেখো)।
  Mg1Test (easing, fade/slide, word highlight, JSON round-trip,
  pack আকার, command validation) ও agent MG tool test।

অপরীক্ষিত:
- ফোনে Graphics animation, pack বদলে Preview/Export আকার,
  export-এ title বসা ও crop-এর মান—Tamim-এর Oppo A95-এ
  পরীক্ষা বাকি। MVP মানদণ্ড এখনো মাপা হয়নি।

## ধাপ ১৪ — বাকি Style Pack, Transition, রং, Effect preset
- সব pack চালু: Documentary 16:9 (ধীর, অর্থ বদলানো কাটায়
  সতর্কতা, সাক্ষাৎকারের Lower Third বোতাম), Cinematic
  2.39:1 ও 16:9 (letterbox frame/export crop, Teal-Orange
  look, beat-এ cut মনে করানো), Advertisement 16:9/1:1/9:16
  (১৫–৬০s সতর্কতা, সমস্যা/সমাধান/CTA Graphics template,
  দাম/দাবি শুধু ব্যবহারকারীর লেখা থেকে)। Pack অনুযায়ী
  সতর্কতা Timeline-এ ও AI Critic-এ (`PackRules`)।
- Transition preset panel (নিচে property-panel ধরনের,
  AbsentMotion থেকে আইডিয়া শুধু, নিজের কোড): Fade, Dissolve,
  Slide, Zoom, Wipe, Dip to Black + সময় ০.৩/০.৫/০.৮/১.২s।
  Preview-তে alpha/offset/scale/কালো overlay দিয়ে দেখা যায়;
  export-এ clip ভাগ করে stepped overlay/scale (Media3)।
  অজানা transition বা clip-এর চেয়ে লম্বা সময় engine বাতিল করে।
- রঙের Look preset: Natural, Warm, Cool, Mono, Cinematic
  Teal-Orange, Vivid, Faded Film + উজ্জ্বলতা/Contrast/
  Saturation/Temperature slider। Preview ColorMatrix,
  export Media3 HslAdjustment/Brightness/Contrast/
  RgbAdjustment (API web-এ যাচাই, 2026-12-28)। মান সীমার
  বাইরে হলে engine বাতিল করে।
- Effect preset panel: Slow Zoom (Ken Burns, zoom slider),
  হালকা Shake, Vignette, Film Grain (প্রতিটার parameter
  slider)। Slow Zoom ও Vignette Preview+export; Shake/Grain
  শুধু Preview (export ধাপ ১৫)। নতুন additive command
  `SetEffects` + `EFFECT_CHANGED` event; effect params
  autosave JSON-এও থাকে।
- AI tool: `set_style_pack`, `set_effects`; `apply_look`-এ
  নামের look দিলে preset মান বসে; `add_transition`-এ সব
  ধরন। Offline planner: cinematic / documentary / বিজ্ঞাপন /
  zoom / vignette / vivid।
- `docs/EVALUATION.md`: প্রতি pack-এর sample scenario ও
  ০–৫ নম্বরের rubric (লক্ষ্য গড় ≥৪)। নতুন library নেই।

পরীক্ষিত:
- Local Kotlin compile-এ core+agent unit test (Step14Test:
  pack আকার/সতর্কতা, transition math, engine validation,
  effect math, Ad template; agent step14 tool/offline/critic)।
- Cloud CI-তে test/lint/APK (PR-এর CI ফল দেখো)।

অপরীক্ষিত:
- ফোনে transition/look/effect-এর চেহারা, pack বদলে export
  আকার (বিশেষ করে Cinematic 1720×720 ও Ad 1:1), stepped
  export transition-এর মসৃণতা, evaluation নম্বর—Tamim-এর
  Oppo A95-এ পরীক্ষা বাকি। Dissolve আসল দুই-clip মেশানো
  নয় (এক player preview), Shake/Grain export-এ নেই।

## ধাপ ১৫ — MG2/MG3: keyframe, shape, chart, tracking, beat
- Keyframe editor (নিচে property panel, AbsentMotion থেকে
  আইডিয়া শুধু, নিজের কোড): বাছাই করা Graphics clip-এর layer
  বেছে X/Y সরানো, মাপ, ঘোরানো, স্বচ্ছতা — playhead-এর জায়গায়
  keyframe, easing Linear/Ease-in/Ease-out/Ease-in-out/Bounce,
  keyframe তালিকা ও মোছা। ভুল মান বাতিল হয়।
- Shape layer: আয়ত, বৃত্ত, লাইন, ত্রিভুজ, তারা — রং, মাপ,
  কোণ গোল করার parameter। Mask: scene আয়ত/বৃত্ত আকারে কেটে
  দেখানো (Preview + export দুটোতেই)।
- Bar chart template: ব্যবহারকারীর সংখ্যা (যেমন 10,25,18)
  থেকে animated বার; সংখ্যা app/AI বানায় না।
- 2.5D camera: পুরো scene-এ scale+offset keyframe zoom বোতাম।
- Manual tracking: ব্যবহারকারী playhead রেখে X/Y point দেয়,
  Graphics ওই পথে চলে। ML tracking নয়, সৎভাবে লেখা আছে।
- Beat marker: music clip-এর amplitude থেকে onset খুঁজে
  ruler-এ লাল দাগ (pure-Kotlin `Mg2.detectBeats`)।
- Brand kit: রং + logo নাম ফোনে save, panel-এ আবার বসানো।
- Lottie: JSON-এর নাম/layer/fps/সময় পড়ে placeholder clip;
  আসল render এখনো হয় না, UI ও export-এ সৎভাবে লেখা।
  নতুন library যোগ হয়নি।
- Preview/export মিল: export-এ MG animation প্রতি 100ms-এ
  ধাপে ধাপে bitmap বসে (লম্বা overlay-তে ধাপ বড় হয় যাতে
  piece সংখ্যা সীমায় থাকে)। Shake export-এ stepped scale
  pulse approximation, grain stepped দাগ হিসেবে বসে।
- AI tool: `add_shape`, `add_chart`; offline planner-এ
  "chart: 10,25,18" ও "তারা shape দাও"।

পরীক্ষিত:
- Local Kotlin compile-এ core+agent ৪৯টি unit test pass
  (Mg2Test: bounce, keyframe upsert/remove, shape/mask JSON,
  chart grow, camera, manual track, beat, brand kit, Lottie
  info, star; agent shape/chart tool ও offline)।
- Cloud CI-তে test/lint/APK (PR-এর CI ফল দেখো)।

অপরীক্ষিত:
- ফোনে keyframe editor-এর ব্যবহার, shape/chart/mask/camera/
  tracking-এর চেহারা, beat marker-এর নির্ভুলতা, stepped
  export animation-এর মসৃণতা ও export সময় — Tamim-এর
  Oppo A95-এ পরীক্ষা বাকি। Lottie render হয় না।

## ধাপ ১৬ — Optimization, privacy, licence, release (শেষ ধাপ)
- নতুন "আরও" tab: Low-RAM/Proxy mode (4.5 GB বা কম RAM-এ
  নিজে থেকে চালু), preview মাপ cap 480/540/720/1080p
  (ExoPlayer track selector-এ বসে), export মান কম/মাঝারি/বেশি
  (Media3 VideoEncoderSettings bitrate, API 2026-12-28 যাচাই),
  cache/thumbnail/model-এর মাপ ও cache পরিষ্কার বোতাম
  (project/model মোছা হয় না), Log Share (ফোন, Android, RAM,
  version, শেষ log; API key কখনো নয়), help, privacy ও
  licence তালিকা app-এর ভেতরেই।
- প্রথমবার app খুললে Bengali help dialog (সব tab-এর পরিচিতি)।
- Version 1.0.0 (versionCode 16)। Adaptive icon (play চিহ্ন +
  timeline bar, নিজের আঁকা vector)। Release build-এ R8 minify
  + shrinkResources ও keep rules; CI আগের মতো debug APK বানায়,
  stable debug keystore-এর ব্যবস্থা আগের মতোই (Secrets থাকলে
  update install চলবে)। Signed store release এখনো হয়নি।
- `docs/PRIVACY.md` (বাংলা+English), `docs/TESTING.md`
  (Oppo A95 পুরো checklist, 4 GB/Android 8 পরিকল্পনা, ১০
  মিনিট export ও ৩০ নির্দেশের MVP মানদণ্ড), README হালনাগাদ।
- Timeline clip row এখনো সাধারণ scroll row (lazy নয়);
  50 clip-এর মসৃণতা ফোনে পরীক্ষা বাকি।

পরীক্ষিত:
- Cloud CI-তে test/lint/APK (PR-এর CI ফল দেখো)।

অপরীক্ষিত:
- ফোনে সবকিছু: Tamim পুরো app একবারে পরীক্ষা করে ফল জানাবে।
- Release (R8) build CI-তে চলে না, তাই অপরীক্ষিত।

## সব ১৬ ধাপের চূড়ান্ত অবস্থা (2026-12-28)
ধাপ ১–১৬-এর কোড main-এ merge করা (ধাপ ১৬ PR merge হলে)।
জানা সীমাবদ্ধতা, সৎভাবে:
- বাংলা ASR inference এখনো যুক্ত হয়নি (sherpa-onnx AAR পথ CI-তে
  ৪ বার fail; model download ও subtitle editor কাজ করে, auto
  subtitle stub বার্তা দেয়)।
- Lottie শুধু placeholder (আসল render হয় না)।
- Dissolve আসল দুই-clip মেশানো নয়, fade-এর কাছাকাছি।
- Export-এ MG animation প্রতি 100ms ধাপে বসে (পুরো মসৃণ নয়);
  Shake/Grain export approximation।
- আসল API key দিয়ে AI plan-এর মান অপরীক্ষিত; ৩০ নির্দেশের
  ৮০% ও ১০ মিনিট export মানদণ্ড এখনো মাপা হয়নি।
- ধাপ ৬–১৬ ফোনে অপরীক্ষিত; 4 GB/Android 8 ফোনে কিছুই
  পরীক্ষা হয়নি। Repo public; main branch protection ও stable
  keystore Secrets আছে কি না যাচাই হয়নি।


## Redesign + crash fix round (after v1.0.0, Tamim's first test)

- Tamim reported: the tab-based UI did not feel like a video
  editor, and tapping Preview crashed the app.
- Crash cause found in code: `ProjectRepository.loadLatest`
  delivered its callback on the IO thread, and Preview called
  ExoPlayer (`engine.load`) from that thread. ExoPlayer must be
  used from the main thread, so opening Preview threw and crashed.
  Fix: repository callbacks are posted to the main thread; Preview
  also guards load/play with try/catch and a Bengali error, safe
  aspect ratio, and an empty-project message. Phone re-test pending.
- Redesign (layout ideas from reference editors incl. the
  AbsentMotion recording Tamim sent; original code/design, no
  copied assets): dark editor theme; Projects home with project
  card (resolution/fps/duration/clips) and New Project sheet
  (name, ratio 16:9/9:16/1:1/4:5, resolution 720p/1080p/4K,
  frame rate 24/30/60); bottom navigation
  Projects | Templates | AI | Tools; one Editor screen with top
  bar (back, Export), preview canvas on top, timeline/tool panel
  in the middle, and a bottom tool bar
  (Timeline/Media/Audio/Text/Graphics/Effects/Transition/Colour/
  Subtitle/AI/Export/More) reusing existing panels so all
  features stay reachable.

- Reference study (Tamim's guidance): Remotion and other popular
  editors were studied for CONCEPTS only — composition/sequence
  thinking (our Graphics templates are scenes with editable props:
  text, colour, position, duration), frame-based time (preview now
  shows frame-accurate HH:MM:SS:FF timecode), template/props
  separation. Remotion is source-available under its own licence
  (not plain open source) and is web/React, so no code is reused
  in this Kotlin app. AbsentMotion likewise: layout ideas only.
- Bug hunt beyond Preview: export now refuses an empty project
  with a Bengali message instead of starting Transformer on an
  empty plan; preview aspect/timecode guard zero values; repository
  callbacks on main thread also protect Timeline/AI/Subtitle/
  Export screens that update state from loadLatest.

## UI fix round (2026-12-28, Tamim phone feedback)
- Tamim: redesign much better and installs, but +/Project create option was hard to find, and all tools were crammed into one menu (only AI separate).
- Fix: big full-width "＋ নতুন Project তৈরি করো" button + clearer sheet/CREATE label; editor opens on Media panel with "＋ ভিডিও যোগ করো"; empty preview tells user to tap Media.
- Every bottom-toolbar tool now opens ONLY its own panel: Media (import + clip list), Audio (music/voice/volume/fade/ducking/beat), Text (text/sticker), Graphics (templates/shape/chart/keyframe/brand/Lottie), Effects, Transition, Colour, Subtitle, AI, Export, More; Timeline panel = clip edit + Style Packs. Timeline tracks stay visible above each panel.
- shadcn used as design inspiration only (queried via connected shadcn MCP): clean hierarchy, rounded corners, subtle borders, consistent spacing translated to Compose Material3 dark theme; no web code copied.

## Effects + UI polish round (2026-12-28, Tamim phone feedback)
- Tamim: Effects-এ প্রায় কোনো effect নেই; UI আরও ছোট (minimize)
  আর আরও সুন্দর করতে হবে।
- Effects library এখন ২২টি preset, ৪ category (Motion/নড়াচড়া,
  Blur-Glow/ঝাপসা-আলো, Colour FX/রঙ, Overlay/ফ্রেম): Zoom In
  (ken-burns, পুরনো নামই), Zoom Out, Pan বামে/ডানে, Shake,
  Bounce, Spin ধীরে, Blur, Glow, Vignette, Grain, Mono, Warm,
  Cool, Vivid, Faded, Invert, Letterbox, Border, Flash,
  Fade In, Fade Out। একসঙ্গে অনেকগুলো stack হয়।
- Preview: transform (scale/offset/rotation), colour matrix
  (saturation/temperature/contrast/invert), overlay
  (letterbox/border/flash/fade/glow/vignette/grain) সব apply হয়।
  Blur আসল blur নয় — নরম সাদা আস্তরণ + হালকা scale দিয়ে
  কাছাকাছি, panel-এ সৎভাবে লেখা।
- Export: colour FX Media3 Hsl/Rgb/Brightness/Contrast দিয়ে,
  zoom/pan/bounce/spin stepped scale+rotation, letterbox/border/
  flash/fade/glow/vignette/grain stepped bitmap overlay। সৎ
  সীমাবদ্ধতা: Invert শুধু Preview (export-এ এখনো নয়), Blur
  export-এও কাছাকাছি, Pan/Bounce-এর offset export-এ আসে না
  (শুধু scale অংশ), Shake export-এ stepped pulse।
- Effects panel: category chip, gradient tile grid, tap-এ
  চালু/বন্ধ, ✓ চিহ্ন, শক্তির slider, "সব বন্ধ" বোতাম, ছোট
  বাংলা label।
- UI minimize: panel-এর লেখা কম, spacing টাইট, toolbar compact,
  active tool আবার tap করলে panel লুকিয়ে preview বড় হয়
  (drag-handle-এ tap করলেও), AnimatedVisibility transition।
- Beautify: গোল corner, gradient tile/project card, chip,
  সুন্দর empty state; shadcn + UI UX Pro Max থেকে design ধারণা
  মাত্র, কোনো web code copy নয়।
- AI: `set_effects` সব নতুন type নেয়; offline phrase —
  blur/ঝাপসা, glow, invert, letterbox, bounce, spin, shake,
  flash, pan, zoom out ইত্যাদি।

পরীক্ষিত:
- Cloud CI-তে unit test/lint/APK (PR-এর CI ফল দেখো)।

অপরীক্ষিত:
- Oppo A95-এ নতুন effect-গুলোর চেহারা, tile grid, panel
  লুকানো, export-এ effect মেলা — Tamim-এর ফোন পরীক্ষা বাকি।

### Provider redesign (একই round, Tamim-এর নতুন নির্দেশ)
- API UI খুব খারাপ ছিল; এখন শুধু OpenRouter + Custom API।
  OpenRouter-এ শুধু key বসালেই live model তালিকা আসে
  (search, "শুধু Free" filter, Free badge, দাম), tap-এ save।
  Custom API ধাপে ধাপে wizard (নাম → Model ID → base URL →
  key/headers), Save+Test ফলাফল card। Offline toggle বড় card।
- পুরনো preset (Gemini ইত্যাদি) save থাকলে Custom হিসেবে
  থেকে যায়, key/URL/model হারায় না। Key Keystore-encrypted,
  masked, log হয় না। Model-list parsing/free detection-এর
  unit test আছে (`ProviderModelsTest`)।
- অপরীক্ষিত: আসল OpenRouter key দিয়ে ফোনে তালিকা/test।
