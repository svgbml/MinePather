const $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
const VERSIONS = ['1.21.11', '1.21.10', '1.21.8', '1.21.5', '1.21.4', '1.21.3', '1.21.1', '1.20.6', '1.20.4', '1.20.2', '1.20.1', '1.19.4', '1.19.2', '1.18.2', '1.17.1', '1.16.5'];
// a datapack's format number per version; from 1.21.9 (88) on a pack gives a range instead
const FORMATS = { '1.21.8': 81, '1.21.5': 71, '1.21.4': 61, '1.21.3': 57, '1.21.1': 48, '1.20.6': 41, '1.20.4': 26, '1.20.2': 18, '1.20.1': 15, '1.19.4': 12, '1.19.2': 10, '1.18.2': 9, '1.17.1': 7, '1.16.5': 6 };
const BLOCKS = [['stone', 'full block'], ['stone_slab[type=bottom]', 'bottom slab'], ['packed_ice', 'ice, packed ice'], ['blue_ice', 'blue ice'], ['slime_block', 'slime block'],
  ['honey_block', 'honey block'], ['soul_sand', 'soul sand'], ['oak_fence', 'fence'], ['cobblestone_wall', 'wall'], ['glass_pane', 'glass pane, iron bars'],
  ['oak_trapdoor[half=bottom]', 'closed trapdoor, low'], ['white_carpet', 'carpet'], ['chest', 'chest'], ['lantern', 'lantern'], ['end_rod[facing=up]', 'end rod']];
const BUDGET = 10000;

const option = (value, text) => { const o = document.createElement('option'); o.value = value; o.textContent = text; return o; };
for (const s of $$('select[name=mc]')) s.append(...VERSIONS.map(v => option(v, v)));
$('select[name=from]').append(...BLOCKS.map(b => option(...b)));
$('select[name=to]').append(...BLOCKS.map(b => option(...b)), option('ladder', 'ladder'));
for (const s of $$('select[name=speed], select[name=boost]')) s.append(...['I', 'II', 'III', 'IV', 'V'].map((r, i) => option(i + 1, r)));

// --- the physics, in a worker; asking again while it is busy starts a new one
let wasm = null, worker = null, waiting = null, count = 0;
const code = URL.createObjectURL(new Blob([$('#loader').textContent, '\n', $('#worker').textContent], { type: 'text/javascript' }));
const unpacked = (async () => {
  const packed = Uint8Array.from(atob($('#physics').textContent), c => c.charCodeAt(0));
  wasm = new Int8Array(await new Response(new Blob([packed]).stream().pipeThrough(new DecompressionStream('gzip'))).arrayBuffer());
})();
const TOO_OLD = 'This browser can’t run the physics (it needs WebAssembly GC). Use a current Chrome, Edge, Firefox or Safari.';

/** Runs these calls ([name, ...args]) in turn; each answer goes to its own callback. A newer ask drops this one. */
async function ask(calls, placed) {
  const mine = ++count;
  await unpacked;
  if (mine !== count) return;
  if (waiting) { worker.terminate(); worker = null; }
  if (!worker) {
    worker = new Worker(code);
    worker.onmessage = e => {
      if (!waiting) return;
      const w = waiting;
      if (e.data.failed) { waiting = null; worker.terminate(); worker = null; w.calls[0].then({ error: TOO_OLD }); return; }
      if (e.data.id !== w.id) return;
      if (e.data.placed) { if (w.placed) w.placed(e.data.placed); return; }
      const done = w.calls.shift();
      if (w.calls.length) next(); else waiting = null;
      done.then(e.data.answer);
    };
    worker.postMessage({ wasm });
  }
  waiting = { id: mine, calls, placed };
  next();
}
const next = () => worker.postMessage({ id: waiting.id, call: waiting.calls[0].call, args: waiting.calls[0].args });

// --- the view and the player running the way shown
const view = makeView($('canvas'));
if (!view) $('#stage p').textContent = 'No 3D view: WebGL is off in this browser. The answers still work.';
let way = null, runs = 0;
function rest(path) { runs++; way = path; if (view) view.player(path && path[0]); for (const b of $$('.play')) b.disabled = !path; }
function play() {
  if (!way || !view) return;
  const mine = ++runs, path = way, from = performance.now();
  const step = now => {
    if (mine !== runs) return;
    const t = Math.max(0, now - from) / 50, i = Math.min(path.length - 1, Math.floor(t)), j = Math.min(path.length - 1, i + 1), f = Math.min(1, t - i);
    view.player(path[i].map((v, k) => v + (path[j][k] - v) * f));
    if (i < path.length - 1) requestAnimationFrame(step);
  };
  requestAnimationFrame(step);
}
for (const b of $$('.play')) b.onclick = play;
/** Yellow to red, as the mod draws a jump. */
const shade = h => { const t = Math.max(0, Math.min(1, h)); return [1, 0.9 - 0.7 * t, 0.2]; };
const percent = h => h > 0 ? `difficulty ${Math.round(h * 100)}%` : h < 0 ? 'ends in a climb' : 'easy';
/** The jump as parkour players write it: 3b, 3x1, 3+0.5, neo. */
function named(gap, side, rise, wall) {
  if (wall) return gap === 1 ? 'neo' : `${gap}-block neo`;
  const height = rise ? (rise > 0 ? '+' : '−') + Math.abs(rise) : '';
  return gap + (side ? 'x' + side : height ? '' : 'b') + height;
}

function fill(el, kind, title, ...lines) {
  el.hidden = false;
  el.className = 'answer ' + kind;
  const head = document.createElement('strong');
  head.textContent = title;
  el.replaceChildren(head, ...lines.filter(Boolean).map(([text, cls]) => {
    const p = document.createElement('p');
    p.textContent = text;
    if (cls) p.className = cls;
    return p;
  }));
}

// --- jump calculator
let jumpShown = null, courseShown = null, picked = 0, timer = 0;
const spec = $('#spec');
function whole(input) { // the number in the field, kept within its limits
  const v = Math.round(Number(input.value));
  return Math.max(+input.min, Math.min(+input.max, Number.isFinite(v) ? v : 0));
}
function calculate() {
  const f = spec.elements, player = [+f.speed.value, +f.boost.value, f.slow.checked, f.sprint.checked, f.mc.value];
  const wall = f.wall.checked;
  f.side.disabled = wall;
  jumpShown = null;
  rest(null);
  fill($('#verdict'), '', 'Calculating…');
  const slow = setTimeout(() => { if (!jumpShown) fill($('#verdict'), '', 'Still searching…', [`It stops after ${BUDGET / 1000} seconds.`, 'muted']); }, 1500);
  const gap = whole(f.gap), side = wall ? 0 : whole(f.side);
  ask([{
    call: 'jump', args: [gap, side, whole(f.level), f.from.value, f.to.value, whole(f.run), +f.ceiling.value, wall, ...player, BUDGET],
    then: a => { clearTimeout(slow); jumpShown = { ...a, name: named(gap, side, a.rise, wall), wall }; if (!$('#jump').hidden) showJump(true); },
  }, {
    call: 'table', args: [f.from.value, ...player],
    then: a => {
      const t = document.createElement('table'), head = t.insertRow(), gaps = t.insertRow();
      const cell = (row, tag, text) => { const c = document.createElement(tag); c.textContent = text; row.append(c); };
      cell(head, 'th', 'Height');
      cell(gaps, 'th', 'Gap');
      for (const [name, longest] of a.rows || []) { cell(head, 'td', name.replace('-', '−')); cell(gaps, 'td', longest || '–'); }
      $('#table').replaceChildren(a.error ? a.error : t);
    },
  }]);
}
function showJump(fresh) {
  const a = jumpShown;
  if (!a) return;
  if (a.error) { fill($('#verdict'), 'no', 'Can’t calculate this', [a.error[0].toUpperCase() + a.error.slice(1) + '.']); rest(null); if (view) view.show([], [], []); return; }
  const rise = a.rise === null || !a.rise ? null : [`Your feet end ${Math.abs(a.rise)} ${Math.abs(a.rise) === 1 ? 'block' : 'blocks'} ${a.rise > 0 ? 'higher' : 'lower'}.`];
  if (a.made) fill($('#verdict'), 'yes', 'Yes, this jump can be made', [`${a.name}${a.wall ? '' : ' · ' + percent(a.hardness)} · ${(a.ticks / 20).toFixed(1)} s`], rise,
    a.wall && ['A neo has no difficulty figure: it turns on timing and turning, not on distance.', 'muted'],
    [a.keys, 'keys'], ['t is a tick, 1/20 second.', 'muted']);
  else fill($('#verdict'), 'no', 'No way found', ['The planner found no route, and no straight sprint jump lands.'], rise,
    ['That is strong evidence, not proof: a rare technique could still make it.', 'muted']);
  if (view) {
    view.show(a.blocks, a.made ? [{ path: a.path, colour: shade(a.hardness) }] : [], a.goals);
    if (fresh) view.look(a.blocks.flatMap(b => [[b[1], b[2], b[3]], [b[1] + 1, b[2] + 1, b[3] + 1]]), a.wall ? 2.2 : -2.2); // a neo from its open side
  }
  rest(a.made ? a.path : null);
}
spec.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(calculate, 250); });
spec.addEventListener('submit', e => { e.preventDefault(); calculate(); });
for (const n of $$('input[type=number]')) n.addEventListener('change', () => { n.value = whole(n); });

// --- course maker
const make = $('#make');
function build() {
  const f = make.elements, jumps = whole(f.jumps), difficulty = +f.difficulty.value, seed = whole(f.seed), mc = f.mc.value;
  courseShown = null;
  rest(null);
  $('#result').hidden = true;
  fill($('#made'), '', `Making ${jumps} ${jumps === 1 ? 'jump' : 'jumps'}…`);
  ask([{
    call: 'course', args: [seed, jumps, difficulty, mc],
    then: a => { courseShown = { ...a, asked: jumps, difficulty, seed, mc }; picked = -1; if (!$('#course').hidden) showCourse(); },
  }], n => fill($('#made'), '', `Making ${jumps} jumps…`, [`${n} done`, 'muted']));
}
function showCourse() {
  const a = courseShown;
  if (!a) return;
  if (a.error) { fill($('#made'), 'no', 'No course made', [a.error]); return; }
  const n = a.jumps.length, length = a.box[5] - a.box[2] + 1;
  fill($('#made'), 'yes', `${n} ${n === 1 ? 'jump' : 'jumps'}, ${length} blocks long`, [`Every jump was made in the physics from where the last one lands.`],
    n < a.asked && [`It stops at ${n}: no other jump fitted after that. Another seed may go on.`]);
  $('#jumps').replaceChildren(...a.jumps.map((j, k) => {
    const li = document.createElement('li'), b = document.createElement('button');
    b.type = 'button';
    for (const text of [`${k + 1}`, j.name, j.expected]) { const s = document.createElement('span'); s.textContent = text; b.append(s); }
    b.lastChild.className = 'muted';
    b.title = j.keys;
    b.onclick = () => { pick(k); play(); };
    li.append(b);
    return li;
  }));
  $('#command').textContent = `#generate ${a.asked} ${a.difficulty} ${a.seed}`;
  $('#long').textContent = length > 150 ? `This course is ${length} blocks long: only loaded chunks can be built in, so set the render distance to at least ${Math.ceil(length / 16) + 1} chunks first.` : '';
  $('#result').hidden = false;
  if (view) view.show(a.blocks, a.jumps.map(j => ({ path: j.path, colour: shade(j.hardness) })), a.goals);
  pick(picked);
}
function pick(k) {
  const a = courseShown;
  picked = k;
  $$('#jumps button').forEach((b, i) => b.setAttribute('aria-pressed', i === k));
  rest(k < 0 ? a.jumps.flatMap(j => j.path) : a.jumps[k].path);
  $('#course .play').textContent = k < 0 ? 'Play the course' : 'Play this jump';
  if (view) view.look(k < 0 ? [a.box.slice(0, 3), a.box.slice(3)] : a.jumps[k].path.flatMap(p => [p, [p[0], p[1] + 2, p[2]]]));
}
make.addEventListener('submit', e => { e.preventDefault(); build(); });
$('#another').onclick = () => { make.elements.seed.value = Math.floor(Math.random() * 100000); build(); };
$('#whole').onclick = () => pick(-1);

// --- the datapack: a zip without compression
function crc(bytes) {
  let c = -1;
  for (const b of bytes) { c ^= b; for (let k = 0; k < 8; k++) c = c >>> 1 ^ (c & 1 ? 0xEDB88320 : 0); }
  return ~c >>> 0;
}
function zip(files) {
  const parts = [], index = [];
  let at = 0, indexSize = 0;
  const words = (...pairs) => { // [value, bytes] pairs, little-endian
    const out = [];
    for (const [v, n] of pairs) for (let i = 0; i < n; i++) out.push(v >>> 8 * i & 255);
    return new Uint8Array(out);
  };
  for (const [path, text] of Object.entries(files)) {
    const name = new TextEncoder().encode(path), data = new TextEncoder().encode(text);
    // version 2.0, UTF-8 names, stored, 1 January 1980
    const same = [[20, 2], [0x800, 2], [0, 2], [0, 2], [0x21, 2], [crc(data), 4], [data.length, 4], [data.length, 4], [name.length, 2], [0, 2]];
    const local = words([0x04034b50, 4], ...same), entry = words([0x02014b50, 4], [20, 2], ...same, [0, 2], [0, 2], [0, 2], [0, 4], [at, 4]);
    parts.push(local, name, data);
    index.push(entry, name);
    at += local.length + name.length + data.length;
    indexSize += entry.length + name.length;
  }
  const n = Object.keys(files).length;
  return new Blob([...parts, ...index, words([0x06054b50, 4], [0, 2], [0, 2], [n, 2], [n, 2], [indexSize, 4], [at, 4], [0, 2])], { type: 'application/zip' });
}
function datapack(a, clear) {
  const format = FORMATS[a.mc], pack = { description: `MinePather parkour course, seed ${a.seed}` };
  if (format) pack.pack_format = format; else { pack.min_format = 88; pack.max_format = 999; }
  const folder = format && format < 48 ? 'functions' : 'function';
  return zip({ 'pack.mcmeta': JSON.stringify({ pack }, null, 2) + '\n', [`data/minepather/${folder}/course.mcfunction`]: (clear ? a.cleared : a.function) + '\n' });
}
function save(blob, name) {
  const link = document.createElement('a'), url = URL.createObjectURL(blob);
  link.href = url;
  link.download = name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 10000);
}
$('#pack').onclick = () => save(datapack(courseShown, $('#clear').checked), `minepather-course-${courseShown.seed}-${courseShown.mc}.zip`);

// --- updates: only when asked
const NEWEST = 'https://raw.githubusercontent.com/svgbml/MinePather/main/tools/parkour/index.html';
const version = +$('meta[name=page-version]').content;
$('#version').textContent = version;
$('#update').onclick = async () => {
  const button = $('#update'), say = text => { $('#updated').textContent = text; };
  button.disabled = true;
  say('Checking…');
  try {
    const answer = await fetch(NEWEST, { cache: 'no-store' });
    if (!answer.ok) throw new Error(`GitHub answered ${answer.status}`);
    const page = await answer.text(), there = /<meta name="page-version" content="(\d+)">/.exec(page);
    if (!there) throw new Error('the page there has no version');
    if (+there[1] > version) {
      save(new Blob([page], { type: 'text/html' }), 'MinePather-Parkour.html');
      say(`Version ${there[1]} is downloaded. Open that file from now on instead of this one (version ${version}).`);
    } else say(`This is the newest version (${version}).`);
  } catch (e) {
    say(`Couldn’t check: ${e.message}. You have version ${version}.`);
  }
  button.disabled = false;
};

// --- tabs
const tabs = $$('[role=tab]');
function open(tab) {
  for (const t of tabs) {
    const on = t === tab;
    t.setAttribute('aria-selected', on);
    t.tabIndex = on ? 0 : -1;
    document.getElementById(t.getAttribute('aria-controls')).hidden = !on;
  }
  rest(null);
  if (view) view.show([], [], []);
  if (tab.id === 'tab-jump') { if (jumpShown) showJump(true); else calculate(); } else if (courseShown) showCourse(); else build();
}
for (const t of tabs) {
  t.onclick = () => open(t);
  t.onkeydown = e => { if (e.key === 'ArrowRight' || e.key === 'ArrowLeft') { const o = tabs[1 - tabs.indexOf(t)]; o.focus(); open(o); } };
}
unpacked.catch(() => fill($('#verdict'), 'no', 'Can’t calculate here', [TOO_OLD]));
calculate();
