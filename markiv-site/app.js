(function () {
  const GITHUB_FALLBACKS = {
    macos: "https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-macOS-AppleSilicon.dmg",
    windows: "https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-Windows-x64.exe",
    android: "https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-Android.apk",
  };

  function toRelativeOrRemote(url) {
    if (!url) return "";
    if (url.startsWith("https://markiv.site/")) {
      return "./" + url.slice("https://markiv.site/".length);
    }
    return url;
  }

  async function ensureDownloadReachable(anchorEl, localUrl, fallbackUrl) {
    if (!anchorEl || !localUrl || !localUrl.startsWith("./")) return;
    try {
      const res = await fetch(localUrl, { method: "HEAD", cache: "no-store" });
      if (!res.ok && fallbackUrl) {
        anchorEl.href = fallbackUrl;
        anchorEl.removeAttribute("download");
        anchorEl.target = "_blank";
        anchorEl.rel = "noopener";
      }
    } catch {
      // Ignore under file:// protocol
    }
  }

  const shaMap = { macos: "", windows: "", android: "" };

  function detectOS() {
    const ua = (navigator.userAgent || "").toLowerCase();
    const platform = (navigator.platform || "").toLowerCase();
    if (/android/.test(ua)) return "android";
    if (/mac/.test(platform) || /macintosh|mac os x/.test(ua)) return "macos";
    if (/win/.test(platform) || /windows/.test(ua)) return "windows";
    return "macos";
  }

  function formatSize(bytes) {
    if (!bytes || bytes <= 0) return "";
    const mb = bytes / (1024 * 1024);
    return mb >= 1 ? `${mb.toFixed(1)} MB` : `${(bytes / 1024).toFixed(0)} KB`;
  }

  function showToast(msg) {
    const el = document.getElementById("toast");
    if (!el) return;
    el.textContent = msg;
    el.classList.add("show");
    clearTimeout(window.__auraToastTimer);
    window.__auraToastTimer = setTimeout(() => el.classList.remove("show"), 2600);
  }

  function highlightOS(os, manifest) {
    const cards = document.querySelectorAll(".download-card");
    cards.forEach((card) => {
      const isMatch = card.dataset.platform === os;
      card.classList.toggle("is-recommended", isMatch);
      const tag = card.querySelector(".recommended-tag");
      if (tag) tag.hidden = !isMatch;
    });

    const btn = document.getElementById("hero-detected-btn");
    const btnText = document.getElementById("hero-detected-text");
    const btnIcon = document.getElementById("hero-detected-icon");
    const navBtn = document.getElementById("nav-primary-btn");
    const navText = document.getElementById("nav-cta-label");
    const badge = document.getElementById("preview-os-badge");

    const p = manifest?.platforms || {};
    const labels = {
      macos: {
        icon: "🍏",
        text: `Download for macOS (.dmg)`,
        cta: "macOS .dmg",
        href: p.macos?.downloadUrl || "./downloads/Aura-Music-macOS-AppleSilicon.dmg",
        badge: "macOS Apple Silicon",
      },
      windows: {
        icon: "🪟",
        text: `Download for Windows (.exe)`,
        cta: "Windows .exe",
        href: p.windows?.downloadUrl || "./downloads/Aura-Music-Windows-x64.exe",
        badge: "Windows 10/11 x64",
      },
      android: {
        icon: "📱",
        text: `Download for Android (.apk)`,
        cta: "Android .apk",
        href: p.android?.downloadUrl || "./downloads/Aura-Music-Android.apk",
        badge: "Android Universal",
      },
    };

    const chosen = labels[os] || labels.macos;
    if (btn && btnText && btnIcon) {
      btn.href = chosen.href;
      btnIcon.textContent = chosen.icon;
      btnText.textContent = chosen.text;
    }
    if (navBtn && navText) {
      navBtn.href = chosen.href;
      navText.textContent = chosen.cta;
    }
    if (badge) {
      badge.textContent = chosen.badge;
    }
  }

  function hydrateManifest(data) {
    const p = data?.platforms || {};

    if (p.macos) {
      const vEl = document.getElementById("ver-macos");
      const dlEl = document.getElementById("dl-macos");
      const qEl = document.getElementById("quick-macos");
      const metaEl = document.getElementById("meta-macos");
      const href = toRelativeOrRemote(p.macos.downloadUrl);
      if (vEl) vEl.textContent = `v${p.macos.version}`;
      if (dlEl && href) dlEl.href = href;
      if (qEl && href) qEl.href = href;
      ensureDownloadReachable(dlEl, href, GITHUB_FALLBACKS.macos);
      ensureDownloadReachable(qEl, href, GITHUB_FALLBACKS.macos);
      if (metaEl) {
        const sizeStr = formatSize(p.macos.sizeBytes);
        metaEl.textContent = sizeStr ? `${p.macos.assetName} • ${sizeStr}` : p.macos.assetName;
      }
      shaMap.macos = p.macos.sha256 || "";
    }

    if (p.windows) {
      const vEl = document.getElementById("ver-windows");
      const dlEl = document.getElementById("dl-windows");
      const qEl = document.getElementById("quick-windows");
      const msiEl = document.getElementById("dl-windows-msi");
      const zipEl = document.getElementById("dl-windows-zip");
      const metaEl = document.getElementById("meta-windows");
      const href = toRelativeOrRemote(p.windows.downloadUrl);
      if (vEl) vEl.textContent = `v${p.windows.version}`;
      if (dlEl && href) dlEl.href = href;
      if (qEl && href) qEl.href = href;
      if (msiEl && p.windows.msiUrl) msiEl.href = toRelativeOrRemote(p.windows.msiUrl);
      if (zipEl && p.windows.portableUrl) zipEl.href = toRelativeOrRemote(p.windows.portableUrl);
      ensureDownloadReachable(dlEl, href, GITHUB_FALLBACKS.windows);
      ensureDownloadReachable(qEl, href, GITHUB_FALLBACKS.windows);
      if (metaEl) {
        const sizeStr = formatSize(p.windows.sizeBytes);
        metaEl.textContent = sizeStr ? `${p.windows.assetName} • ${sizeStr}` : p.windows.assetName;
      }
      shaMap.windows = p.windows.sha256 || "";
    }

    if (p.android) {
      const vEl = document.getElementById("ver-android");
      const dlEl = document.getElementById("dl-android");
      const qEl = document.getElementById("quick-android");
      const gmsEl = document.getElementById("dl-android-gms");
      const metaEl = document.getElementById("meta-android");
      const href = toRelativeOrRemote(p.android.downloadUrl);
      if (vEl) vEl.textContent = `v${p.android.version}`;
      if (dlEl && href) dlEl.href = href;
      if (qEl && href) qEl.href = href;
      if (gmsEl && p.android.gmsDownloadUrl) gmsEl.href = toRelativeOrRemote(p.android.gmsDownloadUrl);
      ensureDownloadReachable(dlEl, href, GITHUB_FALLBACKS.android);
      ensureDownloadReachable(qEl, href, GITHUB_FALLBACKS.android);
      if (metaEl) {
        const sizeStr = formatSize(p.android.sizeBytes);
        metaEl.textContent = sizeStr ? `${p.android.assetName} • ${sizeStr}` : p.android.assetName;
      }
      shaMap.android = p.android.sha256 || "";
    }

    const heroDesktop = document.getElementById("hero-desktop-ver");
    const heroAndroid = document.getElementById("hero-android-ver");
    if (heroDesktop && (p.macos?.version || p.windows?.version)) {
      heroDesktop.textContent = `v${p.macos?.version || p.windows?.version}`;
    }
    if (heroAndroid && p.android?.version) {
      heroAndroid.textContent = `v${p.android.version}`;
    }

    const os = detectOS();
    highlightOS(os, data);

    const rnTitle = document.getElementById("rn-title");
    const rnText = document.getElementById("rn-text");
    const activePlatform = p[os] || p.macos || p.windows || p.android;
    if (rnTitle && activePlatform) {
      rnTitle.textContent = `Release Notes • Desktop v${p.macos?.version || "1.0.3"} / Android v${p.android?.version || "2.1.9"}`;
    }
    if (rnText && activePlatform) {
      rnText.textContent = activePlatform.releaseNotes || "Liquid Glass UI, synced lyrics, 5-band EQ, and markiv.site auto-updates.";
    }

    const snippetEl = document.getElementById("manifest-snippet");
    if (snippetEl) {
      snippetEl.textContent = JSON.stringify(data, null, 2);
    }
  }

  document.querySelectorAll(".copy-sha").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const key = btn.dataset.shaTarget;
      const hash = shaMap[key];
      if (!hash) {
        showToast("SHA-256 hash will appear once this bundle is uploaded.");
        return;
      }
      try {
        await navigator.clipboard.writeText(hash);
        showToast(`Copied ${key.toUpperCase()} SHA-256 checksum!`);
      } catch {
        showToast(hash);
      }
    });
  });

  const detected = detectOS();
  highlightOS(detected, null);

  fetch(`./version.json?t=${Date.now()}`, { cache: "no-store" })
    .then((r) => (r.ok ? r.json() : Promise.reject(new Error("HTTP " + r.status))))
    .then(hydrateManifest)
    .catch(() => {
      const rnText = document.getElementById("rn-text");
      if (rnText) rnText.textContent = "Serve this folder over HTTP/HTTPS (markiv.site) to load live version.json updates.";
    });
})();
