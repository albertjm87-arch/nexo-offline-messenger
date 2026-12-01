package com.nexo.messenger

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen() {
    val context = LocalContext.current
    val palette = LocalNexoPalette.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var profile by remember {
        mutableStateOf(NexoProfileManager.getProfile(context))
    }
    var name by remember { mutableStateOf(profile.name) }
    var about by remember { mutableStateOf(profile.about) }

    var isSavingPhoto by remember { mutableStateOf(false) }
    var isRemovingPhoto by remember { mutableStateOf(false) }
    var isSavingProfile by remember { mutableStateOf(false) }
    var avatarRefreshKey by remember { mutableIntStateOf(0) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                if (isSavingPhoto || isRemovingPhoto) return@launch
                isSavingPhoto = true

                try {
                    val saved = withContext(Dispatchers.IO) {
                        NexoProfileManager.savePhoto(context, uri)
                    }

                    if (saved) {
                        profile = NexoProfileManager.getProfile(context)
                        avatarRefreshKey++
                        Toast.makeText(context, "Fotografía actualizada", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "No se pudo guardar la fotografía", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, "Error inesperado al guardar la fotografía", Toast.LENGTH_SHORT).show()
                } finally {
                    isSavingPhoto = false
                }
            }
        }
    }

    var avatar by remember { mutableStateOf<ImageBitmap?>(null) }
    var avatarLoadFailed by remember { mutableStateOf(false) }

    LaunchedEffect(profile.photoPath, avatarRefreshKey) {
        val photoPath = profile.photoPath
        avatar = null
        avatarLoadFailed = false

        val loadedAvatar = withContext(Dispatchers.IO) {
            photoPath?.let { loadProfileImage(it) }
        }

        avatar = loadedAvatar
        avatarLoadFailed = photoPath != null && loadedAvatar == null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(18.dp))

        Text(
            "NEXO",
            color = palette.primary,
            fontSize = 13.sp,
            letterSpacing = 4.sp
        )

        Spacer(Modifier.height(12.dp))

        Text(
            "Mi perfil",
            color = palette.text,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(25.dp))

        Box(
            modifier = Modifier
                .size(116.dp)
                .clip(CircleShape)
                .background(palette.surface)
                .border(2.dp, palette.primary, CircleShape)
                .clickable(enabled = !isSavingPhoto && !isRemovingPhoto) {
                    imagePicker.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val currentAvatar = avatar
            if (currentAvatar != null) {
                Image(
                    bitmap = currentAvatar,
                    contentDescription = "Fotografía de perfil",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text("◎", color = palette.primary, fontSize = 54.sp)
            }
        }

        TextButton(
            enabled = !isSavingPhoto && !isRemovingPhoto,
            onClick = {
                imagePicker.launch(
                    PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly
                    )
                )
            }
        ) {
            Text("Cambiar fotografía", color = palette.primary)
        }

        if (avatarLoadFailed) {
            Text("No se pudo cargar la fotografía. Puedes elegir otra.", color = palette.mutedText, fontSize = 12.sp)
        }

        Spacer(Modifier.height(20.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("INFORMACIÓN PERSONAL", color = palette.primary, fontSize = 11.sp)
                Spacer(Modifier.height(18.dp))
                ProfileInput("Nombre", name, { name = it.take(40) }, "Tu nombre", palette)
                Spacer(Modifier.height(18.dp))
                ProfileInput("Acerca de mí", about, { about = it.take(120) }, "Cuéntales algo sobre ti", palette, multiline = true)
            }
        }

        Spacer(Modifier.height(22.dp))

        Button(
            onClick = {
                scope.launch {
                    if (isSavingProfile) return@launch
                    isSavingProfile = true

                    try {
                        val saved = withContext(Dispatchers.IO) {
                            NexoProfileManager.saveProfile(context, name, about)
                        }

                        if (saved) {
                            profile = NexoProfileManager.getProfile(context)
                            name = profile.name
                            about = profile.about
                            Toast.makeText(context, "Perfil guardado", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "No se pudo guardar el perfil", Toast.LENGTH_SHORT).show()
                        }
                    } catch (_: Exception) {
                        Toast.makeText(context, "Error al guardar el perfil", Toast.LENGTH_SHORT).show()
                    } finally {
                        isSavingProfile = false
                    }
                }
            },
            enabled = !isSavingProfile,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.primary,
                contentColor = palette.background
            )
        ) {
            Text("Guardar cambios")
        }

        Spacer(Modifier.height(20.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(Modifier.padding(18.dp)) {
                Text(
                    "IDENTIFICADOR NEXO",
                    color = palette.primary,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    profile.userId,
                    color = palette.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(profile.userId))
                        Toast.makeText(
                            context,
                            "Identificador copiado",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Text("Copiar identificador", color = palette.primary)
                }
            }
        }

        if (profile.photoPath != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(
                enabled = !isSavingPhoto && !isRemovingPhoto,
                onClick = {
                    scope.launch {
                        if (isRemovingPhoto) return@launch
                        isRemovingPhoto = true

                        try {
                            val removed = withContext(Dispatchers.IO) {
                                NexoProfileManager.removePhoto(context)
                            }

                            if (removed) {
                                profile = NexoProfileManager.getProfile(context)
                                avatar = null
                                avatarLoadFailed = false
                                avatarRefreshKey++
                                Toast.makeText(
                                    context,
                                    "Fotografía eliminada",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "No se pudo eliminar la fotografía",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                "Error al eliminar la fotografía",
                                Toast.LENGTH_SHORT
                            ).show()
                        } finally {
                            isRemovingPhoto = false
                        }
                    }
                }
            ) {
                Text("Quitar fotografía", color = palette.mutedText)
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProfileInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: NexoPalette,
    multiline: Boolean = false
) {
    Column {
        Text(
            label,
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = !multiline,
            textStyle = TextStyle(
                color = palette.text,
                fontSize = 15.sp
            ),
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    palette.surface,
                    RoundedCornerShape(12.dp)
                )
                .padding(14.dp),
            decorationBox = { innerTextField ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            color = palette.mutedText,
                            fontSize = 15.sp
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}

private fun loadProfileImage(path: String): ImageBitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(path, bounds)

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }

        val largestDimension = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1

        while (largestDimension / sampleSize > 512) {
            sampleSize *= 2
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
        }
        val decoded = BitmapFactory.decodeFile(path, options) ?: return null

        val orientation = ExifInterface(path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL ->
                matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 ->
                matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL ->
                matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 ->
                matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 ->
                matrix.setRotate(-90f)
        }

        val corrected = if (matrix.isIdentity) {
            decoded
        } else {
            Bitmap.createBitmap(
                decoded,
                0,
                0,
                decoded.width,
                decoded.height,
                matrix,
                true
            ).also { if (it !== decoded) decoded.recycle() }
        }

        corrected.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}
