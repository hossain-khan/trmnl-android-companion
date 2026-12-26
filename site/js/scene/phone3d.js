import * as THREE from "three";
import { RoundedBoxGeometry } from "three/addons/geometries/RoundedBoxGeometry.js";
import { SCREEN_CROP } from "../screens.js";

const PHONE_W = 1.24;
const PHONE_H = 2.46;
const PHONE_D = 0.115;

const SCREEN_W = 1.12;
const SCREEN_H = 2.26;

function createRoundedAlphaMask() {
  const w = 512;
  const h = 1024;
  const r = 56;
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

    // Subtle glass edge sheen
    float edge = smoothstep(0.0, 0.03, vUv.x) * smoothstep(1.0, 0.97, vUv.x);
    color *= mix(0.95, 1.0, edge);

    gl_FragColor = vec4(color, mask);
    #include <tonemapping_fragment>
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

    // 1. Matte Obsidian Aluminum Body
    this.bodyGroup = new THREE.Group();
    const chassisGeo = new RoundedBoxGeometry(PHONE_W, PHONE_H, PHONE_D, 5, 0.12);
    const chassisMat = new THREE.MeshStandardMaterial({
      color: 0x22201e,
      roughness: 0.36,
      metalness: 0.72,
    });
    const chassis = new THREE.Mesh(chassisGeo, chassisMat);
    chassis.castShadow = true;
    chassis.receiveShadow = true;
    this.bodyGroup.add(chassis);

    // Side power & volume buttons
    const btnMat = new THREE.MeshStandardMaterial({
      color: 0x3b3835,
      roughness: 0.28,
      metalness: 0.85,
    });
    const powerBtn = new THREE.Mesh(new RoundedBoxGeometry(0.025, 0.18, 0.035, 2, 0.008), btnMat);
    powerBtn.position.set(PHONE_W / 2 + 0.006, 0.34, 0);
    this.bodyGroup.add(powerBtn);

    const volBtn = new THREE.Mesh(new RoundedBoxGeometry(0.025, 0.34, 0.035, 2, 0.008), btnMat);
    volBtn.position.set(PHONE_W / 2 + 0.006, -0.02, 0);
    this.bodyGroup.add(volBtn);

    // Signature Pixel-style rear camera visor bar (visible when orbiting 360 deg!)
    const visorGeo = new RoundedBoxGeometry(PHONE_W - 0.16, 0.24, 0.055, 4, 0.06);
    const visorMat = new THREE.MeshStandardMaterial({
      color: 0x2c2a28,
      roughness: 0.24,
      metalness: 0.84,
    });
    const visor = new THREE.Mesh(visorGeo, visorMat);
    visor.position.set(0, 0.68, -PHONE_D / 2 - 0.018);
    visor.castShadow = true;
    this.bodyGroup.add(visor);

    const lensGeo = new THREE.CylinderGeometry(0.068, 0.068, 0.02, 24);
    const lensMat = new THREE.MeshStandardMaterial({
      color: 0x0b0c10,
      roughness: 0.08,
      metalness: 0.9,
    });
    [-0.26, 0.02].forEach((lx) => {
      const lens = new THREE.Mesh(lensGeo, lensMat);
      lens.rotation.x = Math.PI / 2;
      lens.position.set(lx, 0.68, -PHONE_D / 2 - 0.042);
      this.bodyGroup.add(lens);
    });

    const flashGeo = new THREE.CylinderGeometry(0.032, 0.032, 0.016, 18);
    const flashMat = new THREE.MeshStandardMaterial({
      color: 0xfff1d6,
      roughness: 0.2,
      metalness: 0.1,
    });
    const flash = new THREE.Mesh(flashGeo, flashMat);
    flash.rotation.x = Math.PI / 2;
    flash.position.set(0.32, 0.68, -PHONE_D / 2 - 0.042);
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
    });
    this.screenMesh = new THREE.Mesh(screenGeo, screenMat);
    this.screenMesh.name = "phone-screen";
    this.screenGroup.add(this.screenMesh);

    // Subtle specular glass overlay
    const glassMat = new THREE.MeshPhysicalMaterial({
      color: 0xffffff,
      roughness: 0.08,
      metalness: 0.0,
      transparent: true,
      opacity: 0.055,
      clearcoat: 1.0,
      clearcoatRoughness: 0.08,
      depthWrite: false,
    });
    const glassMesh = new THREE.Mesh(screenGeo, glassMat);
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
    this.rebuildHotspotMarkers(screen.hotspots);
  }

  rebuildHotspotMarkers(hotspots) {
    while (this.hotspotGroup.children.length > 0) {
      const child = this.hotspotGroup.children.pop();
      child.geometry?.dispose();
      child.material?.dispose();
    }
    this.hotspotMeshes = [];

    hotspots.forEach((h, idx) => {
      const [x, y, w, hgt] = h.uv;
      const cx = (x + w / 2 - 0.5) * SCREEN_W;
      const cy = (0.5 - (y + hgt / 2)) * SCREEN_H;

      // Subtle glowing Vermilion ring + center dot (kept compact so button text stays crisp)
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
      holder.userData.hovered = i === index;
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
    // Screen transition progress
    if (this.transitionProgress < 1) {
      this.transitionProgress = Math.min(1, this.transitionProgress + dt * (reducedMotion ? 8 : 4.2));
      this.screenUniforms.uMix.value = this.transitionProgress;
    }

    // Spring haptic recoil on tap
    const springK = 85;
    const damping = 11;
    const force = -springK * this.recoilAngle - damping * this.recoilVel;
    this.recoilVel += force * dt;
    this.recoilAngle += this.recoilVel * dt;

    // Gentle idle float (disabled in reduced motion)
    const floatY = reducedMotion ? 0 : Math.sin(elapsed * 1.15) * 0.022;
    this.group.position.y = -0.05 + floatY;
    this.group.rotation.x = this.recoilAngle;

    // Privacy X-Ray exploded layers
    this.xrayCurrent += (this.xrayTarget - this.xrayCurrent) * Math.min(1, dt * 6);
    this.bodyGroup.position.z = -0.26 * this.xrayCurrent;
    this.tinkPlane.position.z = PHONE_D / 2 + 0.002 + 0.16 * this.xrayCurrent;
    this.tinkMat.opacity = 0.42 * this.xrayCurrent;
    this.screenGroup.position.z = PHONE_D / 2 + 0.004 + 0.48 * this.xrayCurrent;

    // Animate hotspot guide rings
    if (this.showHotspots) {
      this.hotspotMeshes.forEach((holder, idx) => {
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
