'use strict';
// A stand-in for Minecraft in its own process: a green window with something moving in it.
const { app, BrowserWindow, screen } = require('electron');

app.disableHardwareAcceleration();
app.setPath('userData', process.env.FAKE_GAME_DATA);
app.whenReady().then(async () => {
  let win = null;
  const open = async (title, w, h) => {
    const old = win;
    win = new BrowserWindow({ x: 20, y: 20, width: w, height: h, useContentSize: true, webPreferences: { backgroundThrottling: false } });
    win.setMenu(null);
    win.on('page-title-updated', (e) => e.preventDefault());
    await win.loadURL(`data:text/html,<body style="margin:0;background:rgb(0,200,0);overflow:hidden"><div id=a style="position:absolute;bottom:0;height:12px;width:60px;background:white"></div><script>let x=0;setInterval(()=>{a.style.left=(x=(x+7)%25400)+'px'},16)</script>`);
    win.setTitle(title);
    if (old) old.destroy();
  };
  app.on('window-all-closed', () => {});
  process.on('message', async (m) => {
    if (m.open) await open(m.open, m.width || 854, m.height || 480);
    if (m.size) win.setContentSize(...m.size);
    if (m.minimise) win.minimize();
    if (m.restore) { win.restore(); win.show(); }
    if (m.quit) app.exit(0);
    process.send({ done: true, display: screen.getPrimaryDisplay().size });
  });
  process.send({ ready: true });
});
process.on('disconnect', () => app.exit(0));
