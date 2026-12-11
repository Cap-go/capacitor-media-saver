package app.capgo.media_saver

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.PermissionState
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@CapacitorPlugin(
    name = "MediaSaver",
    permissions = [
        Permission(
            alias = "photos33",
            strings = [
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            ],
        ),
        Permission(
            alias = "legacyStorage",
            strings = [
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ],
        ),
    ],
)
class MediaSaverPlugin : Plugin() {

    private val implementation = MediaSaver()
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    override fun handleOnDestroy() {
        executor.shutdown()
        super.handleOnDestroy()
    }

    @PluginMethod
    fun savePhoto(call: PluginCall) {
        handleSave(call, MediaKind.PHOTO)
    }

    @PluginMethod
    fun saveVideo(call: PluginCall) {
        handleSave(call, MediaKind.VIDEO)
    }

    @PluginMethod
    fun saveGif(call: PluginCall) {
        handleSave(call, MediaKind.GIF)
    }

    @PluginMethod
    fun getAlbums(call: PluginCall) {
        executor.execute {
            try {
                val albums = implementation.getAlbums(context)
                val array = JSArray()
                for (album in albums) {
                    array.put(
                        JSObject().apply {
                            put("identifier", album.identifier)
                            put("name", album.name)
                        },
                    )
                }
                call.resolve(
                    JSObject().apply {
                        put("albums", array)
                    },
                )
            } catch (ex: Exception) {
                call.reject(ex.message ?: "Failed to load albums.", ex)
            }
        }
    }

    @PluginMethod
    fun createAlbum(call: PluginCall) {
        val name = call.getString("name")?.trim().orEmpty()
        if (name.isEmpty()) {
            call.reject("Album name is required.")
            return
        }

        executor.execute {
            try {
                val album = implementation.createAlbum(context, name)
                call.resolve(
                    JSObject().apply {
                        put("identifier", album.identifier)
                        put("name", album.name)
                    },
                )
            } catch (ex: Exception) {
                call.reject(ex.message ?: "Failed to create album.", ex)
            }
        }
    }

    @PluginMethod
    override fun checkPermissions(call: PluginCall) {
        call.resolve(
            JSObject().apply {
                put("photos", resolvePhotosPermissionState())
            },
        )
    }

    @PluginMethod
    override fun requestPermissions(call: PluginCall) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manifestPerms = getManifestPermissions()
            if (manifestPerms.contains(Manifest.permission.READ_MEDIA_IMAGES) ||
                manifestPerms.contains(Manifest.permission.READ_MEDIA_VIDEO)
            ) {
                requestPermissionForAlias("photos33", call, "photosPermissionCallback")
                return
            }
            // Scoped Storage (API 29+) requires no permission to save media.
            call.resolve(JSObject().apply { put("photos", "granted") })
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10-12: Scoped Storage requires no WRITE_EXTERNAL_STORAGE permission.
            call.resolve(JSObject().apply { put("photos", "granted") })
            return
        }

        // Legacy Android 8-9 (API 26-28)
        if (getManifestPermissions().contains(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            requestPermissionForAlias("legacyStorage", call, "photosPermissionCallback")
        } else {
            call.resolve(JSObject().apply { put("photos", "denied") })
        }
    }

    @PermissionCallback
    private fun photosPermissionCallback(call: PluginCall) {
        call.resolve(
            JSObject().apply {
                put("photos", resolvePhotosPermissionState())
            },
        )
    }

    @PluginMethod
    fun getPluginVersion(call: PluginCall) {
        call.resolve(
            JSObject().apply {
                put("version", implementation.getPluginVersion())
            },
        )
    }

    private fun handleSave(call: PluginCall, kind: MediaKind) {
        val path = call.getString("path")?.trim().orEmpty()
        if (path.isEmpty()) {
            call.reject("Media path is required.")
            return
        }

        val albumIdentifier = call.getString("albumIdentifier")
        val fileName = call.getString("fileName")

        executor.execute {
            try {
                val saved = implementation.saveMedia(
                    context = context,
                    kind = kind,
                    rawPath = path,
                    albumIdentifier = albumIdentifier,
                    fileName = fileName,
                )
                call.resolve(
                    JSObject().apply {
                        put("filePath", saved.filePath)
                        put("identifier", saved.identifier)
                        put("uri", saved.uri)
                    },
                )
            } catch (ex: Exception) {
                call.reject(ex.message ?: "Failed to save media.", ex)
            }
        }
    }

    private fun resolvePhotosPermissionState(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manifestPerms = getManifestPermissions()
            val declaresReadMedia = manifestPerms.contains(Manifest.permission.READ_MEDIA_IMAGES) ||
                manifestPerms.contains(Manifest.permission.READ_MEDIA_VIDEO)

            if (!declaresReadMedia) {
                return "granted"
            }

            val imagesGranted = !manifestPerms.contains(Manifest.permission.READ_MEDIA_IMAGES) ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
                PackageManager.PERMISSION_GRANTED
            val videosGranted = !manifestPerms.contains(Manifest.permission.READ_MEDIA_VIDEO) ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
                PackageManager.PERMISSION_GRANTED

            if (imagesGranted && videosGranted) {
                return "granted"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                return "limited"
            }

            return mapPermissionState(getPermissionState("photos33"))
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return "granted"
        }

        return mapPermissionState(getPermissionState("legacyStorage"))
    }

    private fun mapPermissionState(state: PermissionState?): String {
        return when (state) {
            PermissionState.GRANTED -> "granted"
            PermissionState.DENIED -> "denied"
            PermissionState.PROMPT_WITH_RATIONALE -> "prompt-with-rationale"
            PermissionState.PROMPT, null -> "prompt"
        }
    }

    private fun getManifestPermissions(): Set<String> {
        return try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_PERMISSIONS,
                )
            }
            packageInfo.requestedPermissions?.toSet().orEmpty()
        } catch (_: Exception) {
            emptySet()
        }
    }
}
