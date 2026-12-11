import Foundation
import Photos
import UniformTypeIdentifiers

@objc public class MediaSaver: NSObject {
    private let pluginVersion = "9.0.0"

    @objc public func getPluginVersion() -> String {
        return pluginVersion
    }

    public func checkPermissionState() -> String {
        let readWriteStatus = PHPhotoLibrary.authorizationStatus(for: .readWrite)
        if readWriteStatus == .authorized {
            return "granted"
        }
        if readWriteStatus == .limited {
            return "limited"
        }

        let addOnlyStatus = PHPhotoLibrary.authorizationStatus(for: .addOnly)
        if addOnlyStatus == .authorized {
            return "granted"
        }

        if readWriteStatus == .denied || readWriteStatus == .restricted {
            return "denied"
        }
        if addOnlyStatus == .denied || addOnlyStatus == .restricted {
            return "denied"
        }

        return "prompt"
    }

    public func requestPermissions(
        accessLevel: PHAccessLevel = .readWrite,
        completion: @escaping (String) -> Void
    ) {
        PHPhotoLibrary.requestAuthorization(for: accessLevel) { status in
            completion(self.mapAuthorizationStatus(status))
        }
    }

    public func mapAuthorizationStatus(_ status: PHAuthorizationStatus) -> String {
        switch status {
        case .authorized:
            return "granted"
        case .limited:
            return "limited"
        case .denied, .restricted:
            return "denied"
        case .notDetermined:
            return "prompt"
        @unknown default:
            return "prompt"
        }
    }

    public func saveMedia(
        kind: MediaKind,
        path: String,
        albumIdentifier: String?,
        fileName: String?,
        completion: @escaping (Result<SavedMediaInfo, Error>) -> Void
    ) {
        let trimmedPath = path.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedPath.isEmpty else {
            completion(.failure(MediaSaverError.missingPath))
            return
        }

        let trimmedAlbum = albumIdentifier?.trimmingCharacters(in: .whitespacesAndNewlines)
        let needsAlbumAccess = (trimmedAlbum?.isEmpty == false)
        let requiredLevel: PHAccessLevel = needsAlbumAccess ? .readWrite : .addOnly

        ensureAuthorization(for: requiredLevel) { granted in
            guard granted else {
                completion(.failure(MediaSaverError.permissionDenied))
                return
            }

            DispatchQueue.global(qos: .userInitiated).async {
                self.performSave(
                    kind: kind,
                    rawPath: trimmedPath,
                    albumIdentifier: needsAlbumAccess ? trimmedAlbum : nil,
                    fileName: fileName,
                    completion: completion
                )
            }
        }
    }

    public func getAlbums(completion: @escaping (Result<[MediaAlbumInfo], Error>) -> Void) {
        ensureAuthorization(for: .readWrite) { granted in
            guard granted else {
                completion(.failure(MediaSaverError.permissionDenied))
                return
            }

            DispatchQueue.global(qos: .userInitiated).async {
                let options = PHFetchOptions()
                options.sortDescriptors = [NSSortDescriptor(key: "localizedTitle", ascending: true)]
                let fetchResult = PHAssetCollection.fetchAssetCollections(
                    with: .album,
                    subtype: .any,
                    options: options
                )
                var albums: [MediaAlbumInfo] = []
                fetchResult.enumerateObjects { collection, _, _ in
                    let title = collection.localizedTitle ?? ""
                    albums.append(MediaAlbumInfo(identifier: collection.localIdentifier, name: title))
                }
                completion(.success(albums))
            }
        }
    }

    public func createAlbum(
        name: String,
        completion: @escaping (Result<MediaAlbumInfo, Error>) -> Void
    ) {
        let trimmedName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedName.isEmpty else {
            completion(.failure(MediaSaverError.missingAlbumName))
            return
        }

        ensureAuthorization(for: .readWrite) { granted in
            guard granted else {
                completion(.failure(MediaSaverError.permissionDenied))
                return
            }

            DispatchQueue.global(qos: .userInitiated).async {
                if let existing = self.findAlbum(identifierOrName: trimmedName) {
                    completion(.success(MediaAlbumInfo(
                        identifier: existing.localIdentifier,
                        name: existing.localizedTitle ?? trimmedName
                    )))
                    return
                }

                var createdIdentifier: String?
                PHPhotoLibrary.shared().performChanges({
                    let request = PHAssetCollectionChangeRequest.creationRequestForAssetCollection(
                        withTitle: trimmedName
                    )
                    createdIdentifier = request.placeholderForCreatedAssetCollection.localIdentifier
                }, completionHandler: { success, error in
                    if let error = error {
                        completion(.failure(error))
                        return
                    }
                    guard success, let identifier = createdIdentifier else {
                        completion(.failure(MediaSaverError.saveFailed("Album creation did not succeed.")))
                        return
                    }
                    completion(.success(MediaAlbumInfo(identifier: identifier, name: trimmedName)))
                })
            }
        }
    }

    public func sanitizeFileName(_ requestedName: String?, defaultExtension: String) -> String {
        return MediaSaverInputResolver.sanitizeFileName(requestedName, defaultExtension: defaultExtension)
    }

    public func decodeDataPayload(
        from rawPath: String,
        defaultExtension: String
    ) -> (data: Data, fileExtension: String)? {
        return MediaSaverInputResolver.decodeDataPayload(from: rawPath, defaultExtension: defaultExtension)
    }
}

private extension MediaSaver {
    func ensureAuthorization(
        for accessLevel: PHAccessLevel,
        completion: @escaping (Bool) -> Void
    ) {
        let current = PHPhotoLibrary.authorizationStatus(for: accessLevel)
        if current == .authorized || current == .limited {
            completion(true)
            return
        }
        if current == .denied || current == .restricted {
            completion(false)
            return
        }
        PHPhotoLibrary.requestAuthorization(for: accessLevel) { newStatus in
            completion(newStatus == .authorized || newStatus == .limited)
        }
    }

    func findAlbum(identifierOrName: String) -> PHAssetCollection? {
        let byId = PHAssetCollection.fetchAssetCollections(
            withLocalIdentifiers: [identifierOrName],
            options: nil
        )
        if let collection = byId.firstObject {
            return collection
        }

        let allAlbums = PHAssetCollection.fetchAssetCollections(
            with: .album,
            subtype: .any,
            options: nil
        )
        var matched: PHAssetCollection?
        allAlbums.enumerateObjects { collection, _, stop in
            if collection.localizedTitle == identifierOrName {
                matched = collection
                stop.pointee = true
            }
        }
        return matched
    }

    func performSave(
        kind: MediaKind,
        rawPath: String,
        albumIdentifier: String?,
        fileName: String?,
        completion: @escaping (Result<SavedMediaInfo, Error>) -> Void
    ) {
        var targetAlbum: PHAssetCollection?
        if let albumIdentifier = albumIdentifier {
            guard let foundAlbum = findAlbum(identifierOrName: albumIdentifier) else {
                completion(.failure(MediaSaverError.albumNotFound(albumIdentifier)))
                return
            }
            targetAlbum = foundAlbum
        }

        let resolved: ResolvedSourceFile
        do {
            resolved = try MediaSaverInputResolver.resolveSourceFile(
                rawPath: rawPath,
                kind: kind,
                fileName: fileName
            )
        } catch {
            completion(.failure(error))
            return
        }

        let gifData: Data?
        if kind == .gif {
            do {
                gifData = try Data(contentsOf: resolved.url)
            } catch {
                MediaSaverInputResolver.cleanupTempFile(resolved)
                completion(.failure(error))
                return
            }
        } else {
            gifData = nil
        }

        commitAssetChange(
            kind: kind,
            resolved: resolved,
            gifData: gifData,
            targetAlbum: targetAlbum,
            completion: completion
        )
    }

    func commitAssetChange(
        kind: MediaKind,
        resolved: ResolvedSourceFile,
        gifData: Data?,
        targetAlbum: PHAssetCollection?,
        completion: @escaping (Result<SavedMediaInfo, Error>) -> Void
    ) {
        var createdIdentifier: String?

        PHPhotoLibrary.shared().performChanges({
            let placeholder = self.createAssetPlaceholder(kind: kind, resolved: resolved, gifData: gifData)
            createdIdentifier = placeholder?.localIdentifier

            if let album = targetAlbum, let placeholder = placeholder {
                PHAssetCollectionChangeRequest(for: album)?.addAssets([placeholder] as NSArray)
            }
        }, completionHandler: { success, error in
            MediaSaverInputResolver.cleanupTempFile(resolved)

            if let error = error {
                completion(.failure(error))
                return
            }

            guard success, let identifier = createdIdentifier else {
                completion(.failure(MediaSaverError.saveFailed("Photo library did not return a created asset.")))
                return
            }

            let uri = "ph://\(identifier)"
            completion(.success(SavedMediaInfo(identifier: identifier, uri: uri, filePath: uri)))
        })
    }

    func createAssetPlaceholder(
        kind: MediaKind,
        resolved: ResolvedSourceFile,
        gifData: Data?
    ) -> PHObjectPlaceholder? {
        switch kind {
        case .photo:
            return PHAssetChangeRequest.creationRequestForAssetFromImage(atFileURL: resolved.url)?
                .placeholderForCreatedAsset
        case .video:
            return PHAssetChangeRequest.creationRequestForAssetFromVideo(atFileURL: resolved.url)?
                .placeholderForCreatedAsset
        case .gif:
            let creationRequest = PHAssetCreationRequest.forAsset()
            let resourceOptions = PHAssetResourceCreationOptions()
            resourceOptions.uniformTypeIdentifier = UTType.gif.identifier
            resourceOptions.originalFilename = resolved.resolvedName
            if let data = gifData {
                creationRequest.addResource(with: .photo, data: data, options: resourceOptions)
            }
            return creationRequest.placeholderForCreatedAsset
        }
    }
}
