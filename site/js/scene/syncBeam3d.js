import * as THREE from "three";

const PACKET_COUNT = 14;

export class SyncBeam3D {
  constructor() {
    this.group = new THREE.Group();
    this.active = false;
    this.elapsed = 0;
    this.duration = 1.65;
    this.arrivalTriggered = false;
    this.onArrive = null;

    this.curve = null;
    this.midPoint = new THREE.Vector3(0.15, 0.92, 0.32);

    // Subtle dashed-feel arc guide tube
    this.arcMat = new THREE.MeshBasicMaterial({
      color: 0xf8654b,
      transparent: true,
      opacity: 0,
      depthWrite: false,
    });
    this.arcMesh = null;

    // 1-bit pixel-cube data packets traveling along the Bezier arc
    const cubeGeo = new THREE.BoxGeometry(0.058, 0.058, 0.058);
    this.packets = [];
    for (let i = 0; i < PACKET_COUNT; i++) {
      const mat = new THREE.MeshStandardMaterial({
        color: 0xf8654b,
        emissive: 0xf8654b,
        emissiveIntensity: 0.95,
        roughness: 0.25,
        transparent: true,
        opacity: 0,
      });
      const mesh = new THREE.Mesh(cubeGeo, mat);
      mesh.visible = false;
      this.group.add(mesh);
      this.packets.push(mesh);
    }

    // Minimalist glowing Gateway sphere at apex
    const nodeGeo = new THREE.OctahedronGeometry(0.095, 1);
    this.nodeMat = new THREE.MeshStandardMaterial({
      color: 0xf8654b,
      emissive: 0xf8654b,
      emissiveIntensity: 0.65,
      roughness: 0.2,
      metalness: 0.2,
      transparent: true,
      opacity: 0,
    });
    this.gatewayNode = new THREE.Mesh(nodeGeo, this.nodeMat);
    this.gatewayNode.visible = false;
    this.group.add(this.gatewayNode);
  }

  trigger(startPos, endPos, onArrive) {
    this.active = true;
    this.elapsed = 0;
    this.arrivalTriggered = false;
    this.onArrive = onArrive;

    const mid = startPos.clone().lerp(endPos, 0.5);
    mid.y += 0.85;
    mid.z += 0.36;
    this.midPoint.copy(mid);

    this.curve = new THREE.CatmullRomCurve3([startPos.clone(), mid, endPos.clone()]);

    if (this.arcMesh) {
      this.group.remove(this.arcMesh);
      this.arcMesh.geometry.dispose();
    }
    const tubeGeo = new THREE.TubeGeometry(this.curve, 48, 0.008, 8, false);
    this.arcMesh = new THREE.Mesh(tubeGeo, this.arcMat);
    this.group.add(this.arcMesh);

    this.gatewayNode.position.copy(mid);
    this.gatewayNode.visible = true;
    this.packets.forEach((p) => {
      p.visible = true;
    });
  }

  getGatewayWorldPosition(out = new THREE.Vector3()) {
    return out.copy(this.midPoint);
  }

  update(dt, reducedMotion) {
    if (!this.active || !this.curve) return;

    this.elapsed += dt * (reducedMotion ? 1.8 : 1.0);
    const p = Math.min(1, this.elapsed / this.duration);

    // Fade arc in then out smoothly
    const arcAlpha = p < 0.15 ? p / 0.15 : p > 0.8 ? (1 - p) / 0.2 : 1;
    this.arcMat.opacity = 0.28 * arcAlpha;

    // Gateway node pulse
    this.nodeMat.opacity = 0.88 * arcAlpha;
    this.gatewayNode.rotation.y += dt * 2.2;
    const nodeScale = 1 + 0.18 * Math.sin(p * Math.PI * 3);
    this.gatewayNode.scale.setScalar(nodeScale);

    // Animate staggered 1-bit pixel packets
    this.packets.forEach((mesh, idx) => {
      const delay = (idx / PACKET_COUNT) * 0.42;
      const localT = (p - delay) / 0.58;
      if (localT >= 0 && localT <= 1) {
        mesh.visible = true;
        this.curve.getPointAt(localT, mesh.position);
        mesh.rotation.x += dt * 4;
        mesh.rotation.y += dt * 5;
        const fade = Math.sin(localT * Math.PI);
        mesh.material.opacity = fade * 0.96;
        mesh.scale.setScalar(0.65 + 0.55 * fade);
      } else {
        mesh.visible = false;
      }
    });

    // Trigger TRMNL e-paper refresh when leading packets arrive
    if (!this.arrivalTriggered && p >= 0.56) {
      this.arrivalTriggered = true;
      if (this.onArrive) this.onArrive();
    }

    if (p >= 1) {
      this.active = false;
      this.arcMat.opacity = 0;
      this.gatewayNode.visible = false;
      this.packets.forEach((m) => {
        m.visible = false;
      });
    }
  }
}
