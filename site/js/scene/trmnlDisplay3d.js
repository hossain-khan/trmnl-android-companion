import * as THREE from "three";
import { STLLoader } from "three/addons/loaders/STLLoader.js";
import { DISPLAY_LAYOUTS } from "../screens.js";

// Real TRMNL OG CAD enclosure dimensions from https://github.com/usetrmnl/mounts (MIT License):
// ENCLOSURE_FRONT + ENCLOSURE_BACK span 174.34 x 116.94 mm, front face at Z = +3.7 mm,
// EPD active window sits recessed at Z = +2.0 mm (~163.2 x 97.92 mm, exact 5:3 ratio).
const MM_SCALE = 2.68 / 174.34;
const SCREEN_W_MM = 165.0; // Slight 0.9 mm bleed behind the real front bezel lip
const SCREEN_H_MM = 99.0;  // Exact 5:3 (800x480) e-paper aspect ratio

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

    // Unlike the backlit OLED phone screen (which bypasses tone mapping for crisp 1:1 sRGB UI),
    // reflective e-paper keeps warm archival paperTint + ACES tone mapping so it reads like physical ink.
    outCol *= paperTint;

    gl_FragColor = vec4(outCol, 1.0);
    #include <tonemapping_fragment>
    #include <colorspace_fragment>
  }
`;

export class TrmnlDisplay3D {
  constructor(renderer) {
    this.group = new THREE.Group();
    this.group.position.set(1.42, -0.32, -0.18);
    this.group.rotation.y = -0.18;
    this.group.rotation.x = -0.14; // Resting desk-frame tilt

    this.maxAnisotropy = Math.min(renderer.capabilities.getMaxAnisotropy(), 16);
    this.loader = new THREE.TextureLoader();
    this.stlLoader = new STLLoader();
    this.textureCache = new Map();

    this.currentLayoutId = "combined";
    this.refreshProgress = 1.0;

    // Container scaled from CAD millimeters to Three.js world units
    this.cadGroup = new THREE.Group();
    this.cadGroup.scale.setScalar(MM_SCALE);
    this.group.add(this.cadGroup);

    // 1. Matte archival white enclosure material (matches TRMNL OG off-white plastic shell)
    const shellMat = new THREE.MeshStandardMaterial({
      color: 0xf4f1eb,
      roughness: 0.68,
      metalness: 0.03,
    });
    const backShellMat = new THREE.MeshStandardMaterial({
      color: 0xeeebe4,
      roughness: 0.72,
      metalness: 0.03,
    });
    const kickstandMat = new THREE.MeshStandardMaterial({
      color: 0xe6e1d8,
      roughness: 0.74,
      metalness: 0.04,
    });

    // Load real CAD STL parts: Front enclosure + Back enclosure + Hinged Kickstand
    const modelBase = "./assets/models/trmnl-og";
    this.stlLoader.load(`${modelBase}/ENCLOSURE_FRONT-2.4.stl`, (geo) => {
      geo.computeVertexNormals();
      const mesh = new THREE.Mesh(geo, shellMat);
      mesh.castShadow = true;
      mesh.receiveShadow = true;
      this.cadGroup.add(mesh);
    });

    this.stlLoader.load(`${modelBase}/ENCLOSURE_BACK-2.4.stl`, (geo) => {
      geo.computeVertexNormals();
      const mesh = new THREE.Mesh(geo, backShellMat);
      mesh.castShadow = true;
      mesh.receiveShadow = true;
      this.cadGroup.add(mesh);
    });

    this.stlLoader.load(`${modelBase}/KICKSTAND-2.4.stl`, (geo) => {
      geo.computeVertexNormals();
      // Hinge kickstand open around its top pin (Y = 12.97 mm, Z = -8.96 mm)
      geo.translate(0, -12.97, 8.96);
      const pivot = new THREE.Group();
      pivot.position.set(0, 12.97, -8.96);
      pivot.rotation.x = 0.46; // Open ~26 deg so it props the TRMNL OG on the desk
      const mesh = new THREE.Mesh(geo, kickstandMat);
      mesh.castShadow = true;
      mesh.receiveShadow = true;
      pivot.add(mesh);
      this.cadGroup.add(pivot);
    });

    // 2. E-Paper screen plane seated right at EPD.stl front face (Z = +2.05 mm)
    const placeholder = new THREE.DataTexture(new Uint8Array([242, 239, 233, 255]), 1, 1);
    placeholder.colorSpace = THREE.SRGBColorSpace;
    placeholder.needsUpdate = true;

    this.uniforms = {
      uPrevTex: { value: placeholder },
      uNextTex: { value: placeholder },
      uProgress: { value: 1.0 },
    };

    const screenGeo = new THREE.PlaneGeometry(SCREEN_W_MM, SCREEN_H_MM);
    const screenMat = new THREE.ShaderMaterial({
      uniforms: this.uniforms,
      vertexShader: EPAPER_VERT,
      fragmentShader: EPAPER_FRAG,
    });
    this.screenMesh = new THREE.Mesh(screenGeo, screenMat);
    this.screenMesh.position.set(0, 0, 2.05);
    this.screenMesh.name = "trmnl-display-screen";
    this.cadGroup.add(this.screenMesh);

    // Opaque backing plate right behind EPD so zero light leaks through the cutout
    const backing = new THREE.Mesh(
      new THREE.PlaneGeometry(SCREEN_W_MM + 4, SCREEN_H_MM + 4),
      new THREE.MeshStandardMaterial({ color: 0x2a2826, roughness: 0.9 })
    );
    backing.position.set(0, 0, 1.8);
    this.cadGroup.add(backing);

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
      const speed = reducedMotion ? 2.8 : 0.92;
      this.refreshProgress = Math.min(1.0, this.refreshProgress + dt * speed);
      this.uniforms.uProgress.value = this.refreshProgress;
    }
  }
}
