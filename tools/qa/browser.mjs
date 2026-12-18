// QA only: headless Chrome driven over HTTP on :9333 (see README.md for the commands).
// Usage: node browser.mjs OUT_DIR [fake-microphone.wav]
import http from 'node:http'; import fs from 'node:fs'; import { spawn } from 'node:child_process'; import zlib from 'node:zlib';
const OUT = process.argv[2]; fs.mkdirSync(OUT, { recursive: true });
const chrome = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', ['--headless=new', '--remote-debugging-port=9444', '--user-data-dir=' + OUT + '/profile', '--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--autoplay-policy=no-user-gesture-required', '--window-size=1280,900', '--no-first-run', '--use-fake-ui-for-media-stream', '--use-fake-device-for-media-stream', ...(process.argv[3] ? ['--use-file-for-fake-audio-capture=' + process.argv[3]] : []), 'about:blank'], { stdio: ['ignore','ignore',fs.openSync(OUT+'/chrome.err','a')] });
for (let i=0;i<30;i++){ try { await fetch('http://127.0.0.1:9444/json'); break; } catch { await new Promise(r => setTimeout(r, 1000)); } }
const targets = await (await fetch('http://127.0.0.1:9444/json')).json();
const page = targets.find(t => t.type === 'page');
let ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise(r => ws.onopen = r);
let id = 0; const pending = new Map(); const logs = [];
const onMessage = ev => {
  const m = JSON.parse(ev.data);
  if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); return; }
  if (m.method === 'Fetch.requestPaused') { shorten(m.params); return; }
  if (m.method === 'Runtime.consoleAPICalled') logs.push(`[console.${m.params.type}] ` + m.params.args.map(a => a.value ?? a.description ?? '').join(' '));
  else if (m.method === 'Runtime.exceptionThrown') logs.push('[exception] ' + (m.params.exceptionDetails.exception?.description || m.params.exceptionDetails.text));
  else if (m.method === 'Log.entryAdded') logs.push(`[log.${m.params.entry.level}] ${m.params.entry.text} ${m.params.entry.url || ''}`);
  else if (m.method === 'Network.responseReceived') { const r = m.params.response; if (r.status >= 400 || /\/v1\//.test(r.url)) logs.push(`[net] ${r.status} ${r.url}`); reqs.set(m.params.requestId, r.url); }
  else if (m.method === 'Network.loadingFailed') logs.push('[netfail] ' + m.params.errorText + ' ' + (reqs.get(m.params.requestId) || ''));
  else if (m.method === 'Network.loadingFinished') { const u = reqs.get(m.params.requestId); if (u && /\/v1\/mock\/.*(section|start)/.test(u)) bodies.push([u, m.params.requestId]); }
};
ws.onmessage = onMessage;

function decode(buf){let pos=8,w,h,ct=6,idat=[];while(pos<buf.length){const len=buf.readUInt32BE(pos),type=buf.toString('ascii',pos+4,pos+8);const d=buf.subarray(pos+8,pos+8+len);if(type==='IHDR'){w=d.readUInt32BE(0);h=d.readUInt32BE(4);ct=d[9];}if(type==='IDAT')idat.push(d);pos+=12+len;}
const raw=zlib.inflateSync(Buffer.concat(idat));const bpp=ct===6?4:3,stride=w*bpp;const out=Buffer.alloc(h*stride);
for(let y=0;y<h;y++){const f=raw[y*(stride+1)];for(let x=0;x<stride;x++){const v=raw[y*(stride+1)+1+x];const a=x>=bpp?out[y*stride+x-bpp]:0,b=y>0?out[(y-1)*stride+x]:0,c=(x>=bpp&&y>0)?out[(y-1)*stride+x-bpp]:0;let r=v;if(f===1)r=v+a;else if(f===2)r=v+b;else if(f===3)r=v+((a+b)>>1);else if(f===4){const pp=a+b-c,pa=Math.abs(pp-a),pb=Math.abs(pp-b),pc=Math.abs(pp-c);r=v+(pa<=pb&&pa<=pc?a:pb<=pc?b:c);}out[y*stride+x]=r&255;}}
return {w,h,bpp,px:out};}
async function greenButtons(){const r=await send('Page.captureScreenshot',{format:'png'});const {w,h,bpp,px}=decode(Buffer.from(r.result.data,'base64'));const rows=[];for(let y=0;y<h;y++){let x0=-1,x1=-1,cnt=0;for(let x=0;x<w;x++){const i=(y*w+x)*bpp;if(Math.abs(px[i]-75)<14&&Math.abs(px[i+1]-197)<14&&Math.abs(px[i+2]-141)<14){if(x0<0)x0=x;x1=x;cnt++;}}if(cnt>250)rows.push([y,x0,x1]);}
const blocks=[];for(const r of rows){const b=blocks[blocks.length-1];if(b&&r[0]-b.y1<=2){b.y1=r[0];}else blocks.push({y0:r[0],y1:r[0],x0:r[1],x1:r[2]});}return blocks.map(b=>({x:Math.round((b.x0+b.x1)/2),y:Math.round((b.y0+b.y1)/2),h:b.y1-b.y0}));}
const reqs = new Map(); const bodies = [];
const pause = ms => new Promise(r => setTimeout(r, ms));
const clickAt = async (x, y) => { for (const type of ['mouseMoved', 'mousePressed', 'mouseReleased']) await send('Input.dispatchMouseEvent', { type, x, y, button: 'left', clickCount: 1 }); };
// Signs in on the web app with the fake auth (any password). The learner profile is created first through the API, so the
// app opens on Home and not on onboarding. [exam] is the profile's target exam code (optional).
async function signin(email, exam) {
  const t = await (await fetch('http://localhost:54321/auth/v1/token?grant_type=password', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ email, password: 'x' }) })).json();
  const profile = { nativeLanguage: 'pt', goals: ['exam'], dailyMinutes: 20, displayName: 'QA', birthYear: 1990, country: 'other', targetExam: exam || 'cambridge_c1_advanced' };
  const r = await fetch('http://localhost:8080/v1/me/profile', { method: 'PUT', headers: { authorization: 'Bearer ' + t.access_token, 'content-type': 'application/json' }, body: JSON.stringify(profile) });
  await send('Page.navigate', { url: 'http://localhost:3000/' }); await pause(1500);
  await send('Runtime.evaluate', { expression: 'localStorage.clear(); sessionStorage.clear(); location.reload()' }); await pause(10000);
  await clickAt(640, 366); await pause(600); await send('Input.insertText', { text: email }); await pause(400);
  await clickAt(640, 426); await pause(600); await send('Input.insertText', { text: 'password1' }); await pause(400);
  await key('Enter', 'Enter', 13, '\r'); await pause(6000);
  return 'profile ' + r.status + ', signed in as ' + email;
}
// Short sections (/short?on=1): the mock test's section bodies keep one question each, so the browser reaches the result
// screen in a few clicks. /short?on=types keeps one question of every kind instead: each part with its first question
// (answers name their part by position, so no part is dropped) and one speaking question per kind and timing.
// The server counts the questions the page never showed as unanswered.
let shortMode = 'off';
const SHORT_PATTERNS = [{ urlPattern: '*/v1/mock/*/sections/*/start', requestStage: 'Response' }, { urlPattern: '*/v1/mock/*/sections/*/submit', requestStage: 'Response' }];
function trim(stage) {
  if (!stage) return stage;
  if (shortMode === 'types') {
    if (stage.parts?.length) stage.parts = stage.parts.map(p => ({ ...p, set: { ...p.set, items: p.set.items.slice(0, 1) } }));
    if (stage.speaking?.length) { const seen = new Set(); stage.speaking = stage.speaking.filter(s => { const k = [s.kind, s.seconds, s.prepSeconds].join('/'); if (seen.has(k)) return false; seen.add(k); return true; }); }
    return stage;
  }
  if (stage.parts?.length) stage.parts = stage.parts.slice(0, 1).map(p => ({ ...p, set: { ...p.set, items: p.set.items.slice(0, 1) } }));
  if (stage.speaking?.length) stage.speaking = stage.speaking.slice(0, 1);
  return stage;
}
async function shorten(p) {
  if (p.request.method !== 'POST' || p.responseStatusCode !== 200) return send('Fetch.continueRequest', { requestId: p.requestId });
  try {
    const r = await send('Fetch.getResponseBody', { requestId: p.requestId });
    let text = r.result.base64Encoded ? Buffer.from(r.result.body, 'base64').toString() : r.result.body;
    const j = JSON.parse(text);
    if (/\/submit$/.test(new URL(p.request.url).pathname)) { if (j.next) j.next = trim(j.next); } else trim(j);
    text = JSON.stringify(j);
    logs.push('[short] ' + p.request.url);
    await send('Fetch.fulfillRequest', { requestId: p.requestId, responseCode: p.responseStatusCode, responseHeaders: p.responseHeaders.filter(h => !/^content-(length|encoding)$/i.test(h.name)), body: Buffer.from(text).toString('base64') });
  } catch (e) { logs.push('[short failed] ' + e); await send('Fetch.continueRequest', { requestId: p.requestId }); }
}
// Every call gives up after 10 s. Then the session is replaced: with a recording playing and the microphone open, Chrome
// sometimes stops answering a session for good while a new one works. The call is tried once more on the new session.
const call = (method, params = {}) => new Promise(r => {
  const i = ++id; pending.set(i, r); ws.send(JSON.stringify({ id: i, method, params }));
  setTimeout(() => { if (pending.delete(i)) r({ timedOut: true, error: { message: 'timeout: ' + method } }); }, 10000);
});
let reconnecting = null;
const send = async (method, params = {}) => {
  if (reconnecting) await reconnecting;
  const m = await call(method, params);
  if (!m.timedOut) return m;
  logs.push('[cdp timeout, new session] ' + method);
  reconnecting ??= reconnect().finally(() => { reconnecting = null; });
  await reconnecting;
  return call(method, params);
};
async function reconnect() {
  try { ws.close(); } catch (e) {}
  const t = (await (await fetch('http://127.0.0.1:9444/json')).json()).find(t => t.type === 'page');
  ws = new WebSocket(t.webSocketDebuggerUrl); ws.onmessage = onMessage;
  await new Promise(r => ws.onopen = r);
  await setup(call);
}
// What a session needs: the events read by /logs, the page scripts, the 1280×900 page and focus, and short sections if on.
async function setup(c) {
await c('Runtime.enable'); await c('Log.enable'); await c('Network.enable'); await c('Page.enable');
// No cache: a rebuilt web app (start.sh after a client change) is what the next page load gets, not the copy from before.
await c('Network.setCacheDisabled', { cacheDisabled: true });
await c('Page.addScriptToEvaluateOnNewDocument', { source: `window.__plays=[];const o=HTMLMediaElement.prototype.play;HTMLMediaElement.prototype.play=function(){window.__plays.push(this.src);console.log('PLAY '+this.src);return o.apply(this,arguments)};` });
// The fake microphone. Chrome's sandbox cannot read --use-file-for-fake-audio-capture, so the pages get the sentence from
// the local CDN (start.sh puts it at /qa-mic.wav) through a getUserMedia of their own, played in a loop.
await c('Page.addScriptToEvaluateOnNewDocument', { source: `(() => {
  if (!navigator.mediaDevices) return;
  let audio = null; const ctx = new AudioContext();
  const load = () => audio ? Promise.resolve(audio) : fetch('http://localhost:54322/qa-mic.wav').then(r => r.arrayBuffer()).then(b => ctx.decodeAudioData(b)).then(a => audio = a);
  navigator.mediaDevices.getUserMedia = async () => {
    const a = await load(); if (ctx.state !== 'running') await ctx.resume();
    const src = ctx.createBufferSource(); src.buffer = a; src.loop = true;
    const dst = ctx.createMediaStreamDestination(); src.connect(dst); src.start();
    dst.stream.getAudioTracks().forEach(t => { const stop = t.stop.bind(t); t.stop = () => { try { src.stop(); } catch (e) {} stop(); }; });
    return dst.stream;
  };
})();` });
await c('Emulation.setDeviceMetricsOverride', { width: 1280, height: 900, deviceScaleFactor: 1, mobile: false });
await c('Emulation.setFocusEmulationEnabled',{enabled:true}); await c('Page.bringToFront');
  if (shortMode !== 'off') await c('Fetch.enable', { patterns: SHORT_PATTERNS });
}
await setup(send);
let n = 0;
const key = async (k, code, vk, text) => { await send('Input.dispatchKeyEvent', { type: 'keyDown', key: k, code, windowsVirtualKeyCode: vk, text }); await send('Input.dispatchKeyEvent', { type: 'keyUp', key: k, code, windowsVirtualKeyCode: vk }); };
http.createServer(async (req, res) => {
  const u = new URL(req.url, 'http://x'); const q = Object.fromEntries(u.searchParams); let out = 'ok';
  try {
    if (u.pathname === '/go') await send('Page.navigate', { url: q.url });
    else if (u.pathname === '/click') { const x = +q.x, y = +q.y; await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y }); await send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 }); await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 }); }
    else if (u.pathname === '/type') { for (const ch of q.text) { await send('Input.dispatchKeyEvent', { type: 'keyDown', key: ch, text: ch, unmodifiedText: ch }); await send('Input.dispatchKeyEvent', { type: 'keyUp', key: ch }); } }
    else if (u.pathname === '/insert') { await send('Input.insertText', { text: q.text }); }
    else if (u.pathname === '/key') { const m = { Enter: [13, 'Enter'], Tab: [9, 'Tab'], Backspace: [8, 'Backspace'], Escape: [27, 'Escape'], End: [35, 'End'], PageDown: [34, 'PageDown'] }[q.k]; await key(q.k, m[1], m[0], q.k === 'Enter' ? '\r' : undefined); }
    else if (u.pathname === '/scroll') await send('Input.dispatchMouseEvent', { type: 'mouseWheel', x: +(q.x || 640), y: +(q.y || 450), deltaX: 0, deltaY: +q.dy });
    else if (u.pathname === '/shot') { const r = await send('Page.captureScreenshot', { format: 'png' }); fs.writeFileSync(`${OUT}/${q.name}.png`, Buffer.from(r.result.data, 'base64')); out = `${OUT}/${q.name}.png`; }
    else if (u.pathname === '/eval') { const r = await send('Runtime.evaluate', { expression: q.js, returnByValue: true }); out = JSON.stringify(r.result.result?.value ?? r.result); }
    else if (u.pathname === '/logs') { out = logs.join('\n'); if (q.clear) logs.length = 0; }
    else if (u.pathname === '/bodies') { out = ''; for (const [url, rid] of bodies.splice(0)) { const b = await send('Network.getResponseBody', { requestId: rid }); fs.writeFileSync(`${OUT}/body-${++n}.json`, b.result.body || ''); out += url + ' -> ' + `${OUT}/body-${n}.json\n`; } }
    else if (u.pathname === '/green') { out = JSON.stringify(await greenButtons()); }
    else if (u.pathname === '/next') { const g = (await greenButtons()).filter(b => b.h > 25); if (!g.length) out = 'NONE'; else { const b = g[g.length-1]; for (const t of ['mouseMoved','mousePressed','mouseReleased']) await send('Input.dispatchMouseEvent', { type: t, x: b.x, y: b.y, button: 'left', clickCount: 1 }); out = JSON.stringify(b); } }
    else if (u.pathname === '/short') { shortMode = q.on === 'types' ? 'types' : q.on === '1' ? 'one' : 'off'; if (shortMode !== 'off') await send('Fetch.enable', { patterns: SHORT_PATTERNS }); else await send('Fetch.disable'); out = 'short ' + shortMode; }
    else if (u.pathname === '/signin') out = await signin(q.email || 'qa@example.test', q.exam || '');
    else if (u.pathname === '/quit') { out = 'bye'; res.end(out); chrome.kill(); process.exit(0); }
  } catch (e) { out = 'ERR ' + e; }
  res.end(out);
}).listen(9333, '127.0.0.1', () => console.log('ctl on 9333'));
