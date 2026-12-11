import type { PermissionState } from '@capacitor/core';

/**
 * Options for saving a photo, video, or animated GIF to the device media library.
 */
export interface SaveMediaOptions {
  /**
   * Media source to save.
   *
   * Supports local `file://` URLs, absolute file paths, Android `content://` URIs,
   * `data:<mime>;base64,<payload>` data URLs, or plain base64-encoded strings.
   */
  path: string;

  /**
   * Optional album identifier to add the saved media asset to.
   *
   * - On iOS: a `PHAssetCollection` `localIdentifier` (from `getAlbums()` or `createAlbum()`) or album name.
   * - On Android: an album subfolder name or relative path (from `getAlbums()` or `createAlbum()`).
   * - On Web: ignored.
   */
  albumIdentifier?: string;

  /**
   * Optional file name (with or without extension) to use for the saved media asset or download.
   */
  fileName?: string;
}

/**
 * Result returned after saving media to the native library or triggering a browser download.
 */
export interface SaveMediaResult {
  /**
   * Platform file path or URI referencing the saved media item.
   *
   * - On Android: the MediaStore `content://` URI string.
   * - On iOS: `ph://<localIdentifier>` referencing the created `PHAsset`.
   * - On Web: the downloaded file name.
   */
  filePath?: string;

  /**
   * Platform-specific unique identifier for the newly saved asset
   * (`PHAsset.localIdentifier` on iOS, MediaStore ID on Android).
   */
  identifier?: string;

  /**
   * Platform URI of the newly saved asset (`content://` on Android, `ph://` on iOS).
   */
  uri?: string;
}

/**
 * Metadata representing a photo/video album in the device gallery.
 */
export interface MediaAlbum {
  /**
   * Platform album identifier.
   *
   * - On iOS: `PHAssetCollection.localIdentifier`.
   * - On Android: MediaStore relative path (for example `Pictures/MyAlbum`).
   */
  identifier: string;

  /**
   * Human-readable display name of the album.
   */
  name: string;
}

/**
 * Result returned by `getAlbums()`.
 */
export interface GetAlbumsResult {
  /**
   * List of available albums on the device.
   */
  albums: MediaAlbum[];
}

/**
 * Options for creating a new album in the device gallery.
 */
export interface CreateAlbumOptions {
  /**
   * Name of the album to create.
   */
  name: string;
}

/**
 * Permission status for accessing and saving to the photo library.
 */
export interface PermissionStatus {
  /**
   * Current permission state for photo library access.
   *
   * On Android 10+ (API 29+), saving via Scoped Storage does not require storage permissions
   * and returns `'granted'` unless the host app explicitly requests gallery read permissions.
   */
  photos: PermissionState;
}

/**
 * Plugin version payload.
 */
export interface PluginVersionResult {
  /**
   * Version identifier returned by the platform implementation.
   */
  version: string;
}

/**
 * Capacitor plugin for saving photos, videos, and animated GIFs to the native Camera Roll and Gallery.
 */
export interface MediaSaverPlugin {
  /**
   * Save a photo to the native Camera Roll / Pictures gallery (or download on Web).
   *
   * Supports local `file://` URLs, absolute paths, `content://` URIs,
   * `data:image/...;base64,...` strings, and plain base64 payloads.
   */
  savePhoto(options: SaveMediaOptions): Promise<SaveMediaResult>;

  /**
   * Save a video file to the native Photos / Movies gallery (or download on Web).
   */
  saveVideo(options: SaveMediaOptions): Promise<SaveMediaResult>;

  /**
   * Save an animated GIF to the native Photos / Pictures gallery while preserving animation.
   */
  saveGif(options: SaveMediaOptions): Promise<SaveMediaResult>;

  /**
   * List available photo and video albums on the device.
   */
  getAlbums(): Promise<GetAlbumsResult>;

  /**
   * Create a new album in the device gallery (or return the existing album if it already exists).
   */
  createAlbum(options: CreateAlbumOptions): Promise<MediaAlbum>;

  /**
   * Check the current photo library permission status.
   */
  checkPermissions(): Promise<PermissionStatus>;

  /**
   * Request photo library permissions from the user.
   */
  requestPermissions(): Promise<PermissionStatus>;

  /**
   * Returns the platform implementation version marker.
   */
  getPluginVersion(): Promise<PluginVersionResult>;
}
