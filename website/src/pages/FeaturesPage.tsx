import { Check, Volume2 } from "lucide-react";
import { STUDIO_ENGINES } from "../data/vakeditData";
import { EyebrowBadge, PhoneMockup, StoreBadges } from "../components/BrandAndBadges";
import { CopyStylePlayground } from "../components/InteractiveShowcases";

const AUDIO_DSP_STAGES = [
  { step: "01", name: "Noise Cancellation", detail: "AI De-Noise • Strips wind & room hum", stat: "78%" },
  { step: "02", name: "Amplify & Normalize", detail: "Gain boost + Peak Limiter (-1.0 dBFS)", stat: "+6.0 dB" },
  { step: "03", name: "Clean (Voice Isolate)", detail: "Studio De-Reverb & vocal presence EQ", stat: "64%" },
  { step: "04", name: "Smooth (Comp & De-Ess)", detail: "Evens loudness & tames harsh sibilants", stat: "Auto" },
  { step: "05", name: "Auto-Duck Music", detail: "Lowers music bed during voiceover speech", stat: "-12 dB" }
];

export function FeaturesPage({
  onOpenDownload
}: {
  onOpenDownload: (platform?: "ios" | "android") => void;
}) {
  return (
    <div>
      <section className="mx-auto max-w-[1280px] px-5 sm:px-8 py-16 sm:py-24 text-center space-y-5">
        <EyebrowBadge>DEEP-DIVE STUDIO ARCHITECTURE</EyebrowBadge>
        <h1 className="font-display text-4xl sm:text-6xl font-bold tracking-tight text-white max-w-4xl mx-auto">
          Every pro editing desk tool. <span className="vak-gradient-text">Zero laptop required.</span>
        </h1>
        <p className="max-w-2xl mx-auto text-base sm:text-lg text-[#B0B0BC]">
          Inspect the 6 offline-first engines powering VakEdit — from Whisper AI captions and 28+ OFL
          fonts to Bezier speed ramps, Premiere/DaVinci color wheels, and 5-stage vocal DSP.
        </p>
        <div className="pt-2 flex justify-center">
          <StoreBadges onSelectStore={(p) => onOpenDownload(p)} />
        </div>
      </section>

      {/* Alternating Engine Deep Dives */}
      <section className="divide-y divide-white/10 border-t border-white/10">
        {STUDIO_ENGINES.map((engine, idx) => {
          const reverse = idx % 2 === 1;
          return (
            <div key={engine.id} className={reverse ? "bg-[#0B0B0B]" : "bg-black"}>
              <div className="mx-auto max-w-[1280px] px-5 sm:px-8 py-16 sm:py-20 grid gap-12 lg:grid-cols-12 items-center">
                <div className={`lg:col-span-6 space-y-5 ${reverse ? "lg:order-2" : ""}`}>
                  <span className="font-mono-cmd text-xs text-[#E478FF]">
                    {engine.number} • {engine.command}
                  </span>
                  <h2 className="font-display text-3xl sm:text-4xl font-bold tracking-tight text-white">
                    {engine.title}
                  </h2>
                  <p className="text-base leading-relaxed text-[#B0B0BC]">{engine.description}</p>
                  <ul className="space-y-3 pt-1">
                    {engine.bullets.map((b) => (
                      <li key={b} className="flex items-start gap-3 text-sm sm:text-base text-[#D4D4DD]">
                        <Check className="h-4 w-4 mt-1 shrink-0 text-[#7A78FF]" />
                        <span>{b}</span>
                      </li>
                    ))}
                  </ul>
                  <p className="font-mono-cmd text-xs text-[#7A78FF] pt-1">{engine.specBadge}</p>
                </div>

                <div className={`lg:col-span-6 flex justify-center ${reverse ? "lg:order-1" : ""}`}>
                  <PhoneMockup
                    src={engine.screenSrc}
                    alt={engine.screenAlt}
                    className="w-[265px] sm:w-[295px]"
                  />
                </div>
              </div>
            </div>
          );
        })}
      </section>

      {/* 5-Stage Audio DSP Chain + Copy Style Sandbox */}
      <section className="border-t border-white/10 bg-[#0B0B0B]">
        <div className="mx-auto max-w-[1280px] px-5 sm:px-8 py-20 space-y-14">
          <div>
            <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 mb-8">
              <div>
                <EyebrowBadge>VOICEOVER &amp; BROADCAST DSP</EyebrowBadge>
                <h2 className="font-display text-3xl sm:text-4xl font-bold text-white mt-3">
                  5-Stage Studio Audio DSP Pipeline
                </h2>
              </div>
              <span className="inline-flex items-center gap-2 font-mono-cmd text-xs text-[#34C759]">
                <Volume2 className="h-4 w-4" /> Applies across VO, Music &amp; Video Sound
              </span>
            </div>

            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
              {AUDIO_DSP_STAGES.map((stage) => (
                <div
                  key={stage.step}
                  className="rounded-2xl bg-[#1C1C1E] border border-[#343437] p-5 flex flex-col justify-between gap-4"
                >
                  <div>
                    <div className="flex items-center justify-between font-mono-cmd text-xs">
                      <span className="text-[#E478FF]">{stage.step}</span>
                      <span className="rounded-full bg-[#7A78FF]/20 px-2 py-0.5 text-[#7A78FF]">
                        {stage.stat}
                      </span>
                    </div>
                    <h3 className="font-display text-lg font-bold text-white mt-3">{stage.name}</h3>
                    <p className="mt-1.5 text-xs leading-relaxed text-[#B0B0BC]">{stage.detail}</p>
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="grid gap-8 lg:grid-cols-12 items-center">
            <div className="lg:col-span-6">
              <CopyStylePlayground />
            </div>
            <div className="lg:col-span-6 flex justify-center gap-5 flex-wrap sm:flex-nowrap">
              <PhoneMockup
                src="/screens/voiceover-track.png"
                alt="VakEdit Voiceover recording track"
                className="w-[235px]"
              />
              <PhoneMockup
                src="/screens/commercial-fonts.png"
                alt="VakEdit 28+ Commercial-Free OFL Font browser"
                className="w-[235px]"
              />
            </div>
          </div>
        </div>
      </section>
    </div>
  );
}
