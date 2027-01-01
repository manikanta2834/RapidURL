import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';
import { StaticCompressionFallback, type SceneState } from './StaticCompressionFallback';

interface CompressionSceneProps {
  state: SceneState;
}

function canUseWebGL(): boolean {
  if (typeof window === 'undefined') return false;
  if (window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return false;
  try {
    const canvas = document.createElement('canvas');
    return Boolean(canvas.getContext('webgl2') || canvas.getContext('webgl'));
  } catch {
    return false;
  }
}

export default function CompressionScene({ state }: CompressionSceneProps) {
  const hostRef = useRef<HTMLDivElement | null>(null);
  const stateRef = useRef<SceneState>(state);
  const [webglReady, setWebglReady] = useState<boolean>(() => canUseWebGL());

  useEffect(() => {
    stateRef.current = state;
  }, [state]);

  useEffect(() => {
    const container = hostRef.current;
    if (!container || !webglReady) return;

    let renderer: THREE.WebGLRenderer;
    try {
      renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
    } catch {
      setWebglReady(false);
      return;
    }

    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(container.clientWidth || 480, container.clientHeight || 340);
    container.appendChild(renderer.domElement);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(
      42,
      (container.clientWidth || 480) / (container.clientHeight || 340),
      0.1,
      100
    );
    camera.position.set(0, 0.2, 8.2);

    const root = new THREE.Group();
    scene.add(root);

    // 1. Long tangled particle stream condensing into a clean short beam
    const PARTICLE_COUNT = 220;
    const positions = new Float32Array(PARTICLE_COUNT * 3);
    const colors = new Float32Array(PARTICLE_COUNT * 3);
    const seeds = new Float32Array(PARTICLE_COUNT * 3);

    const inkMuted = new THREE.Color('#A9B2CC');
    const iris = new THREE.Color('#5B52E8');
    const mint = new THREE.Color('#2DE2C5');

    for (let i = 0; i < PARTICLE_COUNT; i++) {
      seeds[i * 3] = Math.random();
      seeds[i * 3 + 1] = Math.random() * Math.PI * 2;
      seeds[i * 3 + 2] = 0.4 + Math.random() * 0.9;
    }

    const streamGeo = new THREE.BufferGeometry();
    streamGeo.setAttribute('position', new THREE.BufferAttribute(positions, 3));
    streamGeo.setAttribute('color', new THREE.BufferAttribute(colors, 3));

    const streamMat = new THREE.PointsMaterial({
      size: 0.075,
      vertexColors: true,
      transparent: true,
      opacity: 0.9,
      depthWrite: false,
    });
    const streamPoints = new THREE.Points(streamGeo, streamMat);
    root.add(streamPoints);

    // 2. Compression gate ring at x = 0.1
    const ringGeo = new THREE.TorusGeometry(0.42, 0.025, 12, 48);
    const ringMat = new THREE.MeshBasicMaterial({ color: iris, transparent: true, opacity: 0.85 });
    const ring = new THREE.Mesh(ringGeo, ringMat);
    ring.position.set(0.1, 0, 0);
    ring.rotation.y = Math.PI / 2.4;
    root.add(ring);

    // 3. Wireframe edge globe on the right
    const globeGroup = new THREE.Group();
    globeGroup.position.set(2.35, 0, 0);
    root.add(globeGroup);

    const icoGeo = new THREE.IcosahedronGeometry(1.28, 1);
    const wireGeo = new THREE.WireframeGeometry(icoGeo);
    const wireMat = new THREE.LineBasicMaterial({ color: '#2A3352', transparent: true, opacity: 0.9 });
    const globeWire = new THREE.LineSegments(wireGeo, wireMat);
    globeGroup.add(globeWire);

    const nodePositions = icoGeo.attributes.position;
    const nodeGeo = new THREE.SphereGeometry(0.055, 8, 8);
    const nodeMat = new THREE.MeshBasicMaterial({ color: mint });
    const nodeMeshes: THREE.Mesh[] = [];
    const seen = new Set<string>();
    for (let i = 0; i < nodePositions.count && nodeMeshes.length < 14; i++) {
      const vx = nodePositions.getX(i);
      const vy = nodePositions.getY(i);
      const vz = nodePositions.getZ(i);
      const key = `${vx.toFixed(2)},${vy.toFixed(2)},${vz.toFixed(2)}`;
      if (seen.has(key)) continue;
      seen.add(key);
      const dot = new THREE.Mesh(nodeGeo, nodeMat);
      dot.position.set(vx, vy, vz);
      globeGroup.add(dot);
      nodeMeshes.push(dot);
    }

    // Fan-out beam lines from compression gate to globe nodes
    const fanPoints: THREE.Vector3[] = [];
    for (let i = 0; i < 6; i++) {
      const target = nodeMeshes[i % nodeMeshes.length].position.clone().add(globeGroup.position);
      fanPoints.push(new THREE.Vector3(0.9, 0, 0), target);
    }
    const fanGeo = new THREE.BufferGeometry().setFromPoints(fanPoints);
    const fanMat = new THREE.LineBasicMaterial({ color: mint, transparent: true, opacity: 0.35 });
    const fanLines = new THREE.LineSegments(fanGeo, fanMat);
    root.add(fanLines);

    let mouseX = 0;
    let mouseY = 0;
    function handlePointerMove(e: PointerEvent) {
      if (!container) return;
      const rect = container.getBoundingClientRect();
      if (!rect.width || !rect.height) return;
      mouseX = ((e.clientX - rect.left) / rect.width - 0.5) * 0.45;
      mouseY = ((e.clientY - rect.top) / rect.height - 0.5) * -0.3;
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

      const speed = curState === 'submitting' ? 0.55 : curState === 'success' ? 0.38 : 0.22;
      elapsed += dt * speed;

      const gatherFactor = curState === 'focused' ? 0.55 : curState === 'success' ? 0.35 : 1.0;
      const pulse = curState === 'submitting' ? 1 + Math.sin(now * 0.01) * 0.14 : 1;

      const posAttr = streamGeo.attributes.position as THREE.BufferAttribute;
      const colAttr = streamGeo.attributes.color as THREE.BufferAttribute;

      for (let i = 0; i < PARTICLE_COUNT; i++) {
        const t = (seeds[i * 3] + elapsed * seeds[i * 3 + 2]) % 1;
        const phase = seeds[i * 3 + 1];
        const x = -3.8 + t * 5.0; // -3.8 (long tangled) -> +1.2 (into globe)

        let spread = 0;
        if (x < 0.1) {
          const norm = Math.max(0, (-x) / 3.9);
          spread = Math.pow(norm, 1.35) * 1.35 * gatherFactor;
        } else {
          spread = Math.max(0, (x - 0.85) * 0.45);
        }

        const y = Math.sin(x * 2.2 + phase + elapsed * 2.5) * spread;
        const z = Math.cos(x * 1.8 + phase - elapsed * 2.0) * spread;
        posAttr.setXYZ(i, x, y, z);

        const c = curState === 'success'
          ? mint
          : x < -0.6
            ? inkMuted
            : x < 0.35
              ? iris
              : mint;
        colAttr.setXYZ(i, c.r, c.g, c.b);
      }
      posAttr.needsUpdate = true;
      colAttr.needsUpdate = true;

      ring.scale.setScalar(pulse);
      ringMat.color.copy(curState === 'success' ? mint : iris);
      fanMat.opacity = curState === 'success' ? 0.72 : 0.32;

      globeGroup.rotation.y += dt * (curState === 'submitting' ? 0.7 : 0.22);
      globeGroup.rotation.x = Math.sin(elapsed * 0.8) * 0.12;

      root.rotation.y += (mouseX - root.rotation.y) * 0.05;
      root.rotation.x += (mouseY - root.rotation.x) * 0.05;

      renderer.render(scene, camera);
    }

    rafId = requestAnimationFrame(tick);

    return () => {
      cancelAnimationFrame(rafId);
      resizeObserver.disconnect();
      window.removeEventListener('pointermove', handlePointerMove);
      streamGeo.dispose();
      streamMat.dispose();
      ringGeo.dispose();
      ringMat.dispose();
      icoGeo.dispose();
      wireGeo.dispose();
      wireMat.dispose();
      nodeGeo.dispose();
      nodeMat.dispose();
      fanGeo.dispose();
      fanMat.dispose();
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
