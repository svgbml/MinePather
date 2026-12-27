// Runs the physics beside the page: {id, call, args} in, {id, answer} out, and {id, placed} for each jump of a course.
let physics, current;
self.placed = n => postMessage({ id: current, placed: n });
onmessage = async e => {
  if (e.data.wasm) {
    physics = TeaVM.wasmGC.load(e.data.wasm).then(t => t.exports);
    physics.catch(() => postMessage({ failed: true }));
    return;
  }
  const { id, call, args } = e.data;
  try {
    const exports = await physics;
    current = id;
    postMessage({ id, answer: JSON.parse(exports[call](...args)) });
  } catch (err) {
    postMessage({ id, answer: { error: String(err && err.message || err) } });
  }
};
