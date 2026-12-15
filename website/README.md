# VakEdit Marketing Website

Production marketing site for **VakEdit** (AI Video Editor & Auto-Captioning Studio for iOS & Android), designed to drive Apple App Store & Google Play conversions.

## Stack
- **React 19 + TypeScript + Vite 6 + Tailwind CSS v4**
- **Icons:** `lucide-react` + exported VakEdit brand SVGs (`public/brand/vakedit-mark.svg`, `public/brand/vakedit-app-icon.svg`)
- **App Previews:** Exported screen renders from VakEdit Figma file (`xzoaHTpDzLT5dDw0DNHg9B`) in `public/screens/`
- **Typography:** Inter, Space Grotesk, JetBrains Mono, and commercial-free SIL OFL display fonts (Syne, Anton, Cinzel, Montserrat, Bangers, Medula One)

## Local Development
```bash
npm install
npm run dev
```

## Production Build
```bash
npm run build
npm run preview
```

Outputs static assets to `dist/`.
