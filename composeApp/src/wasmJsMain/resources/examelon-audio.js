// Browser audio for Examelon: clip playback and microphone recording as 16 kHz mono 16-bit WAV.
window.examelonAudio = (() => {
  const TARGET_RATE = 16000;
  let audio = null;
  let rec = null; // { stream, ctx, source, node, chunks, rate }

  function play(url, onEnd) {
    stopPlayback();
    const a = new Audio(url);
    audio = a;
    // onEnd(true) only when the clip played to its end; a failure also ends playback, but is not "listened".
    const finish = (completed) => () => { if (audio === a) { audio = null; onEnd(completed); } };
    a.addEventListener('ended', finish(true));
    a.addEventListener('error', finish(false));
    a.play().catch(finish(false));
  }

  // Plays startMs..endMs of the clip, then stops and reports it as played to the end.
  function playRange(url, startMs, endMs, onEnd) {
    stopPlayback();
    const a = new Audio(url);
    audio = a;
    const finish = (completed) => () => { if (audio === a) { audio = null; a.pause(); onEnd(completed); } };
    const end = endMs / 1000;
    a.addEventListener('timeupdate', () => { if (a.currentTime >= end) finish(true)(); });
    a.addEventListener('ended', finish(true));
    a.addEventListener('error', finish(false));
    a.addEventListener('loadedmetadata', () => { a.currentTime = startMs / 1000; a.play().catch(finish(false)); }, { once: true });
    a.load();
  }

  // Warms the browser's HTTP cache (the CDN marks clips as cacheable for a long time), so the next play needs no download.
  function prefetch(url) {
    try { fetch(url, { mode: 'no-cors' }).catch(() => {}); } catch (e) { /* offline: playback will try again */ }
  }

  function stopPlayback() {
    if (audio) { const a = audio; audio = null; a.pause(); a.src = ''; }
  }

  async function startRecording(onResult) {
    cancelRecording();
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true },
      });
      const ctx = new (window.AudioContext || window.webkitAudioContext)();
      await ctx.resume();
      const source = ctx.createMediaStreamSource(stream);
      // ScriptProcessor is deprecated but works in every browser without a separate worklet file.
      const node = ctx.createScriptProcessor(4096, 1, 1);
      const chunks = [];
      node.onaudioprocess = (e) => chunks.push(new Float32Array(e.inputBuffer.getChannelData(0)));
      source.connect(node);
      node.connect(ctx.destination); // required for onaudioprocess to fire; the output stays silent
      rec = { stream, ctx, source, node, chunks, rate: ctx.sampleRate };
      onResult(true);
    } catch (e) {
      console.warn('Microphone unavailable', e);
      onResult(false);
    }
  }

  function release(r) {
    r.node.onaudioprocess = null;
    r.source.disconnect();
    r.node.disconnect();
    r.stream.getTracks().forEach((t) => t.stop());
    r.ctx.close();
  }

  function cancelRecording() {
    if (rec) { const r = rec; rec = null; release(r); }
  }

  function stopRecording(onResult) {
    if (!rec) { onResult(''); return; }
    const r = rec;
    rec = null;
    release(r);
    onResult(toBase64(encodeWav(resample(concat(r.chunks), r.rate))));
  }

  function concat(chunks) {
    const out = new Float32Array(chunks.reduce((n, c) => n + c.length, 0));
    let at = 0;
    for (const c of chunks) { out.set(c, at); at += c.length; }
    return out;
  }

  // Averages the input samples that fall into each output sample (a cheap low-pass), then interpolates.
  function resample(input, rate) {
    if (rate === TARGET_RATE) return input;
    const ratio = rate / TARGET_RATE;
    const out = new Float32Array(Math.floor(input.length / ratio));
    for (let i = 0; i < out.length; i++) {
      const start = Math.floor(i * ratio);
      const end = Math.min(input.length, Math.max(start + 1, Math.floor((i + 1) * ratio)));
      let sum = 0;
      for (let j = start; j < end; j++) sum += input[j];
      out[i] = sum / (end - start);
    }
    return out;
  }

  function encodeWav(samples) {
    const buf = new ArrayBuffer(44 + samples.length * 2);
    const v = new DataView(buf);
    const str = (at, s) => { for (let i = 0; i < s.length; i++) v.setUint8(at + i, s.charCodeAt(i)); };
    str(0, 'RIFF'); v.setUint32(4, 36 + samples.length * 2, true); str(8, 'WAVE');
    str(12, 'fmt '); v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true);
    v.setUint32(24, TARGET_RATE, true); v.setUint32(28, TARGET_RATE * 2, true);
    v.setUint16(32, 2, true); v.setUint16(34, 16, true);
    str(36, 'data'); v.setUint32(40, samples.length * 2, true);
    for (let i = 0; i < samples.length; i++) {
      const s = Math.max(-1, Math.min(1, samples[i]));
      v.setInt16(44 + i * 2, s < 0 ? s * 0x8000 : s * 0x7fff, true);
    }
    return new Uint8Array(buf);
  }

  function toBase64(bytes) {
    let bin = '';
    for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
    return btoa(bin);
  }

  return { play, playRange, prefetch, stopPlayback, startRecording, stopRecording, cancelRecording };
})();
