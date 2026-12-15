import { useState } from "react";
import { CHANGELOG_RELEASES } from "../data/vakeditData";
import { EyebrowBadge, QRMatrixCard, StoreBadges } from "../components/BrandAndBadges";

const CATEGORIES = ["All Releases", "Color & Speed", "AI & Captions", "Audio DSP", "Offline Engine"] as const;

export function ChangelogPage({
  onOpenDownload
}: {
  onOpenDownload: (platform?: "ios" | "android") => void;
}) {
  const [filter, setFilter] = useState<(typeof CATEGORIES)[number]>("All Releases");
  const filtered =
    filter === "All Releases"
      ? CHANGELOG_RELEASES
      : CHANGELOG_RELEASES.filter((r) => r.category === filter);

  return (
    <div>
      <section className="mx-auto max-w-[920px] px-5 sm:px-8 py-16 sm:py-24">
        <div className="text-center space-y-4">
          <EyebrowBadge>SHIPPING WEEKLY ON IOS &amp; ANDROID</EyebrowBadge>
          <h1 className="font-display text-4xl sm:text-6xl font-bold tracking-tight text-white">
            Changelog
          </h1>
          <p className="max-w-xl mx-auto text-base sm:text-lg text-[#B0B0BC]">
            Every new studio engine, OFL font drop, Audio DSP upgrade, and offline rendering
            optimization shipped to VakEdit.
          </p>

          <div className="pt-4 flex flex-wrap justify-center gap-2.5">
            {CATEGORIES.map((cat) => (
              <button
                key={cat}
                type="button"
                onClick={() => setFilter(cat)}
                className={`rounded-full px-4 py-2 font-mono-cmd text-xs font-medium transition-all cursor-pointer ${
                  filter === cat
                    ? "bg-[#7A78FF]/20 border border-[#7A78FF] text-white"
                    : "bg-[#1C1C1E] border border-[#343437] text-[#B0B0BC] hover:text-white"
                }`}
              >
                {cat}
              </button>
            ))}
          </div>
        </div>

        <div className="mt-12 space-y-5">
          {filtered.map((rel) => (
            <article
              key={rel.version}
              className="rounded-[20px] bg-[#1C1C1E] border border-[#343437] p-7 space-y-4 hover:border-[#7A78FF]/60 transition-colors"
            >
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-3">
                  <span className="rounded-full bg-[#7A78FF]/20 border border-[#7A78FF] px-3 py-1 font-mono-cmd text-xs font-semibold text-[#E478FF]">
                    {rel.version}
                  </span>
                  <span className="text-xs sm:text-sm text-[#B0B0BC]">{rel.date}</span>
                </div>
                <span className="rounded-full bg-[#272729] border border-[#343437] px-3 py-1 font-mono-cmd text-[11px] text-[#D4D4DD]">
                  {rel.category}
                </span>
              </div>

              <h2 className="font-display text-2xl font-bold text-white">{rel.title}</h2>
              <p className="text-sm sm:text-base leading-relaxed text-[#B0B0BC]">{rel.summary}</p>

              <div className="flex flex-wrap gap-2 pt-1">
                {rel.highlights.map((h) => (
                  <span
                    key={h}
                    className="rounded-lg bg-[#0B0B0B] border border-white/10 px-3 py-1 font-mono-cmd text-xs text-[#7A78FF]"
                  >
                    + {h}
                  </span>
                ))}
              </div>
            </article>
          ))}
        </div>
      </section>

      <section className="border-t border-white/10 bg-[#0B0B0B]">
        <div className="mx-auto max-w-[1140px] px-5 sm:px-8 py-16 flex flex-col md:flex-row items-center justify-between gap-8">
          <div className="space-y-4">
            <h2 className="font-display text-3xl font-bold text-white">
              Try the latest release on your phone.
            </h2>
            <p className="text-sm sm:text-base text-[#B0B0BC] max-w-md">
              Download VakEdit v2.4 on iOS or Android — 4K 60fps offline export is free forever.
            </p>
            <StoreBadges onSelectStore={(p) => onOpenDownload(p)} />
          </div>
          <QRMatrixCard />
        </div>
      </section>
    </div>
  );
}
