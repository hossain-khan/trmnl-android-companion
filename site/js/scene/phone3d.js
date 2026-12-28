import * as THREE from "three";
import { RoundedBoxGeometry } from "three/addons/geometries/RoundedBoxGeometry.js";
import { SCREEN_CROP } from "../screens.js";

// High-detail procedural Pixel Pro chassis tuned to hug our exact 1080x2176 (0.4963 aspect)
// cropped Pixel 11 Pro screenshots with zero image distortion and sleek uniform bezels.
const PHONE_W = 1.24;
const PHONE_H = 2.46;
const PHONE_D = 0.112;

const SCREEN_W = 1.12;
const SCREEN_H = 2.26; // 1.12 / 2.26 = 0.4956 -> 1:1 undistorted aspect ratio

function createRoundedRectShape(w, h, r) {
  const s = new THREE.Shape();
  const x = -w / 2;
  const y = -h / 2;
  s.moveTo(x + r, y);
  s.lineTo(x + w - r, y);
  s.quadraticCurveTo(x + w, y, x + w, y + r);
  s.lineTo(x + w, y + h - r);
  s.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
  s.lineTo(x + r, y + h);
  s.quadraticCurveTo(x, y + h, x, y + h - r);
  s.lineTo(x, y + r);
  s.quadraticCurveTo(x, y, x + r, y);
  return s;
}

function createRoundedAlphaMask() {
  const w = 512;
  const h = 1024;
  // Concentric with the outer rail corner radius (0.155) minus bezel inset (~0.045) -> ~0.11 world units
  const r = 50;
  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext("2d");
  ctx.fillStyle = "#000000";
  ctx.fillRect(0, 0, w, h);
  ctx.fillStyle = "#ffffff";
  ctx.beginPath();
  ctx.roundRect(0, 0, w, h, r);
  ctx.fill();
  const tex = new THREE.CanvasTexture(canvas);
  tex.minFilter = THREE.LinearFilter;
  tex.magFilter = THREE.LinearFilter;
  return tex;
}

const SCREEN_VERT = /* glsl */ `
  varying vec2 vUv;
  void main() {
    vUv = uv;
    gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
  }
`;

const SCREEN_FRAG = /* glsl */ `
  uniform sampler2D uPrevTex;
  uniform sampler2D uNextTex;
  uniform sampler2D uAlphaMask;
  uniform float uMix;
  uniform float uDir;
  uniform float uCropTop;
  uniform float uCropBottom;
  varying vec2 vUv;

  vec2 cropUv(vec2 uv) {
    float span = 1.0 - uCropTop - uCropBottom;
    return vec2(uv.x, uCropBottom + uv.y * span);
  }

  void main() {
    float mask = texture2D(uAlphaMask, vUv).r;
    if (mask < 0.08) discard;

    float t = smoothstep(0.0, 1.0, uMix);
    float slide = (1.0 - t) * 0.10 * uDir;

    vec2 prevUv = cropUv(vec2(clamp(vUv.x - t * 0.06 * uDir, 0.0, 1.0), vUv.y));
    vec2 nextUv = cropUv(vec2(clamp(vUv.x + slide, 0.0, 1.0), vUv.y));

    vec4 prevCol = texture2D(uPrevTex, prevUv);
    vec4 nextCol = texture2D(uNextTex, nextUv);
    vec3 color = mix(prevCol.rgb, nextCol.rgb, t);

    float edge = smoothstep(0.0, 0.025, vUv.x) * smoothstep(1.0, 0.975, vUv.x);
    color *= mix(0.96, 1.0, edge);

    // Keep 2D Android UI screenshots color-accurate: intentionally omit <tonemapping_fragment>
    // so ACES Filmic tone mapping does not lift charcoal ink or desaturate Warm Paper in Light Mode,
    // while keeping <colorspace_fragment> for linear-to-sRGB output encoding.
    gl_FragColor = vec4(color, mask);
    #include <colorspace_fragment>
  }
`;

export class Phone3D {
  constructor(renderer) {
    this.group = new THREE.Group();
    this.group.position.set(-1.12, -0.05, 0.16);
    this.group.rotation.y = 0.22;

    this.maxAnisotropy = Math.min(renderer.capabilities.getMaxAnisotropy(), 16);
    this.loader = new THREE.TextureLoader();
    this.textureCache = new Map();

    // Spring physics state
    this.recoilVel = 0;
    this.recoilAngle = 0;
    this.transitionProgress = 1;
    this.xrayTarget = 0;
    this.xrayCurrent = 0;

    // 1. High-detail sculpted Pixel Pro chassis
    this.bodyGroup = new THREE.Group();

    // Polished Light-Gray / Silver-Titanium mid-frame rail (pairs cleanly with the white TRMNL OG frame)
    const railShape = createRoundedRectShape(PHONE_W - 0.024, PHONE_H - 0.024, 0.155);
    const railGeo = new THREE.ExtrudeGeometry(railShape, {
      depth: PHONE_D - 0.028,
      bevelEnabled: true,
      bevelThickness: 0.014,
      bevelSize: 0.012,
      bevelSegments: 8,
      curveSegments: 28,
    });
    railGeo.center();
    const railMat = new THREE.MeshStandardMaterial({
      color: 0xc9ccd1,
      roughness: 0.17,
      metalness: 0.9,
    });
    const railMesh = new THREE.Mesh(railGeo, railMat);
    railMesh.castShadow = true;
    railMesh.receiveShadow = true;
    this.bodyGroup.add(railMesh);

    // Front obsidian glass bezel face
    const frontBezelShape = createRoundedRectShape(PHONE_W - 0.044, PHONE_H - 0.044, 0.145);
    const frontBezelGeo = new THREE.ShapeGeometry(frontBezelShape, 24);
    const frontBezelMat = new THREE.MeshPhysicalMaterial({
      color: 0x111110,
      roughness: 0.08,
      metalness: 0.05,
      clearcoat: 1.0,
      clearcoatRoughness: 0.06,
    });
    const frontBezel = new THREE.Mesh(frontBezelGeo, frontBezelMat);
    frontBezel.position.z = PHONE_D / 2 + 0.001;
    this.bodyGroup.add(frontBezel);

    // Matte Light-Gray frosted rear glass panel (complements the matte white TRMNL OG hardware)
    const backPanelGeo = new THREE.ShapeGeometry(frontBezelShape, 24);
    const backPanelMat = new THREE.MeshPhysicalMaterial({
      color: 0xc6c9cd,
      roughness: 0.48,
      metalness: 0.06,
      clearcoat: 0.22,
      clearcoatRoughness: 0.36,
    });
    const backPanel = new THREE.Mesh(backPanelGeo, backPanelMat);
    backPanel.rotation.y = Math.PI;
    backPanel.position.z = -PHONE_D / 2 - 0.001;
    this.bodyGroup.add(backPanel);

    // Subtle antenna band lines on top/bottom of side rails
    const bandMat = new THREE.MeshStandardMaterial({ color: 0x8b8f96, roughness: 0.48, metalness: 0.22 });
    [-0.92, 0.92].forEach((by) => {
      [-1, 1].forEach((side) => {
        const band = new THREE.Mesh(new THREE.BoxGeometry(0.006, 0.022, PHONE_D - 0.024), bandMat);
        band.position.set(side * (PHONE_W / 2 - 0.001), by, 0);
        this.bodyGroup.add(band);
      });
    });

    // Tactile side power & volume buttons (polished silver titanium)
    const btnMat = new THREE.MeshStandardMaterial({
      color: 0xd5d8dd,
      roughness: 0.15,
      metalness: 0.92,
    });
    const powerBtn = new THREE.Mesh(new RoundedBoxGeometry(0.022, 0.17, 0.032, 3, 0.008), btnMat);
    powerBtn.position.set(PHONE_W / 2 + 0.006, 0.38, 0);
    this.bodyGroup.add(powerBtn);

    const volBtn = new THREE.Mesh(new RoundedBoxGeometry(0.022, 0.34, 0.032, 3, 0.008), btnMat);
    volBtn.position.set(PHONE_W / 2 + 0.006, 0.02, 0);
    this.bodyGroup.add(volBtn);

    // Bottom USB-C port recess + speaker dots
    const portMat = new THREE.MeshStandardMaterial({ color: 0x0b0b0a, roughness: 0.8, metalness: 0.2 });
    const usbc = new THREE.Mesh(new RoundedBoxGeometry(0.14, 0.016, 0.036, 2, 0.006), portMat);
    usbc.position.set(0, -PHONE_H / 2 + 0.002, 0);
    this.bodyGroup.add(usbc);

    // Top earpiece slit on front bezel
    const earpiece = new THREE.Mesh(new RoundedBoxGeometry(0.18, 0.012, 0.006, 2, 0.004), portMat);
    earpiece.position.set(0, PHONE_H / 2 - 0.048, PHONE_D / 2 + 0.002);
    this.bodyGroup.add(earpiece);

    // Signature Pixel 11 Pro pill-shaped rear camera visor (wider, taller, thin champagne rim, flush glass)
    const visorY = 0.72;
    const visorShape = createRoundedRectShape(1.11, 0.36, 0.18);
    const visorGeo = new THREE.ExtrudeGeometry(visorShape, {
      depth: 0.052,
      bevelEnabled: true,
      bevelThickness: 0.012,
      bevelSize: 0.008,
      bevelSegments: 6,
      curveSegments: 32,
    });
    visorGeo.center();
    const visorMesh = new THREE.Mesh(visorGeo, railMat);
    visorMesh.position.set(0, visorY, -PHONE_D / 2 - 0.026);
    visorMesh.castShadow = true;
    this.bodyGroup.add(visorMesh);

    // Continuous flush glossy obsidian glass pill inlay leaving a razor-thin champagne-titanium rim
    const inlayShape = createRoundedRectShape(1.06, 0.312, 0.156);
    const inlayGeo = new THREE.ShapeGeometry(inlayShape, 32);
    const inlayMat = new THREE.MeshPhysicalMaterial({
      color: 0x0b0b0c,
      roughness: 0.05,
      metalness: 0.08,
      clearcoat: 1.0,
      clearcoatRoughness: 0.04,
    });
    const inlayMesh = new THREE.Mesh(inlayGeo, inlayMat);
    inlayMesh.rotation.y = Math.PI;
    inlayMesh.position.set(0, visorY, -PHONE_D / 2 - 0.0645);
    this.bodyGroup.add(inlayMesh);

    // Three flush under-glass camera optics (subtle dark barrels + sapphire-violet AR coating glint)
    // Looking at the back (-Z facing viewer): left is +X, right is -X (so flash sits on the right at -X)
    const barrelMat = new THREE.MeshStandardMaterial({ color: 0x15161a, roughness: 0.3, metalness: 0.5 });
    const glintMat = new THREE.MeshPhysicalMaterial({
      color: 0x1b284d,
      emissive: 0x131e3d,
      emissiveIntensity: 0.45,
      roughness: 0.06,
      metalness: 0.25,
      clearcoat: 1.0,
    });

    [
      { x: 0.30, r: 0.072, inner: 0.036 },  // Ultrawide (left)
      { x: 0.06, r: 0.082, inner: 0.044 },  // Main Wide (center, largest)
      { x: -0.15, r: 0.056, inner: 0.026 }, // Telephoto (center-right)
    ].forEach(({ x, r, inner }) => {
      const barrel = new THREE.Mesh(new THREE.CircleGeometry(r, 28), barrelMat);
      barrel.rotation.y = Math.PI;
      barrel.position.set(x, visorY, -PHONE_D / 2 - 0.0652);
      this.bodyGroup.add(barrel);

      const optic = new THREE.Mesh(new THREE.CircleGeometry(inner, 24), glintMat);
      optic.rotation.y = Math.PI;
      optic.position.set(x, visorY, -PHONE_D / 2 - 0.0656);
      this.bodyGroup.add(optic);

      // Tiny sapphire specular dot inside lens
      const spec = new THREE.Mesh(
        new THREE.CircleGeometry(inner * 0.28, 16),
        new THREE.MeshBasicMaterial({ color: 0x4f68a8 })
      );
      spec.rotation.y = Math.PI;
      spec.position.set(x + inner * 0.26, visorY + inner * 0.22, -PHONE_D / 2 - 0.066);
      this.bodyGroup.add(spec);
    });

    // Centered circular matte silver-white LED flash on the right side of the pill
    const flash = new THREE.Mesh(
      new THREE.CircleGeometry(0.052, 28),
      new THREE.MeshStandardMaterial({ color: 0xd8d9d6, roughness: 0.35, metalness: 0.08 })
    );
    flash.rotation.y = Math.PI;
    flash.position.set(-0.355, visorY, -PHONE_D / 2 - 0.0655);
    this.bodyGroup.add(flash);

    this.group.add(this.bodyGroup);

    // 2. Encrypted Tink Security Layer (revealed during Privacy X-Ray!)
    const tinkGeo = new THREE.PlaneGeometry(SCREEN_W * 0.94, SCREEN_H * 0.94);
    this.tinkMat = new THREE.MeshStandardMaterial({
      color: 0xf8654b,
      emissive: 0xf8654b,
      emissiveIntensity: 0.35,
      transparent: true,
      opacity: 0.0,
      wireframe: true,
    });
    this.tinkPlane = new THREE.Mesh(tinkGeo, this.tinkMat);
    this.tinkPlane.position.z = PHONE_D / 2 + 0.002;
    this.group.add(this.tinkPlane);

    // 3. Front Screen Layer (with custom rounded-corner transition shader)
    this.screenGroup = new THREE.Group();
    this.screenGroup.position.z = PHONE_D / 2 + 0.004;

    const placeholder = new THREE.DataTexture(new Uint8Array([242, 239, 233, 255]), 1, 1);
    placeholder.colorSpace = THREE.SRGBColorSpace;
    placeholder.needsUpdate = true;

    this.screenUniforms = {
      uPrevTex: { value: placeholder },
      uNextTex: { value: placeholder },
      uAlphaMask: { value: createRoundedAlphaMask() },
      uMix: { value: 1.0 },
      uDir: { value: 1.0 },
      uCropTop: { value: SCREEN_CROP.top },
      uCropBottom: { value: SCREEN_CROP.bottom },
    };

    const screenGeo = new THREE.PlaneGeometry(SCREEN_W, SCREEN_H);
    const screenMat = new THREE.ShaderMaterial({
      uniforms: this.screenUniforms,
      vertexShader: SCREEN_VERT,
      fragmentShader: SCREEN_FRAG,
      transparent: true,
      // Bypass renderer tone mapping so Light & Dark UI screenshots stay 1:1 true-to-pixel sRGB.
      toneMapped: false,
    });
    this.screenMesh = new THREE.Mesh(screenGeo, screenMat);
    this.screenMesh.name = "phone-screen";
    this.screenGroup.add(this.screenMesh);

    // Subtle specular Gorilla Glass overlay matching the rounded front glass silhouette.
    // Keep opacity/clearcoat/envMapIntensity restrained so Light Mode RoomEnvironment reflections
    // add only a faint grazing glint without washing out dark charcoal text on Warm Paper.
    const glassMat = new THREE.MeshPhysicalMaterial({
      color: 0xffffff,
      roughness: 0.08,
      metalness: 0.0,
      transparent: true,
      opacity: 0.018,
      clearcoat: 0.35,
      clearcoatRoughness: 0.1,
      envMapIntensity: 0.25,
      depthWrite: false,
    });
    const glassMesh = new THREE.Mesh(frontBezelGeo, glassMat);
    glassMesh.position.z = 0.002;
    this.screenGroup.add(glassMesh);

    // 4. Hotspot indicator markers (3D pulsing rings on the screen surface)
    this.hotspotGroup = new THREE.Group();
    this.hotspotGroup.position.z = 0.008;
    this.screenGroup.add(this.hotspotGroup);
    this.hotspotMeshes = [];
    this.showHotspots = true;

    this.group.add(this.screenGroup);

    // 5. Anchor points for Privacy X-Ray HTML callouts
    this.xrayAnchors = {
      raw: new THREE.Object3D(),
      tink: new THREE.Object3D(),
      https: new THREE.Object3D(),
      perms: new THREE.Object3D(),
    };
    this.xrayAnchors.raw.position.set(-0.92, 0.72, -0.04);
    this.xrayAnchors.tink.position.set(0.95, 0.35, 0.28);
    this.xrayAnchors.https.position.set(0.98, -0.35, 0.56);
    this.xrayAnchors.perms.position.set(-0.92, -0.78, 0.32);
    Object.values(this.xrayAnchors).forEach((a) => this.group.add(a));
  }

  loadTexture(theme, file) {
    const key = `${theme}/${file}`;
    if (this.textureCache.has(key)) {
      return Promise.resolve(this.textureCache.get(key));
    }
    return new Promise((resolve) => {
      this.loader.load(
        `./assets/screens/${theme}/${file}`,
        (tex) => {
          tex.colorSpace = THREE.SRGBColorSpace;
          tex.anisotropy = this.maxAnisotropy;
          tex.minFilter = THREE.LinearMipmapLinearFilter;
          tex.magFilter = THREE.LinearFilter;
          this.textureCache.set(key, tex);
          resolve(tex);
        },
        undefined,
        () => resolve(this.screenUniforms.uNextTex.value)
      );
    });
  }

  async setScreen(theme, screen, direction = 1, animate = true) {
    const tex = await this.loadTexture(theme, screen.file);
    this.screenUniforms.uPrevTex.value = this.screenUniforms.uNextTex.value;
    this.screenUniforms.uNextTex.value = tex;
    this.screenUniforms.uDir.value = direction;
    this.transitionProgress = animate ? 0 : 1;
    this.screenUniforms.uMix.value = this.transitionProgress;
    this.rebuildHotspotMarkers(screen.hotspots, theme);
  }

  rebuildHotspotMarkers(hotspots, theme = "dark") {
    while (this.hotspotGroup.children.length > 0) {
      const child = this.hotspotGroup.children.pop();
      child.geometry?.dispose();
      child.material?.dispose();
    }
    this.hotspotMeshes = [];

    hotspots.forEach((h, idx) => {
      if (h.hideMarker) {
        this.hotspotMeshes.push(null);
        return;
      }
      // Allow optional per-theme uvDark override when Light/Dark captures differ by a transient banner or scroll offset.
      const [x, y, w, hgt] = theme === "dark" && h.uvDark ? h.uvDark : h.uv;
      const cx = (x + w / 2 - 0.5) * SCREEN_W;
      const cy = (0.5 - (y + hgt / 2)) * SCREEN_H;

      const ringGeo = new THREE.RingGeometry(0.026, 0.04, 28);
      const ringMat = new THREE.MeshBasicMaterial({
        color: 0xf8654b,
        transparent: true,
        opacity: 0.58,
        side: THREE.DoubleSide,
        depthWrite: false,
      });
      const ring = new THREE.Mesh(ringGeo, ringMat);
      ring.position.set(cx, cy, 0.001);

      const dotGeo = new THREE.CircleGeometry(0.014, 20);
      const dotMat = new THREE.MeshBasicMaterial({
        color: 0xf8654b,
        transparent: true,
        opacity: 0.78,
        depthWrite: false,
      });
      const dot = new THREE.Mesh(dotGeo, dotMat);
      dot.position.set(cx, cy, 0.002);

      const holder = new THREE.Group();
      holder.add(ring);
      holder.add(dot);
      holder.userData = { index: idx, ring, dot, baseScale: 1 };
      this.hotspotGroup.add(holder);
      this.hotspotMeshes.push(holder);
    });
    this.hotspotGroup.visible = this.showHotspots;
  }

  setShowHotspots(visible) {
    this.showHotspots = visible;
    this.hotspotGroup.visible = visible;
  }

  setHoveredHotspot(index) {
    this.hotspotMeshes.forEach((holder, i) => {
      if (holder) holder.userData.hovered = i === index;
    });
  }

  triggerTapRecoil() {
    this.recoilVel = -1.65;
  }

  setXrayMode(enabled) {
    this.xrayTarget = enabled ? 1 : 0;
  }

  getTopEdgeWorldPosition(out = new THREE.Vector3()) {
    out.set(0.32, 0.58, 0.08);
    return this.group.localToWorld(out);
  }

  update(dt, elapsed, reducedMotion) {
    if (this.transitionProgress < 1) {
      this.transitionProgress = Math.min(1, this.transitionProgress + dt * (reducedMotion ? 8 : 4.2));
      this.screenUniforms.uMix.value = this.transitionProgress;
    }

    const springK = 85;
    const damping = 11;
    const force = -springK * this.recoilAngle - damping * this.recoilVel;
    this.recoilVel += force * dt;
    this.recoilAngle += this.recoilVel * dt;

    const floatY = reducedMotion ? 0 : Math.sin(elapsed * 1.15) * 0.022;
    this.group.position.y = -0.05 + floatY;
    this.group.rotation.x = this.recoilAngle;

    this.xrayCurrent += (this.xrayTarget - this.xrayCurrent) * Math.min(1, dt * 6);
    this.bodyGroup.position.z = -0.26 * this.xrayCurrent;
    this.tinkPlane.position.z = PHONE_D / 2 + 0.002 + 0.16 * this.xrayCurrent;
    this.tinkMat.opacity = 0.42 * this.xrayCurrent;
    this.screenGroup.position.z = PHONE_D / 2 + 0.004 + 0.48 * this.xrayCurrent;

    if (this.showHotspots) {
      this.hotspotMeshes.forEach((holder, idx) => {
        if (!holder) return;
        const hovered = holder.userData.hovered;
        const pulse = reducedMotion
          ? 1.0
          : 1.0 + 0.24 * Math.sin(elapsed * 3.4 + idx * 0.9);
        const s = hovered ? 1.42 : pulse;
        holder.userData.ring.scale.setScalar(s);
        holder.userData.ring.material.opacity = hovered ? 0.96 : 0.42 + 0.32 * (1.24 - pulse);
        holder.userData.dot.scale.setScalar(hovered ? 1.25 : 1.0);
      });
    }
  }
}
