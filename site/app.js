// Audiofy website: latest-release info, analytics events and small UI touches.
(() => {
  // Google Analytics 4 measurement id (website only; the app has no analytics). Empty = off.
  const GA_ID = "G-MZT8M6C4MF";
  // Public Google Form for no-account reviews. Empty = fall back to GitHub Discussions.
  const FEEDBACK_FORM_URL = "https://docs.google.com/forms/d/e/1FAIpQLScyIg2CPXZfwOOYnQcBidtB7B0ka_so5eJgRpkx9J8OA7nk0w/viewform";
  const REPO = "dipesh-as-ai/Audiofy";

  // ---- Analytics -----------------------------------------------------------------------------
  window.dataLayer = window.dataLayer || [];
  function gtag() { window.dataLayer.push(arguments); }
  const track = (name, params = {}) => { if (GA_ID) gtag("event", name, params); };

  if (GA_ID) {
    const s = document.createElement("script");
    s.async = true;
    s.src = `https://www.googletagmanager.com/gtag/js?id=${GA_ID}`;
    document.head.appendChild(s);
    gtag("js", new Date());
    gtag("config", GA_ID, { anonymize_ip: true });
  }

  document.querySelectorAll("[data-download]").forEach((a) => {
    a.addEventListener("click", () => track("download_click", { placement: a.dataset.download }));
  });
  document.querySelectorAll("[data-outbound]").forEach((a) => {
    a.addEventListener("click", () => track("outbound_click", { target: a.dataset.outbound }));
  });
  if (FEEDBACK_FORM_URL) {
    document.querySelectorAll("[data-feedback]").forEach((a) => { a.href = FEEDBACK_FORM_URL; });
  }

  const install = document.getElementById("install");
  if (install && "IntersectionObserver" in window) {
    const io = new IntersectionObserver((entries) => {
      if (entries.some((e) => e.isIntersecting)) {
        track("install_guide_view");
        io.disconnect();
      }
    }, { threshold: 0.4 });
    io.observe(install);
  }

  // ---- Latest release: version + size next to the button -----------------------------------
  fetch(`https://api.github.com/repos/${REPO}/releases/latest`, { headers: { Accept: "application/vnd.github+json" } })
    .then((r) => (r.ok ? r.json() : null))
    .then((rel) => {
      if (!rel) return;
      const apk = (rel.assets || []).find((a) => a.name.endsWith(".apk"));
      const v = document.querySelector("[data-version]");
      const size = document.querySelector("[data-size]");
      if (v && rel.tag_name) v.textContent = `Version ${rel.tag_name.replace(/^v/, "")}`;
      if (size && apk) size.textContent = `${(apk.size / 1048576).toFixed(1)} MB`;
    })
    .catch(() => {});

  // ---- Header border + mobile sticky button --------------------------------------------------
  const top = document.querySelector(".top");
  const sticky = document.querySelector("[data-sticky]");
  const hero = document.querySelector(".hero .cta-row");
  const onScroll = () => {
    top?.classList.toggle("scrolled", window.scrollY > 8);
    if (sticky && hero) sticky.classList.toggle("show", hero.getBoundingClientRect().bottom < 0);
  };
  window.addEventListener("scroll", onScroll, { passive: true });
  onScroll();
})();
