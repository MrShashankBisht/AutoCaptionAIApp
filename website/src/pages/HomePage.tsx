import { Copy, Gauge, Mic, Palette, QrCode, Sparkles, Zap } from "lucide-react";
import { CREATOR_STORIES, RoutePath, STUDIO_ENGINES } from "../data/vakeditData";
import { EyebrowBadge, PhoneMockup, QRMatrixCard, StoreBadges } from "../components/BrandAndBadges";
import {
  CopyStylePlayground,
  FaqAccordion,
  PricingSection,
  StudioCommandSwitcher,
  TypographyPlayground
} from "../components/InteractiveShowcases";

const BENTO_ICONS = [Sparkles, Copy, Palette, Mic, Gauge, Zap];

export function HomePage({
  onNavigate,
  onOpenDownload
}: {
  onNavigate: (route: RoutePath, hash?: string) => void;
  onOpenDownload: (platform?: "ios" | "android") => void;
}) {
  return (
    <div>
      {/* 1. Hero Section */}
      <section className="relative overflow-hidden bg-black">
        <div
          aria-hidden="true"
          className="vak-hero-orb pointer-events-none absolute -top-24 right-[-8%] h-[620px] w-[620px] rounded-full blur-2xl"
        />
        <div className="mx-auto max-w-[1280px] px-5 sm:px-8 py-14 sm:py-20 lg:py-24">
          <div className="grid gap-12 lg:grid-cols-12 items-center">
            <div className="lg:col-span-7 space-y-6">
              <EyebrowBadge>WHISPER AI + DAVINCI PRO COLOR • IOS &amp; ANDROID</EyebrowBadge>

              <h1 className="font-display text-4xl sm:text-6xl lg:text-[64px] font-bold leading-[1.06] tracking-tight text-white">
                Cut faster.
                <br />
                Caption with soul.
                <br />
                <span className="vak-gradient-text">Export 4K offline.</span>
              </h1>

              <p className="max-w-xl text-base sm:text-lg leading-relaxed text-[#B0B0BC]">
                VakEdit pairs Whisper AI auto-captioning and 28+ commercial-free OFL fonts with
                Premiere-grade 3D LUTs, Lift/Gamma/Gain color wheels, 5-stage Pro Audio DSP, and
                100% offline 4K 60fps rendering — straight on iPhone and Android.
              </p>

              <div className="flex flex-wrap items-center gap-3 pt-1">
                <StoreBadges onSelectStore={(p) => onOpenDownload(p)} />
                <button
                  type="button"
                  onClick={() => onOpenDownload()}
                  className="inline-flex items-center gap-2 rounded-[14px] border border-[#343437] bg-[#1C1C1E] px-5 py-3.5 text-sm font-semibold text-white hover:border-[#7A78FF] transition-colors cursor-pointer"
                >
                  <QrCode className="h-4 w-4 text-[#E478FF]" />
                  Scan QR Code
                </button>
              </div>

              <p className="font-mono-cmd text-xs sm:text-[13px] text-[#7A78FF]">
                4.9 ★ App Store &amp; Google Play • Free Forever Offline 4K 60fps • Zero Watermark
              </p>
            </div>

            {/* Dual Overlapping Phone Showcases */}
            <div className="lg:col-span-5 relative flex items-center justify-center min-h-[460px] sm:min-h-[560px]">
              <div className="hidden sm:block absolute right-0 top-10 w-[240px] lg:w-[260px] opacity-90 rotate-2">
                <PhoneMockup
                  src="/screens/editor-workspace.png"
                  alt="VakEdit multi-track timeline editor workspace"
                />
              </div>
              <div className="relative z-10 sm:-translate-x-14 w-[275px] sm:w-[295px]">
                <PhoneMockup
                  src="/screens/whisper-captions.png"
                  alt="VakEdit Whisper AI Auto-Captioning studio screen"
                />
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* 2. Metrics Trust Ribbon */}
      <section className="border-y border-white/10 bg-[#0B0B0B]">
        <div className="mx-auto max-w-[1280px] px-5 sm:px-8 py-7 grid grid-cols-2 lg:grid-cols-4 gap-6">
          {[
            ["28+ OFL", "Commercial-Free Fonts & HSV Picker"],
            ["100% Offline", "Local 4K 60fps Export • Zero Queue"],
            ["5-Stage DSP", "Voiceover Track + Clean + Auto-Duck"],
            ["1/8x – 8x", "Bezier Speed Ramps & Style Copy"]
          ].map(([val, label]) => (
            <div key={val}>
              <div className="font-display text-2xl sm:text-3xl font-bold text-white">{val}</div>
              <div className="mt-1 text-xs sm:text-sm text-[#B0B0BC]">{label}</div>
            </div>
          ))}
        </div>
      </section>

      {/* 3. Slash-Cut Inspired Interactive 6-Tool Command Switcher */}
      <StudioCommandSwitcher onExploreFeatures={() => onNavigate("/features")} />

      {/* 4. Six Flagship Pillars Bento Grid */}
      <section className="border-y border-white/10 bg-[#0B0B0B]">
        <div className="mx-auto max-w-[1280px] px-5 sm:px-8 py-20 sm:py-24">
          <div className="text-center max-w-2xl mx-auto space-y-4">
            <EyebrowBadge>BUILT FOR MOBILE CREATORS</EyebrowBadge>
            <h2 className="font-display text-3xl sm:text-5xl font-bold tracking-tight text-white">
              Six flagship engines. Zero compromises.
            </h2>
          </div>

          <div className="mt-12 grid gap-6 md:grid-cols-2 lg:grid-cols-3">
            {STUDIO_ENGINES.map((engine, i) => {
              const Icon = BENTO_ICONS[i] ?? Sparkles;
              return (
                <div
                  key={engine.id}
                  className="flex flex-col justify-between rounded-[20px] bg-[#1C1C1E] border border-[#343437] p-7 hover:border-[#7A78FF]/70 transition-colors"
                >
                  <div>
                    <div className="flex items-center justify-between gap-3 mb-5">
                      <span className="inline-flex h-11 w-11 items-center justify-center rounded-xl bg-[#7A78FF]/15 border border-[#7A78FF]/45 text-[#7A78FF]">
                        <Icon className="h-5 w-5" />
                      </span>
                      <span className="rounded-full bg-[#272729] border border-[#343437] px-3 py-1 font-mono-cmd text-[10px] font-bold tracking-wider text-[#E478FF]">
                        {engine.tag}
                      </span>
                    </div>
                    <h3 className="font-display text-xl font-bold text-white">{engine.shortTitle}</h3>
                    <p className="mt-3 text-sm leading-relaxed text-[#B0B0BC]">{engine.description}</p>
                  </div>
                  <p className="mt-5 font-mono-cmd text-xs text-[#7A78FF]">{engine.specBadge}</p>
                </div>
              );
            })}
          </div>
        </div>
      </section>

      {/* 5. Interactive OFL Font & HSV Color Playground */}
      <TypographyPlayground />

      {/* 6. Pro Color Wheels + Voiceover Audio DSP 2-Up + Interactive Copy Style */}
      <section className="border-y border-white/10 bg-[#0B0B0B]">
        <div className="mx-auto max-w-[1280px] px-5 sm:px-8 py-20 sm:py-24 space-y-10">
          <div className="grid gap-8 lg:grid-cols-2">
            <div className="rounded-3xl bg-[#1C1C1E] border border-[#343437] p-7 sm:p-9 flex flex-col items-center text-center">
              <span className="font-mono-cmd text-[11px] font-bold tracking-widest text-[#E478FF]">
                PREMIERE / DAVINCI GRADE
              </span>
              <h3 className="font-display text-2xl sm:text-3xl font-bold text-white mt-2">
                Color Wheels, RGB Histogram &amp; Selective HSL
              </h3>
              <p className="mt-3 max-w-md text-sm leading-relaxed text-[#B0B0BC]">
                Sculpt shadows, midtones, and highlights on Lift/Gamma/Gain wheels, load 3D LUTs, and
                isolate 8 HSL channels directly on mobile.
              </p>
              <PhoneMockup
                src="/screens/color-wheels.png"
                alt="VakEdit DaVinci Color Wheels and Selective HSL"
                className="mt-7 w-[260px] sm:w-[285px]"
              />
            </div>

            <div className="rounded-3xl bg-[#1C1C1E] border border-[#343437] p-7 sm:p-9 flex flex-col items-center text-center">
              <span className="font-mono-cmd text-[11px] font-bold tracking-widest text-[#E478FF]">
                VOICEOVER + 5-STAGE DSP
              </span>
              <h3 className="font-display text-2xl sm:text-3xl font-bold text-white mt-2">
                Clean Voice Isolate &amp; -12 dB Auto-Ducking
              </h3>
              <p className="mt-3 max-w-md text-sm leading-relaxed text-[#B0B0BC]">
                Record Voiceover on its own lane, strip room hum with AI De-Noise, tame harsh sibilants,
                and auto-duck background music -12 dB during speech.
              </p>
              <PhoneMockup
                src="/screens/audio-dsp.png"
                alt="VakEdit Audio Pro DSP controls"
                className="mt-7 w-[260px] sm:w-[285px]"
              />
            </div>
          </div>

          {/* Interactive Style Clipboard + Offline Export Highlight */}
          <div className="grid gap-8 lg:grid-cols-12 items-center pt-4">
            <div className="lg:col-span-6">
              <CopyStylePlayground />
            </div>
            <div className="lg:col-span-6 rounded-3xl bg-[#1C1C1E] border border-[#343437] p-7 sm:p-9 flex flex-col items-center text-center">
              <EyebrowBadge>LOCAL-FIRST ENGINE</EyebrowBadge>
              <h3 className="font-display text-2xl sm:text-3xl font-bold text-white mt-4">
                100% Offline 4K 60fps Export + Optional Cloud Sync
              </h3>
              <p className="mt-3 max-w-md text-sm leading-relaxed text-[#B0B0BC]">
                Edit and render on flights, trains, or remote shoots without burning data or waiting in a
                server render queue. Sync presets &amp; projects to VakEdit Cloud whenever you’re back online.
              </p>
              <PhoneMockup
                src="/screens/offline-export.png"
                alt="VakEdit 100% Offline 4K 60fps Export sheet"
                className="mt-6 w-[250px] sm:w-[275px]"
              />
            </div>
          </div>
        </div>
      </section>

      {/* 7. Creator Stories */}
      <section id="creator-stories" className="mx-auto max-w-[1280px] px-5 sm:px-8 py-20 sm:py-24">
        <div className="text-center max-w-2xl mx-auto space-y-3 mb-12">
          <EyebrowBadge>CREATOR STORIES</EyebrowBadge>
          <h2 className="font-display text-3xl sm:text-4xl font-bold text-white">
            Built for daily shorts, reels &amp; studio cuts.
          </h2>
        </div>
        <div className="grid gap-6 md:grid-cols-3">
          {CREATOR_STORIES.map((story) => (
            <div
              key={story.handle}
              className="rounded-2xl bg-[#1C1C1E] border border-[#343437] p-7 flex flex-col justify-between gap-6"
            >
              <p className="text-sm sm:text-base leading-relaxed text-[#D4D4DD]">“{story.quote}”</p>
              <div>
                <p className="font-semibold text-white">{story.name}</p>
                <p className="font-mono-cmd text-xs text-[#7A78FF] mt-0.5">{story.handle}</p>
              </div>
            </div>
          ))}
        </div>
      </section>

      {/* 8. Pricing Section */}
      <PricingSection onSelectPlan={() => onOpenDownload()} />

      {/* 9. FAQ */}
      <FaqAccordion />

      {/* 10. Final Download & QR Banner */}
      <section className="mx-auto max-w-[1280px] px-5 sm:px-8 py-20">
        <div className="rounded-[28px] bg-[#25242C] border border-[#7A78FF]/80 p-8 sm:p-14 vak-glow-card flex flex-col lg:flex-row items-center justify-between gap-10">
          <div className="max-w-xl space-y-5">
            <span className="font-mono-cmd text-xs font-bold tracking-widest text-[#E478FF]">
              DOWNLOAD ON IOS &amp; ANDROID
            </span>
            <h2 className="font-display text-3xl sm:text-5xl font-bold tracking-tight text-white">
              Your studio fits in your pocket.
            </h2>
            <p className="text-base sm:text-lg leading-relaxed text-[#B0B0BC]">
              Install VakEdit on Apple App Store or Google Play — start cutting, auto-captioning, and
              exporting 4K 60fps offline in seconds.
            </p>
            <StoreBadges onSelectStore={(p) => onOpenDownload(p)} />
          </div>
          <QRMatrixCard />
        </div>
      </section>
    </div>
  );
}
