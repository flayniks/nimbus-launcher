// Runs in the recorder's page: pictures and sound made up here, through the same code as the real ones.
window.feed = async () => {
  const sleep = (ms) => new Promise((r) => { setTimeout(r, ms); });
  const gen = new MediaStreamTrackGenerator({ kind: 'video' });
  const out = gen.writable.getWriter();
  // a tone, on a clock that has nothing to do with the pictures'
  const tone = new MediaStreamTrackGenerator({ kind: 'audio' });
  const say = tone.writable.getWriter();
  let said = 0;
  const from = performance.now();
  setInterval(() => {
    for (; said * 10 < performance.now() - from; said++) {
      const d = new Float32Array(960);
      for (let i = 0; i < 480; i++) d[i] = d[480 + i] = Math.sin((said * 480 + i) * 0.06) * 0.5;
      say.write(new AudioData({ format: 'f32-planar', sampleRate: 48000, numberOfFrames: 480, numberOfChannels: 2, timestamp: 5e12 + said * 10_000, data: d }));
    }
  }, 10);
  window.nimbusClip.listen(tone);
  window.nimbusClip.record(gen);
  const t0 = performance.now();
  const show = async (w, h, ms, fill = 'rgb(0,200,0)') => {
    const c = new OffscreenCanvas(w, h);
    const x = c.getContext('2d');
    for (const end = performance.now() + ms; performance.now() < end; await sleep(33)) {
      x.fillStyle = fill;
      x.fillRect(0, 0, w, h);
      const f = new VideoFrame(c, { timestamp: Math.round((performance.now() - t0) * 1000) });
      await out.write(f);
    }
  };
  await show(640, 360, 2500);
  await show(1, 1, 5000, '#000'); // minimised
  await show(640, 360, 2500);
  const real = VideoEncoder.prototype.encode;
  let n = 0;
  VideoEncoder.prototype.encode = function encode(...a) {
    if (++n === 5) { VideoEncoder.prototype.encode = real; this.close(); throw new Error('the encoder gave up'); }
    return real.apply(this, a);
  };
  await show(640, 360, 1500);
  return true;
};
null;
