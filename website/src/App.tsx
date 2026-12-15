import { useEffect, useState } from "react";
import { RoutePath } from "./data/vakeditData";
import { DownloadModal, Footer, Navbar } from "./components/NavbarAndFooter";
import { HomePage } from "./pages/HomePage";
import { FeaturesPage } from "./pages/FeaturesPage";
import { PricingPage } from "./pages/PricingPage";
import { ChangelogPage } from "./pages/ChangelogPage";

const VALID_ROUTES: RoutePath[] = ["/", "/features", "/pricing", "/changelog"];

function parseInitialRoute(): RoutePath {
  const path = window.location.pathname as RoutePath;
  return VALID_ROUTES.includes(path) ? path : "/";
}

export function App() {
  const [route, setRoute] = useState<RoutePath>(parseInitialRoute);
  const [modalOpen, setModalOpen] = useState(false);
  const [modalPlatform, setModalPlatform] = useState<"ios" | "android" | null>(null);

  useEffect(() => {
    const onPopState = () => setRoute(parseInitialRoute());
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setModalOpen(false);
    };
    window.addEventListener("popstate", onPopState);
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("popstate", onPopState);
      window.removeEventListener("keydown", onKeyDown);
    };
  }, []);

  const navigate = (nextRoute: RoutePath, hash?: string) => {
    if (nextRoute !== route) {
      window.history.pushState({}, "", nextRoute);
      setRoute(nextRoute);
    }
    if (hash) {
      setTimeout(() => {
        document.getElementById(hash)?.scrollIntoView({ behavior: "smooth" });
      }, 60);
    } else {
      window.scrollTo({ top: 0, behavior: "smooth" });
    }
  };

  const openDownload = (platform?: "ios" | "android") => {
    setModalPlatform(platform ?? null);
    setModalOpen(true);
  };

  return (
    <div className="min-h-screen flex flex-col bg-black text-white">
      <Navbar currentRoute={route} onNavigate={navigate} onOpenDownload={openDownload} />

      <main className="flex-1">
        {route === "/" && <HomePage onNavigate={navigate} onOpenDownload={openDownload} />}
        {route === "/features" && <FeaturesPage onOpenDownload={openDownload} />}
        {route === "/pricing" && <PricingPage onOpenDownload={openDownload} />}
        {route === "/changelog" && <ChangelogPage onOpenDownload={openDownload} />}
      </main>

      <Footer onNavigate={navigate} onOpenDownload={openDownload} />

      <DownloadModal
        open={modalOpen}
        initialPlatform={modalPlatform}
        onClose={() => setModalOpen(false)}
      />
    </div>
  );
}

export default App;
