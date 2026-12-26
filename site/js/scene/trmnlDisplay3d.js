import * as THREE from "three";
import { RoundedBoxGeometry } from "three/addons/geometries/RoundedBoxGeometry.js";
import { DISPLAY_LAYOUTS } from "../screens.js";

const FRAME_W = 2.66;
const FRAME_H = 1.78;
const FRAME_D = 0.13;
const SCREEN_W = 2.30;
const SCREEN_H = 1.38; // exact 5:3 (800x480) e-paper ratio

const EPAPER_VERT = /* glsl */ `
  varying vec2 vUv;
  void main() {
    vUv = uv;
    gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
  }
`;

// Authentic 1-bit Bayer-dithered e-paper refresh shader (single gentle flash + horizontal dither sweep)
const EPAPER_FRAG = /* glsl */ `
  uniform sampler2D uPrevTex;
  uniform sampler2D uNextTex;
  uniform float uProgress;
  varying vec2 vUv;

  float bayer4(vec2 p) {
    vec2 c = floor(mod(p, 4.0));
    int x = int(c.x);
    int y = int(c.y);
    int idx = x + y * 4;
    if (idx == 0) return 0.0 / 16.0;
    if (idx == 1) return 8.0 / 16.0;
    if (idx == 2) return 2.0 / 16.0;
    if (idx == 3) return 10.0 / 16.0;
    if (idx == 4) return 12.0 / 16.0;
    if (idx == 5) return 4.0 / 16.0;
    if (idx == 6) return 14.0 / 16.0;
    if (idx == 7) return 6.0 / 16.0;
    if (idx == 8) return 3.0 / 16.0;
    if (idx == 9) return 11.0 / 16.0;
    if (idx == 10) return 1.0 / 16.0;
    if (idx == 11) return 9.0 / 16.0;
    if (idx == 12) return 15.0 / 16.0;
    if (idx == 13) return 7.0 / 16.0;
    if (idx == 14) return 13.0 / 16.0;
    return 5.0 / 16.0;
  }

  void main() {
    vec3 prevCol = texture2D(uPrevTex, vUv).rgb;
    vec3 nextCol = texture2D(uNextTex, vUv).rgb;
    vec3 paperTint = vec3(0.955, 0.945, 0.922);

    vec3 outCol = nextCol;
    if (uProgress < 1.0) {
      float sweep = smoothstep(0.14, 0.90, uProgress);
      float bandEdge = sweep * 1.25 - 0.125;
      float dist = vUv.x - bandEdge;
      float threshold = bayer4(vUv * vec2(160.0, 96.0));

      // Gentle single dark invert band moving left-to-right (well under 3 flashes/sec)
      if (dist > -0.10 && dist < 0.08) {
        float strength = 1.0 - abs(dist + 0.01) / 0.09;
        float dither = step(threshold, strength * 0.92);
        vec3 inverted = vec3(1.0) - mix(prevCol, nextCol, 0.5);
        outCol = mix(nextCol, inverted * 0.32, dither);
      } else if (dist >= 0.08) {
        outCol = prevCol;
      } else {
        outCol = nextCol;
      }
    }

    // Subtle warm e-paper substrate tint
    outCol *= paperTint;

    gl_FragColor = vec4(outCol, 1.0);
    #include <tonemapping_fragment>
    #include <colorspace_fragment>
  }
`;

export class TrmnlDisplay3D {
  constructor(renderer) {
    this.group = new THREE.Group();
    this.group.position.set(1.42, -0.28, -0.18);
    this.group.rotation.y = -0.18;
    this.group.rotation.x = -0.14; // Resting desk-frame tilt

    this.maxAnisotropy = Math.min(renderer.capabilities.getMaxAnisotropy(), 16);
    this.loader = new THREE.TextureLoader();
    this.textureCache = new Map();

    this.currentLayoutId = "combined";
    this.refreshProgress = 1.0;

    // 1. Matte archival white TRMNL OG outer bezel
    const outerGeo = new RoundedBoxGeometry(FRAME_W, FRAME_H, FRAME_D, 4, 0.075);
    const outerMat = new THREE.MeshStandardMaterial({
      color: 0xf4f1eb,
      roughness: 0.72,
      metalness: 0.04,
    });
    this.frameMesh = new THREE.Mesh(outerGeo, outerMat);
    this.frameMesh.castShadow = true;
    this.frameMesh.receiveShadow = true;
    this.group.add(this.frameMesh);

    // Recessed inner bevel lip
    const innerLipGeo = new THREE.PlaneGeometry(SCREEN_W + 0.05, SCREEN_H + 0.05);
    const innerLipMat = new THREE.MeshStandardMaterial({
      color: 0xd8d3c9,
      roughness: 0.9,
      metalness: 0.0,
    });
    const innerLip = new THREE.Mesh(innerLipGeo, innerLipMat);
    innerLip.position.z = FRAME_D / 2 + 0.001;
    this.group.add(innerLip);

    // Subtle rear kickstand
    const standGeo = new RoundedBoxGeometry(0.44, 1.12, 0.05, 2, 0.015);
    const standMat = new THREE.MeshStandardMaterial({
      color: 0xe2ddd4,
      roughness: 0.78,
      metalness: 0.04,
    });
    const stand = new THREE.Mesh(standGeo, standMat);
    stand.position.set(0, -0.26, -0.34);
    stand.rotation.x = 0.42;
    stand.castShadow = true;
    this.group.add(stand);

    // 2. E-Paper screen plane with custom 1-bit Bayer refresh shader
    const placeholder = new THREE.DataTexture(new Uint8Array([242, 239, 233, 255]), 1, 1);
    placeholder.colorSpace = THREE.SRGBColorSpace;
    placeholder.needsUpdate = true;

    this.uniforms = {
      uPrevTex: { value: placeholder },
      uNextTex: { value: placeholder },
      uProgress: { value: 1.0 },
    };

    const screenGeo = new THREE.PlaneGeometry(SCREEN_W, SCREEN_H);
    const screenMat = new THREE.ShaderMaterial({
      uniforms: this.uniforms,
      vertexShader: EPAPER_VERT,
      fragmentShader: EPAPER_FRAG,
    });
    this.screenMesh = new THREE.Mesh(screenGeo, screenMat);
    this.screenMesh.position.z = FRAME_D / 2 + 0.004;
    this.screenMesh.name = "trmnl-display-screen";
    this.group.add(this.screenMesh);

    // Load initial layout
    this.setLayout("combined", false);
  }

  loadLayoutTexture(layoutId) {
    const layout = DISPLAY_LAYOUTS.find((l) => l.id === layoutId) || DISPLAY_LAYOUTS[0];
    if (this.textureCache.has(layout.id)) {
      return Promise.resolve(this.textureCache.get(layout.id));
    }
    return new Promise((resolve) => {
      this.loader.load(
        `./assets/displays/${layout.file}`,
        (tex) => {
          tex.colorSpace = THREE.SRGBColorSpace;
          tex.anisotropy = this.maxAnisotropy;
          tex.minFilter = THREE.LinearMipmapLinearFilter;
          tex.magFilter = THREE.LinearFilter;
          this.textureCache.set(layout.id, tex);
          resolve(tex);
        },
        undefined,
        () => resolve(this.uniforms.uNextTex.value)
      );
    });
  }

  async setLayout(layoutId, animateRefresh = true) {
    this.currentLayoutId = layoutId;
    const tex = await this.loadLayoutTexture(layoutId);
    this.uniforms.uPrevTex.value = this.uniforms.uNextTex.value;
    this.uniforms.uNextTex.value = tex;
    this.refreshProgress = animateRefresh ? 0.0 : 1.0;
    this.uniforms.uProgress.value = this.refreshProgress;
  }

  cycleLayout() {
    const idx = DISPLAY_LAYOUTS.findIndex((l) => l.id === this.currentLayoutId);
    const next = DISPLAY_LAYOUTS[(idx + 1) % DISPLAY_LAYOUTS.length];
    this.setLayout(next.id, true);
    return next;
  }

  triggerRefresh() {
    this.uniforms.uPrevTex.value = this.uniforms.uNextTex.value;
    this.refreshProgress = 0.0;
    this.uniforms.uProgress.value = 0.0;
  }

  getTargetWorldPosition(out = new THREE.Vector3()) {
    out.set(-0.92, 0.15, 0.09);
    return this.group.localToWorld(out);
  }

  update(dt, reducedMotion) {
    if (this.refreshProgress < 1.0) {
      const speed = reducedMotion ? 2.8 : 0.92; // ~1.08s tactile e-paper sweep
      this.refreshProgress = Math.min(1.0, this.refreshProgress + dt * speed);
      this.uniforms.uProgress.value = this.refreshProgress;
    }
  }
}
