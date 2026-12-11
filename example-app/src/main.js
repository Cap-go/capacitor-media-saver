import './style.css';

import { Capacitor } from '@capacitor/core';
import { MediaSaver } from '@capgo/capacitor-media-saver';

// @capgo/capacitor-updater has no Capacitor 9 release yet. No-op stand-in for the example app until it does.
const CapacitorUpdater = {
  notifyAppReady: async () => undefined,
};

const SAMPLE_GIF_DATA_URL =
  'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7';

const output = document.getElementById('plugin-output');
const albumInput = document.getElementById('album-name');

const setOutput = (value) => {
  output.textContent = typeof value === 'string' ? value : JSON.stringify(value, null, 2);
};

const createSamplePhotoDataUrl = () => {
  const canvas = document.createElement('canvas');
  canvas.width = 256;
  canvas.height = 256;
  const ctx = canvas.getContext('2d');
  if (ctx) {
    ctx.fillStyle = '#0f172a';
    ctx.fillRect(0, 0, 256, 256);
    ctx.fillStyle = '#20a7ff';
    ctx.fillRect(32, 32, 192, 192);
    ctx.fillStyle = '#f8fafc';
    ctx.font = 'bold 28px sans-serif';
    ctx.fillText('Capgo', 82, 138);
  }
  return canvas.toDataURL('image/png');
};

if (Capacitor.isNativePlatform()) {
  void CapacitorUpdater.notifyAppReady().catch((error) => {
    console.error('CapacitorUpdater.notifyAppReady failed', error);
  });
}

document.getElementById('check-permissions').addEventListener('click', async () => {
  try {
    setOutput(await MediaSaver.checkPermissions());
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

document.getElementById('request-permissions').addEventListener('click', async () => {
  try {
    setOutput(await MediaSaver.requestPermissions());
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

document.getElementById('save-photo').addEventListener('click', async () => {
  try {
    const result = await MediaSaver.savePhoto({
      path: createSamplePhotoDataUrl(),
      fileName: 'capgo-sample-photo.png',
    });
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

document.getElementById('save-gif').addEventListener('click', async () => {
  try {
    const result = await MediaSaver.saveGif({
      path: SAMPLE_GIF_DATA_URL,
      fileName: 'capgo-sample.gif',
    });
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

document.getElementById('create-album').addEventListener('click', async () => {
  try {
    const result = await MediaSaver.createAlbum({ name: albumInput.value });
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

document.getElementById('get-albums').addEventListener('click', async () => {
  try {
    setOutput(await MediaSaver.getAlbums());
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

document.getElementById('get-version').addEventListener('click', async () => {
  try {
    setOutput(await MediaSaver.getPluginVersion());
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});
