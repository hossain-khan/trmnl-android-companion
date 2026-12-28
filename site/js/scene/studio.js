import * as THREE from "three";
import { OrbitControls } from "three/addons/controls/OrbitControls.js";
import { RoomEnvironment } from "three/addons/environments/RoomEnvironment.js";

function createDeskGridTexture(isDark) {
  const size = 512;
  const canvas = document.createElement("canvas");
  canvas.width = size;
  canvas.height = size;
  const ctx = canvas.getContext("2d");

  // Warm drafting-mat stone in Light Mode so the white TRMNL OG frame pops cleanly
  ctx.fillStyle = isDark ? "#1a1918" : "#dcd6ca";
  ctx.fillRect(0, 0, size, size);

  // Minor graph-paper subdivisions (every 32px)
  const minor = 32;
  ctx.strokeStyle = isDark ? "rgba(239, 235, 228, 0.035)" : "rgba(34, 32, 30, 0.065)";
  ctx.lineWidth = 1;
  for (let i = 0; i <= size; i += minor) {
    ctx.beginPath();
    ctx.moveTo(i, 0);
    ctx.lineTo(i, size);
    ctx.stroke();

    ctx.beginPath();
    ctx.moveTo(0, i);
    ctx.lineTo(size, i);
    ctx.stroke();
  }

  // Major architectural grid lines (every 128px) so the 3D perspective plane reads immediately
  const major = 128;
  ctx.strokeStyle = isDark ? "rgba(239, 235, 228, 0.095)" : "rgba(34, 32, 30, 0.16)";
  ctx.lineWidth = 1.5;
  for (let i = 0; i <= size; i += major) {
    ctx.beginPath();
    ctx.moveTo(i, 0);
    ctx.lineTo(i, size);
    ctx.stroke();

    ctx.beginPath();
    ctx.moveTo(0, i);
    ctx.lineTo(size, i);
    ctx.stroke();
  }

  // Drafting-board crosshair (+) marks and Vermilion accent dots at major intersections
  for (let x = 0; x <= size; x += major) {
    for (let y = 0; y <= size; y += major) {
      ctx.strokeStyle = isDark ? "rgba(239, 235, 228, 0.22)" : "rgba(34, 32, 30, 0.28)";
      ctx.lineWidth = 1.5;
      ctx.beginPath();
      ctx.moveTo(x - 6, y);
      ctx.lineTo(x + 6, y);
      ctx.moveTo(x, y - 6);
      ctx.lineTo(x, y + 6);
      ctx.stroke();

      if ((x / major + y / major) % 2 === 0) {
        ctx.fillStyle = isDark ? "rgba(248, 101, 75, 0.34)" : "rgba(224, 91, 68, 0.36)";
        ctx.beginPath();
        ctx.arc(x, y, 2.5, 0, Math.PI * 2);
        ctx.fill();
      }
    }
  }

  const tex = new THREE.CanvasTexture(canvas);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(14, 14);
  tex.colorSpace = THREE.SRGBColorSpace;
  tex.anisotropy = 8;
  return tex;
}

export class StudioScene {
  constructor(canvas, initialTheme) {
    this.canvas = canvas;
    this.scene = new THREE.Scene();

    this.renderer = new THREE.WebGLRenderer({
      canvas,
      antialias: true,
      powerPreference: "high-performance",
    });
    this.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    this.renderer.setSize(window.innerWidth, window.innerHeight);
    this.renderer.shadowMap.enabled = true;
    this.renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    // ACES Filmic tone mapping shapes 3D metals, shadows, and studio lighting; 2D phone UI
    // screenshots opt out via toneMapped: false in phone3d.js to preserve crisp Light Mode ink.
    this.renderer.toneMapping = THREE.ACESFilmicToneMapping;
    this.renderer.toneMappingExposure = 1.04;
    this.renderer.outputColorSpace = THREE.SRGBColorSpace;

    // Soft studio IBL environment map so brushed titanium, glass, and lenses reflect realistic softboxes
    // (lower intensity in Dark Mode prevents over-bright reflections on obsidian surfaces).
    const pmrem = new THREE.PMREMGenerator(this.renderer);
    this.scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
    this.scene.environmentIntensity = initialTheme === "dark" ? 0.55 : 0.85;
    pmrem.dispose();

    this.camera = new THREE.PerspectiveCamera(
      36,
      window.innerWidth / window.innerHeight,
      0.1,
      60
    );
    this.camera.position.set(0.25, 0.55, 5.45);

    this.controls = new OrbitControls(this.camera, canvas);
    this.controls.enableDamping = true;
    this.controls.dampingFactor = 0.065;
    this.controls.enablePan = false;
    this.controls.minDistance = 2.6;
    this.controls.maxDistance = 9.2;
    this.controls.minPolarAngle = 0.45;
    this.controls.maxPolarAngle = Math.PI * 0.495;
    this.controls.target.set(0.35, -0.02, 0);

    // Camera flight state
    this.flightActive = false;
    this.flightGoalPos = new THREE.Vector3();
    this.flightGoalTarget = new THREE.Vector3();
    this.controls.addEventListener("start", () => {
      this.flightActive = false;
    });

    // Desk plane
    this.lightGridTex = createDeskGridTexture(false);
    this.darkGridTex = createDeskGridTexture(true);

    const deskGeo = new THREE.PlaneGeometry(34, 34);
    this.deskMat = new THREE.MeshStandardMaterial({
      map: initialTheme === "dark" ? this.darkGridTex : this.lightGridTex,
      roughness: 0.92,
      metalness: 0.02,
    });
    this.desk = new THREE.Mesh(deskGeo, this.deskMat);
    this.desk.rotation.x = -Math.PI / 2;
    this.desk.position.y = -1.32;
    this.desk.receiveShadow = true;
    this.scene.add(this.desk);

    // Soft studio lighting rig
    this.ambient = new THREE.HemisphereLight(0xfff9f2, 0xd9d2c5, 1.05);
    this.scene.add(this.ambient);

    this.keyLight = new THREE.DirectionalLight(0xfff7ee, 1.35);
    this.keyLight.position.set(4.5, 7.2, 5.8);
    this.keyLight.castShadow = true;
    this.keyLight.shadow.mapSize.set(2048, 2048);
    this.keyLight.shadow.camera.near = 1;
    this.keyLight.shadow.camera.far = 22;
    this.keyLight.shadow.camera.left = -5.5;
    this.keyLight.shadow.camera.right = 5.5;
    this.keyLight.shadow.camera.top = 5.5;
    this.keyLight.shadow.camera.bottom = -5.5;
    this.keyLight.shadow.bias = -0.0005;
    this.scene.add(this.keyLight);

    this.rimLight = new THREE.DirectionalLight(0xf8654b, 0.35);
    this.rimLight.position.set(-5.2, 3.4, -4.5);
    this.scene.add(this.rimLight);

    this.fillLight = new THREE.PointLight(0xffe9dc, 0.45, 16);
    this.fillLight.position.set(-2.5, 2.2, 3.8);
    this.scene.add(this.fillLight);

    this.bgColor = new THREE.Color();
    this.targetBgColor = new THREE.Color();
    this.scene.background = this.bgColor;
    this.scene.fog = new THREE.Fog(this.bgColor, 10, 22);

    this.applyTheme(initialTheme, true);

    window.addEventListener("resize", () => this.onResize());
  }

  applyTheme(theme, immediate = false) {
    const isDark = theme === "dark";
    // Slightly warmer stone-paper sky in Light Mode so the white TRMNL OG bezel stands out clearly
    this.targetBgColor.set(isDark ? 0x161615 : 0xe5dfd4);
    if (immediate) {
      this.bgColor.copy(this.targetBgColor);
      this.scene.fog.color.copy(this.targetBgColor);
    }

    this.deskMat.map = isDark ? this.darkGridTex : this.lightGridTex;
    this.deskMat.needsUpdate = true;

    this.ambient.color.set(isDark ? 0x3b3632 : 0xfff8f0);
    this.ambient.groundColor.set(isDark ? 0x121110 : 0xcbc3b6);
    this.ambient.intensity = isDark ? 0.72 : 0.84;

    this.keyLight.color.set(isDark ? 0xffdfc8 : 0xfff7ee);
    this.keyLight.intensity = isDark ? 1.15 : 1.48;

    this.rimLight.intensity = isDark ? 0.72 : 0.32;
    this.fillLight.intensity = isDark ? 0.65 : 0.34;
    this.scene.environmentIntensity = isDark ? 0.55 : 0.82;
  }

  flyTo(preset, instant = false) {
    const isMobile = window.innerWidth < 900;
    const aspect = window.innerWidth / Math.max(1, window.innerHeight);
    if (isMobile) {
      // On narrow portrait mobile viewports, center on the phone (x = -1.12) for clarity
      const focusX = preset === undefined ? -1.12 : preset.target[0] > 0.5 ? 1.42 : -1.12;
      const dist = Math.max(4.6, 2.35 / Math.max(0.38, aspect));
      this.flightGoalPos.set(focusX, 0.18, dist);
      this.flightGoalTarget.set(focusX, -0.35, 0);
    } else {
      this.flightGoalPos.set(preset.pos[0], preset.pos[1], preset.pos[2]);
      this.flightGoalTarget.set(preset.target[0], preset.target[1], preset.target[2]);
    }
    if (instant) {
      this.camera.position.copy(this.flightGoalPos);
      this.controls.target.copy(this.flightGoalTarget);
      this.flightActive = false;
    } else {
      this.flightActive = true;
    }
  }

  update(dt) {
    // Smooth background color transition
    this.bgColor.lerp(this.targetBgColor, Math.min(1, dt * 6));
    this.scene.fog.color.copy(this.bgColor);

    if (this.flightActive) {
      const k = Math.min(1, dt * 4.5);
      this.camera.position.lerp(this.flightGoalPos, k);
      this.controls.target.lerp(this.flightGoalTarget, k);
      if (
        this.camera.position.distanceTo(this.flightGoalPos) < 0.015 &&
        this.controls.target.distanceTo(this.flightGoalTarget) < 0.015
      ) {
        this.flightActive = false;
      }
    }

    this.controls.update();
  }

  render() {
    this.renderer.render(this.scene, this.camera);
  }

  onResize() {
    this.camera.aspect = window.innerWidth / window.innerHeight;
    this.camera.updateProjectionMatrix();
    this.renderer.setSize(window.innerWidth, window.innerHeight);
  }
}
