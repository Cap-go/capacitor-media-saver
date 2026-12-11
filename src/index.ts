import { registerPlugin } from '@capacitor/core';

import type { MediaSaverPlugin } from './definitions';

const MediaSaver = registerPlugin<MediaSaverPlugin>('MediaSaver', {
  web: () => import('./web').then((m) => new m.MediaSaverWeb()),
});

export * from './definitions';
export { MediaSaver };
