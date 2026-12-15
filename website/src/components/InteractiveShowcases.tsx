import { useState } from "react";
import { ArrowRight, Check, ChevronDown, Copy, Layers, Sparkles } from "lucide-react";
import {
  CLIPBOARD_ATTRIBUTES,
  CLIPBOARD_LAYERS,
  ClipboardLayer,
  FAQ_ITEMS,
  FULL_28_OFL_FONTS,
  OFL_FONT_SPECIMENS,
  PRICING_TIERS,
  STUDIO_ENGINES
} from "../data/vakeditData";
import { EyebrowBadge, PhoneMockup } from "./BrandAndBadges";

export function StudioCommandSwitcher({
  onExploreFeatures
}: {
  onExploreFeatures: () => void;
}) {
  const [activeId, setActiveId] = useState(STUDIO_ENGINES[0].id);
  const active = STUDIO_ENGINES.find((e) => e.id === activeId) ?? STUDIO_ENGINES[0];

  return (
    <section className="mx-auto max-w-[1280px] px-5 sm:px-8 py-20 sm:py-24">
      <div className="text-center max-w-3xl mx-auto space-y-4">
        <EyebrowBadge>ONE STUDIO, SIX PRO ENGINES</EyebrowBadge>
        <h2 className="font-display text-3xl sm:text-5xl font-bold tracking-tight text-white">
          Edit like a pro studio, right on your phone.
        </h2>
        <p className="text-base sm:text-lg text-[#B0B0BC]">
          Select any studio engine below — every pipeline runs locally at 60fps with instant cross-layer style copy.
        </p>
      </div>

      {/* Slash-Cut inspired command pill switcher */}
      <div className="mt-10 flex flex-wrap justify-center gap-2.5">
        {STUDIO_ENGINES.map((engine) => {
          const isSelected = engine.id === active.id;
          return (
            <button
              key={engine.id}
              type="button"
              onClick={() => setActiveId(engine.id)}
              className={`rounded-full px-4 py-2.5 font-mono-cmd text-xs sm:text-[13px] font-medium transition-all cursor-pointer ${
                isSelected
                  ? "bg-[#7A78FF]/20 border border-[#7A78FF] text-white shadow-[0_0_24px_-6px_rgba(122,120,255,0.65)]"
                  : "bg-[#1C1C1E] border border-[#343437] text-[#B0B0BC] hover:text-white hover:border-white/25"
              }`}
            >
              {engine.command}
            </button>
          );
        })}
      </div>

      {/* Spotlight Container */}
      <div className="mt-10 rounded-[28px] bg-[#1C1C1E] border border-[#7A78FF]/70 p-6 sm:p-12 vak-glow-card">
        <div className="grid gap-10 lg:grid-cols-12 items-center">
          <div className="lg:col-span-7 space-y-6">
            <div className="font-mono-cmd text-sm text-[#E478FF]">
              {active.number} • {active.command}
            </div>
            <h3 className="font-display text-3xl sm:text-[40px] font-bold leading-[1.12] tracking-tight text-white">
              {active.title}
            </h3>
            <p className="text-base sm:text-lg leading-relaxed text-[#B0B0BC]">{active.description}</p>
            <ul className="space-y-3 pt-1">
              {active.bullets.map((b) => (
                <li key={b} className="flex items-start gap-3 text-sm sm:text-base text-[#D4D4DD]">
                  <span className="mt-1 flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-[#7A78FF]/20 text-[#E478FF]">
                    <Check className="h-3.5 w-3.5" />
                  </span>
                  <span>{b}</span>
                </li>
              ))}
            </ul>
            <div className="pt-2 flex flex-wrap items-center gap-4">
              <button
                type="button"
                onClick={onExploreFeatures}
                className="vak-gradient-bg inline-flex items-center gap-2 rounded-full px-6 py-3 text-sm font-semibold text-white hover:opacity-95 transition-opacity cursor-pointer"
              >
                Explore All 6 Engines <ArrowRight className="h-4 w-4" />
              </button>
              <span className="font-mono-cmd text-xs text-[#7A78FF]">{active.specBadge}</span>
            </div>
          </div>

          <div className="lg:col-span-5 flex justify-center">
            <PhoneMockup
              src={active.screenSrc}
              alt={active.screenAlt}
              className="w-[270px] sm:w-[300px]"
            />
          </div>
        </div>
      </div>
    </section>
  );
}

const SPECTRUM_PRESETS = [
  { name: "Studio Gold", hex: "#FFDF36" },
  { name: "Electric Violet", hex: "#7A78FF" },
  { name: "Neon Magenta", hex: "#E478FF" },
  { name: "Pure White", hex: "#FFFFFF" },
  { name: "Cyber Mint", hex: "#34C759" },
  { name: "Flame Orange", hex: "#FF8A00" }
];

export function TypographyPlayground() {
  const [selectedFont, setSelectedFont] = useState(OFL_FONT_SPECIMENS[0]);
  const [hueColor, setHueColor] = useState("#FFDF36");
  const [appliedAll, setAppliedAll] = useState(false);

  const handleApplyAll = () => {
    setAppliedAll(true);
    setTimeout(() => setAppliedAll(false), 2200);
  };

  return (
    <section id="typography-wall" className="mx-auto max-w-[1280px] px-5 sm:px-8 py-20 sm:py-24">
      <div className="text-center max-w-3xl mx-auto space-y-4">
        <EyebrowBadge>28+ COMMERCIAL-FREE OFL FONTS</EyebrowBadge>
        <h2 className="font-display text-3xl sm:text-5xl font-bold tracking-tight text-white">
          Typography that stops the scroll.
        </h2>
        <p className="text-base sm:text-lg text-[#B0B0BC]">
          Click any OFL typeface and HSV color below to preview stylized Whisper AI captions — then apply across every layer in one tap.
        </p>
      </div>

      {/* Live interactive HSV + Font Caption Preview Bar */}
      <div className="mt-10 rounded-2xl bg-[#1C1C1E] border border-[#343437] p-5 sm:p-6 flex flex-col lg:flex-row items-center justify-between gap-6">
        <div className="flex flex-col sm:flex-row items-center gap-5 w-full lg:w-auto">
          <div className="rounded-xl bg-black/90 border border-white/10 px-6 py-4 min-w-[260px] text-center">
            <p className="text-[11px] font-mono-cmd text-[#7A7A86] mb-1">
              PREVIEW • {selectedFont.name.toUpperCase()}
            </p>
            <p
              className="text-2xl sm:text-3xl leading-tight drop-shadow-[0_2px_10px_rgba(0,0,0,0.8)]"
              style={{
                fontFamily: selectedFont.fontFamily,
                fontWeight: selectedFont.fontWeight,
                letterSpacing: selectedFont.letterSpacing,
                color: hueColor
              }}
            >
              EVERY FRAME TELLS A STORY
            </p>
          </div>

          <div className="space-y-2.5 w-full sm:w-auto">
            <span className="block font-mono-cmd text-[11px] uppercase tracking-wider text-[#B0B0BC]">
              HSV Color Spectrum
            </span>
            <div className="flex flex-wrap items-center gap-2">
              {SPECTRUM_PRESETS.map((c) => (
                <button
                  key={c.hex}
                  type="button"
                  onClick={() => setHueColor(c.hex)}
                  aria-label={`Select color ${c.name}`}
                  className={`h-7 w-7 rounded-full transition-transform cursor-pointer ${
                    hueColor === c.hex ? "scale-115 ring-2 ring-white ring-offset-2 ring-offset-[#1C1C1E]" : ""
                  }`}
                  style={{ backgroundColor: c.hex }}
                />
              ))}
              <label className="inline-flex items-center gap-1.5 rounded-full bg-[#272729] border border-[#343437] px-2.5 py-1 text-[11px] font-mono-cmd text-[#D4D4DD] cursor-pointer">
                <span>HSV</span>
                <input
                  type="color"
                  value={hueColor}
                  onChange={(e) => setHueColor(e.target.value)}
                  className="h-4 w-4 bg-transparent border-0 cursor-pointer"
                  aria-label="Pick custom HSV color"
                />
              </label>
            </div>
          </div>
        </div>

        <button
          type="button"
          onClick={handleApplyAll}
          className={`inline-flex items-center gap-2 rounded-full px-5 py-2.5 text-sm font-semibold border transition-all shrink-0 cursor-pointer ${
            appliedAll
              ? "bg-[#34C759]/15 border-[#34C759] text-[#34C759]"
              : "bg-[#272729] border-[#7A78FF] text-white hover:bg-[#7A78FF]/20"
          }`}
        >
          <Sparkles className="h-4 w-4" />
          {appliedAll ? "Applied Style to All 6 Caption Layers!" : "Apply Style to All Text (6)"}
        </button>
      </div>

      {/* 8 Interactive OFL Font Specimen Cards */}
      <div className="mt-6 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {OFL_FONT_SPECIMENS.map((spec) => {
          const isSelected = spec.id === selectedFont.id;
          return (
            <button
              key={spec.id}
              type="button"
              onClick={() => setSelectedFont(spec)}
              className={`rounded-2xl p-5 text-left border transition-all cursor-pointer ${
                isSelected
                  ? "bg-[#25242C] border-[#7A78FF] shadow-[0_0_24px_-8px_rgba(122,120,255,0.65)]"
                  : "bg-[#1C1C1E] border-[#343437] hover:border-white/25"
              }`}
            >
              <div className="flex items-center justify-between gap-2 mb-3">
                <span className="font-mono-cmd text-xs text-[#B0B0BC]">{spec.name}</span>
                <span className="font-mono-cmd text-[10px] font-bold text-[#34C759]">OFL FREE</span>
              </div>
              <div
                className="text-2xl text-white truncate"
                style={{
                  fontFamily: spec.fontFamily,
                  fontWeight: spec.fontWeight,
                  letterSpacing: spec.letterSpacing
                }}
              >
                {spec.sample}
              </div>
            </button>
          );
        })}
      </div>

      {/* Complete 28+ OFL Roster Strip */}
      <div className="mt-6 rounded-2xl bg-[#0B0B0B] border border-white/10 p-5">
        <p className="font-mono-cmd text-[11px] uppercase tracking-wider text-[#7A78FF] mb-3">
          INCLUDED SIL OPEN FONT LICENSE ROSTER ({FULL_28_OFL_FONTS.length} BUILT-IN)
        </p>
        <div className="flex flex-wrap gap-2">
          {FULL_28_OFL_FONTS.map((font) => (
            <span
              key={font}
              className="rounded-lg bg-[#1C1C1E] border border-[#343437] px-2.5 py-1 text-xs text-[#D4D4DD]"
            >
              {font}
            </span>
          ))}
        </div>
      </div>
    </section>
  );
}

export function CopyStylePlayground() {
  const [targetLayer, setTargetLayer] = useState<ClipboardLayer>("Video");
  const [selectedAttrs, setSelectedAttrs] = useState<string[]>(["color", "speed", "text"]);
  const [pastedMsg, setPastedMsg] = useState<string | null>(null);

  const toggleAttr = (id: string) => {
    setSelectedAttrs((prev) => (prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]));
  };

  const triggerPaste = (all: boolean) => {
    const count = selectedAttrs.length;
    setPastedMsg(
      all
        ? `Applied ${count} attributes to all ${targetLayer} clips (4)`
        : `Pasted ${count} attributes to selected ${targetLayer} layer`
    );
    setTimeout(() => setPastedMsg(null), 2400);
  };

  return (
    <div className="rounded-3xl bg-[#1C1C1E] border border-[#343437] p-6 sm:p-8 space-y-6">
      <div className="flex items-center justify-between gap-3">
        <div>
          <span className="font-mono-cmd text-xs text-[#E478FF]">INTERACTIVE STYLE CLIPBOARD</span>
          <h3 className="font-display text-2xl font-bold text-white mt-1">Copy &amp; Paste Edit Style</h3>
        </div>
        <span className="inline-flex h-10 w-10 items-center justify-center rounded-xl bg-[#7A78FF]/15 border border-[#7A78FF]/45 text-[#7A78FF]">
          <Copy className="h-5 w-5" />
        </span>
      </div>

      <div>
        <p className="text-xs font-medium text-[#B0B0BC] mb-2">Paste Target Layer Type</p>
        <div className="grid grid-cols-4 gap-2">
          {CLIPBOARD_LAYERS.map((layer) => (
            <button
              key={layer}
              type="button"
              onClick={() => setTargetLayer(layer)}
              className={`rounded-xl py-2 text-xs font-semibold border transition-all cursor-pointer ${
                targetLayer === layer
                  ? "bg-[#7A78FF]/20 border-[#7A78FF] text-white"
                  : "bg-[#272729] border-[#343437] text-[#B0B0BC] hover:text-white"
              }`}
            >
              {layer}
            </button>
          ))}
        </div>
      </div>

      <div className="space-y-2.5">
        <p className="text-xs font-medium text-[#B0B0BC]">Attributes Included in Paste</p>
        {CLIPBOARD_ATTRIBUTES.map((attr) => {
          const checked = selectedAttrs.includes(attr.id);
          const relevant = attr.layers.includes(targetLayer);
          return (
            <button
              key={attr.id}
              type="button"
              onClick={() => toggleAttr(attr.id)}
              className={`w-full flex items-center gap-3 rounded-xl p-3 border text-left transition-all cursor-pointer ${
                checked
                  ? "bg-[#25242C] border-[#7A78FF]/80"
                  : "bg-[#272729]/60 border-[#343437] opacity-75 hover:opacity-100"
              }`}
            >
              <span
                className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-md border ${
                  checked ? "bg-[#7A78FF] border-[#7A78FF] text-white" : "border-[#6A6A6A]"
                }`}
              >
                {checked && <Check className="h-3.5 w-3.5" />}
              </span>
              <span className="min-w-0 flex-1">
                <span className="block text-sm font-medium text-white truncate">{attr.label}</span>
                <span className="block text-xs text-[#B0B0BC] truncate">{attr.detail}</span>
              </span>
              {relevant && (
                <span className="rounded-full bg-[#7A78FF]/15 px-2 py-0.5 font-mono-cmd text-[10px] text-[#E478FF]">
                  {targetLayer}
                </span>
              )}
            </button>
          );
        })}
      </div>

      <div className="flex flex-col sm:flex-row gap-3 pt-1">
        <button
          type="button"
          onClick={() => triggerPaste(false)}
          className="flex-1 rounded-full bg-[#7A78FF] py-3 px-4 text-sm font-semibold text-white hover:opacity-95 cursor-pointer"
        >
          Paste Style to Selected
        </button>
        <button
          type="button"
          onClick={() => triggerPaste(true)}
          className="flex-1 inline-flex items-center justify-center gap-2 rounded-full border border-[#7A78FF]/60 bg-[#0B0B0B] py-3 px-4 text-sm font-semibold text-white hover:bg-[#25242C] cursor-pointer"
        >
          <Layers className="h-4 w-4 text-[#E478FF]" />
          Apply to All {targetLayer}s (4)
        </button>
      </div>

      {pastedMsg && (
        <div className="rounded-xl bg-[#34C759]/15 border border-[#34C759]/50 px-4 py-2.5 text-xs font-mono-cmd text-[#34C759]">
          ✓ {pastedMsg}
        </div>
      )}
    </div>
  );
}

export function PricingSection({
  onSelectPlan
}: {
  onSelectPlan: () => void;
}) {
  const [annual, setAnnual] = useState(true);

  return (
    <section className="mx-auto max-w-[1280px] px-5 sm:px-8 py-20 sm:py-24">
      <div className="text-center max-w-3xl mx-auto space-y-4">
        <EyebrowBadge>HONEST LOCAL-FIRST PRICING</EyebrowBadge>
        <h2 className="font-display text-3xl sm:text-5xl font-bold tracking-tight text-white">
          4K 60fps offline editing is free forever.
        </h2>
        <p className="text-base sm:text-lg text-[#B0B0BC]">
          Never pay a subscription just to remove a watermark or render 4K locally. Upgrade only for Whisper Cloud batching and cross-device sync.
        </p>

        {/* Billing Toggle */}
        <div className="pt-2 flex justify-center">
          <div className="inline-flex items-center rounded-full bg-[#1C1C1E] border border-[#343437] p-1">
            <button
              type="button"
              onClick={() => setAnnual(false)}
              className={`rounded-full px-4 py-1.5 text-xs font-semibold transition-colors cursor-pointer ${
                !annual ? "bg-[#303033] text-white" : "text-[#B0B0BC] hover:text-white"
              }`}
            >
              Monthly
            </button>
            <button
              type="button"
              onClick={() => setAnnual(true)}
              className={`rounded-full px-4 py-1.5 text-xs font-semibold transition-colors cursor-pointer ${
                annual ? "bg-[#7A78FF] text-white" : "text-[#B0B0BC] hover:text-white"
              }`}
            >
              Annual • Save 22%
            </button>
          </div>
        </div>
      </div>

      <div className="mt-12 grid gap-6 lg:grid-cols-3 items-stretch">
        {PRICING_TIERS.map((tier) => {
          const price = annual ? tier.annualPrice : tier.monthlyPrice;
          return (
            <div
              key={tier.id}
              className={`flex flex-col justify-between rounded-[24px] p-8 border ${
                tier.featured
                  ? "bg-[#25242C] border-[#7A78FF] vak-glow-card"
                  : "bg-[#1C1C1E] border-[#343437]"
              }`}
            >
              <div>
                <div className="flex items-center justify-between gap-2">
                  <h3 className="font-display text-2xl font-bold text-white">{tier.name}</h3>
                  <span
                    className={`rounded-full px-2.5 py-1 font-mono-cmd text-[10px] font-bold tracking-wider ${
                      tier.featured
                        ? "bg-[#7A78FF]/20 border border-[#7A78FF] text-[#E478FF]"
                        : "bg-[#272729] border border-[#343437] text-[#B0B0BC]"
                    }`}
                  >
                    {tier.badge}
                  </span>
                </div>

                <div className="mt-5 flex items-baseline gap-1.5">
                  <span className="font-display text-5xl font-bold text-white">${price}</span>
                  {price > 0 && <span className="text-sm text-[#B0B0BC]">/ mo</span>}
                </div>
                <p className={`mt-1 text-xs ${tier.featured ? "text-[#7A78FF]" : "text-[#B0B0BC]"}`}>
                  {price > 0 && annual
                    ? `Billed annually ($${tier.monthlyPrice}/mo monthly) • ${tier.cadenceNote}`
                    : tier.cadenceNote}
                </p>

                <p className="mt-4 text-sm leading-relaxed text-[#B0B0BC]">{tier.description}</p>
                <div className="my-6 h-px bg-white/10" />

                <ul className="space-y-3">
                  {tier.bullets.map((b) => (
                    <li key={b} className="flex items-start gap-2.5 text-sm text-[#D4D4DD]">
                      <Check className="h-4 w-4 mt-0.5 shrink-0 text-[#7A78FF]" />
                      <span>{b}</span>
                    </li>
                  ))}
                </ul>
              </div>

              <button
                type="button"
                onClick={onSelectPlan}
                className={`mt-8 w-full rounded-full py-3.5 px-5 text-sm font-semibold transition-all cursor-pointer ${
                  tier.featured
                    ? "vak-gradient-bg text-white shadow-[0_6px_24px_-6px_rgba(228,120,255,0.65)] hover:opacity-95"
                    : "bg-[#272729] border border-[#343437] text-white hover:border-[#7A78FF]"
                }`}
              >
                {tier.cta}
              </button>
            </div>
          );
        })}
      </div>
    </section>
  );
}

export function FaqAccordion() {
  const [openIndex, setOpenIndex] = useState<number | null>(0);

  return (
    <section id="faq" className="border-t border-white/10 bg-[#0B0B0B]">
      <div className="mx-auto max-w-[880px] px-5 sm:px-8 py-20 sm:py-24">
        <h2 className="font-display text-3xl sm:text-4xl font-bold text-center text-white mb-10">
          Frequently Asked Questions
        </h2>
        <div className="space-y-3.5">
          {FAQ_ITEMS.map((item, idx) => {
            const isOpen = openIndex === idx;
            return (
              <div
                key={item.q}
                className={`rounded-2xl border transition-colors ${
                  isOpen ? "bg-[#1C1C1E] border-[#7A78FF]" : "bg-[#1C1C1E] border-[#343437]"
                }`}
              >
                <button
                  type="button"
                  onClick={() => setOpenIndex(isOpen ? null : idx)}
                  className="w-full flex items-center justify-between gap-4 px-6 py-5 text-left cursor-pointer"
                  aria-expanded={isOpen}
                >
                  <span className="text-base font-semibold text-white">{item.q}</span>
                  <ChevronDown
                    className={`h-5 w-5 shrink-0 text-[#7A78FF] transition-transform ${
                      isOpen ? "rotate-180" : ""
                    }`}
                  />
                </button>
                {isOpen && (
                  <div className="px-6 pb-5 text-sm leading-relaxed text-[#B0B0BC]">{item.a}</div>
                )}
              </div>
            );
          })}
        </div>
      </div>
    </section>
  );
}
