# ধাপ ৩ চুক্তি (Contracts)

এই ফাইল ও `core-timeline` module-এর Kotlin type-গুলোই চুক্তি।
বদল দরকার হলে আগে Tamim-কে জানাতে হবে, নিজে বদলানো যাবে না।

## মূল নিয়ম
- AI ভিডিও ফাইল বদলায় না, শুধু Timeline বদলায়।
- AI ও user একই Command ব্যবহার করে (`Commands.kt`)।
- প্রতিটি Command code দিয়ে যাচাই হবে: clip id, সময়ের range,
  overlap, locked clip। ভুল Command কখনো apply হবে না।
- User-এর বদলানো clip locked থাকে; অনুমতি ছাড়া AI বদলাবে না।
- এক round AI কাজ একবারে undo করা যাবে, আলাদাভাবেও করা যাবে।
- প্রতিটি বদলে Event তৈরি হবে (আগে/পরে, কারণ, confidence,
  status), যাতে preview-তে AI-এর কাজ দেখা যায়।
- Timeline Engine engine-neutral `RenderPlan` বানায়; Preview ও
  Export একই plan ব্যবহার করে।
- সব সময় millisecond-এ। Project JSON-এ `version` থাকবে।

## Project JSON (format version 1)
```json
{
  "id": "project-1",
  "name": "আমার ভিডিও",
  "version": 1,
  "widthPx": 1920,
  "heightPx": 1080,
  "frameRate": 30.0,
  "tracks": [
    {
      "id": "track-video",
      "type": "VIDEO",
      "clips": [
        {
          "id": "clip-1",
          "sourceId": "media-1",
          "sourceInMs": 0,
          "sourceOutMs": 10000,
          "startMs": 0,
          "speed": 1.0,
          "createdBy": "USER",
          "locked": true
        }
      ]
    },
    { "id": "track-subtitle", "type": "SUBTITLE", "clips": [] }
  ]
}
```
Track type: `VIDEO`, `OVERLAY`, `VOICE`, `MUSIC`, `SUBTITLE`, `EFFECT`।
JSON-এ raw file path নয়, `sourceId` থাকবে; আসল ফাইলের হিসাব
Room-এ (ধাপ ৫)। অজানা field পড়ার সময় উপেক্ষা করতে হবে, যাতে
নতুন version-এর ফাইল পুরোনো অ্যাপে ভেঙে না পড়ে।

## Command নাম (AI tool নামের সঙ্গে মিলিয়ে)
`cut_range`, `split_clip`, `move_clip`, `trim_clip`, `delete_clip`,
`add_clip`, `set_speed`, `add_transition`, `add_music`,
`add_captions`, `apply_look`, `set_locked`, `set_transform`, `set_audio`,
`set_caption_text`।
(`set_transform` ধাপ ৮-এ যোগ হয়েছে — additive বদল, Tamim-এর
স্থায়ী অনুমতির মধ্যে; crop/rotate/scale-এর জন্য, Transform field
ধাপ ৩ থেকেই ছিল। `set_audio` ধাপ ৯-এ যোগ হয়েছে — additive বদল;
volume/fade/ducking-এর জন্য, AudioSettings field ধাপ ৩ থেকেই ছিল।
Volume ০–১৫০%, fade clip-এর দৈর্ঘ্যের মধ্যে থাকতে হবে।)
Kotlin type: `CutRange`, `SplitClip`, ইত্যাদি (`Commands.kt`)।
`set_caption_text` ধাপ ১০-এ যোগ হয়েছে — additive বদল; subtitle লেখা ঠিক করার জন্য, Clip.text ধাপ ৩ থেকেই ছিল।

## Preview / Export
- অ্যাপ শুধু `PreviewEngine` interface চেনে: load, play, pause,
  seek, update, capabilities।
- ধাপ ২-তে ফোনে প্রমাণিত: ExoPlayer playlist (পথ B) ও
  Transformer partial pre-render (পথ C); Export-এ Media3
  Transformer দিয়ে 720p ও 1080p সফল (Oppo A95, 2026-12-28)।
- CompositionPlayer (পথ A) পরে feature flag-এর পেছনে।

## Style Pack
প্রতি video type-এর এক editable rule: YouTube, Shorts,
Documentary, Cinematic, Advertisement (`StylePack.kt`)।
কঠিন নিয়ম: documentary-তে কথার অর্থ বদলে কাটা যাবে না;
advertisement-এ claim ও দাম শুধু user-এর কাছ থেকে।

## Motion Graphics format (version 1)
JSON scene: text, shape, image, Lottie layer; keyframe, easing,
anchor, safe area (`MotionGraphics.kt`)। একই renderer preview ও
export-এ আঁকবে। AI শুধু template/parameter বাছবে, নিজের
shader/code চালাবে না। বাংলা লেখা Android text layout-এ,
word/grapheme ধরে animation, যাতে যুক্তাক্ষর না ভাঙে।

## AI provider
Gemini, OpenRouterসহ preset provider + Custom API অপশন
(provider নাম, base URL, API key, model, দরকারে extra header)।
Key ফোনে encrypted; কোড/APK/log-এ নয়। Transcript, summary ও
কিছু keyframe cloud-এ যাবে শুধু সম্মতির পর, কোন provider-এ
যাচ্ছে তা দেখিয়ে (`AiProvider.kt`)।

## অপরীক্ষিত / খোলা ঝুঁকি
- বাংলা ASR এখনো যুক্ত হয়নি; ধাপ ১০-এর আগে model/library
  যাচাই করে ফোনে পরীক্ষা করতে হবে।
- 4 GB RAM / Android 8 ফোনে কোনো পরীক্ষা হয়নি।


## AI agent plan format (ধাপ ১১)
মডেল শুধু JSON plan দেয়:
`{"stage","summary","actions":[{"tool","args","reason","confidence"}],"questions":[]}`
Tool নাম: cut_range, split_clip, move_clip, trim_clip,
delete_clip, set_speed, add_transition, add_music, add_captions,
apply_look, set_transform, set_audio, set_caption_text।
প্রতিটি tool একই TimelineCommand-এ বদলায়; engine-এর atomic
validation-ই শেষ কথা। বিস্তারিত `docs/AI_AGENT.md`।

## ধাপ ১৩-এর additive সংযোজন
- `Project.stylePackId`, `Clip.mgSceneJson`,
  `RenderSegment.mgSceneJson`, `RenderPlan.stylePackId`
  (সব nullable, পুরনো JSON পড়তে সমস্যা নেই)।
- Command: `SetMgScene` (MG scene যাচাই করে বসায়),
  `SetStylePack` (pack অনুযায়ী project-এর আকার বদলায়)।
  Event: `MG_CHANGED`, `STYLE_PACK_CHANGED`।
- MG1 scene JSON-এ params-ও থাকে, যাতে panel-এ আবার খুলে
  বদলানো যায় (`Mg1.kt`: templates, evaluator, JSON)।
- AI tool যোগ: `add_mg_title`, `add_lower_third`।
- Export-এ MG স্থির bitmap; animated MG export ধাপ ১৫।

## ধাপ ১৪-এর additive সংযোজন
- Command: `SetEffects` (effect preset যাচাই করে বসায়)।
  Event: `EFFECT_CHANGED`।
- Pack variant id: `cinematic-169-v1`,
  `advertisement-square-v1`, `advertisement-vertical-v1`
  (একই নিয়ম, আলাদা frame)। সব pack এখন চালু।
- Transition ধরন নির্দিষ্ট তালিকা: fade, dissolve, slide,
  zoom, wipe, dip-to-black; সময় clip দৈর্ঘ্যের মধ্যে।
- Look id নির্দিষ্ট তালিকা: natural, warm, cool, mono,
  teal-orange, vivid, faded-film; রঙের মান প্রতিটা -1..1।
- Effect ধরন: ken-burns, shake, vignette, grain; parameter
  সীমা `EffectPresets`-এ। MG template যোগ: mg1-ad-problem,
  mg1-ad-solution, mg1-ad-cta।
- AI tool যোগ: `set_style_pack`, `set_effects`।

## ধাপ ১৫-এর additive সংযোজন
- `MgEasing.BOUNCE` যোগ; keyframe property তালিকা:
  offsetX, offsetY, scale, rotation, opacity, grow (chart)।
  মানের সীমা `Mg2.isValidKeyframe`-এ।
- `MgScene.maskKind` (none|rect|circle) ও
  `MgScene.cameraKeyframes` (2.5D camera scale/offset);
  `MgShapeLayer.cornerFraction`; `MgParams`-এ shapeKind,
  shapeSizeFraction, cornerFraction, chartData, maskKind।
  সব default-সহ, পুরনো scene JSON পড়তে সমস্যা নেই।
- MG template যোগ: mg2-shape, mg3-bar-chart। Lottie layer
  JSON পড়া যায়, render placeholder (সৎভাবে চিহ্নিত)।
- AI tool যোগ: `add_shape`, `add_chart` (chart-এর সংখ্যা
  শুধু ব্যবহারকারীর দেওয়া)।
- Export MG animation stepped 100ms (লম্বা overlay-তে ধাপ
  বড়); preview-র সঙ্গে প্রায় মেলে, frame-perfect নয়।

## Effects + UI polish round-এর additive সংযোজন
- `EffectPreset.category` (Motion | Blur-Glow | Colour FX |
  Overlay; default Motion, পুরনো কোড/JSON-এ সমস্যা নেই)।
- Effect ধরন বেড়ে ২২টি: আগের ken-burns/shake/vignette/grain
  (একই parameter নাম) + zoom-out, pan-left, pan-right, bounce,
  spin-slow, blur-approx, glow, mono-fx, warm-fx, cool-fx,
  vivid-fx, faded-fx, invert, letterbox, border-frame, flash,
  fade-in, fade-out। সীমা `EffectPresets`-এ; `SetEffects`
  আগের মতোই যাচাই করে, এক clip-এ এক ধরন একবারই।
- `EffectState`-এ নতুন field (সব default-সহ): rotationDeg,
  alpha, blurAmount, glowAmount, saturationDelta,
  temperatureDelta, contrastDelta, brightnessDelta,
  invertAmount, letterboxFraction, borderStrength, flashAlpha,
  blackAlpha। `EffectMath.stateAt` সব হিসাব করে; preview ও
  export একই state ব্যবহার করে।
- AI tool `set_effects` সব নতুন type নেয় (stack হয়)।
