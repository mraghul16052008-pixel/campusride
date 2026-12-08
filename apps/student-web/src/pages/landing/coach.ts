import * as THREE from 'three';

export function buildCoach(): THREE.Group {
  const coach = new THREE.Group();
  coach.name = 'CampusShuttleCoach';

  const whiteMat = new THREE.MeshStandardMaterial({ color: 0xf4f6f9, roughness: 0.35, metalness: 0.08 });
  const cobaltMat = new THREE.MeshStandardMaterial({ color: 0x1b4fd8, roughness: 0.35, metalness: 0.15 });
  const trimMat = new THREE.MeshStandardMaterial({ color: 0x202630, roughness: 0.72, metalness: 0.12 });
  const glassMat = new THREE.MeshStandardMaterial({ color: 0x121d2b, roughness: 0.14, metalness: 0.25 });
  const tireMat = new THREE.MeshStandardMaterial({ color: 0x1a1d22, roughness: 0.88, metalness: 0.05 });
  const alloyMat = new THREE.MeshStandardMaterial({ color: 0xcbd2dc, roughness: 0.32, metalness: 0.72 });
  const headMat = new THREE.MeshStandardMaterial({
    color: 0xfff6dc,
    emissive: 0xffe4a0,
    emissiveIntensity: 0.65,
    roughness: 0.2,
  });
  const tailMat = new THREE.MeshStandardMaterial({
    color: 0xd92121,
    emissive: 0x7c0b0b,
    emissiveIntensity: 0.7,
    roughness: 0.25,
  });

  const addBox = (
    w: number,
    h: number,
    d: number,
    x: number,
    y: number,
    z: number,
    mat: THREE.Material,
    rz = 0,
  ): void => {
    const mesh = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), mat);
    mesh.position.set(x, y, z);
    if (rz !== 0) mesh.rotation.z = rz;
    coach.add(mesh);
  };

  // Closed extruded body shell: outer bounds x[-1.36, 1.37], y[0.24, 1.44], z[-0.53, 0.53]
  const shellShape = new THREE.Shape();
  shellShape.moveTo(-1.335, 0.265);
  for (const cx of [-0.82, 0.82]) {
    shellShape.lineTo(cx - 0.275, 0.265);
    shellShape.lineTo(cx - 0.18, 0.475);
    shellShape.lineTo(cx + 0.18, 0.475);
    shellShape.lineTo(cx + 0.275, 0.265);
  }
  shellShape.lineTo(1.295, 0.265);
  shellShape.lineTo(1.345, 0.58);
  shellShape.lineTo(1.06, 1.375);
  shellShape.lineTo(0.96, 1.415);
  shellShape.lineTo(-1.27, 1.415);
  shellShape.lineTo(-1.335, 1.35);
  shellShape.closePath();

  const shellGeo = new THREE.ExtrudeGeometry(shellShape, {
    depth: 1.01,
    bevelEnabled: true,
    bevelThickness: 0.025,
    bevelSize: 0.025,
    bevelSegments: 2,
    curveSegments: 8,
  });
  shellGeo.translate(0, 0, -0.505);
  coach.add(new THREE.Mesh(shellGeo, whiteMat));

  // Dark undercarriage chassis core and front/rear bumpers (overall x[-1.4, 1.4], z[-0.55, 0.55])
  addBox(2.62, 0.25, 0.78, 0, 0.325, 0, trimMat);
  addBox(0.08, 0.14, 1.1, 1.36, 0.27, 0, trimMat);
  addBox(0.08, 0.13, 1.1, -1.36, 0.265, 0, trimMat);

  // Sloped front windshield (+x) and destination header
  const dx = 1.06 - 1.345;
  const dy = 1.375 - 0.58;
  const slopeLen = Math.hypot(dx, dy);
  const nx = dy / slopeLen;
  const ny = -dx / slopeLen;
  const wsRot = Math.atan2(-dx, dy);
  const placeOnSlope = (t: number, thick: number, h: number, w: number, off: number, mat: THREE.Material): void => {
    const px = 1.345 + dx * t + nx * (0.025 + off);
    const py = 0.58 + dy * t + ny * (0.025 + off);
    addBox(thick, h, w, px, py, 0, mat, wsRot);
  };
  placeOnSlope(0.5, 0.024, 0.58, 0.9, 0.002, trimMat);
  placeOnSlope(0.5, 0.018, 0.52, 0.84, 0.008, glassMat);
  placeOnSlope(0.91, 0.018, 0.07, 0.54, 0.004, cobaltMat);

  // Front nose cobalt band, lower grille, and twin headlights (+x)
  addBox(0.036, 0.085, 0.96, 1.356, 0.53, 0, cobaltMat);
  addBox(0.036, 0.11, 0.54, 1.344, 0.41, 0, trimMat);
  const headGeo = new THREE.BoxGeometry(0.036, 0.09, 0.16);
  for (const sz of [-0.4, 0.4]) {
    const hl = new THREE.Mesh(headGeo, headMat);
    hl.position.set(1.345, 0.42, sz);
    coach.add(hl);
  }

  // Side cobalt stripe and segmented dark side windows
  const sideStripeGeo = new THREE.BoxGeometry(2.58, 0.105, 0.016);
  const winFrameGeo = new THREE.BoxGeometry(2.1, 0.49, 0.016);
  const paneGeo = new THREE.BoxGeometry(0.455, 0.425, 0.012);
  for (const side of [-1, 1]) {
    const stripe = new THREE.Mesh(sideStripeGeo, cobaltMat);
    stripe.position.set(0, 0.675, side * 0.53);
    coach.add(stripe);

    const frame = new THREE.Mesh(winFrameGeo, trimMat);
    frame.position.set(-0.12, 1.015, side * 0.53);
    coach.add(frame);

    for (const px of [-0.885, -0.375, 0.135, 0.645]) {
      const pane = new THREE.Mesh(paneGeo, glassMat);
      pane.position.set(px, 1.015, side * 0.535);
      coach.add(pane);
    }
  }

  // Closed rear panel (-x): framed dark rear glass, cobalt accent, twin red taillights
  addBox(0.022, 0.43, 0.8, -1.358, 1.06, 0, trimMat);
  addBox(0.016, 0.36, 0.73, -1.365, 1.06, 0, glassMat);
  addBox(0.016, 0.085, 0.54, -1.358, 0.675, 0, cobaltMat);
  const tailBezelGeo = new THREE.BoxGeometry(0.024, 0.105, 0.19);
  const tailLensGeo = new THREE.BoxGeometry(0.018, 0.075, 0.155);
  for (const sz of [-0.38, 0.38]) {
    const bezel = new THREE.Mesh(tailBezelGeo, trimMat);
    bezel.position.set(-1.358, 0.47, sz);
    const lens = new THREE.Mesh(tailLensGeo, tailMat);
    lens.position.set(-1.365, 0.47, sz);
    coach.add(bezel, lens);
  }

  // Subtle low-profile roof vents reaching y = 1.50
  addBox(0.56, 0.052, 0.56, 0.12, 1.464, 0, whiteMat);
  addBox(0.44, 0.014, 0.42, 0.12, 1.493, 0, trimMat);
  addBox(0.32, 0.02, 0.38, -0.74, 1.445, 0, trimMat);
  addBox(0.28, 0.042, 0.34, -0.74, 1.462, 0, whiteMat);

  // Wheels (radius 0.21 at y = 0.21 -> touch y = 0) and alloy/cobalt hubs
  const tireGeo = new THREE.CylinderGeometry(0.21, 0.21, 0.13, 24);
  const rimGeo = new THREE.CylinderGeometry(0.13, 0.13, 0.136, 16);
  const hubGeo = new THREE.CylinderGeometry(0.055, 0.055, 0.144, 12);
  tireGeo.rotateX(Math.PI / 2);
  rimGeo.rotateX(Math.PI / 2);
  hubGeo.rotateX(Math.PI / 2);

  for (const wx of [-0.82, 0.82]) {
    for (const wz of [-0.47, 0.47]) {
      const wheel = new THREE.Group();
      wheel.position.set(wx, 0.21, wz);
      wheel.add(
        new THREE.Mesh(tireGeo, tireMat),
        new THREE.Mesh(rimGeo, alloyMat),
        new THREE.Mesh(hubGeo, cobaltMat),
      );
      coach.add(wheel);
    }
  }

  return coach;
}
