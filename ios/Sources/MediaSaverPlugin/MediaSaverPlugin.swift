import Foundation
import Capacitor

@objc(MediaSaverPlugin)
public class MediaSaverPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "MediaSaverPlugin"
    public let jsName = "MediaSaver"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "savePhoto", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "saveVideo", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "saveGif", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "getAlbums", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "createAlbum", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "checkPermissions", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "requestPermissions", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "getPluginVersion", returnType: CAPPluginReturnPromise)
    ]

    private let implementation = MediaSaver()

    @objc func savePhoto(_ call: CAPPluginCall) {
        handleSave(call, kind: .photo)
    }

    @objc func saveVideo(_ call: CAPPluginCall) {
        handleSave(call, kind: .video)
    }

    @objc func saveGif(_ call: CAPPluginCall) {
        handleSave(call, kind: .gif)
    }

    @objc func getAlbums(_ call: CAPPluginCall) {
        implementation.getAlbums { result in
            switch result {
            case .success(let albums):
                let payload = albums.map { album in
                    [
                        "identifier": album.identifier,
                        "name": album.name
                    ]
                }
                call.resolve([
                    "albums": payload
                ])
            case .failure(let error):
                call.reject(error.localizedDescription)
            }
        }
    }

    @objc func createAlbum(_ call: CAPPluginCall) {
        guard let name = call.getString("name"), !name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            call.reject("Album name is required.")
            return
        }

        implementation.createAlbum(name: name) { result in
            switch result {
            case .success(let album):
                call.resolve([
                    "identifier": album.identifier,
                    "name": album.name
                ])
            case .failure(let error):
                call.reject(error.localizedDescription)
            }
        }
    }

    @objc override public func checkPermissions(_ call: CAPPluginCall) {
        call.resolve([
            "photos": implementation.checkPermissionState()
        ])
    }

    @objc override public func requestPermissions(_ call: CAPPluginCall) {
        implementation.requestPermissions { state in
            call.resolve([
                "photos": state
            ])
        }
    }

    @objc func getPluginVersion(_ call: CAPPluginCall) {
        call.resolve([
            "version": implementation.getPluginVersion()
        ])
    }

    private func handleSave(_ call: CAPPluginCall, kind: MediaKind) {
        guard let path = call.getString("path"), !path.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            call.reject("Media path is required.")
            return
        }

        let albumIdentifier = call.getString("albumIdentifier")
        let fileName = call.getString("fileName")

        implementation.saveMedia(
            kind: kind,
            path: path,
            albumIdentifier: albumIdentifier,
            fileName: fileName
        ) { result in
            switch result {
            case .success(let saved):
                call.resolve([
                    "filePath": saved.filePath,
                    "identifier": saved.identifier,
                    "uri": saved.uri
                ])
            case .failure(let error):
                call.reject(error.localizedDescription)
            }
        }
    }
}
