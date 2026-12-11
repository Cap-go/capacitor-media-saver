# @capgo/capacitor-media-saver

<a href="https://capgo.app/?ref=plugin_media_saver"><img src="https://capgo.app/readme-banner.svg?repo=Cap-go/capacitor-media-saver" alt="Capgo - Build Capacitor apps with AI, ship updates instantly" /></a>

<div align="center">
  <p><b>Capgo</b>: push fixes to your Capacitor users in minutes, build signed iOS and Android apps without a Mac, and roll back in one click.</p>
  <h2><a href="https://capgo.app/register/?ref=plugin_media_saver">➡️ Get started for free</a></h2>
  <p>14-day unlimited free trial. No credit card required</p>
</div>

> 🤖 **Building with an AI coding agent?** Install [Capgo skills](https://capgo.app/skills/?ref=plugin_media_saver) so Claude Code, Codex, Cursor, Copilot, or Gemini CLI know how to install and use `@capgo/capacitor-media-saver` in your Capacitor app: `npx skills add Cap-go/capgo-skills`. Then ask your agent: *"Add @capgo/capacitor-media-saver to my Capacitor app and wire it up."* [Agent setup guides](https://capgo.app/agents/?ref=plugin_media_saver) · [Hosted MCP](https://capgo.app/docs/ai/mcp/?ref=plugin_media_saver)

Capacitor 9 plugin for saving photos, videos, and animated GIFs to the native iOS Camera Roll (`PHPhotoLibrary`) and Android Gallery (`MediaStore` Scoped Storage), with automatic browser downloads on Web.

## Built and maintained with AI

We build, improve and fix our plugins with heavy use of AI, so issues usually get fixed in under a day and pull requests get feedback the same day. A human still reviews, tests and merges 50+ pull requests daily.

- Most plugin issues get a fix pull request the same day, often within a couple of hours, and are usually resolved in one to two days.
- Every pull request goes through our AI review system, usually within minutes.
- Our AI pre-checks tests, code review, conventions and security, then a human reviews, tests and merges.
- A human, Martin, reviews, tests and merges 50+ pull requests every day.
- In the last 90 days, 95% of plugin issues were resolved.

[Learn more about how we build with AI](https://capgo.app/docs/plugins/ai-engineering/)

## Features

- **Save photos** (`savePhoto`) from `file://` URLs, absolute paths, Android `content://` URIs, `data:image/...;base64,...`, or plain base64 strings.
- **Save videos** (`saveVideo`) directly to iOS Photos and Android `Movies` via `MediaStore`.
- **Save animated GIFs** (`saveGif`) while preserving multi-frame animation on iOS (`PHAssetCreationRequest` + `UTType.gif`) and Android (`image/gif`).
- **Album management** (`getAlbums`, `createAlbum`) with optional `albumIdentifier` targeting on save.
- **Android Scoped Storage (API 29+)**: zero `WRITE_EXTERNAL_STORAGE` permission required on Android 10–16.
- **Web fallback**: triggers clean browser file downloads (`<a download>`).

## Compatibility

| Plugin version | Capacitor compatibility | Maintained |
| -------------- | ----------------------- | ---------- |
| v9.\*.\*       | v9.\*.\*                | ✅         |

Capacitor 9 requires Node.js 24+, iOS 16+, and Android `minSdk 26` / `compileSdk 37`.

## Install

You can use our AI-Assisted Setup to install the plugin. Add the Capgo skills to your AI tool using the following command:

```bash
npx skills add https://github.com/cap-go/capacitor-skills --skill capacitor-plugins
```

Then use the following prompt:

```text
Use the `capacitor-plugins` skill from `cap-go/capacitor-skills` to install the `@capgo/capacitor-media-saver` plugin in my project.
```

If you prefer Manual Setup, install the plugin and sync your native projects:

```bash
npm install @capgo/capacitor-media-saver
npx cap sync
```

Or with Bun:

```bash
bun add @capgo/capacitor-media-saver
bunx cap sync
```

## Platform Setup

### iOS

Add the required Photos usage descriptions to your app's `ios/App/App/Info.plist`:

```xml
<!-- Required to save photos, videos, and GIFs to Camera Roll -->
<key>NSPhotoLibraryAddUsageDescription</key>
<string>This app needs permission to save photos and videos to your Photo Library.</string>

<!-- Required if you use getAlbums(), createAlbum(), or save into a specific albumIdentifier -->
<key>NSPhotoLibraryUsageDescription</key>
<string>This app needs access to your Photo Library to organize media into albums.</string>
```

When saving without an `albumIdentifier`, the plugin only requests `.addOnly` authorization (`NSPhotoLibraryAddUsageDescription`). Listing albums, creating albums, or targeting a specific `albumIdentifier` requests `.readWrite` authorization (`NSPhotoLibraryUsageDescription`).

### Android (Scoped Storage)

On Android 10–16 (API 29+), `@capgo/capacitor-media-saver` uses `MediaStore` Scoped Storage (`RELATIVE_PATH` + `IS_PENDING`). **No `WRITE_EXTERNAL_STORAGE` permission is needed** to save photos, videos, or GIFs to `Pictures` / `Movies` or app-created album folders.

If your app also wants `getAlbums()` to enumerate gallery albums created by *other* apps on Android 13+ (API 33+), you may optionally declare:

```xml
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
<uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
```

For Android 8–9 (API 26–28) legacy devices only, if you still support API < 29:

```xml
<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="28" />
```

### Web

On Web, `savePhoto`, `saveVideo`, and `saveGif` trigger a browser file download using an `<a download>` element. `getAlbums()` returns `{ albums: [] }`, and `createAlbum()` rejects as unimplemented.

## Usage

```typescript
import { MediaSaver } from '@capgo/capacitor-media-saver';

// Check or request permissions (no-op granted on Android 10+ Scoped Storage)
const status = await MediaSaver.checkPermissions();
if (status.photos !== 'granted' && status.photos !== 'limited') {
  await MediaSaver.requestPermissions();
}

// Create or reuse an album
const album = await MediaSaver.createAlbum({ name: 'My App' });

// Save a photo (supports file://, data:image/...;base64,..., or plain base64)
const savedPhoto = await MediaSaver.savePhoto({
  path: 'data:image/png;base64,iVBORw0KGgo...',
  albumIdentifier: album.identifier,
  fileName: 'vacation-shot.png',
});

// Save a video from a local file path
const savedVideo = await MediaSaver.saveVideo({
  path: 'file:///path/to/clip.mp4',
  albumIdentifier: album.identifier,
});

// Save an animated GIF while preserving animation
const savedGif = await MediaSaver.saveGif({
  path: 'file:///path/to/animated.gif',
  fileName: 'funny.gif',
});

// List albums
const { albums } = await MediaSaver.getAlbums();
console.log(savedPhoto.uri, savedVideo.uri, savedGif.uri, albums);
```

## Migrating from `@capacitor-community/media`

`@capgo/capacitor-media-saver` is designed as a modern, Capacitor 9-ready replacement for `@capacitor-community/media` with native Kotlin + Android Scoped Storage (no `WRITE_EXTERNAL_STORAGE` required on Android 10+) and Swift 5.9+ `PHPhotoLibrary` support:

1. Replace the package:

   ```bash
   npm uninstall @capacitor-community/media
   npm install @capgo/capacitor-media-saver
   npx cap sync
   ```

2. Update your imports and method calls:

   ```typescript
   // Before (@capacitor-community/media)
   import { Media } from '@capacitor-community/media';
   await Media.savePhoto({ path, albumIdentifier });
   await Media.saveVideo({ path, albumIdentifier });
   await Media.getAlbums();
   await Media.createAlbum({ name: 'My Album' });

   // After (@capgo/capacitor-media-saver)
   import { MediaSaver } from '@capgo/capacitor-media-saver';
   await MediaSaver.savePhoto({ path, albumIdentifier, fileName: 'photo.jpg' });
   await MediaSaver.saveVideo({ path, albumIdentifier, fileName: 'video.mp4' });
   await MediaSaver.saveGif({ path: gifPath, albumIdentifier });
   await MediaSaver.getAlbums();
   await MediaSaver.createAlbum({ name: 'My Album' });
   ```

3. Remove legacy `WRITE_EXTERNAL_STORAGE` (for Android 10+) from `AndroidManifest.xml` — Scoped Storage handles `MediaStore` writes without storage permission prompts.

## Example App

The `example-app/` folder is linked via `file:..` and demonstrates saving photos, saving GIFs, checking/requesting permissions, and listing/creating albums.

<!-- capgo-related-plugins:start -->
## Related Capgo Plugins

### Related & complementary Capgo plugins

- [`@capgo/capacitor-file-picker`](https://github.com/Cap-go/capacitor-file-picker) ([docs](https://capgo.app/docs/plugins/file-picker/)) — Saving photos, videos, and GIFs to the native Camera Roll / Android Gallery (Scoped Storage) and creating albums. Write-side counterpart to `capacitor-file-picker` and `capacitor-photo-library`.
- [`@capgo/capacitor-photo-library`](https://github.com/Cap-go/capacitor-photo-library) ([docs](https://capgo.app/docs/plugins/photo-library/)) — Read/browse albums and photos with `capacitor-photo-library`; save photos, videos, and GIFs back to Camera Roll / Gallery with `capacitor-media-saver`.

<!-- capgo-related-plugins:end -->

## API

<docgen-index>

* [`savePhoto(...)`](#savephoto)
* [`saveVideo(...)`](#savevideo)
* [`saveGif(...)`](#savegif)
* [`getAlbums()`](#getalbums)
* [`createAlbum(...)`](#createalbum)
* [`checkPermissions()`](#checkpermissions)
* [`requestPermissions()`](#requestpermissions)
* [`getPluginVersion()`](#getpluginversion)
* [Interfaces](#interfaces)
* [Type Aliases](#type-aliases)

</docgen-index>

<docgen-api>
<!--Update the source file JSDoc comments and rerun docgen to update the docs below-->

Capacitor plugin for saving photos, videos, and animated GIFs to the native Camera Roll and Gallery.

### savePhoto(...)

```typescript
savePhoto(options: SaveMediaOptions) => Promise<SaveMediaResult>
```

Save a photo to the native Camera Roll / Pictures gallery (or download on Web).

Supports local `file://` URLs, absolute paths, `content://` URIs,
`data:image/...;base64,...` strings, and plain base64 payloads.

| Param         | Type                                                          |
| ------------- | ------------------------------------------------------------- |
| **`options`** | <code><a href="#savemediaoptions">SaveMediaOptions</a></code> |

**Returns:** <code>Promise&lt;<a href="#savemediaresult">SaveMediaResult</a>&gt;</code>

--------------------


### saveVideo(...)

```typescript
saveVideo(options: SaveMediaOptions) => Promise<SaveMediaResult>
```

Save a video file to the native Photos / Movies gallery (or download on Web).

| Param         | Type                                                          |
| ------------- | ------------------------------------------------------------- |
| **`options`** | <code><a href="#savemediaoptions">SaveMediaOptions</a></code> |

**Returns:** <code>Promise&lt;<a href="#savemediaresult">SaveMediaResult</a>&gt;</code>

--------------------


### saveGif(...)

```typescript
saveGif(options: SaveMediaOptions) => Promise<SaveMediaResult>
```

Save an animated GIF to the native Photos / Pictures gallery while preserving animation.

| Param         | Type                                                          |
| ------------- | ------------------------------------------------------------- |
| **`options`** | <code><a href="#savemediaoptions">SaveMediaOptions</a></code> |

**Returns:** <code>Promise&lt;<a href="#savemediaresult">SaveMediaResult</a>&gt;</code>

--------------------


### getAlbums()

```typescript
getAlbums() => Promise<GetAlbumsResult>
```

List available photo and video albums on the device.

**Returns:** <code>Promise&lt;<a href="#getalbumsresult">GetAlbumsResult</a>&gt;</code>

--------------------


### createAlbum(...)

```typescript
createAlbum(options: CreateAlbumOptions) => Promise<MediaAlbum>
```

Create a new album in the device gallery (or return the existing album if it already exists).

| Param         | Type                                                              |
| ------------- | ----------------------------------------------------------------- |
| **`options`** | <code><a href="#createalbumoptions">CreateAlbumOptions</a></code> |

**Returns:** <code>Promise&lt;<a href="#mediaalbum">MediaAlbum</a>&gt;</code>

--------------------


### checkPermissions()

```typescript
checkPermissions() => Promise<PermissionStatus>
```

Check the current photo library permission status.

**Returns:** <code>Promise&lt;<a href="#permissionstatus">PermissionStatus</a>&gt;</code>

--------------------


### requestPermissions()

```typescript
requestPermissions() => Promise<PermissionStatus>
```

Request photo library permissions from the user.

**Returns:** <code>Promise&lt;<a href="#permissionstatus">PermissionStatus</a>&gt;</code>

--------------------


### getPluginVersion()

```typescript
getPluginVersion() => Promise<PluginVersionResult>
```

Returns the platform implementation version marker.

**Returns:** <code>Promise&lt;<a href="#pluginversionresult">PluginVersionResult</a>&gt;</code>

--------------------


### Interfaces


#### SaveMediaResult

Result returned after saving media to the native library or triggering a browser download.

| Prop             | Type                | Description                                                                                                                                                                                                                       |
| ---------------- | ------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **`filePath`**   | <code>string</code> | Platform file path or URI referencing the saved media item. - On Android: the MediaStore `content://` URI string. - On iOS: `ph://&lt;localIdentifier&gt;` referencing the created `PHAsset`. - On Web: the downloaded file name. |
| **`identifier`** | <code>string</code> | Platform-specific unique identifier for the newly saved asset (`PHAsset.localIdentifier` on iOS, MediaStore ID on Android).                                                                                                       |
| **`uri`**        | <code>string</code> | Platform URI of the newly saved asset (`content://` on Android, `ph://` on iOS).                                                                                                                                                  |


#### SaveMediaOptions

Options for saving a photo, video, or animated GIF to the device media library.

| Prop                  | Type                | Description                                                                                                                                                                                                                                                                            |
| --------------------- | ------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **`path`**            | <code>string</code> | Media source to save. Supports local `file://` URLs, absolute file paths, Android `content://` URIs, `data:&lt;mime&gt;;base64,&lt;payload&gt;` data URLs, or plain base64-encoded strings.                                                                                            |
| **`albumIdentifier`** | <code>string</code> | Optional album identifier to add the saved media asset to. - On iOS: a `PHAssetCollection` `localIdentifier` (from `getAlbums()` or `createAlbum()`) or album name. - On Android: an album subfolder name or relative path (from `getAlbums()` or `createAlbum()`). - On Web: ignored. |
| **`fileName`**        | <code>string</code> | Optional file name (with or without extension) to use for the saved media asset or download.                                                                                                                                                                                           |


#### GetAlbumsResult

Result returned by `getAlbums()`.

| Prop         | Type                      | Description                             |
| ------------ | ------------------------- | --------------------------------------- |
| **`albums`** | <code>MediaAlbum[]</code> | List of available albums on the device. |


#### MediaAlbum

Metadata representing a photo/video album in the device gallery.

| Prop             | Type                | Description                                                                                                                                        |
| ---------------- | ------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------- |
| **`identifier`** | <code>string</code> | Platform album identifier. - On iOS: `PHAssetCollection.localIdentifier`. - On Android: MediaStore relative path (for example `Pictures/MyAlbum`). |
| **`name`**       | <code>string</code> | Human-readable display name of the album.                                                                                                          |


#### CreateAlbumOptions

Options for creating a new album in the device gallery.

| Prop       | Type                | Description                  |
| ---------- | ------------------- | ---------------------------- |
| **`name`** | <code>string</code> | Name of the album to create. |


#### PermissionStatus

Permission status for accessing and saving to the photo library.

| Prop         | Type                                                        | Description                                                                                                                                                                                                                           |
| ------------ | ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **`photos`** | <code><a href="#permissionstate">PermissionState</a></code> | Current permission state for photo library access. On Android 10+ (API 29+), saving via Scoped Storage does not require storage permissions and returns `'granted'` unless the host app explicitly requests gallery read permissions. |


#### PluginVersionResult

Plugin version payload.

| Prop          | Type                | Description                                                 |
| ------------- | ------------------- | ----------------------------------------------------------- |
| **`version`** | <code>string</code> | Version identifier returned by the platform implementation. |


### Type Aliases


#### PermissionState

<code>'prompt' | 'prompt-with-rationale' | 'granted' | 'denied'</code>

</docgen-api>
