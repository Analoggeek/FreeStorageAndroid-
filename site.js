/* FreeStorage for Android — zero-dependency interactive 3D stage & live GitHub release wiring */
'use strict';

const REPO = 'Analoggeek/FreeStorageAndroid-';
const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
const finePointer = window.matchMedia('(hover: hover) and (pointer: fine)');
const motionOn = () => !reduceMotion.matches;

/* ------------------------------------------------------------------- nav */
const nav = document.getElementById('nav');
const progress = document.getElementById('progress-bar');

const onScroll = () => {
  const y = window.scrollY;
  nav?.classList.toggle('scrolled', y > 12);
  if (progress) {
    const max = document.documentElement.scrollHeight - window.innerHeight;
    progress.style.width = `${max > 0 ? Math.min(100, (y / max) * 100) : 0}%`;
  }
};
onScroll();
window.addEventListener('scroll', onScroll, { passive: true });
window.addEventListener('resize', onScroll, { passive: true });

/* ---------------------------------------------------------------- drawer */
const burger = document.getElementById('burger');
const drawer = document.getElementById('drawer');

function setDrawer(open) {
  if (!burger || !drawer) return;
  burger.setAttribute('aria-expanded', String(open));
  burger.setAttribute('aria-label', open ? 'Close menu' : 'Open menu');
  drawer.hidden = !open;
  document.body.style.overflow = open ? 'hidden' : '';
}

burger?.addEventListener('click', () => setDrawer(burger.getAttribute('aria-expanded') !== 'true'));
drawer?.addEventListener('click', (e) => {
  if (e.target.closest('a')) setDrawer(false);
});
document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') setDrawer(false);
});
window.addEventListener('resize', () => {
  if (window.innerWidth > 900) setDrawer(false);
});

/* ----------------------------------------------------------- scroll reveal */
const revealables = document.querySelectorAll('.reveal');
if ('IntersectionObserver' in window && motionOn()) {
  const io = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        entry.target.classList.add('in');
        io.unobserve(entry.target);
      }
    },
    { rootMargin: '0px 0px -8% 0px', threshold: 0.08 },
  );
  revealables.forEach((el) => io.observe(el));
} else {
  revealables.forEach((el) => el.classList.add('in'));
}

/* ---------------------------------------------------------------- counters */
const counters = document.querySelectorAll('[data-count]');
const runCounter = (el) => {
  const target = Number(el.dataset.count) || 0;
  if (!motionOn() || target === 0) {
    el.textContent = String(target);
    return;
  }
  const start = performance.now();
  const duration = 950;
  const tick = (now) => {
    const p = Math.min(1, (now - start) / duration);
    el.textContent = String(Math.round(target * (1 - (1 - p) ** 3)));
    if (p < 1) requestAnimationFrame(tick);
  };
  requestAnimationFrame(tick);
};
if ('IntersectionObserver' in window) {
  const co = new IntersectionObserver((entries) => {
    for (const entry of entries) {
      if (!entry.isIntersecting) continue;
      runCounter(entry.target);
      co.unobserve(entry.target);
    }
  }, { threshold: 0.4 });
  counters.forEach((el) => co.observe(el));
} else {
  counters.forEach(runCounter);
}

/* ----------------------------------------- interactive 3D phone screen tabs */
const pillButtons = Array.from(document.querySelectorAll('[data-screen]'));
const phoneViews = Array.from(document.querySelectorAll('[data-view]'));
const phoneGotoButtons = Array.from(document.querySelectorAll('[data-goto-screen]'));

function activateScreen(name) {
  pillButtons.forEach((btn) => {
    const active = btn.dataset.screen === name;
    btn.classList.toggle('active', active);
    btn.setAttribute('aria-selected', String(active));
  });
  phoneViews.forEach((view) => {
    view.classList.toggle('active', view.dataset.view === name);
  });
  document.querySelectorAll('.p-bottomnav button').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.gotoScreen === name);
  });
}

pillButtons.forEach((btn) => {
  btn.addEventListener('click', () => activateScreen(btn.dataset.screen));
});
phoneGotoButtons.forEach((btn) => {
  btn.addEventListener('click', () => activateScreen(btn.dataset.gotoScreen));
});

/* ------------------------------------------------------------- hero 3D tilt */
const scene = document.getElementById('scene');
const sceneInner = document.getElementById('scene-inner');

if (scene && sceneInner && finePointer.matches && motionOn()) {
  let raf = 0;
  let tx = 0;
  let ty = 0;

  const apply = () => {
    raf = 0;
    sceneInner.style.setProperty('--ry', `${(-14 + tx * 16).toFixed(2)}deg`);
    sceneInner.style.setProperty('--rx', `${(7 - ty * 10).toFixed(2)}deg`);
  };

  scene.addEventListener('pointermove', (event) => {
    const rect = scene.getBoundingClientRect();
    tx = (event.clientX - rect.left) / rect.width - 0.5;
    ty = (event.clientY - rect.top) / rect.height - 0.5;
    if (!raf) raf = requestAnimationFrame(apply);
  });
  scene.addEventListener('pointerleave', () => {
    tx = 0;
    ty = 0;
    if (!raf) raf = requestAnimationFrame(apply);
  });
}

/* ------------------------------------------------------ card tilt + spotlight */
if (finePointer.matches && motionOn()) {
  const MAX = 6.5;
  document.querySelectorAll('[data-tilt]').forEach((card) => {
    let raf = 0;
    card.addEventListener('pointermove', (event) => {
      if (raf) return;
      raf = requestAnimationFrame(() => {
        raf = 0;
        const rect = card.getBoundingClientRect();
        const px = (event.clientX - rect.left) / rect.width;
        const py = (event.clientY - rect.top) / rect.height;
        card.style.setProperty('--ty', `${((px - 0.5) * MAX * 2).toFixed(2)}deg`);
        card.style.setProperty('--tx', `${((0.5 - py) * MAX * 2).toFixed(2)}deg`);
        card.style.setProperty('--mx', `${(px * 100).toFixed(1)}%`);
        card.style.setProperty('--my', `${(py * 100).toFixed(1)}%`);
      });
    });
    card.addEventListener('pointerleave', () => {
      card.style.setProperty('--ty', '0deg');
      card.style.setProperty('--tx', '0deg');
    });
  });
}

/* --------------------------------------------------------- active nav link */
const sections = Array.from(document.querySelectorAll('main section[id]'));
const navLinks = Array.from(document.querySelectorAll('.nav-links a'));
if ('IntersectionObserver' in window && sections.length && navLinks.length) {
  const spy = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        const id = entry.target.id;
        navLinks.forEach((link) => link.classList.toggle('active', link.getAttribute('href') === `#${id}`));
      }
    },
    { rootMargin: '-45% 0px -50% 0px' },
  );
  sections.forEach((section) => spy.observe(section));
}

/* -------------------------------------------- live GitHub release hydration */
let latestShaText = '';
(async function hydrateLatestRelease() {
  try {
    const res = await fetch(`https://api.github.com/repos/${REPO}/releases/latest`, {
      headers: { Accept: 'application/vnd.github+json' },
    });
    if (!res.ok) return;
    const data = await res.json();
    const tag = String(data.tag_name || '').trim();
    if (!tag) return;
    const cleanVer = tag.replace(/^[vV]/, '');
    const assets = Array.isArray(data.assets) ? data.assets : [];

    const arm64 = assets.find((a) => /arm64-v8a\.apk$/i.test(a.name)) || assets.find((a) => /\.apk$/i.test(a.name));
    const universal = assets.find((a) => /universal\.apk$/i.test(a.name));

    const metaVer = document.getElementById('meta-version');
    if (metaVer) metaVer.textContent = cleanVer;

    const badge = document.getElementById('hero-version-badge');
    if (badge) badge.textContent = `${tag} · Android 8.0 – 15+ · No Root · MIT Open Source`;

    if (arm64) {
      const heroBtn = document.getElementById('hero-dl-btn');
      const heroLbl = document.getElementById('hero-dl-label');
      const dlArm = document.getElementById('dl-arm64');
      const dlArmLbl = document.getElementById('dl-arm64-label');
      if (heroBtn) heroBtn.href = arm64.browser_download_url;
      if (heroLbl) heroLbl.textContent = `Download APK (${tag})`;
      if (dlArm) dlArm.href = arm64.browser_download_url;
      if (dlArmLbl) dlArmLbl.textContent = arm64.name;
    }
    if (universal) {
      const dlUni = document.getElementById('dl-universal');
      if (dlUni) dlUni.href = universal.browser_download_url;
    }

    const shaAsset = arm64 && assets.find((a) => a.name === `${arm64.name}.sha256`);
    if (shaAsset) {
      const copyBtn = document.getElementById('copy-sha');
      const copyLbl = document.getElementById('copy-sha-label');
      if (copyBtn) copyBtn.dataset.sha = shaAsset.browser_download_url;
      if (copyLbl) copyLbl.textContent = 'SHA-256 Checksum';
    }
  } catch {
    /* keep static fallback URLs */
  }
})();

const copyButton = document.getElementById('copy-sha');
copyButton?.addEventListener('click', async () => {
  const val = copyButton.dataset.sha || `https://github.com/${REPO}/releases/latest`;
  if (/^https?:\/\//i.test(val) && !latestShaText) {
    window.open(val, '_blank', 'noreferrer');
    return;
  }
  try {
    await navigator.clipboard.writeText(latestShaText || val);
    const label = document.getElementById('copy-sha-label');
    if (label) {
      const prev = label.textContent;
      label.textContent = 'Copied!';
      setTimeout(() => { label.textContent = prev; }, 1800);
    }
  } catch {
    window.open(`https://github.com/${REPO}/releases/latest`, '_blank', 'noreferrer');
  }
});

/* ------------------------------------------------------ one open FAQ at a time */
const faqItems = Array.from(document.querySelectorAll('.faq details'));
faqItems.forEach((item) => {
  item.addEventListener('toggle', () => {
    if (!item.open) return;
    faqItems.forEach((other) => {
      if (other !== item) other.open = false;
    });
  });
});

document.addEventListener('visibilitychange', () => {
  document.documentElement.classList.toggle('is-hidden', document.hidden);
});
