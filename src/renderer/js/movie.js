// Plays a clip for the gallery inside the game (src/core/gamemedia.js): the sound comes out here, the pictures are
// scaled to what the game asked for and go to it as plain pixels, one at a time.
const video = document.createElement('video');
const canvas = document.createElement('canvas');
const g = canvas.getContext('2d', { willReadFrequently: true, alpha: false });
const FPS = 30;

let room = { w: 1, h: 1 };
let ready = true; // the last picture is on its way to the game
let dirty = true; // there's something new to show even though it isn't playing
let told = 0;
let trouble = false;

const state = () => ({ time: video.currentTime || 0, length: Number.isFinite(video.duration) ? video.duration : 0, paused: video.paused, ended: video.ended, trouble });

function fit() {
  const k = Math.min(1, room.w / video.videoWidth, room.h / video.videoHeight);
  canvas.width = Math.max(1, Math.round(video.videoWidth * k));
  canvas.height = Math.max(1, Math.round(video.videoHeight * k));
  g.imageSmoothingQuality = 'medium';
}

function tick() {
  if (!ready) return;
  const moving = !video.paused && !video.ended && !video.seeking;
  const shows = video.readyState >= 2 && video.videoWidth > 0;
  if (shows && (moving || dirty)) {
    if (!moving && !video.seeking) dirty = false;
    g.drawImage(video, 0, 0, canvas.width, canvas.height);
    const { data } = g.getImageData(0, 0, canvas.width, canvas.height);
    ready = false;
    told = performance.now();
    window.movie.send({ w: canvas.width, h: canvas.height, ...state() }, new Uint8Array(data.buffer));
  } else if (performance.now() - told > 1000) {
    // nothing new, but the game should know we're still here
    ready = false;
    told = performance.now();
    window.movie.send(state());
  }
}

for (const e of ['seeked', 'loadeddata', 'pause', 'ended', 'play']) video.addEventListener(e, () => { dirty = true; });
video.addEventListener('loadedmetadata', fit);
video.addEventListener('resize', fit);
video.addEventListener('error', () => { trouble = true; told = 0; });

window.movie.on((msg) => {
  switch (msg.type) {
    case 'open':
      room = { w: msg.w, h: msg.h };
      video.crossOrigin = 'anonymous'; // or its pixels couldn't be read
      video.volume = msg.volume;
      video.preservesPitch = true;
      video.src = msg.url;
      video.play().catch(() => {});
      setInterval(tick, 1000 / FPS);
      break;
    case 'next': ready = true; break;
    case 'play':
      if (video.ended) video.currentTime = 0;
      video.play().catch(() => {});
      break;
    case 'pause': video.pause(); break;
    case 'seek':
      video.currentTime = Math.min(msg.to, Math.max(0, (video.duration || 0) - 0.05));
      break;
    case 'volume': video.volume = msg.to; break;
    default:
  }
});
