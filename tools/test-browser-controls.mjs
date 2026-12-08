import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import vm from 'node:vm';

const source = readFileSync(new URL('../app/src/main/assets/browser-video-controls.js', import.meta.url), 'utf8');
function environment(videos) {
  const window = {};
  const control = vm.runInNewContext(source, { window, document: { querySelectorAll: () => videos } });
  return { window, control };
}
function video(overrides = {}) {
  return {
    paused: true, currentTime: 20, duration: 100, clientWidth: 640, clientHeight: 360,
    play() { this.paused = false; return Promise.resolve(); },
    pause() { this.paused = true; }, ...overrides
  };
}
const settle = () => new Promise(resolve => setImmediate(resolve));

test('blocked play remains pending until rejection and reports blocked', async () => {
  const v = video({ play() { return Promise.reject({ name: 'NotAllowedError' }); } });
  const { window, control } = environment([v]);
  assert.equal(control('Play/Pause', 1), 'pending');
  await settle();
  assert.equal(window.__jiraVrMediaCommand.status, 'blocked');
  assert.equal(v.paused, true);
});
test('successful play is confirmed after its promise resolves', async () => {
  const { window, control } = environment([video()]);
  assert.equal(control('Play/Pause', 2), 'pending');
  await settle();
  assert.equal(window.__jiraVrMediaCommand.status, 'playing');
});
test('pause stops the playing video before a larger paused video', () => {
  const playing = video({ paused: false });
  const paused = video({ clientWidth: 1920, clientHeight: 1080 });
  const { control } = environment([paused, playing]);
  assert.equal(control('Play/Pause', 3), 'paused');
  assert.equal(playing.paused, true);
  assert.equal(paused.paused, true);
});
test('missing top-level video returns an explicit status', () => {
  assert.equal(environment([]).control('Play/Pause', 4), 'no-video');
});
test('seek clamps at start and finite duration', () => {
  const v = video({ currentTime: 4, duration: 8 });
  const { control } = environment([v]);
  assert.equal(control('-10s', 5), 'seeked');
  assert.equal(v.currentTime, 0);
  assert.equal(control('+10s', 6), 'seeked');
  assert.equal(v.currentTime, 8);
});
test('an older play promise cannot change the latest command status', async () => {
  let finish;
  const v = video({ play() { return new Promise(resolve => { finish = resolve; }); } });
  const { window, control } = environment([v]);
  control('Play/Pause', 7);
  control('+10s', 8);
  finish();
  await settle();
  assert.equal(window.__jiraVrMediaCommand.id, 8);
  assert.equal(window.__jiraVrMediaCommand.status, 'seeked');
});
