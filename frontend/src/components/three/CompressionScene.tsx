import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';
import { StaticCompressionFallback, type SceneState } from './StaticCompressionFallback';

interface CompressionSceneProps {
  state: SceneState;
}

function hasWebGLSupport(): boolean {
  if (typeof window === 'undefined') return false;
  try {
    const canvas = document.createElement('canvas');
    return Boolean(
      canvas.getContext('webgl2') ||
        canvas.getContext('webgl') ||
        canvas.getContext('experimental-webgl')
    );
  } catch {
    return false;
  }
}

function getThemeColor(name: string, fallback: string): THREE.Color {
  if (typeof window === 'undefined') return new THREE.Color(fallback);
  const raw = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return new THREE.Color(raw || fallback);
}

function createGlowSpriteTexture(): THREE.CanvasTexture | null {
  const size = 64;
  const canvas = document.createElement('canvas');
  canvas.width = size;
  canvas.height = size;
  const ctx = canvas.getContext('2d');
  if (!ctx) return null;

  const white = getComputedStyle(document.documentElement).getPropertyValue('--on-teal').trim() || '#FFFFFF';
  const grad = ctx.createRadialGradient(size / 2, size / 2, 0, size / 2, size / 2, size / 2);
  grad.addColorStop(0, white);
  grad.addColorStop(0.5, white);
  grad.addColorStop(1, 'transparent');
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, size, size);

  const texture = new THREE.CanvasTexture(canvas);
  texture.needsUpdate = true;
  return texture;
}

export default function CompressionScene({ state }: CompressionSceneProps) {
  const hostRef = useRef<HTMLDivElement | null>(null);
  const stateRef = useRef<SceneState>(state);
  const [webglReady, setWebglReady] = useState<boolean>(() => hasWebGLSupport());

  useEffect(() => {
    stateRef.current = state;
  }, [state]);

  useEffect(() => {
    const container = hostRef.current;
    if (!container || !webglReady) return;

    let renderer: THREE.WebGLRenderer;
    try {
      renderer = new THREE.WebGLRenderer({
        antialias: true,
        alpha: true,
        powerPreference: 'default',
      });
    } catch {
      setWebglReady(false);
      return;
    }

    const width = container.clientWidth || 520;
    const height = container.clientHeight || 360;
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(width, height);
    renderer.domElement.style.display = 'block';
    renderer.domElement.style.width = '100%';
    renderer.domElement.style.height = '100%';
    container.appendChild(renderer.domElement);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(40, width / height, 0.1, 100);
    camera.position.set(0, 0.25, 8.6);

    const root = new THREE.Group();
    scene.add(root);

    const white = getThemeColor('--on-teal', '#FFFFFF');
    const amber = getThemeColor('--amber', '#F2A93B');

    const spriteTex = createGlowSpriteTexture();

    // 1. Tangled 3D particle funnel (white & amber particles on deep teal)
    const PARTICLE_COUNT = 360;
    const positions = new Float32Array(PARTICLE_COUNT * 3);
    const colors = new Float32Array(PARTICLE_COUNT * 3);
    const seeds = new Float32Array(PARTICLE_COUNT * 3);

    for (let i = 0; i < PARTICLE_COUNT; i++) {
      seeds[i * 3] = Math.random();
      seeds[i * 3 + 1] = Math.random() * Math.PI * 2;
      seeds[i * 3 + 2] = 0.45 + Math.random() * 0.85;
    }

    const streamGeo = new THREE.BufferGeometry();
    streamGeo.setAttribute('position', new THREE.BufferAttribute(positions, 3));
    streamGeo.setAttribute('color', new THREE.BufferAttribute(colors, 3));

    const streamMat = new THREE.PointsMaterial({
      size: 0.15,
      map: spriteTex ?? undefined,
      vertexColors: true,
      transparent: true,
      opacity: 0.92,
      depthWrite: false,
    });
    const streamPoints = new THREE.Points(streamGeo, streamMat);
    root.add(streamPoints);

    // 2. Dual counter-rotating compression rings at x = -0.15
    const gateGroup = new THREE.Group();
    gateGroup.position.set(-0.15, 0, 0);
    root.add(gateGroup);

    const outerRingGeo = new THREE.TorusGeometry(0.56, 0.028, 16, 64);
    const outerRingMat = new THREE.MeshBasicMaterial({
      color: white,
      transparent: true,
      opacity: 0.88,
    });
    const outerRing = new THREE.Mesh(outerRingGeo, outerRingMat);
    outerRing.rotation.y = Math.PI / 2.2;
    gateGroup.add(outerRing);

    const innerRingGeo = new THREE.TorusGeometry(0.36, 0.022, 14, 48);
    const innerRingMat = new THREE.MeshBasicMaterial({
      color: amber,
      transparent: true,
      opacity: 0.95,
    });
    const innerRing = new THREE.Mesh(innerRingGeo, innerRingMat);
    innerRing.rotation.y = Math.PI / 2.2;
    innerRing.rotation.x = 0.45;
    gateGroup.add(innerRing);

    // 3. Compressed short-link core beam + traveling amber data pulses
    const beamGeo = new THREE.CylinderGeometry(0.032, 0.032, 1.35, 12);
    beamGeo.rotateZ(Math.PI / 2);
    const beamMat = new THREE.MeshBasicMaterial({
      color: white,
      transparent: true,
      opacity: 0.9,
    });
    const beamMesh = new THREE.Mesh(beamGeo, beamMat);
    beamMesh.position.set(0.52, 0, 0);
    root.add(beamMesh);

    const pulseGeo = new THREE.SphereGeometry(0.068, 12, 12);
    const pulseMat = new THREE.MeshBasicMaterial({ color: amber });
    const pulses: THREE.Mesh[] = [];
    for (let i = 0; i < 3; i++) {
      const p = new THREE.Mesh(pulseGeo, pulseMat);
      root.add(p);
      pulses.push(p);
    }

    // 4. 3D Wireframe Edge Globe + Orbital Ring + Amber Nodes
    const globeGroup = new THREE.Group();
    globeGroup.position.set(2.25, 0, 0);
    root.add(globeGroup);

    const icoGeo = new THREE.IcosahedronGeometry(1.36, 2);
    const wireGeo = new THREE.WireframeGeometry(icoGeo);
    const wireMat = new THREE.LineBasicMaterial({
      color: white,
      transparent: true,
      opacity: 0.28,
    });
    const globeWire = new THREE.LineSegments(wireGeo, wireMat);
    globeGroup.add(globeWire);

    const orbitGeo = new THREE.TorusGeometry(1.62, 0.012, 8, 72);
    const orbitMat = new THREE.MeshBasicMaterial({
      color: white,
      transparent: true,
      opacity: 0.26,
    });
    const orbitRing = new THREE.Mesh(orbitGeo, orbitMat);
    orbitRing.rotation.x = Math.PI / 2.6;
    orbitRing.rotation.y = 0.35;
    globeGroup.add(orbitRing);

    const nodePositions = icoGeo.attributes.position;
    const nodeGeo = new THREE.SphereGeometry(0.055, 10, 10);
    const nodeMat = new THREE.MeshBasicMaterial({ color: amber });
    const nodeMeshes: THREE.Mesh[] = [];
    const seen = new Set<string>();
    for (let i = 0; i < nodePositions.count && nodeMeshes.length < 18; i++) {
      const vx = nodePositions.getX(i);
      const vy = nodePositions.getY(i);
      const vz = nodePositions.getZ(i);
      const key = `${vx.toFixed(1)},${vy.toFixed(1)},${vz.toFixed(1)}`;
      if (seen.has(key)) continue;
      seen.add(key);
      const dot = new THREE.Mesh(nodeGeo, nodeMat);
      dot.position.set(vx, vy, vz);
      globeGroup.add(dot);
      nodeMeshes.push(dot);
    }

    // 5. Curved 3D signal arcs from beam tip to globe nodes
    const arcGeos: THREE.BufferGeometry[] = [];
    const arcMat = new THREE.LineBasicMaterial({
      color: amber,
      transparent: true,
      opacity: 0.65,
    });
    const arcOrigin = new THREE.Vector3(1.18, 0, 0);
    for (let i = 0; i < 6; i++) {
      const targetLocal = nodeMeshes[(i * 3) % nodeMeshes.length].position;
      const targetWorld = targetLocal.clone().add(globeGroup.position);
      const mid = arcOrigin.clone().lerp(targetWorld, 0.5);
      mid.y += (i % 2 === 0 ? 1 : -1) * 0.42;
      mid.z += 0.35;
      const curve = new THREE.QuadraticBezierCurve3(arcOrigin, mid, targetWorld);
      const pts = curve.getPoints(20);
      const geo = new THREE.BufferGeometry().setFromPoints(pts);
      arcGeos.push(geo);
      root.add(new THREE.Line(geo, arcMat));
    }

    let mouseX = 0;
    let mouseY = 0;
    function handlePointerMove(e: PointerEvent) {
      if (!container) return;
      const rect = container.getBoundingClientRect();
      if (!rect.width || !rect.height) return;
      mouseX = ((e.clientX - rect.left) / rect.width - 0.5) * 0.5;
      mouseY = ((e.clientY - rect.top) / rect.height - 0.5) * -0.35;
    }
    window.addEventListener('pointermove', handlePointerMove, { passive: true });

    const resizeObserver = new ResizeObserver((entries) => {
      for (const entry of entries) {
        const w = Math.max(1, entry.contentRect.width);
        const h = Math.max(1, entry.contentRect.height);
        camera.aspect = w / h;
        camera.updateProjectionMatrix();
        renderer.setSize(w, h);
      }
    });
    resizeObserver.observe(container);

    const prefersReducedMotion =
      typeof window !== 'undefined' &&
      Boolean(window.matchMedia?.('(prefers-reduced-motion: reduce)').matches);

    let rafId = 0;
    let elapsed = 0;
    let lastTime = performance.now();

    function tick(now: number) {
      rafId = requestAnimationFrame(tick);
      if (document.hidden) {
        lastTime = now;
        return;
      }

      const dt = Math.min(0.05, (now - lastTime) / 1000);
      lastTime = now;
      const curState = stateRef.current;
      const motionScale = prefersReducedMotion ? 0.3 : 1.0;

      const baseSpeed =
        curState === 'submitting' ? 0.62 : curState === 'success' ? 0.42 : 0.26;
      elapsed += dt * baseSpeed * motionScale;

      const gatherFactor =
        curState === 'focused' ? 0.52 : curState === 'success' ? 0.35 : 1.0;
      const pulseScale =
        curState === 'submitting' && !prefersReducedMotion
          ? 1 + Math.sin(now * 0.012) * 0.14
          : 1;

      const posAttr = streamGeo.attributes.position as THREE.BufferAttribute;
      const colAttr = streamGeo.attributes.color as THREE.BufferAttribute;

      for (let i = 0; i < PARTICLE_COUNT; i++) {
        const t = (seeds[i * 3] + elapsed * seeds[i * 3 + 2]) % 1;
        const phase = seeds[i * 3 + 1];
        const x = -4.0 + t * 5.2;

        let spread = 0;
        if (x < -0.15) {
          const norm = Math.max(0, (-0.15 - x) / 3.85);
          spread = Math.pow(norm, 1.3) * 1.48 * gatherFactor;
        } else {
          spread = Math.max(0, (x - 0.95) * 0.4);
        }

        const y = Math.sin(x * 2.3 + phase + elapsed * 3.0) * spread;
        const z = Math.cos(x * 1.9 + phase - elapsed * 2.4) * spread;
        posAttr.setXYZ(i, x, y, z);

        const c =
          curState === 'success'
            ? amber
            : i % 4 === 0 || x >= 0.25
              ? amber
              : white;
        colAttr.setXYZ(i, c.r, c.g, c.b);
      }
      posAttr.needsUpdate = true;
      colAttr.needsUpdate = true;

      // Gate rings rotation & state color
      gateGroup.scale.setScalar(pulseScale);
      outerRing.rotation.z += dt * (curState === 'submitting' ? 1.5 : 0.45) * motionScale;
      innerRing.rotation.z -= dt * (curState === 'submitting' ? 2.1 : 0.65) * motionScale;
      outerRingMat.color.copy(curState === 'success' ? amber : white);
      innerRingMat.color.copy(amber);
      beamMat.color.copy(curState === 'success' ? amber : white);

      // Traveling compressed link pulses along beam
      for (let i = 0; i < pulses.length; i++) {
        const pt = (elapsed * 1.9 + i / pulses.length) % 1;
        pulses[i].position.set(-0.15 + pt * 1.35, 0, 0);
        const s = 0.8 + Math.sin(pt * Math.PI) * 0.55;
        pulses[i].scale.setScalar(s);
      }

      // Wireframe globe + nodes subtle pulse
      globeGroup.rotation.y += dt * (curState === 'submitting' ? 0.8 : 0.28) * motionScale;
      globeGroup.rotation.x = Math.sin(elapsed * 0.9) * 0.14;
      orbitRing.rotation.z += dt * 0.35 * motionScale;
      arcMat.opacity = curState === 'success' ? 0.82 : 0.42;

      for (let i = 0; i < nodeMeshes.length; i++) {
        const s = 0.85 + Math.sin(elapsed * 4 + i * 0.7) * 0.25;
        nodeMeshes[i].scale.setScalar(s);
      }

      root.rotation.y += (mouseX - root.rotation.y) * 0.05;
      root.rotation.x += (mouseY - root.rotation.x) * 0.05;

      renderer.render(scene, camera);
    }

    rafId = requestAnimationFrame(tick);

    return () => {
      cancelAnimationFrame(rafId);
      resizeObserver.disconnect();
      window.removeEventListener('pointermove', handlePointerMove);
      spriteTex?.dispose();
      streamGeo.dispose();
      streamMat.dispose();
      outerRingGeo.dispose();
      outerRingMat.dispose();
      innerRingGeo.dispose();
      innerRingMat.dispose();
      beamGeo.dispose();
      beamMat.dispose();
      pulseGeo.dispose();
      pulseMat.dispose();
      icoGeo.dispose();
      wireGeo.dispose();
      wireMat.dispose();
      orbitGeo.dispose();
      orbitMat.dispose();
      nodeGeo.dispose();
      nodeMat.dispose();
      arcGeos.forEach((g) => g.dispose());
      arcMat.dispose();
      renderer.dispose();
      if (renderer.domElement.parentNode === container) {
        container.removeChild(renderer.domElement);
      }
    };
  }, [webglReady]);

  return (
    <div ref={hostRef} className="scene-canvas-host" aria-hidden="true">
      {!webglReady && <StaticCompressionFallback state={state} />}
    </div>
  );
}
