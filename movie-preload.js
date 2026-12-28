'use strict';
// The hidden window that plays a clip for the game: takes commands from the main process, gives pictures back.
const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('movie', {
  on(fn) {
    ipcRenderer.on('movie:cmd', (_e, msg) => fn(msg));
  },
  /** `data`: a picture's pixels, if there is one. */
  send(msg, data) {
    ipcRenderer.send('movie:event', msg, data);
  },
});
