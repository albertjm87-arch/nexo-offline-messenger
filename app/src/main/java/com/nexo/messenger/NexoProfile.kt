package com.nexo.messenger

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class NexoProfile(
    val name: String,
    val about: String,
    val userId: String,
    val photoPath: String?
)

object NexoProfileManager {
    private const val PREFS_NAME = "nexo_profile"
    private const val KEY_NAME = "name"
    private const val KEY_ABOUT = "about"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_PHOTO_PATH = "photo_path"
    private const val MAX_PHOTO_BYTES = 12L * 1024L * 1024L

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    fun getProfile(context: Context): NexoProfile {
        val appContext = context.applicationContext
        val prefs = preferences(appContext)

        val storedUserId = prefs.getString(KEY_USER_ID, null)
        val userId = if (!storedUserId.isNullOrBlank()) {
            storedUserId
        } else {
            val generatedUserId = "NX-" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .take(12)
                .uppercase()

            check(
                prefs.edit()
                    .putString(KEY_USER_ID, generatedUserId)
                    .commit()
            ) {
                "No se pudo guardar el identificador de identidad NEXO."
            }

            check(prefs.getString(KEY_USER_ID, null) == generatedUserId) {
                "El identificador de identidad NEXO no pudo verificarse."
            }

            generatedUserId
        }

        val profileDirectory = File(appContext.filesDir, "profile")
        val destinationFile = File(profileDirectory, "avatar")
        val backupFile = File(profileDirectory, "avatar.bak")

        if (!destinationFile.exists() && backupFile.exists()) {
            backupFile.renameTo(destinationFile)
        }

        val savedPhoto = prefs.getString(KEY_PHOTO_PATH, null)
        val photoPath = savedPhoto?.takeIf { File(it).isFile }

        return NexoProfile(
            name = prefs.getString(KEY_NAME, "") ?: "",
            about = prefs.getString(KEY_ABOUT, "") ?: "",
            userId = userId,
            photoPath = photoPath
        )
    }

    fun saveProfile(context: Context, name: String, about: String): Boolean {
        return preferences(context).edit()
            .putString(KEY_NAME, name.trim().take(40))
            .putString(KEY_ABOUT, about.trim().take(120))
            .commit()
    }

    fun savePhoto(context: Context, uri: Uri): Boolean {
        val appContext = context.applicationContext
        val profileDirectory = File(appContext.filesDir, "profile")
        if (!profileDirectory.exists() && !profileDirectory.mkdirs()) return false

        val temporaryFile = File(profileDirectory, "avatar.tmp")
        val destinationFile = File(profileDirectory, "avatar")
        val backupFile = File(profileDirectory, "avatar.bak")
        var previousPhotoMoved = false
        var newPhotoInstalled = false

        return try {
            if (temporaryFile.exists() && !temporaryFile.delete()) return false
            if (backupFile.exists() && !backupFile.delete()) return false

            val input = appContext.contentResolver.openInputStream(uri) ?: return false
            input.use { source ->
                FileOutputStream(temporaryFile).use { output ->
                    val buffer = ByteArray(8192)
                    var totalBytes = 0L

                    while (true) {
                        val count = source.read(buffer)
                        if (count == -1) break
                        totalBytes += count
                        if (totalBytes > MAX_PHOTO_BYTES) {
                            throw IllegalArgumentException("La fotografía supera el límite permitido.")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }

            if (temporaryFile.length() <= 0L) {
                temporaryFile.delete()
                return false
            }

            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(temporaryFile.absolutePath, bounds)

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                temporaryFile.delete()
                return false
            }

            if (destinationFile.exists()) {
                if (!destinationFile.renameTo(backupFile)) {
                    temporaryFile.delete()
                    return false
                }
                previousPhotoMoved = true
            }

            if (!temporaryFile.renameTo(destinationFile)) {
                if (previousPhotoMoved) {
                    backupFile.renameTo(destinationFile)
                }
                temporaryFile.delete()
                return false
            }
            newPhotoInstalled = true

            val saved = preferences(appContext).edit()
                .putString(KEY_PHOTO_PATH, destinationFile.absolutePath)
                .commit()

            if (!saved) {
                destinationFile.delete()
                if (previousPhotoMoved) {
                    backupFile.renameTo(destinationFile)
                }
                return false
            }

            if (backupFile.exists()) backupFile.delete()
            true
        } catch (_: Exception) {
            temporaryFile.delete()
            if (newPhotoInstalled) destinationFile.delete()
            if (previousPhotoMoved && backupFile.exists()) {
                backupFile.renameTo(destinationFile)
            }
            false
        }
    }

    fun removePhoto(context: Context): Boolean {
        val appContext = context.applicationContext
        val profileDirectory = File(appContext.filesDir, "profile")

        val avatarFile = File(profileDirectory, "avatar")
        val temporaryFile = File(profileDirectory, "avatar.tmp")
        val backupFile = File(profileDirectory, "avatar.bak")

        return try {
            if (temporaryFile.exists() && !temporaryFile.delete()) {
                return false
            }

            val hadAvatar = avatarFile.exists()

            if (hadAvatar && backupFile.exists() && !backupFile.delete()) {
                return false
            }

            if (hadAvatar && !avatarFile.renameTo(backupFile)) {
                return false
            }

            val saved = preferences(appContext).edit()
                .remove(KEY_PHOTO_PATH)
                .commit()

            if (!saved) {
                if (hadAvatar && backupFile.exists()) {
                    backupFile.renameTo(avatarFile)
                }
                return false
            }

            if (backupFile.exists()) backupFile.delete()
            true
        } catch (_: Exception) {
            if (!avatarFile.exists() && backupFile.exists()) {
                backupFile.renameTo(avatarFile)
            }
            false
        }
    }
}
