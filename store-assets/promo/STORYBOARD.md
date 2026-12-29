# VakEdit — Promotional Product Showcase Storyboard & Feature Mapping

**Figma Source of Truth:** [`VakEdit — App Design - End-to-End Flow`](https://www.figma.com/design/xzoaHTpDzLT5dDw0DNHg9B/VakEdit-%E2%80%94-App-Design---End-to-End-Flow?node-id=2-3)  
**Creative Reference:** [`Edits App Preview` (`QT5dHvWImso`)](https://www.youtube.com/watch?v=QT5dHvWImso)  
**Master Deliverable Format:** 16:9 4K UHD (`3840 × 2160`, 60 FPS, `vakedit_promo_4k.mp4`), `1080p` 60 FPS web hero cut (`1920 × 1080`, `vakedit_promo_web_1080p.mp4`), and `9:16` 30 FPS social adaptation (`1080 × 1920`, `vakedit_promo_social_1080x1920.mp4`), `84.0s` runtime, stereo `48 kHz` AAC audio (`~ -12.4 LUFS` integrated after `-1.5 dB` master trim).

---

## 1. Creative Direction & Visual Language

- **Atmospheric Stage:** Deep obsidian void (`#000000` / `#030306` / `#121317`) with subtle multi-stop ambient lighting (`#7A78FF` Purple, `#E478FF` Magenta, `#DC4CBD` Pink), 3D volumetric particles, and subtle specular glass reflections sweeps across hardware bezels.
- **Motivated Motion Continuity (Reference-Inspired):**
  - Instead of static screenshot fades, scenes pass geometric anchors across cuts — the Scene 1 playhead laser line becomes VakEdit's segmented `V` mark; Scene 2's chaotic timeline fragments collapse into a vertical glowing rim that opens right onto `02 · Onboarding Welcome`; Scene 4 & Scene 8 preview canvases animate photorealistic `raw_lighthouse.jpg` motion with real-time LUT color grades inside the real Figma canvas rectangle (preserving the authentic `Shorts / Reels Safe Area` and `LIGHTHOUSE` caption overlays); Scene 5 zooms straight from Scene 4's `+ Audio to Text (Auto Captions)` CTA into generated Whisper caption layers.
- **UI Authenticity Guarantee:**
  - Every VakEdit screen is rendered directly from the 4× mobile (`1572 × 3408`) and 2× desktop (`3024 × 1944`) Figma frames without altering UI colors, spacing, icons, fonts, or button layouts.
  - Display headings use VakEdit's brand typography (`Medula One` + `Inter` Light/Medium/Bold) paired with restrained micro-callout pills.
- **Musical & SFX Sync Architecture (`120 BPM` — `2.0s/bar`):**
  - **0.0s – 17.5s:** Atmospheric electronic synth pad intro + sparse pulse (`Scene 1` & `Scene 2`).
  - **17.5s – 18.0s:** Brief tension drop followed by **Beat Drop #1 at `18.0s`** (`Scene 3` Dashboard & Workspace reveal).
  - **34.0s:** High-sparkle synth arpeggios layer in (`Scene 4` live LUTs & Speed Curve).
  - **56.0s – 65.5s:** Filtered atmospheric breakdown + `riser_snap` (`Scene 6` multi-layer craft into `Scene 7` build).
  - **66.0s – 81.5s:** **Climax Drop #2 at `66.0s`** (`Scene 7` rapid pro montage + `Scene 8` Ecosystem Reveal).
  - **81.5s – 84.0s:** Clean resolved synth chord + natural tail fade (`VakEdit — Your Creative Workspace.`).

---

## 2. Verified Feature-to-Figma-Screen Mapping

Every demonstrated capability below is confirmed implemented in [`FEATURE_TRACKING.md`](../../FEATURE_TRACKING.md) and matched directly to its Figma frame in project `xzoaHTpDzLT5dDw0DNHg9B`:

| Capability Shown | Verified Implementation Module | Primary Figma Frame(s) | Node ID |
|---|---|---|---|
| **Brand Launch & Offline Engine** | `SplashScreen` / Offline KMP Engine | `01 · Splash Screen` & Brand Vector | `9:35`, `3:39` |
| **Creator Onboarding** | `OnboardingScreen` | `02 · Onboarding Welcome` | `9:64` |
| **Local-First Projects & Cloud Sync** | `ProjectsDashboardScreen` | `05 · Projects Dashboard` | `10:247` |
| **Multi-Clip Media Selection** | `MediaPickerScreen` | `08 · Media Picker — Recents` | `10:665` |
| **Multi-Track Editor & Live Scrubbing** | `EditorScreen` + `TrackHeaderState` / Snap / Ripple | `10 · Editor Workspace (Main Timeline)` & `47 · Enhanced Main Editor (v2)` | `11:730`, `96:4298` |
| **Real-Time 3D `.cube` LUTs** | `FilterPanel` + `AndroidProVideoGlEffect` | `11 · LUT Filters` & `M2 · macOS Studio (LUTs & 5-Track)` | `11:894`, `38:284` |
| **Bezier Speed Ramps** | `SpeedPanel` | `12 · Speed Curve` | `11:1054` |
| **Multi-Track Audio Mixer & CTA** | `AudioPanel` | `14 · Audio Mixer` | `11:1361` |
| **On-Device Whisper AI Transcription** | `AndroidPcmDecoder` + `AndroidOfflineCaptionEngine` | `15 · Text & Whisper AI Auto-Captions` | `13:1197` |
| **Word-Level Karaoke Sync & `.SRT`** | `TextOverlayCanvas`, `SrtExporter`, `TextPanel` | `41 · Animated Word-by-Word Captions` | `96:3869` |
| **Multi-Layer Text & Font Wheel** | `TextPanel` + `VakEditTypography` bundled fonts | `16 · Text Font Wheel` | `13:1331` |
| **Full HSV Color Picker, Align & Copy Style** | `TextPanel` styling + batch copy/paste style | `24 · Full Spectrum Color Picker`, `18 · Text Align`, `23 · Copy & Paste Edit Style` | `21:2057`, `13:1568`, `21:1884` |
| **Cross-Platform Desktop NLE Studio** | Compose Desktop NLE Workstation | `M4 · macOS Studio — Captions & Picker` | `38:1772` |
| **Pro Color Wheels, Scopes & HSL** | `ProColorGrade` + `ProColorPanel` | `29 · DaVinci Color Wheels & HSL` & `M3 · macOS Color Wheels` | `22:2550`, `38:1063` |
| **Voiceover, AI De-Noise & Auto-Duck** | `AndroidVoiceoverAndTtsEngine` + `ProAudioDspProcessor` | `25 · Voiceover Recording`, `26 · Audio Pro DSP` | `21:2180`, `21:2255` |
| **10 GPU Shader Transitions** | `TransitionsPanel` + `AndroidProVideoGlEffect` | `30 · Transitions Panel` | `96:2726` |
| **SDF Masks & Chroma Key** | `MaskingPanel` + `ChromaKeyPanel` shaders | `31 · Masking & Feathering`, `36 · Chroma Key` | `96:2840`, `96:3319` |
| **AI Auto-Cut Silence & Fillers** | `AndroidBeatAndSilenceDetector` + `AiSmartToolsPanel` | `43 · AI Auto-Cut & 60fps Upscale` | `96:4050` |
| **Offline Local 4K/60fps & ProRes Export** | `ExportSheet` + `AndroidVideoExporter` | `19`/`20`/`21 · Export Sheet` & `M7 · macOS Pro Export` | `13:1737`, `13:1867`, `13:2001`, `39:2566` |

---

## 3. Detailed 8-Scene Shot List & Timing (`0:00 – 1:24.0`)

| Scene | Timecode | Duration | Visual Action & Real UI Staging | On-Screen Copy | Transition & Camera | Audio & SFX Cues |
|---|---|---|---|---|---|---|
| **1. Cinematic Opening** | `00.0s – 08.0s` | `8.0s` | Dark `#030305` void with soft `#7A78FF`/`#E478FF` radial glow & bokeh dust. Horizontal laser playhead extends and morphs into the 4-part VakEdit vector mark (`mark_a.svg`), then reveals `01 · Splash Screen` inside a subtle rim-lit titanium silhouette. | `"Your Creativity."` `"Your Vision."` `"Your Edit."` + `VAKEDIT` (`Medula One`) + `100% Offline Engine Ready` | Playhead bar slice (`2.0s`), 3D camera push-in (`0→6s`), horizontal whip pan right (`7.7–8.0s`) | Synth pad fades in `1.4s`; `whoosh_low` (`1.6s`), `boom_deep` (`2.0s`), `ui_chime` (`5.6s`), `whoosh` (`7.7s`) |
| **2. The Problem** | `08.0s – 16.0s` | `8.0s` | Fast-paced dark Z-parallax cards visualize editing friction (using real creator/lighthouse/city footage strips with abstract wireframe chaos): (a) disconnected timelines, (b) untranscribed raw speech waves, (c) stalled cloud export ring. Everything compresses inward into a glowing vertical beam. | `"Fragmented timelines."` `"Manual captioning."` `"Slow cloud queues."` → `"Editing shouldn't slow you down."` | Quick snap cuts on bars (`8.0s`, `9.8s`, `11.5s`), iris compression into vertical neon beam (`14.0–16.0s`) | Tension chords; `ui_click` micro-cuts (`8.2s`, `9.9s`, `11.6s`); `riser_snap` (`13.8–15.9s`) |
| **3. Introducing VakEdit** | `16.0s – 25.0s` | `9.0s` | Glowing vertical edge opens 3D titanium frame to `02 · Onboarding Welcome`. At `18.0s` drop, touch ripple taps **Start Creating**, dolly-gliding into `05 · Projects Dashboard` alongside parallax `CLOUD SYNCED` project cards (`LIGHTHOUSE`, `CREATOR REEL`, `NEON CITY`), finishing in an angled hero view of `10 · Editor Workspace` playing live animated `LIGHTHOUSE` footage. | `"Meet VakEdit"` → `"Everything You Need to Create. One Powerful Workspace."` | `RotateY -35° → 0°` reveal (`16.0s`), push-through tap match cut (`18.0s`), orbital dolly (`21.5–25.0s`) | `17.5s` silence breath → **`18.0s` Beat Drop #1 + `boom_deep` + `ui_confirm`**, `whoosh_low` (`21.5s`) |
| **4. Video Editing Experience** | `25.0s – 38.0s` | `13.0s` | Close-up `08 · Media Picker` selects `2` clips & taps **Create (2)** (`26.2s`), sweeping into full-height macro `10 · Editor Workspace` where **live animated `LIGHTHOUSE` footage plays** above a moving playhead across filmstrips, `Liquid Honey`, & `VO_Take_01`. Cuts smoothly at `31.8s` to `11 · LUT Filters` (live grading toggle synced to `34.0s` synth lift), then carousel-glides through `12 · Speed Curve` (`2.0x Montage` spline) into `14 · Audio Mixer`. | `"Select clips. Cut effortlessly."` `"3D LUTs & Speed Curves."` | Match pan (`26.4s`), macro camera dive onto timeline (`28–31s`), smooth card morph (`31.8s`), carousel swipe (`35.0s`) | `ui_click` (`26.2s`), `whoosh_low` (`26.4s`), `ui_confirm` (`34.0s` synth lift), `whoosh` (`35.0s`) |
| **5. AI-Powered Transcription** | `38.0s – 50.0s` | `12.0s` | Zooms directly onto `14 · Audio Mixer`'s purple **`+ Audio to Text (Auto Captions)`** CTA (`39.0s` tap pulse), pulsing into a horizontal **Audio → AI Transcription → Editable Text** flow indicator. Morphs into `15 · Text & Whisper AI Auto-Captions` displaying `✓ Whisper AI • Generated 6 timed caption layers`, then glides into `41 · Animated Word-by-Word Captions` spotlighting word pills (`EVERY 0.2s` → `STORY 1.4s`), `Karaoke Pop / Bounce / Typewriter`, & `.SRT`. | `"Turn Your Audio Into Editable Text"` (`Audio → AI Transcription → Editable Text`) | Macro CTA push-in (`38.2–40.6s`), luminous mask wipe (`40.8s`), parallax tilt (`44.5–50.0s`) | `ui_confirm` (`39.0s`), `whoosh_high` (`40.6s`), `ui_chime` (`41.4s`), `ui_click` word pills (`45.6s`, `46.6s`, `47.6s`) |
| **6. Multi-Layer Text Editing** | `50.0s – 62.0s` | `12.0s` | Transitions cleanly to `16 · Text Font Wheel` (`TELLS A STORY`, `+ New`, `Lock`, offline fonts `BEBAS NEUE`, `Oswald`, `Poppins`, `Lobster`). At `54.5s` fans three crisp Z-layered controls without distortion: `24 · Full Spectrum Color Picker`, `18 · Text Align & Spacing Sliders`, `23 · Copy & Paste Edit Style`. Pulls wide into `M4 · macOS Studio` laptop showcasing synced 5-track multi-layer captions. | `"More Control. More Creativity."` | Horizontal parallax glide (`50.0s`), clean 3-panel depth fan (`54.5s`), desktop zoom-out reveal (`58.5s`) | `whoosh` (`50.0s`), `ui_click` (`52.0s`), `whoosh_low` (`54.5s`), atmospheric breakdown chord (`56–62s`), `whoosh_high` (`58.5s`) |
| **7. Complete Product Experience** | `62.0s – 75.0s` | `13.0s` | Rapid, sharp, beat-locked showcase (~1.6s–2.2s/beat, fully readable UI): `29 · Color Wheels` + `M3 · macOS Scopes` (`62.0s`) → `25 · Voiceover` + `26 · Audio DSP` (`63.8s`) → **`66.0s` Climax Drop**: `30 · Transitions` (`66.0s`) → `31 · Masking` + `36 · Chroma Key` (`68.0s`) → `43 · AI Auto-Cut` + `47 · Editor v2` (`70.0s`) → `19/20/21 · Export Sheet` (`4K 60fps` → `68%` → `Saved to Device Gallery`) + `M7 · macOS ProRes Export` (`72.2–75.0s`). | `"DaVinci Wheels & Scopes"` `"AI Noise Cancel"` `"10 GPU Transitions"` `"SDF Masks & Chroma"` `"Smart Auto-Cut"` `"4K Export. Zero Wait."` | Fast beat-locked whip cuts on downbeats (`62`, `63.8`, `66`, `68`, `70`, `72.2s`) | `riser_snap` (`63.8–65.9s`), **`66.0s` Climax Drop #2 + `boom_double`**, beat-synced `whoosh` (`68s`, `70s`, `72.2s`), `ui_chime` (`74.2s`) |
| **8. Final Brand Reveal** | `75.0s – 84.0s` | `9.0s` | Wide heroic 3-device ecosystem arc (`10_editor_4x` Mobile + `M2_desktop_2x` MacBook Pro playing `LIGHTHOUSE` + `15_captions_4x` Mobile) over reflective obsidian glass floor with purple/magenta volumetric bloom (`75–79.5s`). Devices softly dissolve into deep space as the **4-part VakEdit `V` Logo** re-emerges center stage (`79.8s`), closing on clean brand end card. | `"Create Without Limits."` `"Edit Smarter. Create Faster."` → **`VakEdit — Your Creative Workspace.`** | Wide orbital crane reveal (`75.0s`), soft depth recede into iconic centered mark lockup (`79.6–84.0s`) | Peak synth climax (`75–81.5s`), `boom_deep` (`79.8s`), `ui_chime` (`80.6s`), resolved final chord fade (`81.5–84.0s`) |
