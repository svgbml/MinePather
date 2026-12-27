// A small WebGL view: block boxes, the way through as a line, the landings, and the player's hitbox moving along the way.
const COLOURS = [
  [/ice/, [0.55, 0.75, 1]], [/slime/, [0.45, 0.8, 0.4]], [/honey|hay|glowstone|end_rod|lantern/, [0.95, 0.72, 0.25]],
  [/water|bubble/, [0.25, 0.45, 0.95]], [/soul_sand/, [0.38, 0.29, 0.23]], [/ladder|vine|scaffolding/, [0.72, 0.58, 0.33]],
  [/leaves|lily|grass/, [0.3, 0.6, 0.28]], [/red_bed|cake/, [0.8, 0.3, 0.3]], [/snow|carpet|skull/, [0.92, 0.94, 0.96]],
  [/glass|bars|pane/, [0.68, 0.8, 0.84]], [/oak|spruce|chest|barrel|fence/, [0.66, 0.5, 0.3]], [/enchanting|anvil|cauldron|hopper/, [0.36, 0.36, 0.42]],
  [/./, [0.62, 0.64, 0.68]],
];
const colourOf = name => COLOURS.find(c => c[0].test(name))[1];

function makeView(canvas) {
  const gl = canvas.getContext('webgl', { antialias: true });
  if (!gl) return null;
  const compile = (type, src) => { const s = gl.createShader(type); gl.shaderSource(s, src); gl.compileShader(s); return s; };
  const prog = gl.createProgram();
  gl.attachShader(prog, compile(gl.VERTEX_SHADER,
    'attribute vec3 p; attribute vec3 c; uniform mat4 m; varying vec3 v; void main() { v = c; gl_Position = m * vec4(p, 1.0); }'));
  gl.attachShader(prog, compile(gl.FRAGMENT_SHADER, 'precision mediump float; varying vec3 v; void main() { gl_FragColor = vec4(v, 1.0); }'));
  gl.linkProgram(prog);
  gl.useProgram(prog);
  const P = gl.getAttribLocation(prog, 'p'), C = gl.getAttribLocation(prog, 'c'), M = gl.getUniformLocation(prog, 'm');
  gl.enableVertexAttribArray(P);
  gl.enableVertexAttribArray(C);
  gl.enable(gl.DEPTH_TEST);

  const still = { buffer: gl.createBuffer(), n: 0 }, edges = { buffer: gl.createBuffer(), n: 0 }, player = { buffer: gl.createBuffer(), n: 0 };
  // each face's four corners as bits of (x, y, z), and how light it is
  const FACES = [[[0, 1, 5, 4], 0.5], [[2, 6, 7, 3], 1], [[0, 2, 3, 1], 0.72], [[4, 5, 7, 6], 0.72], [[0, 4, 6, 2], 0.85], [[1, 3, 7, 5], 0.85]];
  const corner = (b, i) => [b[i & 1 ? 3 : 0], b[i & 2 ? 4 : 1], b[i & 4 ? 5 : 2]];
  function box(out, b, c) {
    for (const [ids, light] of FACES) {
      const shade = c.map(v => v * light);
      for (const k of [0, 1, 2, 0, 2, 3]) out.push(...corner(b, ids[k]), ...shade);
    }
  }
  function outline(out, b, c) {
    for (let i = 0; i < 8; i++) for (const bit of [1, 2, 4]) if (!(i & bit)) out.push(...corner(b, i), ...c, ...corner(b, i | bit), ...c);
  }
  /** A thin square bar from a to b (WebGL lines are one pixel wide), a little over the feet. */
  function tube(out, a, b, c) {
    if (Math.hypot(...sub(b, a)) < 1e-4) return;
    const along = unit(sub(b, a)), side = unit(cross(Math.abs(along[1]) > 0.99 ? [1, 0, 0] : [0, 1, 0], along)), over = cross(along, side), t = 0.03;
    const at = (p, s, o) => p.map((v, i) => v + (side[i] * s + over[i] * o) * t + (i === 1 ? 0.06 : 0));
    const ring = [[-1, -1], [1, -1], [1, 1], [-1, 1]];
    ring.forEach((r, k) => {
      const q = ring[(k + 1) % 4], quad = [at(a, ...r), at(b, ...r), at(b, ...q), at(a, ...q)];
      for (const i of [0, 1, 2, 0, 2, 3]) out.push(...quad[i], ...c);
    });
  }
  function upload(part, data) {
    gl.bindBuffer(gl.ARRAY_BUFFER, part.buffer);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(data), gl.DYNAMIC_DRAW);
    part.n = data.length / 6;
  }

  const cam = { yaw: -2.2, pitch: 0.5, dist: 14, at: [0.5, 64, 0] };
  const sub = (a, b) => a.map((v, i) => v - b[i]), dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
  const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const unit = a => { const l = Math.hypot(...a); return a.map(v => v / l); };
  function axes() {
    const back = [Math.sin(cam.yaw) * Math.cos(cam.pitch), Math.sin(cam.pitch), Math.cos(cam.yaw) * Math.cos(cam.pitch)];
    const right = unit(cross([0, 1, 0], back));
    return { back, right, up: cross(back, right), eye: cam.at.map((v, i) => v + back[i] * cam.dist) };
  }
  function matrix() {
    const { back, right, up, eye } = axes(), f = 1 / Math.tan(0.45), a = canvas.width / canvas.height, near = 0.05, far = 1000;
    const wide = Math.min(1, a), fx = f * wide / a, fy = f * wide, A = (far + near) / (near - far), B = 2 * far * near / (near - far);
    const col = i => [fx * right[i], fy * up[i], A * back[i], -back[i]];
    const t = [-dot(right, eye), -dot(up, eye), -dot(back, eye)];
    return new Float32Array([...col(0), ...col(1), ...col(2), fx * t[0], fy * t[1], A * t[2] + B, -t[2]]);
  }

  let queued = false;
  function redraw() {
    if (queued) return;
    queued = true;
    requestAnimationFrame(() => {
      queued = false;
      const w = Math.round(canvas.clientWidth * devicePixelRatio), h = Math.round(canvas.clientHeight * devicePixelRatio);
      if (!w || !h) return;
      if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
      gl.viewport(0, 0, w, h);
      gl.clearColor(0.114, 0.125, 0.149, 1);
      gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      gl.uniformMatrix4fv(M, false, matrix());
      for (const [part, mode] of [[still, gl.TRIANGLES], [edges, gl.LINES], [player, gl.LINES]]) {
        if (!part.n) continue;
        gl.bindBuffer(gl.ARRAY_BUFFER, part.buffer);
        gl.vertexAttribPointer(P, 3, gl.FLOAT, false, 24, 0);
        gl.vertexAttribPointer(C, 3, gl.FLOAT, false, 24, 12);
        gl.drawArrays(mode, 0, part.n);
      }
    });
  }
  new ResizeObserver(redraw).observe(canvas);

  const held = new Map();
  canvas.addEventListener('pointerdown', e => { canvas.setPointerCapture(e.pointerId); held.set(e.pointerId, [e.clientX, e.clientY]); });
  for (const end of ['pointerup', 'pointercancel']) canvas.addEventListener(end, e => held.delete(e.pointerId));
  canvas.addEventListener('contextmenu', e => e.preventDefault());
  const spread = () => { const [a, b] = [...held.values()]; return Math.hypot(a[0] - b[0], a[1] - b[1]); };
  canvas.addEventListener('pointermove', e => {
    const was = held.get(e.pointerId);
    if (!was) return;
    const dx = e.clientX - was[0], dy = e.clientY - was[1], two = held.size === 2, before = two ? spread() : 0;
    held.set(e.pointerId, [e.clientX, e.clientY]);
    if (two) zoom(before / Math.max(1, spread()));
    if (two || e.buttons & 2 || e.shiftKey) {
      const { right, up } = axes(), k = cam.dist / canvas.clientHeight / (two ? 2 : 1);
      cam.at = cam.at.map((v, i) => v - right[i] * dx * k + up[i] * dy * k);
    } else {
      cam.yaw -= dx * 0.008;
      cam.pitch = Math.max(-1.5, Math.min(1.5, cam.pitch + dy * 0.008));
    }
    redraw();
  });
  const zoom = f => { cam.dist = Math.max(2, Math.min(400, cam.dist * f)); redraw(); };
  canvas.addEventListener('wheel', e => { e.preventDefault(); zoom(Math.exp(e.deltaY * 0.001)); }, { passive: false });

  return {
    /** blocks as the physics gives them, ways as {path, colour}, goals as feet blocks. */
    show(blocks, ways, goals) {
      const solid = [], lines = [];
      for (const [name, x, y, z, shape] of blocks) {
        const c = colourOf(name);
        if (!shape.length) outline(lines, [x, y, z, x + 1, y + 1, z + 1], c); // vines and water hold nobody up
        for (let i = 0; i < shape.length; i += 6) {
          const b = [x + shape[i], y + shape[i + 1], z + shape[i + 2], x + shape[i + 3], y + shape[i + 4], z + shape[i + 5]];
          box(solid, b, c);
          outline(lines, b, c.map(v => v * 0.35));
        }
      }
      for (const g of goals) outline(lines, [g[0] + 0.02, g[1] + 0.02, g[2] + 0.02, g[0] + 0.98, g[1] + 0.98, g[2] + 0.98], [1, 0.8, 0.25]);
      for (const w of ways) for (let i = 1; i < w.path.length; i++) tube(solid, w.path[i - 1], w.path[i], w.colour);
      upload(still, solid);
      upload(edges, lines);
      redraw();
    },
    player(at) {
      const out = [];
      if (at) outline(out, [at[0] - 0.3, at[1], at[2] - 0.3, at[0] + 0.3, at[1] + 1.8, at[2] + 0.3], [1, 1, 1]);
      upload(player, out);
      redraw();
    },
    /** Looks at the middle of these points, from far enough to see them all; yaw turns the camera there first. */
    look(points, yaw = cam.yaw) {
      cam.yaw = yaw;
      const lo = [0, 1, 2].map(i => Math.min(...points.map(p => p[i]))), hi = [0, 1, 2].map(i => Math.max(...points.map(p => p[i])));
      cam.at = lo.map((v, i) => (v + hi[i]) / 2);
      cam.dist = Math.max(7, Math.hypot(...sub(hi, lo)) * 1.15 + 3);
      redraw();
    },
  };
}
