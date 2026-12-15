import React from "react";

export function VakEditMark({ className = "h-6 w-7" }: { className?: string }) {
  return (
    <img
      src="/brand/vakedit-mark.svg"
      alt="VakEdit logo mark"
      className={className}
    />
  );
}

export function VakEditAppIcon({ className = "h-10 w-10" }: { className?: string }) {
  return (
    <img
      src="/brand/vakedit-app-icon.svg"
      alt="VakEdit app icon"
      className={className}
    />
  );
}

export function StoreBadges({
  onSelectStore,
  compact = false,
  className = ""
}: {
  onSelectStore: (platform: "ios" | "android") => void;
  compact?: boolean;
  className?: string;
}) {
  const pad = compact ? "px-3.5 py-2 gap-2.5" : "px-5 py-2.5 gap-3";
  const iconCls = compact ? "h-5 w-5" : "h-6 w-6";
  const subCls = compact ? "text-[9px]" : "text-[10px]";
  const mainCls = compact ? "text-sm" : "text-[17px]";

  return (
    <div className={`flex flex-wrap items-center gap-3 ${className}`}>
      <button
        type="button"
        onClick={() => onSelectStore("ios")}
        className={`group inline-flex items-center ${pad} rounded-[14px] bg-[#1C1C1E] border border-[#343437] hover:border-[#7A78FF] hover:bg-[#25242C] transition-all text-left cursor-pointer`}
      >
        <svg viewBox="0 0 24 24" className={`${iconCls} shrink-0 fill-white`} aria-hidden="true">
          <path d="M16.365 1.43c0 1.14-.493 2.27-1.177 3.08-.744.9-1.99 1.57-2.987 1.57-.12 0-.23-.02-.3-.03-.01-.06-.04-.22-.04-.39 0-1.15.572-2.27 1.206-2.98.804-.94 2.142-1.64 3.248-1.68.03.13.05.28.05.43zm4.565 15.71c-.03.07-.463 1.58-1.518 3.12-.945 1.34-1.94 2.71-3.43 2.71-1.517 0-1.9-.88-3.63-.88-1.698 0-2.302.91-3.67.91-1.377 0-2.332-1.26-3.428-2.8-1.287-1.82-2.323-4.63-2.323-7.28 0-4.28 2.797-6.55 5.552-6.55 1.448 0 2.675.95 3.6.95.865 0 2.222-1.01 3.902-1.01.613 0 2.886.06 4.374 2.19-.13.09-2.383 1.37-2.383 4.19 0 3.26 2.854 4.42 2.955 4.45z" />
        </svg>
        <span className="leading-tight">
          <span className={`block font-medium text-[#B0B0BC] ${subCls}`}>Download on the</span>
          <span className={`block font-display font-bold text-white ${mainCls}`}>App Store</span>
        </span>
      </button>

      <button
        type="button"
        onClick={() => onSelectStore("android")}
        className={`group inline-flex items-center ${pad} rounded-[14px] bg-[#1C1C1E] border border-[#343437] hover:border-[#E478FF] hover:bg-[#25242C] transition-all text-left cursor-pointer`}
      >
        <svg viewBox="0 0 24 24" className={`${iconCls} shrink-0`} aria-hidden="true">
          <path d="M3.609 1.814L13.792 12 3.61 22.186a1.48 1.48 0 0 1-.61-1.19V3.004c0-.49.236-.927.609-1.19z" fill="#32BBFF" />
          <path d="M17.207 8.585L13.792 12l3.415 3.415 3.86-2.198c.71-.404.71-1.429 0-1.834l-3.86-2.798z" fill="#FFCE00" />
          <path d="M3.609 22.186L13.792 12l3.415 3.415-12.567 7.155c-.383.218-.797.147-1.031-.384z" fill="#F14336" />
          <path d="M17.207 8.585L4.64 1.43c-.383-.218-.797-.147-1.031.384L13.792 12l3.415-3.415z" fill="#00F076" />
        </svg>
        <span className="leading-tight">
          <span className={`block font-medium text-[#B0B0BC] ${subCls}`}>GET IT ON</span>
          <span className={`block font-display font-bold text-white ${mainCls}`}>Google Play</span>
        </span>
      </button>
    </div>
  );
}

const QR_PATTERN = [
  "11111110101111111",
  "10000010011000001",
  "10111010101011101",
  "10111010011011101",
  "10111010111011101",
  "10000010101000001",
  "11111110101111111",
  "00000000110000000",
  "10110111001101011",
  "01011001010010100",
  "11111110101101101",
  "10000010110010010",
  "10111010011101101",
  "10111010100011010",
  "10111010110100111",
  "10000010001011001",
  "11111110111010111"
];

export function QRMatrixCard({
  platformLabel = "Opens App Store (iOS) or Google Play (Android)"
}: {
  platformLabel?: string;
}) {
  return (
    <div className="inline-flex flex-col items-center gap-3.5 rounded-[20px] bg-[#1C1C1E] border border-[#343437] p-6 text-center">
      <div className="relative h-40 w-40 rounded-2xl bg-white p-2 shadow-inner">
        <svg viewBox="0 0 160 160" className="h-full w-full" aria-label="VakEdit mobile install QR code">
          {QR_PATTERN.map((row, r) =>
            row.split("").map((cell, c) => {
              if (r >= 6 && r <= 10 && c >= 6 && c <= 10) return null;
              if (cell !== "1") return null;
              return (
                <rect
                  key={`${r}-${c}`}
                  x={12 + c * 8}
                  y={12 + r * 8}
                  width={7}
                  height={7}
                  rx={1.5}
                  fill="#0B0B0B"
                />
              );
            })
          )}
        </svg>
        <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
          <div className="h-9 w-9 rounded-xl bg-[#030303] p-1 shadow-md ring-2 ring-white">
            <VakEditAppIcon className="h-full w-full" />
          </div>
        </div>
      </div>
      <div>
        <p className="text-base font-semibold text-white">Scan to Download VakEdit</p>
        <p className="mt-0.5 text-xs text-[#B0B0BC]">{platformLabel}</p>
      </div>
    </div>
  );
}

export function PhoneMockup({
  src,
  alt,
  className = ""
}: {
  src: string;
  alt: string;
  className?: string;
}) {
  return (
    <div
      className={`relative rounded-[42px] bg-[#030303] p-2.5 border border-[#343437] shadow-[0_28px_80px_-20px_rgba(0,0,0,0.9),0_0_50px_-18px_rgba(122,120,255,0.45)] ${className}`}
    >
      <div className="overflow-hidden rounded-[34px] bg-black ring-1 ring-white/10">
        <img src={src} alt={alt} className="block w-full h-auto object-cover" loading="lazy" />
      </div>
    </div>
  );
}

export function EyebrowBadge({ children }: { children: React.ReactNode }) {
  return (
    <span className="inline-flex items-center gap-2 rounded-full bg-[#7A78FF]/15 border border-[#7A78FF]/45 px-3.5 py-1.5 font-mono-cmd text-[11px] font-bold tracking-[0.12em] uppercase text-[#D4D4DD]">
      <span className="h-1.5 w-1.5 rounded-full bg-[#E478FF] shadow-[0_0_8px_#E478FF]" />
      {children}
    </span>
  );
}
