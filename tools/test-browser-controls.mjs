import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import vm from 'node:vm';

const source = readFileSync(new URL('../app/src/main/assets/browser-video-controls.js', import.meta.url), 'utf8');
const regionSource = readFileSync(new URL('../app/src/main/assets/browser-video-region.js', import.meta.url), 'utf8');
const videoStatus = readFileSync(new URL('../app/src/main/assets/browser-video-status.js', import.meta.url), 'utf8');
function environment(videos, frames = []) {
  const window = {};
  const document = { querySelectorAll: selector => selector === 'video' ? videos : frames };
  const control = vm.runInNewContext(source, { window, document });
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
test('watch action leaves an already playing movie running', () => {
  const v = video({ paused: false });
  assert.equal(environment([v]).control('Play if paused', 11), 'playing');
  assert.equal(v.paused, false);
});
test('detection recognizes a ready website video before it starts playing', () => {
  const v = video({ readyState: 1 });
  const document = { querySelectorAll: selector => selector === 'video' ? [v] : [] };
  const result = vm.runInNewContext(videoStatus, { document });
  assert.equal(result.paused, true);
  assert.equal(result.duration, 100);
});
test('only a visible provider prompt on a paused player reports an app handoff', () => {
  const v = video({ readyState: 1 });
  const prompt = { innerText: 'Watch in BiliBili', getBoundingClientRect: () => ({ width: 80, height: 30 }) };
  const document = {
    location: { hostname: 'www.bilibili.tv' },
    querySelectorAll: selector => selector === 'video' ? [v] : selector === 'iframe' ? [] : [prompt]
  };
  const inspect = () => vm.runInNewContext(videoStatus, { document }).issue;
  assert.equal(inspect(), 'app-required');
  v.paused = false;
  assert.equal(inspect(), null);
  v.paused = true;
  prompt.getBoundingClientRect = () => ({ width: 0, height: 0 });
  assert.equal(inspect(), null);
  v.error = { code: 4 };
  assert.equal(inspect(), 'media-error');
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
test('seeks an active video in an accessible embedded player', () => {
  const embedded = video({ paused: false });
  const frame = { contentDocument: { querySelectorAll: selector => selector === 'video' ? [embedded] : [] } };
  assert.equal(environment([video()], [frame]).control('+10s', 9), 'seeked');
  assert.equal(embedded.currentTime, 30);
});
test('a cross-origin frame does not block other controls or become a seek target', () => {
  assert.equal(environment([], [{ contentDocument: null }]).control('+10s', 10), 'no-video');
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

function browserRegion({ rect = { left: 100, top: 100, width: 600, height: 350 },
                         style = {}, fullscreen = false, wrapper = false, parent = null } = {}) {
  const htmlVideo = video({
    tagName: 'VIDEO', videoWidth: 640, videoHeight: 180,
    offsetWidth: 640, offsetHeight: 360, getBoundingClientRect: () => rect, parentElement: parent
  });
  const document = {
    querySelectorAll: () => [htmlVideo],
    fullscreenElement: fullscreen ? (wrapper ? { querySelectorAll: () => [htmlVideo] } : htmlVideo) : null
  };
  const visualViewport = { width: 800, height: 600, offsetLeft: 0, offsetTop: 0 };
  const getComputedStyle = element => element === htmlVideo ? {
    visibility: 'visible', transform: 'none', clipPath: 'none', objectFit: 'contain',
    objectPosition: '50% 50%', padding: '0px', ...style
  } : element.style;
  const locate = vm.runInNewContext(regionSource, { window: { visualViewport }, document, getComputedStyle });
  const result = locate(fullscreen, 16 / 9);
  return result && Array.from(result);
}

test('inline stereo crop uses the intrinsic video inside a letterboxed element', () => {
  assert.deepEqual(browserRegion(), [0.125, 0.3177083333333333, 0.75, 0.28125, 32 / 9]);
});

test('accepts letterboxing clipped by a streaming player when the picture still fits', () => {
  const parent = {
    style: { transform: 'none', clipPath: 'none', overflowX: 'hidden', overflowY: 'hidden' },
    getBoundingClientRect: () => ({ left: 100, top: 185, right: 700, bottom: 365 })
  };
  assert.deepEqual(browserRegion({
    rect: { left: 100, top: 100, right: 700, bottom: 450, width: 600, height: 350 }, parent
  }), [0.125, 0.3177083333333333, 0.75, 0.28125, 32 / 9]);
});

test('native fullscreen stereo excludes virtual display letterboxing', () => {
  assert.deepEqual(browserRegion({ fullscreen: true }), [0, .25, 1, .5, 32 / 9]);
  assert.equal(browserRegion({ fullscreen: true, wrapper: true }), null);
});

test('clipped or transformed inline elements cannot be passed off as stereo frames', () => {
  assert.equal(browserRegion({ rect: { left: -40, top: 100, width: 600, height: 350 } }), null);
  assert.equal(browserRegion({ style: { transform: 'matrix(-1,0,0,1,0,0)' } }), null);
  const parent = {
    style: { transform: 'none', clipPath: 'none', overflowX: 'hidden', overflowY: 'visible' },
    getBoundingClientRect: () => ({ left: 50, right: 550 })
  };
  assert.equal(browserRegion({
    parent, rect: { left: 100, right: 700, top: 100, bottom: 450, width: 600, height: 350 }
  }), null);
});
