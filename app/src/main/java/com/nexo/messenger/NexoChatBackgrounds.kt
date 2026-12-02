package com.nexo.messenger

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object NexoChatBackgrounds {
    private const val DIRECTORY = "chat_backgrounds"
    private const val MAX_IMAGE_BYTES = 12L * 1024L * 1024L
    private val lock = Any()

    private fun getDirectory(context: Context): File =
        File(context.applicationContext.filesDir, DIRECTORY)

    private fun getFile(context: Context, chatId: String): File {
        require(chatId.matches(Regex("[A-Za-z0-9_-]{1,80}"))) {
            "Identificador de conversación inválido."
        }
        return File(getDirectory(context), "background_$chatId")
    }

    fun getBackgroundPath(context: Context, chatId: String): String? {
        val file = getFile(context, chatId)
        val backup = File(file.parentFile, "${file.name}.bak")

        synchronized(lock) {
            if (!file.exists() && backup.isFile) {
                backup.renameTo(file)
            }

            return file.takeIf { it.isFile && it.length() > 0L }?.absolutePath
        }
    }

    fun saveBackground(context: Context, chatId: String, uri: Uri): Boolean {
        val appContext = context.applicationContext
        val destination = getFile(appContext, chatId)
        val directory = destination.parentFile ?: return false
        val temporary = File(directory, "${destination.name}.tmp")
        val backup = File(directory, "${destination.name}.bak")

        synchronized(lock) {
            var previousMoved = false

            return try {
                if (!directory.exists() && !directory.mkdirs()) return false

                if (!destination.exists() && backup.exists()) {
                    if (!backup.renameTo(destination)) return false
                }

                if (temporary.exists() && !temporary.delete()) return false
                if (backup.exists() && !backup.delete()) return false

                val input = appContext.contentResolver.openInputStream(uri)
                    ?: return false

                input.use { source ->
                    FileOutputStream(temporary).use { output ->
                        val buffer = ByteArray(8192)
                        var totalBytes = 0L

                        while (true) {
                            val count = source.read(buffer)
                            if (count == -1) break

                            totalBytes += count
                            if (totalBytes > MAX_IMAGE_BYTES) {
                                throw IllegalArgumentException(
                                    "La imagen supera el límite de 12 MB."
                                )
                            }

                            output.write(buffer, 0, count)
                        }

                        output.fd.sync()
                    }
                }

                if (temporary.length() <= 0L) {
                    temporary.delete()
                    return false
                }

                val bounds = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeFile(temporary.absolutePath, bounds)

                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    temporary.delete()
                    return false
                }

                if (destination.exists()) {
                    if (!destination.renameTo(backup)) {
                        temporary.delete()
                        return false
                    }
                    previousMoved = true
                }

                if (!temporary.renameTo(destination)) {
                    if (previousMoved) backup.renameTo(destination)
                    temporary.delete()
                    return false
                }

                if (backup.exists()) backup.delete()
                true
            } catch (_: Exception) {
                temporary.delete()
                if (previousMoved && backup.exists() && !destination.exists()) {
                    backup.renameTo(destination)
                }
                false
            }
        }
    }

    fun removeBackground(context: Context, chatId: String): Boolean {
        val destination = getFile(context, chatId)
        val directory = destination.parentFile ?: return false
        val temporary = File(directory, "${destination.name}.tmp")
        val backup = File(directory, "${destination.name}.bak")

        synchronized(lock) {
            var movedToBackup = false

            return try {
                if (temporary.exists() && !temporary.delete()) return false

                if (destination.exists()) {
                    if (backup.exists() && !backup.delete()) return false
                    if (!destination.renameTo(backup)) return false
                    movedToBackup = true
                } else if (backup.exists()) {
                    movedToBackup = true
                }

                if (backup.exists() && !backup.delete()) {
                    if (movedToBackup && !destination.exists()) {
                        backup.renameTo(destination)
                    }
                    return false
                }

                true
            } catch (_: Exception) {
                if (movedToBackup && backup.exists() && !destination.exists()) {
                    backup.renameTo(destination)
                }
                false
            }
        }
    }

}
