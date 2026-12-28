import * as THREE from "three";
import {
  CAMERA_PRESETS,
  CHAPTERS,
  DISPLAY_LAYOUTS,
  SCREEN_BY_ID,
  SCREENS,
} from "./screens.js";
import { StudioScene } from "./scene/studio.js";
import { Phone3D } from "./scene/phone3d.js";
import { TrmnlDisplay3D } from "./scene/trmnlDisplay3d.js";
import { SyncBeam3D } from "./scene/syncBeam3d.js";
import { SoundEngine } from "./sound.js";

const reducedMotionQuery = window.matchMedia("(prefers-reduced-motion: reduce)");
const darkSchemeQuery = window.matchMedia("(prefers-color-scheme: dark)");

function getEffectiveTheme() {
  const meta = document.querySelector('meta[name="color-scheme"]');
  const content = meta?.getAttribute("content") || "light dark";
  if (content === "dark") return "dark";
  if (content === "light") return "light";
  return darkSchemeQuery.matches ? "dark" : "light";
}

function toggleColorSchemeOverride() {
  const current = getEffectiveTheme();
  const target = current === "dark" ? "light" : "dark";
  const systemPref = darkSchemeQuery.matches ? "dark" : "light";
  const meta = document.querySelector('meta[name="color-scheme"]');

  try {
    if (target === systemPref) {
      localStorage.removeItem("color-scheme");
      meta.content = "light dark";
    } else {
      localStorage.setItem("color-scheme", target);
      meta.content = target;
    }
  } catch (_) {
    meta.content = target;
  }
  return target;
}

function projectToScreen(worldPos, camera) {
  const v = worldPos.clone().project(camera);
  return {
    x: (v.x * 0.5 + 0.5) * window.innerWidth,
    y: (-v.y * 0.5 + 0.5) * window.innerHeight,
    visible: v.z < 1,
  };
}

function init() {
  const canvas = document.getElementById("stage");
  const fallback = document.getElementById("webgl-fallback");

  let studio;
  try {
    studio = new StudioScene(canvas, getEffectiveTheme());
  } catch (_) {
    fallback.hidden = false;
    return;
  }

  const phone = new Phone3D(studio.renderer);
  const display = new TrmnlDisplay3D(studio.renderer);
  const syncBeam = new SyncBeam3D();
  const sound = new SoundEngine();

  // Unlock Web Audio and fade in calm ambient music on the visitor's first interaction
  const unlockAudioOnce = () => {
    sound.unlockAndStartAmbient();
    window.removeEventListener("pointerdown", unlockAudioOnce);
    window.removeEventListener("keydown", unlockAudioOnce);
  };
  window.addEventListener("pointerdown", unlockAudioOnce, { passive: true });
  window.addEventListener("keydown", unlockAudioOnce, { passive: true });

  studio.scene.add(phone.group);
  studio.scene.add(display.group);
  studio.scene.add(syncBeam.group);

  // State
  let currentIndex = 0;
  let currentTheme = getEffectiveTheme();
  let xrayActive = false;
  let hoveredHotspot = null;
  let hoveredDisplay = false;
  let pointerDownPos = { x: 0, y: 0 };

  // DOM refs
  const hoverPill = document.getElementById("hover-pill");
  const hoverPillText = document.getElementById("hover-pill-text");
  const xrayLayer = document.getElementById("xray-layer");
  const xrayTags = [...document.querySelectorAll(".xray-tag")];
  const gatewayBadge = document.getElementById("gateway-badge");
  const storyBadge = document.getElementById("story-badge");
  const storyTitle = document.getElementById("story-title");
  const storyDesc = document.getElementById("story-desc");
  const storyActions = document.getElementById("story-actions");
  const chapterList = document.getElementById("chapter-list");
  const btnLayout = document.getElementById("btn-layout");
  const btnSync = document.getElementById("btn-sync");
  const btnXray = document.getElementById("btn-xray");
  const btnGuides = document.getElementById("btn-guides");
  const btnSound = document.getElementById("btn-sound");
  const btnTheme = document.getElementById("btn-theme");
  const btnReset = document.getElementById("btn-reset");
  const btnPrev = document.getElementById("btn-prev");
  const btnNext = document.getElementById("btn-next");

  // Build chapter buttons
  const chapterButtons = new Map();
  CHAPTERS.forEach((ch) => {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "chapter-btn";
    btn.textContent = ch.label;
    btn.addEventListener("click", () => {
      sound.playTap();
      goToScreen(ch.startScreen);
    });
    chapterList.appendChild(btn);
    chapterButtons.set(ch.id, btn);
  });

  function updateDisplayLabel(layoutId) {
    const found = DISPLAY_LAYOUTS.find((l) => l.id === layoutId);
    if (found) btnLayout.textContent = found.label;
  }

  function renderStoryCard(screen) {
    const idx = SCREENS.findIndex((s) => s.id === screen.id);
    const ch = CHAPTERS.find((c) => c.id === screen.chapter);
    storyBadge.textContent = `${String(idx + 1).padStart(2, "0")} / ${SCREENS.length} · ${ch ? ch.label : ""}`;
    storyTitle.textContent = screen.title;
    storyDesc.textContent = screen.desc;

    // Quick-tap chips mirroring the 3D screen's primary hotspots (also great for keyboard users!)
    storyActions.innerHTML = "";
    screen.hotspots.slice(0, 3).forEach((h) => {
      const chip = document.createElement("button");
      chip.type = "button";
      chip.className = h.action === "sync" ? "action-chip action-chip--sync" : "action-chip";
      chip.textContent = h.label;
      chip.addEventListener("click", () => handleHotspotActivation(h));
      storyActions.appendChild(chip);
    });

    chapterButtons.forEach((btn, id) => {
      if (id === screen.chapter) {
        btn.setAttribute("aria-current", "step");
      } else {
        btn.removeAttribute("aria-current");
      }
    });
  }

  async function goToScreen(screenId, { animate = true, skipCamera = false } = {}) {
    const targetScreen = SCREEN_BY_ID.get(screenId) || SCREENS[0];
    const nextIndex = SCREENS.findIndex((s) => s.id === targetScreen.id);
    const direction = nextIndex >= currentIndex ? 1 : -1;
    currentIndex = nextIndex;

    renderStoryCard(targetScreen);
    await phone.setScreen(currentTheme, targetScreen, direction, animate);

    if (!skipCamera && targetScreen.camera && CAMERA_PRESETS[targetScreen.camera]) {
      studio.flyTo(CAMERA_PRESETS[targetScreen.camera], !animate || reducedMotionQuery.matches);
    }

    if (targetScreen.display && targetScreen.display !== display.currentLayoutId) {
      display.setLayout(targetScreen.display, animate);
      updateDisplayLabel(targetScreen.display);
    }

    // Preload immediate next screen(s) in current theme for zero-latency clicks
    targetScreen.hotspots.slice(0, 6).forEach((h) => {
      if (h.target && SCREEN_BY_ID.has(h.target)) {
        phone.loadTexture(currentTheme, SCREEN_BY_ID.get(h.target).file);
      }
    });
  }

  function triggerLiveSync(targetScreenId = "24") {
    sound.playSyncStart();
    phone.triggerTapRecoil();
    studio.flyTo(CAMERA_PRESETS.dualDesk, reducedMotionQuery.matches);

    const startPos = phone.getTopEdgeWorldPosition();
    const endPos = display.getTargetWorldPosition();

    syncBeam.trigger(startPos, endPos, () => {
      sound.playEpaperRefresh();
      display.setLayout("combined", true);
      updateDisplayLabel("combined");
      if (SCREENS[currentIndex].id !== targetScreenId) {
        goToScreen(targetScreenId, { animate: true, skipCamera: true });
      }
    });
  }

  function handleHotspotActivation(hotspot) {
    phone.triggerTapRecoil();
    if (hotspot.action === "sync") {
      triggerLiveSync(hotspot.target || "24");
    } else if (hotspot.action === "inplace") {
      sound.playTap();
      goToScreen(hotspot.target, { animate: false, skipCamera: true });
    } else {
      sound.playTap();
      goToScreen(hotspot.target);
    }
  }

  // Theme application
  function syncTheme(newTheme) {
    currentTheme = newTheme;
    studio.applyTheme(newTheme);
    phone.setScreen(currentTheme, SCREENS[currentIndex], 1, false);
  }

  darkSchemeQuery.addEventListener("change", () => {
    const resolved = getEffectiveTheme();
    if (resolved !== currentTheme) syncTheme(resolved);
  });

  window.addEventListener("storage", (e) => {
    if (e.key === "color-scheme") {
      const meta = document.querySelector('meta[name="color-scheme"]');
      meta.content = e.newValue || "light dark";
      syncTheme(getEffectiveTheme());
    }
  });

  // Toolbar listeners
  btnTheme.addEventListener("click", () => {
    sound.playTap();
    const next = toggleColorSchemeOverride();
    syncTheme(next);
  });

  btnSync.addEventListener("click", () => {
    triggerLiveSync("24");
  });

  btnXray.addEventListener("click", () => {
    xrayActive = !xrayActive;
    btnXray.setAttribute("aria-pressed", String(xrayActive));
    phone.setXrayMode(xrayActive);
    xrayLayer.hidden = !xrayActive;
    sound.playXrayToggle(xrayActive);
    if (xrayActive) {
      studio.flyTo(CAMERA_PRESETS.phoneClose, reducedMotionQuery.matches);
    }
  });

  btnGuides.addEventListener("click", () => {
    const next = btnGuides.getAttribute("aria-pressed") !== "true";
    btnGuides.setAttribute("aria-pressed", String(next));
    phone.setShowHotspots(next);
    sound.playTap();
  });

  btnSound.addEventListener("click", () => {
    const next = btnSound.getAttribute("aria-pressed") !== "true";
    btnSound.setAttribute("aria-pressed", String(next));
    btnSound.setAttribute("aria-label", next ? "Mute tactile sound effects" : "Enable tactile sound effects");
    sound.setEnabled(next);
  });

  btnReset.addEventListener("click", () => {
    sound.playTap();
    const screen = SCREENS[currentIndex];
    studio.flyTo(CAMERA_PRESETS[screen.camera] || CAMERA_PRESETS.dualDesk);
  });

  btnLayout.addEventListener("click", () => {
    sound.playEpaperRefresh();
    const next = display.cycleLayout();
    updateDisplayLabel(next.id);
  });

  btnPrev.addEventListener("click", () => {
    sound.playTap();
    const prevIdx = (currentIndex - 1 + SCREENS.length) % SCREENS.length;
    goToScreen(SCREENS[prevIdx].id);
  });

  btnNext.addEventListener("click", () => {
    sound.playTap();
    const nextIdx = (currentIndex + 1) % SCREENS.length;
    goToScreen(SCREENS[nextIdx].id);
  });

  // Keyboard shortcuts
  window.addEventListener("keydown", (e) => {
    if (e.target.tagName === "INPUT" || e.target.tagName === "TEXTAREA") return;
    if (e.key === "ArrowRight") btnNext.click();
    else if (e.key === "ArrowLeft") btnPrev.click();
    else if (e.key.toLowerCase() === "t") btnTheme.click();
    else if (e.key.toLowerCase() === "s") btnSync.click();
    else if (e.key.toLowerCase() === "x") btnXray.click();
    else if (e.key.toLowerCase() === "g") btnGuides.click();
    else if (e.key.toLowerCase() === "m") btnSound.click();
    else if (e.key.toLowerCase() === "r") btnReset.click();
  });

  // 3D Raycasting for Phone Hotspots & TRMNL Display
  const raycaster = new THREE.Raycaster();
  const pointer = new THREE.Vector2();

  function updateRaycast(clientX, clientY) {
    pointer.x = (clientX / window.innerWidth) * 2 - 1;
    pointer.y = -(clientY / window.innerHeight) * 2 + 1;
    raycaster.setFromCamera(pointer, studio.camera);

    const hits = raycaster.intersectObjects([phone.screenMesh, display.screenMesh], false);
    hoveredHotspot = null;
    hoveredDisplay = false;
    phone.setHoveredHotspot(-1);

    if (hits.length > 0) {
      const hit = hits[0];
      if (hit.object === phone.screenMesh && hit.uv) {
        const sx = hit.uv.x;
        const sy = 1.0 - hit.uv.y;
        const screen = SCREENS[currentIndex];
        const matchIdx = screen.hotspots.findIndex((h) => {
          const [x, y, w, hgt] = currentTheme === "dark" && h.uvDark ? h.uvDark : h.uv;
          return sx >= x && sx <= x + w && sy >= y && sy <= y + hgt;
        });

        if (matchIdx !== -1) {
          hoveredHotspot = screen.hotspots[matchIdx];
          phone.setHoveredHotspot(matchIdx);
          canvas.classList.add("is-hotspot-hover");
          canvas.classList.remove("is-display-hover");
          hoverPillText.textContent = hoveredHotspot.label;
          hoverPill.style.left = `${clientX}px`;
          hoverPill.style.top = `${clientY}px`;
          hoverPill.hidden = false;
          return;
        }
      } else if (hit.object === display.screenMesh) {
        hoveredDisplay = true;
        canvas.classList.remove("is-hotspot-hover");
        canvas.classList.add("is-display-hover");
        hoverPillText.textContent = "Click TRMNL display to cycle e-paper layout";
        hoverPill.style.left = `${clientX}px`;
        hoverPill.style.top = `${clientY}px`;
        hoverPill.hidden = false;
        return;
      }
    }

    canvas.classList.remove("is-hotspot-hover", "is-display-hover");
    hoverPill.hidden = true;
  }

  canvas.addEventListener("pointermove", (e) => {
    updateRaycast(e.clientX, e.clientY);
  });

  canvas.addEventListener("pointerdown", (e) => {
    pointerDownPos = { x: e.clientX, y: e.clientY };
  });

  canvas.addEventListener("pointerup", (e) => {
    const dist = Math.hypot(e.clientX - pointerDownPos.x, e.clientY - pointerDownPos.y);
    if (dist > 7) return; // User was orbiting, not tapping

    updateRaycast(e.clientX, e.clientY);
    if (hoveredHotspot) {
      handleHotspotActivation(hoveredHotspot);
    } else if (hoveredDisplay) {
      sound.playEpaperRefresh();
      const next = display.cycleLayout();
      updateDisplayLabel(next.id);
    }
  });

  // Optional clean-capture mode (?og=split-dark | split-light | cinema) used by
  // scripts/site/generate_og_images.py to render real WebGL frames for Open Graph cards.
  const params = new URLSearchParams(window.location.search);
  const ogMode = params.get("og");
  if (ogMode) {
    document.querySelectorAll(".topbar, .story-card, .chapter-rail, .hover-pill").forEach((el) => {
      el.style.display = "none";
    });
    const ogTheme = ogMode.includes("light") ? "light" : "dark";
    const meta = document.querySelector('meta[name="color-scheme"]');
    if (meta) meta.content = ogTheme;
    currentTheme = ogTheme;
    studio.applyTheme(ogTheme, true);
    phone.setShowHotspots(false);
    const ogScreen = params.get("screen") || "24";
    goToScreen(ogScreen, { animate: false, skipCamera: true });
    if (ogMode === "cinema") {
      studio.flyTo({ pos: [0.35, 1.45, 4.95], target: [0.15, -0.18, -0.05] }, true);
    } else {
      // Frame both devices cleanly in the right ~56% of the 1200x630 canvas with zero clipping
      studio.flyTo({ pos: [-1.45, 0.78, 6.55], target: [-1.35, -0.06, -0.05] }, true);
    }
  } else {
    goToScreen("01", { animate: false, skipCamera: true });
    studio.flyTo(CAMERA_PRESETS.dualDesk, true);
  }

  // Animation loop
  const clock = new THREE.Clock();
  const tmpWorld = new THREE.Vector3();

  function animate() {
    requestAnimationFrame(animate);
    const dt = Math.min(clock.getDelta(), 0.05);
    const elapsed = clock.elapsedTime;
    const reduced = reducedMotionQuery.matches;

    studio.update(dt);
    phone.update(dt, elapsed, reduced);
    display.update(dt, reduced);
    syncBeam.update(dt, reduced);

    // Update mid-air Gateway badge projection during active sync
    if (syncBeam.active) {
      syncBeam.getGatewayWorldPosition(tmpWorld);
      tmpWorld.y += 0.24;
      const p = projectToScreen(tmpWorld, studio.camera);
      gatewayBadge.hidden = !p.visible;
      gatewayBadge.style.left = `${p.x}px`;
      gatewayBadge.style.top = `${p.y}px`;
    } else if (!gatewayBadge.hidden) {
      gatewayBadge.hidden = true;
    }

    // Update Privacy X-Ray 3D callout anchors
    if (xrayActive) {
      xrayTags.forEach((tag) => {
        const key = tag.dataset.anchor;
        const anchor = phone.xrayAnchors[key];
        if (!anchor) return;
        anchor.getWorldPosition(tmpWorld);
        const p = projectToScreen(tmpWorld, studio.camera);
        tag.style.left = `${Math.max(110, Math.min(window.innerWidth - 110, p.x))}px`;
        tag.style.top = `${Math.max(96, Math.min(window.innerHeight - 96, p.y))}px`;
      });
    }

    studio.render();
  }

  animate();
}

init();
