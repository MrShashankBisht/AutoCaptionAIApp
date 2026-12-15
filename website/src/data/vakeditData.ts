export type RoutePath = "/" | "/features" | "/pricing" | "/changelog";

export interface StudioEngine {
  id: string;
  number: string;
  command: string;
  tag: string;
  title: string;
  shortTitle: string;
  description: string;
  bullets: string[];
  specBadge: string;
  screenSrc: string;
  screenAlt: string;
}

export const STUDIO_ENGINES: StudioEngine[] = [
  {
    id: "whisper-captions",
    number: "01",
    command: "/whisper-captions",
    tag: "CAPTIONS & FONTS",
    title: "Whisper AI Auto-Captioning + 28+ Commercial-Free OFL Fonts",
    shortTitle: "Whisper AI + 28+ OFL Fonts",
    description:
      "Transcribe speech into frame-accurate timed caption layers automatically. Style with 28+ commercial-free OFL fonts, dial any color via the full HSV Spectrum Picker, and tap Apply Style to All Text Layers.",
    bullets: [
      "Word-level Whisper AI timing across multi-track timelines",
      "Full HSV Spectrum Color Picker + Opacity, Stroke, Shadow & Background",
      "Save Caption Styles locally or to VakEdit Cloud for 1-tap reuse"
    ],
    specBadge: "28+ OFL Fonts • Full HSV Picker • Apply All",
    screenSrc: "/screens/whisper-captions.png",
    screenAlt: "VakEdit Whisper AI Auto-Captioning interface showing timed caption blocks and Saved Styles"
  },
  {
    id: "copy-style",
    number: "02",
    command: "/copy-style",
    tag: "WORKFLOW",
    title: "Copy & Paste Edit Style Across Every Layer Type",
    shortTitle: "Copy & Paste Edit Style",
    description:
      "Duplicate an entire look in one tap. Selectively copy Color Grades & 3D LUTs, Bezier Speed Curves, Transforms, Text styling, or Audio DSP across Video, Overlay, Audio, and Text layers.",
    bullets: [
      "Granular 5-attribute clipboard checklist per paste operation",
      "Layer-aware targeting: Video, Overlay, Audio & Text tracks",
      "One-tap Apply Style to All Clips of Same Type across your cut"
    ],
    specBadge: "Cross-Layer Style Clipboard • Apply All",
    screenSrc: "/screens/copy-style.png",
    screenAlt: "VakEdit Copy and Paste Edit Style sheet targeting Video, Overlay, Audio, and Text layers"
  },
  {
    id: "color-wheels",
    number: "03",
    command: "/color-wheels",
    tag: "COLOR SUITE",
    title: "Premiere / DaVinci Pro Color Grading & Selective HSL",
    shortTitle: "DaVinci Color Wheels & LUTs",
    description:
      "Grade mobile footage like a cinema finishing suite. Stack 3D LUTs, tune Exposure/Contrast/Saturation/Temp/Vignette sliders, inspect a live RGB Histogram, and sculpt Lift/Gamma/Gain Color Wheels & 8-channel HSL.",
    bullets: [
      "Three-way Lift (Shadows), Gamma (Midtones), Gain (Highlights) wheels",
      "Real-time RGB Histogram overlay on your vertical or widescreen frame",
      "8-channel Selective HSL hue/sat/lum tuning + Copy Grade to All"
    ],
    specBadge: "3D LUTs • RGB Histogram • Lift/Gamma/Gain",
    screenSrc: "/screens/color-wheels.png",
    screenAlt: "VakEdit DaVinci-style Color Wheels, RGB Histogram, and Selective HSL screen"
  },
  {
    id: "voice-dsp",
    number: "04",
    command: "/voice-dsp",
    tag: "AUDIO STUDIO",
    title: "Voiceover Studio & 5-Stage Pro Audio DSP Chain",
    shortTitle: "Voiceover + Pro Audio DSP",
    description:
      "Record voiceover directly onto its own track alongside Music and Video Sound, then polish vocals with Noise Cancellation, Amplify/Normalize, Clean (Voice Isolate), Smooth (Compressor & De-Ess), and Auto-Ducking.",
    bullets: [
      "Dedicated multi-track Voiceover recording with live waveform metering",
      "AI De-Noise, De-Reverb Voice Isolate, Peak Limiter (-1.0 dBFS) & De-Ess",
      "Auto-Ducking lowers background music -12 dB whenever speech enters"
    ],
    specBadge: "5-Stage Vocal DSP • -12 dB Auto-Ducking",
    screenSrc: "/screens/audio-dsp.png",
    screenAlt: "VakEdit Audio Enhance DSP panel showing Noise Cancellation, Amplify, Clean, Smooth, and Auto-Duck"
  },
  {
    id: "speed-ramps",
    number: "05",
    command: "/speed-ramps",
    tag: "TIME REMAPPING",
    title: "Bezier Speed Ramps from 1/8x Slow-Mo to 8x Hyperlapse",
    shortTitle: "Bezier Speed Ramps (1/8x–8x)",
    description:
      "Sculpt dramatic velocity curves with Montage, Hero, Bullet, and Jump Cut presets — or drag custom Bezier keyframes across the timeline with pitch-preserved audio.",
    bullets: [
      "Interactive Bezier curve editor spanning 1/8x to 8x velocity",
      "One-tap Montage, Hero, Bullet, and Jump Cut rhythm presets",
      "Copy & paste speed ramp curves onto B-roll clips instantly"
    ],
    specBadge: "Montage • Hero • Bullet • Jump Cut",
    screenSrc: "/screens/speed-curve.png",
    screenAlt: "VakEdit Bezier Speed Curve editor showing Montage preset and interactive keyframes"
  },
  {
    id: "offline-4k",
    number: "06",
    command: "/offline-4k",
    tag: "ARCHITECTURE",
    title: "100% Offline 4K 60fps Local Export + Optional Cloud Sync",
    shortTitle: "Offline 4K 60fps + Cloud Sync",
    description:
      "Local-first mobile performance: render crisp 720p, 1080p, or 4K at 24/30/60fps directly on your device GPU with zero cloud upload queue or watermark — plus optional VakEdit Cloud project backup.",
    bullets: [
      "100% local Metal (iOS) & Vulkan (Android) hardware-accelerated export",
      "Zero watermark on 720p, 1080p & 4K 60fps — even on the Free plan",
      "Optional VakEdit Cloud sync for projects & Saved Caption Styles"
    ],
    specBadge: "Local-First GPU Render • Zero Watermark",
    screenSrc: "/screens/offline-export.png",
    screenAlt: "VakEdit Offline Export sheet with 720p, 1080p, 4K and 24/30/60fps controls"
  }
];

export interface FontSpecimen {
  id: string;
  name: string;
  category: string;
  sample: string;
  fontFamily: string;
  fontWeight: number;
  letterSpacing?: string;
}

export const OFL_FONT_SPECIMENS: FontSpecimen[] = [
  { id: "syne", name: "Syne Bold", category: "Display", sample: "CREATOR POP", fontFamily: "'Syne', sans-serif", fontWeight: 800 },
  { id: "anton", name: "Anton", category: "Poster", sample: "VIRAL HOOK", fontFamily: "'Anton', sans-serif", fontWeight: 400, letterSpacing: "0.03em" },
  { id: "cinzel", name: "Cinzel Serif", category: "Editorial", sample: "CINEMATIC", fontFamily: "'Cinzel', serif", fontWeight: 700, letterSpacing: "0.06em" },
  { id: "space", name: "Space Grotesk", category: "Tech Sans", sample: "STUDIO LAB", fontFamily: "'Space Grotesk', sans-serif", fontWeight: 700 },
  { id: "montserrat", name: "Montserrat Black", category: "Modern", sample: "PODCAST BOLD", fontFamily: "'Montserrat', sans-serif", fontWeight: 900 },
  { id: "bangers", name: "Bangers", category: "Comic", sample: "COMIC PUNCH!", fontFamily: "'Bangers', cursive", fontWeight: 400, letterSpacing: "0.04em" },
  { id: "jetbrains", name: "JetBrains Mono", category: "Timecode", sample: "00:04:15:24", fontFamily: "'JetBrains Mono', monospace", fontWeight: 700 },
  { id: "medula", name: "Medula One", category: "Title Card", sample: "VAKEDIT FILM", fontFamily: "'Medula One', sans-serif", fontWeight: 400, letterSpacing: "0.08em" }
];

export const FULL_28_OFL_FONTS = [
  "Syne", "Anton", "Space Grotesk", "Montserrat", "Cinzel", "Bangers", "JetBrains Mono",
  "Medula One", "Inter", "Oswald", "Bebas Neue", "Archivo Black", "Plus Jakarta Sans",
  "Playfair Display", "Cormorant Garamond", "Outfit", "DM Sans", "Unbounded",
  "Chakra Petch", "Permanent Marker", "Pacifico", "Caveat", "Righteous", "Teko",
  "Rubik", "Manrope", "Sora", "Fraunces"
];

export const CLIPBOARD_LAYERS = ["Video", "Overlay", "Audio", "Text"] as const;
export type ClipboardLayer = (typeof CLIPBOARD_LAYERS)[number];

export interface ClipboardAttr {
  id: string;
  label: string;
  detail: string;
  layers: ClipboardLayer[];
}

export const CLIPBOARD_ATTRIBUTES: ClipboardAttr[] = [
  { id: "color", label: "Color Grade & 3D LUT", detail: "Cinematic 85% • Sat +24 • Wheels", layers: ["Video", "Overlay"] },
  { id: "speed", label: "Speed Ramp Curve", detail: "Montage Preset (0.5x – 3.0x)", layers: ["Video", "Overlay"] },
  { id: "transform", label: "Transform, Crop & Opacity", detail: "Scale 1.04 • 9:16 Safe Frame", layers: ["Video", "Overlay", "Text"] },
  { id: "text", label: "Text Font, HSV Color & Shadow", detail: "Syne Bold • #E478FF • Stroke", layers: ["Text"] },
  { id: "dsp", label: "Audio DSP (De-Noise / Clean)", detail: "Noise Cancel 78% • +6dB • Duck -12dB", layers: ["Audio", "Video"] }
];

export interface PricingTier {
  id: "free" | "pro" | "studio";
  name: string;
  badge: string;
  monthlyPrice: number;
  annualPrice: number;
  cadenceNote: string;
  description: string;
  bullets: string[];
  cta: string;
  featured?: boolean;
}

export const PRICING_TIERS: PricingTier[] = [
  {
    id: "free",
    name: "VakEdit Free",
    badge: "100% OFFLINE CORE",
    monthlyPrice: 0,
    annualPrice: 0,
    cadenceNote: "Forever free • Zero watermark",
    description: "Full on-device video studio. Render crisp 4K 60fps locally without internet or cloud queues.",
    bullets: [
      "100% Offline 4K 60fps export (no watermark)",
      "28+ commercial-free OFL fonts + HSV picker",
      "Premiere / DaVinci LUTs, Wheels & HSL",
      "Voiceover Studio & 5-stage Audio DSP",
      "Bezier Speed Ramps (1/8x–8x) & Copy Style"
    ],
    cta: "Download Free"
  },
  {
    id: "pro",
    name: "VakEdit Pro",
    badge: "MOST POPULAR",
    monthlyPrice: 9,
    annualPrice: 7,
    cadenceNote: "Includes 7-day free trial • Cancel anytime",
    description: "Add Whisper AI Studio cloud batching, cross-device VakEdit Cloud sync, and reusable preset libraries.",
    bullets: [
      "Everything in Free Offline Studio",
      "Unlimited Whisper AI Cloud Auto-Captions",
      "VakEdit Cloud Sync across iOS & Android",
      "Sync Saved Caption Styles & custom LUTs",
      "Priority Whisper multi-language transcription"
    ],
    cta: "Start 7-Day Pro Trial",
    featured: true
  },
  {
    id: "studio",
    name: "VakEdit Studio",
    badge: "TEAMS & AGENCIES",
    monthlyPrice: 24,
    annualPrice: 18,
    cadenceNote: "Includes 5 creator seats • Shared Cloud",
    description: "Shared caption style systems, brand LUT kits, and collaborative cloud backups for creator teams.",
    bullets: [
      "Everything in VakEdit Pro for 5 seats",
      "Shared Team Caption Style & OFL Brand Kits",
      "Collaborative Cloud Project versioning",
      "Shared Audio DSP & Color Grade presets",
      "Early access to new Whisper & DSP models"
    ],
    cta: "Get Studio Team"
  }
];

export const PRICING_COMPARISON = [
  { capability: "100% Offline 4K 60fps Export (Zero Watermark)", free: "Included", pro: "Included", studio: "Included" },
  { capability: "28+ Commercial-Free OFL Fonts + HSV Picker", free: "Included", pro: "Included", studio: "Included" },
  { capability: "DaVinci Color Wheels, 3D LUTs & Selective HSL", free: "Included", pro: "Included", studio: "Included" },
  { capability: "Voiceover Track + 5-Stage Audio DSP & Auto-Duck", free: "Included", pro: "Included", studio: "Included" },
  { capability: "Copy & Paste Edit Style Across All Layer Types", free: "Included", pro: "Included", studio: "Included" },
  { capability: "Whisper AI Cloud Auto-Caption Batching", free: "5 clips / mo", pro: "Unlimited", studio: "Unlimited" },
  { capability: "VakEdit Cross-Device Cloud Sync (iOS ↔ Android)", free: "Local only", pro: "100 GB", studio: "1 TB Shared" },
  { capability: "Shared Team Brand Kits & Caption Style Presets", free: "—", pro: "Personal", studio: "5 Team Seats" }
];

export interface ChangelogRelease {
  version: string;
  date: string;
  category: "Color & Speed" | "AI & Captions" | "Audio DSP" | "Offline Engine";
  title: string;
  summary: string;
  highlights: string[];
}

export const CHANGELOG_RELEASES: ChangelogRelease[] = [
  {
    version: "v2.4.0",
    date: "December 2026 • iOS & Android",
    category: "Color & Speed",
    title: "DaVinci-Style Color Wheels, RGB Histogram & Selective HSL",
    summary:
      "Added three-way Lift (Shadows), Gamma (Midtones), and Gain (Highlights) color wheels alongside a real-time RGB histogram overlay and 8-channel selective HSL tuning.",
    highlights: ["Lift / Gamma / Gain Wheels", "Live RGB Histogram", "1-Tap Apply Grade to All Clips"]
  },
  {
    version: "v2.3.0",
    date: "November 2026 • iOS & Android",
    category: "Color & Speed",
    title: "Cross-Layer Copy & Paste Edit Style Clipboard",
    summary:
      "Copy any combination of Color Grade, 3D LUT, Speed Ramp Curve, Transform, Text styling, and Audio DSP chain and paste selectively across Video, Overlay, Audio, and Text layers.",
    highlights: ["5-Attribute Checklist", "Layer-Aware Paste Targets", "Apply to All Clips of Same Type"]
  },
  {
    version: "v2.2.0",
    date: "October 2026 • iOS & Android",
    category: "Audio DSP",
    title: "Voiceover Studio Track & 5-Stage Pro Audio DSP",
    summary:
      "Added a dedicated Voiceover recording lane alongside Music & Video Sound tracks, powered by Noise Cancellation, Amplify/Normalize, Clean Voice Isolate, Smooth De-Ess, and -12dB Auto-Duck.",
    highlights: ["Dedicated Voiceover Lane", "AI De-Reverb Voice Isolate", "-12 dB Smart Auto-Ducking"]
  },
  {
    version: "v2.1.0",
    date: "September 2026 • iOS & Android",
    category: "AI & Captions",
    title: "Whisper AI Auto-Captioning & 28+ Commercial-Free OFL Fonts",
    summary:
      "Integrated Whisper AI speech-to-caption layer generation paired with 28+ SIL Open Font License typefaces, a full HSV Spectrum Color Picker, and cloud-synced Saved Caption Styles.",
    highlights: ["Whisper Word Timing", "28+ OFL Display Fonts", "Full HSV Spectrum Picker"]
  },
  {
    version: "v2.0.0",
    date: "August 2026 • iOS & Android",
    category: "Offline Engine",
    title: "100% Offline 4K 60fps Local Render + Optional VakEdit Cloud",
    summary:
      "Rebuilt our mobile rendering pipeline on native Metal & Vulkan shaders so every creator exports 4K 60fps offline with zero watermark, backed by optional VakEdit Cloud sync.",
    highlights: ["Metal & Vulkan 4K 60fps", "Zero Watermark Core", "Optional Cloud Backup"]
  }
];

export const FAQ_ITEMS = [
  {
    q: "Does VakEdit really export 4K 60fps offline for free?",
    a: "Yes. Rendering happens locally on your iPhone or Android GPU — zero cloud render queues, zero watermarks, and zero resolution paywalls even on the Free plan."
  },
  {
    q: "Are all 28+ built-in fonts cleared for commercial YouTube & client videos?",
    a: "Yes. Every built-in VakEdit typeface (including Syne, Anton, Montserrat, Space Grotesk, Cinzel, Bangers, and JetBrains Mono) is licensed under the SIL Open Font License (OFL) or Apache 2.0 — 100% free for monetized channels and client work."
  },
  {
    q: "How does Copy & Paste Edit Style work across layers?",
    a: "Tap Copy on any edited clip or caption, choose which attributes to carry (Color Grade & 3D LUT, Speed Curve, Transform, Text Style, or Audio DSP), pick your target layer type (Video, Overlay, Audio, or Text), and paste to one item or Apply to All Clips of Same Type."
  },
  {
    q: "How does Voiceover Studio prevent background music from overpowering speech?",
    a: "VakEdit gives Voiceover its own track separate from Music and Video Sound. Enable Auto-Ducking in Audio Enhance (DSP) to automatically duck background music by -12 dB during speech, paired with Noise Cancellation, Clean Voice Isolate, and Smooth De-Ess."
  },
  {
    q: "Can I sync projects and Saved Caption Styles between iOS and Android?",
    a: "Yes. While VakEdit works 100% offline out of the box, signing in to optional VakEdit Cloud syncs your Saved Caption Styles, custom LUTs, and project timelines seamlessly between iOS and Android."
  }
];

export const CREATOR_STORIES = [
  {
    quote: "Copying my 3D LUT, speed ramp, and Syne caption style across 14 Shorts takes two taps now — and exporting 4K 60fps on a flight with zero Wi-Fi is unreal.",
    name: "Aarav Mehta",
    handle: "@aaravcuts • 480K Shorts Creators"
  },
  {
    quote: "Having real Lift/Gamma/Gain wheels and an RGB histogram on my phone replaced half my desktop grading workflow. Plus Clean Voice Isolate + Auto-Duck sounds like an SM7B booth.",
    name: "Maya Okafor",
    handle: "@mayamakes • Documentary & Reels"
  },
  {
    quote: "Every font inside VakEdit is OFL commercial-free, so our agency never worries about client font licensing strikes when scaling daily TikTok & Reels output.",
    name: "Devon Brooks",
    handle: "@framehouse.co • Creative Director"
  }
];
