import { PRICING_COMPARISON } from "../data/vakeditData";
import { EyebrowBadge } from "../components/BrandAndBadges";
import { FaqAccordion, PricingSection } from "../components/InteractiveShowcases";

export function PricingPage({
  onOpenDownload
}: {
  onOpenDownload: (platform?: "ios" | "android") => void;
}) {
  return (
    <div>
      <section className="pt-8">
        <PricingSection onSelectPlan={() => onOpenDownload()} />
      </section>

      {/* Feature Comparison Matrix */}
      <section className="border-t border-white/10 bg-[#0B0B0B]">
        <div className="mx-auto max-w-[1140px] px-5 sm:px-8 py-20">
          <div className="text-center space-y-3 mb-12">
            <EyebrowBadge>DETAILED PLAN BREAKDOWN</EyebrowBadge>
            <h2 className="font-display text-3xl sm:text-4xl font-bold text-white">
              Compare Offline Core vs Pro Cloud
            </h2>
          </div>

          <div className="overflow-x-auto rounded-2xl border border-[#343437] bg-[#1C1C1E]">
            <table className="w-full min-w-[640px] text-left border-collapse">
              <thead>
                <tr className="bg-[#272729] border-b border-white/10 text-sm font-semibold">
                  <th className="py-4 px-6 text-white">Capability</th>
                  <th className="py-4 px-5 text-center text-white">Free ($0)</th>
                  <th className="py-4 px-5 text-center text-[#E478FF]">Pro ($7/mo)</th>
                  <th className="py-4 px-5 text-center text-white">Studio ($18/mo)</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/10 text-sm">
                {PRICING_COMPARISON.map((row) => (
                  <tr key={row.capability} className="hover:bg-white/[0.02]">
                    <td className="py-4 px-6 text-[#D4D4DD]">{row.capability}</td>
                    <td className="py-4 px-5 text-center text-[#B0B0BC]">{row.free}</td>
                    <td className="py-4 px-5 text-center font-mono-cmd text-xs font-semibold text-[#7A78FF]">
                      {row.pro}
                    </td>
                    <td className="py-4 px-5 text-center text-[#D4D4DD]">{row.studio}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </section>

      <FaqAccordion />
    </div>
  );
}
