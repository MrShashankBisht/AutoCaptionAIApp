import { useEffect, useState } from "react";
import { Check, Copy, Menu, QrCode, Smartphone, X } from "lucide-react";
import { RoutePath } from "../data/vakeditData";
import { QRMatrixCard, StoreBadges, VakEditAppIcon, VakEditMark } from "./BrandAndBadges";

const NAV_ITEMS: { label: string; route: RoutePath; hash?: string }[] = [
  { label: "Features", route: "/features" },
  { label: "Fonts & Style", route: "/", hash: "typography-wall" },
  { label: "Pricing", route: "/pricing" },
  { label: "Changelog", route: "/changelog" }
];

export function Navbar({
  currentRoute,
  onNavigate,
  onOpenDownload
}: {
  currentRoute: RoutePath;
  onNavigate: (route: RoutePath, hash?: string) => void;
  onOpenDownload: (platform?: "ios" | "android") => void;
}) {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  return (
    <>
      <header className="sticky top-0 z-40 border-b border-white/10 bg-[#0A0A0E]/82 backdrop-blur-xl">
        <div className="mx-auto flex h-[72px] max-w-[1280px] items-center justify-between px-5 sm:px-8">
          <button
            type="button"
            onClick={() => onNavigate("/")}
            className="flex items-center gap-3 text-left cursor-pointer group"
          >
            <VakEditMark className="h-6 w-7 transition-transform group-hover:scale-105" />
            <span className="font-display text-xl font-bold tracking-tight text-white">VakEdit</span>
          </button>

          <nav className="hidden md:flex items-center gap-8" aria-label="Primary navigation">
            {NAV_ITEMS.map((item) => {
              const isActive = item.route === currentRoute && !item.hash;
              return (
                <button
                  key={item.label}
                  type="button"
                  onClick={() => onNavigate(item.route, item.hash)}
                  className={`text-sm font-medium transition-colors cursor-pointer ${
                    isActive ? "text-white" : "text-[#B0B0BC] hover:text-white"
                  }`}
                >
                  {item.label}
                </button>
              );
            })}
          </nav>

          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={() => onOpenDownload()}
              className="hidden sm:inline-flex items-center gap-2 rounded-full border border-[#343437] bg-[#1C1C1E] px-4 py-2 text-xs font-medium text-[#D4D4DD] hover:border-[#7A78FF] transition-colors cursor-pointer"
            >
              <QrCode className="h-3.5 w-3.5 text-[#7A78FF]" />
              QR Install
            </button>
            <button
              type="button"
              onClick={() => onOpenDownload()}
              className="vak-gradient-bg rounded-full px-5 py-2.5 text-sm font-semibold text-white shadow-[0_6px_24px_-6px_rgba(228,120,255,0.65)] hover:opacity-95 transition-opacity cursor-pointer"
            >
              Download App
            </button>
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              className="md:hidden inline-flex h-10 w-10 items-center justify-center rounded-xl border border-[#343437] bg-[#1C1C1E] text-white cursor-pointer"
              aria-label="Open navigation menu"
            >
              <Menu className="h-5 w-5" />
            </button>
          </div>
        </div>
      </header>

      {mobileMenuOpen && (
        <div className="fixed inset-0 z-50 md:hidden bg-black/80 backdrop-blur-md flex flex-col justify-between p-6 overflow-y-auto">
          <div>
            <div className="flex items-center justify-between">
              <button
                type="button"
                onClick={() => {
                  onNavigate("/");
                  setMobileMenuOpen(false);
                }}
                className="flex items-center gap-2.5"
              >
                <VakEditMark className="h-6 w-7" />
                <span className="font-display text-xl font-bold text-white">VakEdit</span>
              </button>
              <button
                type="button"
                onClick={() => setMobileMenuOpen(false)}
                className="h-10 w-10 rounded-full bg-[#1C1C1E] border border-[#343437] flex items-center justify-center text-white"
                aria-label="Close navigation menu"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="mt-6 flex flex-col gap-3">
              {[
                { label: "Home", route: "/" as RoutePath },
                { label: "Features & Studio", route: "/features" as RoutePath },
                { label: "Pricing", route: "/pricing" as RoutePath },
                { label: "Changelog", route: "/changelog" as RoutePath }
              ].map((item) => (
                <button
                  key={item.label}
                  type="button"
                  onClick={() => {
                    onNavigate(item.route);
                    setMobileMenuOpen(false);
                  }}
                  className="w-full rounded-2xl border border-[#343437] bg-[#1C1C1E] px-5 py-4 text-left text-base font-semibold text-white hover:border-[#7A78FF]"
                >
                  {item.label}
                </button>
              ))}
            </div>
          </div>

          <div className="mt-8 flex flex-col items-center gap-4">
            <QRMatrixCard />
            <StoreBadges
              compact
              onSelectStore={(p) => {
                setMobileMenuOpen(false);
                onOpenDownload(p);
              }}
            />
          </div>
        </div>
      )}
    </>
  );
}

export function Footer({
  onNavigate,
  onOpenDownload
}: {
  onNavigate: (route: RoutePath, hash?: string) => void;
  onOpenDownload: (platform?: "ios" | "android") => void;
}) {
  return (
    <footer className="border-t border-white/10 bg-[#0B0B0B]">
      <div className="mx-auto max-w-[1280px] px-5 sm:px-8 py-16">
        <div className="grid gap-12 lg:grid-cols-12">
          <div className="lg:col-span-5 space-y-5">
            <div className="flex items-center gap-3">
              <VakEditMark className="h-6 w-7" />
              <span className="font-display text-xl font-bold text-white">VakEdit</span>
            </div>
            <p className="max-w-sm text-sm leading-relaxed text-[#B0B0BC]">
              Studio-grade Whisper AI auto-captions, DaVinci color wheels, 5-stage vocal DSP, and
              100% offline 4K 60fps export on iOS &amp; Android.
            </p>
            <StoreBadges compact onSelectStore={(p) => onOpenDownload(p)} />
          </div>

          <div className="lg:col-span-7 grid grid-cols-2 sm:grid-cols-3 gap-8">
            <div>
              <h3 className="text-sm font-semibold text-white mb-4">Studio Engines</h3>
              <ul className="space-y-2.5 text-sm text-[#B0B0BC]">
                {[
                  "Whisper Auto-Captions",
                  "28+ OFL Font Library",
                  "Copy & Paste Style",
                  "DaVinci Color Wheels",
                  "Voiceover & Audio DSP",
                  "Bezier Speed Ramps"
                ].map((txt) => (
                  <li key={txt}>
                    <button
                      type="button"
                      onClick={() => onNavigate("/features")}
                      className="hover:text-white transition-colors text-left cursor-pointer"
                    >
                      {txt}
                    </button>
                  </li>
                ))}
              </ul>
            </div>

            <div>
              <h3 className="text-sm font-semibold text-white mb-4">Product</h3>
              <ul className="space-y-2.5 text-sm text-[#B0B0BC]">
                <li>
                  <button type="button" onClick={() => onNavigate("/features")} className="hover:text-white cursor-pointer">
                    Features
                  </button>
                </li>
                <li>
                  <button type="button" onClick={() => onNavigate("/pricing")} className="hover:text-white cursor-pointer">
                    Pricing
                  </button>
                </li>
                <li>
                  <button type="button" onClick={() => onNavigate("/changelog")} className="hover:text-white cursor-pointer">
                    Changelog
                  </button>
                </li>
                <li>
                  <button type="button" onClick={() => onOpenDownload()} className="hover:text-white cursor-pointer">
                    Download App
                  </button>
                </li>
                <li>
                  <button type="button" onClick={() => onNavigate("/", "faq")} className="hover:text-white cursor-pointer">
                    Offline 4K Architecture
                  </button>
                </li>
              </ul>
            </div>

            <div>
              <h3 className="text-sm font-semibold text-white mb-4">Company</h3>
              <ul className="space-y-2.5 text-sm text-[#B0B0BC]">
                <li>
                  <button type="button" onClick={() => onNavigate("/", "creator-stories")} className="hover:text-white cursor-pointer">
                    Creator Stories
                  </button>
                </li>
                <li>
                  <button type="button" onClick={() => onNavigate("/", "typography-wall")} className="hover:text-white cursor-pointer">
                    OFL Font Licenses
                  </button>
                </li>
                <li>
                  <button type="button" onClick={() => onNavigate("/pricing")} className="hover:text-white cursor-pointer">
                    VakEdit Cloud Sync
                  </button>
                </li>
                <li>
                  <button type="button" onClick={() => onNavigate("/", "faq")} className="hover:text-white cursor-pointer">
                    Privacy (Local-First)
                  </button>
                </li>
              </ul>
            </div>
          </div>
        </div>

        <div className="mt-12 pt-8 border-t border-white/10 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 text-xs text-[#7A7A86]">
          <p>© 2026 VakEdit Studio. All 28+ built-in fonts licensed under SIL Open Font License (100% Commercial-Free).</p>
          <p className="font-mono-cmd text-[#7A78FF]">Available on Apple App Store &amp; Google Play</p>
        </div>
      </div>
    </footer>
  );
}

export function DownloadModal({
  open,
  initialPlatform,
  onClose
}: {
  open: boolean;
  initialPlatform: "ios" | "android" | null;
  onClose: () => void;
}) {
  const [platform, setPlatform] = useState<"all" | "ios" | "android">(initialPlatform ?? "all");
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (open) setPlatform(initialPlatform ?? "all");
  }, [open, initialPlatform]);

  if (!open) return null;

  const activePlatform = platform;
  const linkUrl =
    activePlatform === "ios"
      ? "https://apps.apple.com/app/vakedit-ai-video-editor"
      : activePlatform === "android"
      ? "https://play.google.com/store/apps/details?id=com.vakedit.app"
      : "https://vakedit.app/download";

  const copyLink = () => {
    navigator.clipboard?.writeText(linkUrl);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 backdrop-blur-md p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="download-modal-title"
      onClick={onClose}
    >
      <div
        className="relative w-full max-w-[540px] rounded-[28px] bg-[#1C1C1E] border border-[#7A78FF]/70 p-7 sm:p-9 vak-glow-card text-center"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between mb-4">
          <div className="flex items-center gap-3">
            <VakEditAppIcon className="h-10 w-10" />
            <h2 id="download-modal-title" className="font-display text-2xl font-bold text-white">
              Install VakEdit
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="h-9 w-9 rounded-full bg-[#272729] border border-[#343437] flex items-center justify-center text-white hover:border-[#7A78FF] cursor-pointer"
            aria-label="Close download modal"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <p className="text-sm text-[#B0B0BC] mb-5">
          Scan with your phone camera to install VakEdit on iOS or Android — 100% offline 4K 60fps free forever.
        </p>

        <div className="inline-flex rounded-full bg-[#0B0B0B] border border-[#343437] p-1 mb-5">
          {[
            { id: "all", label: "Universal QR" },
            { id: "ios", label: "iOS (App Store)" },
            { id: "android", label: "Android (Google Play)" }
          ].map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => setPlatform(tab.id as "all" | "ios" | "android")}
              className={`rounded-full px-3.5 py-1.5 text-xs font-medium transition-colors cursor-pointer ${
                activePlatform === tab.id ? "bg-[#7A78FF] text-white" : "text-[#B0B0BC] hover:text-white"
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        <div className="flex justify-center mb-5">
          <QRMatrixCard
            platformLabel={
              activePlatform === "ios"
                ? "Direct link to Apple App Store (iOS 16+)"
                : activePlatform === "android"
                ? "Direct link to Google Play (Android 11+)"
                : "Opens App Store (iOS) or Google Play (Android)"
            }
          />
        </div>

        <div className="flex justify-center mb-4">
          <StoreBadges onSelectStore={(p) => setPlatform(p)} />
        </div>

        <div className="flex items-center justify-between gap-2 rounded-xl bg-[#0B0B0B] border border-[#343437] px-3.5 py-2.5 text-xs">
          <span className="flex items-center gap-2 text-[#B0B0BC] truncate font-mono-cmd">
            <Smartphone className="h-3.5 w-3.5 text-[#E478FF] shrink-0" />
            <span className="truncate">{linkUrl}</span>
          </span>
          <button
            type="button"
            onClick={copyLink}
            className="inline-flex items-center gap-1.5 rounded-lg bg-[#272729] px-2.5 py-1 text-white hover:bg-[#343437] shrink-0 cursor-pointer"
          >
            {copied ? <Check className="h-3.5 w-3.5 text-[#34C759]" /> : <Copy className="h-3.5 w-3.5" />}
            {copied ? "Copied" : "Copy"}
          </button>
        </div>

        <p className="mt-4 font-mono-cmd text-xs text-[#7A78FF]">
          iOS 16.0+ (iPhone &amp; iPad) • Android 11+ (ARM64 Vulkan)
        </p>
      </div>
    </div>
  );
}
