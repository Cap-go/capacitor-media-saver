import { WebPlugin } from '@capacitor/core';

import type {
  CreateAlbumOptions,
  GetAlbumsResult,
  MediaAlbum,
  MediaSaverPlugin,
  PermissionStatus,
  PluginVersionResult,
  SaveMediaOptions,
  SaveMediaResult,
} from './definitions';

const MIME_TO_EXTENSION: Record<string, string> = {
  'image/jpeg': 'jpg',
  'image/jpg': 'jpg',
  'image/png': 'png',
  'image/gif': 'gif',
  'image/webp': 'webp',
  'image/heic': 'heic',
  'image/heif': 'heif',
  'image/avif': 'avif',
  'image/bmp': 'bmp',
  'video/mp4': 'mp4',
  'video/quicktime': 'mov',
  'video/webm': 'webm',
  'video/x-matroska': 'mkv',
  'video/3gpp': '3gp',
};

export class MediaSaverWeb extends WebPlugin implements MediaSaverPlugin {
  async savePhoto(options: SaveMediaOptions): Promise<SaveMediaResult> {
    return this.triggerDownload(options, 'image/jpeg', 'jpg', 'photo');
  }

  async saveVideo(options: SaveMediaOptions): Promise<SaveMediaResult> {
    return this.triggerDownload(options, 'video/mp4', 'mp4', 'video');
  }

  async saveGif(options: SaveMediaOptions): Promise<SaveMediaResult> {
    return this.triggerDownload(options, 'image/gif', 'gif', 'animation');
  }

  async getAlbums(): Promise<GetAlbumsResult> {
    return { albums: [] };
  }

  async createAlbum(options: CreateAlbumOptions): Promise<MediaAlbum> {
    void options;
    throw this.unimplemented('Creating photo albums is not supported on web.');
  }

  async checkPermissions(): Promise<PermissionStatus> {
    return { photos: 'granted' };
  }

  async requestPermissions(): Promise<PermissionStatus> {
    return { photos: 'granted' };
  }

  async getPluginVersion(): Promise<PluginVersionResult> {
    return {
      version: 'web',
    };
  }

  private async triggerDownload(
    options: SaveMediaOptions,
    defaultMimeType: string,
    defaultExtension: string,
    prefix: string,
  ): Promise<SaveMediaResult> {
    const rawPath = options?.path?.trim();
    if (!rawPath) {
      throw new Error('MediaSaver: "path" is required.');
    }

    if (typeof document === 'undefined') {
      throw new Error('MediaSaver: browser DOM is not available to download media.');
    }

    let downloadUrl = rawPath;
    let shouldRevokeObjectUrl = false;
    let detectedExtension = defaultExtension;

    if (rawPath.startsWith('data:')) {
      const parsed = this.parseDataUrl(rawPath, defaultMimeType);
      detectedExtension = MIME_TO_EXTENSION[parsed.mimeType] ?? defaultExtension;
      const blob = this.base64ToBlob(parsed.base64Data, parsed.mimeType);
      downloadUrl = URL.createObjectURL(blob);
      shouldRevokeObjectUrl = true;
    } else if (/^(https?:|blob:)/i.test(rawPath)) {
      const urlExt = this.extractExtensionFromPath(rawPath);
      if (urlExt) {
        detectedExtension = urlExt;
      }
      downloadUrl = rawPath;
    } else {
      const normalizedBase64 = rawPath.replace(/\s+/g, '');
      const inferredMime = this.inferMimeTypeFromBase64(normalizedBase64, defaultMimeType);
      detectedExtension = MIME_TO_EXTENSION[inferredMime] ?? defaultExtension;
      const blob = this.base64ToBlob(normalizedBase64, inferredMime);
      downloadUrl = URL.createObjectURL(blob);
      shouldRevokeObjectUrl = true;
    }

    const fileName = this.resolveFileName(options.fileName, rawPath, prefix, detectedExtension);

    const anchor = document.createElement('a');
    anchor.href = downloadUrl;
    anchor.download = fileName;
    anchor.rel = 'noopener';
    anchor.style.display = 'none';
    document.body.appendChild(anchor);
    anchor.click();
    document.body.removeChild(anchor);

    if (shouldRevokeObjectUrl) {
      setTimeout(() => {
        URL.revokeObjectURL(downloadUrl);
      }, 1000);
    }

    return {
      filePath: fileName,
      uri: fileName,
    };
  }

  private parseDataUrl(dataUrl: string, fallbackMime: string): { mimeType: string; base64Data: string } {
    const commaIndex = dataUrl.indexOf(',');
    if (commaIndex === -1) {
      throw new Error('MediaSaver: invalid data URL.');
    }
    const header = dataUrl.slice(5, commaIndex);
    const mimeMatch = /^([^;]+)/.exec(header);
    const mimeType = mimeMatch ? mimeMatch[1].toLowerCase() : fallbackMime;
    const base64Data = dataUrl.slice(commaIndex + 1).replace(/\s+/g, '');
    return { mimeType, base64Data };
  }

  private inferMimeTypeFromBase64(base64Data: string, fallbackMime: string): string {
    if (base64Data.startsWith('/9j/')) {
      return 'image/jpeg';
    }
    if (base64Data.startsWith('iVBORw0KGgo')) {
      return 'image/png';
    }
    if (base64Data.startsWith('R0lGOD')) {
      return 'image/gif';
    }
    if (base64Data.startsWith('UklGR')) {
      return 'image/webp';
    }
    return fallbackMime;
  }

  private base64ToBlob(base64Data: string, mimeType: string): Blob {
    const binaryString = atob(base64Data);
    const length = binaryString.length;
    const bytes = new Uint8Array(length);
    for (let i = 0; i < length; i++) {
      bytes[i] = binaryString.charCodeAt(i);
    }
    return new Blob([bytes], { type: mimeType });
  }

  private extractExtensionFromPath(value: string): string | undefined {
    const cleaned = value.split('?')[0].split('#')[0];
    const lastSegment = cleaned.split('/').pop() ?? '';
    const dotIndex = lastSegment.lastIndexOf('.');
    if (dotIndex > 0 && dotIndex < lastSegment.length - 1) {
      return lastSegment.slice(dotIndex + 1).toLowerCase();
    }
    return undefined;
  }

  private resolveFileName(
    requestedName: string | undefined,
    rawPath: string,
    prefix: string,
    extension: string,
  ): string {
    const sanitized = requestedName?.trim().replace(/[/\\]/g, '_');
    if (sanitized) {
      return sanitized.includes('.') ? sanitized : `${sanitized}.${extension}`;
    }

    if (/^https?:/i.test(rawPath)) {
      const cleaned = rawPath.split('?')[0].split('#')[0];
      const segment = cleaned.split('/').pop();
      if (segment?.includes('.')) {
        return segment;
      }
    }

    return `${prefix}-${Date.now()}.${extension}`;
  }
}
