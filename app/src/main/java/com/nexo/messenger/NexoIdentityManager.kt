package com.nexo.messenger

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.sync.Mutex
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec

data class NexoDeviceIdentity(
    val userId: String,
    val publicKeyBase64: String,
    val fingerprint: String
)

object NexoIdentityManager {
    private const val KEY_ALIAS = "nexo_device_identity_v1"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val IDENTITY_PREFS = "nexo_identity"
    private const val FINGERPRINT_KEY = "identity_fingerprint"
    private const val INITIALIZED_KEY = "identity_initialized"
    private val lock = Any()
    private val initializationMutex = Mutex()

    suspend fun getOrCreateIdentity(context: Context): NexoDeviceIdentity {
        val appContext = context.applicationContext
        initializationMutex.lock()
        try {
            val hasPairedDevices = NexoChatRepository(appContext).hasPairedDevices()
            return synchronized(lock) {
            val preferences = appContext.getSharedPreferences(
                IDENTITY_PREFS,
                Context.MODE_PRIVATE
            )
            val storedFingerprint = preferences.getString(
                FINGERPRINT_KEY,
                null
            ).orEmpty()
            val identityInitialized = preferences.getBoolean(
                INITIALIZED_KEY,
                false
            )

            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
                load(null)
            }
            val keyExists = keyStore.containsAlias(KEY_ALIAS)

            check(keyExists || (!identityInitialized && storedFingerprint.isBlank())) {
                "No se encontró la clave criptográfica original de NEXO. Por seguridad, no se generó otra identidad. Es necesario recuperar o volver a verificar la identidad del dispositivo."
            }

            val keyPair = getOrCreateKeyPair(
                allowCreate = !hasPairedDevices &&
                    !identityInitialized &&
                    storedFingerprint.isBlank()
            )
            require(isP256(keyPair.public)) {
                "La identidad NEXO no utiliza la curva secp256r1."
            }

            val publicKey = keyPair.public.encoded
            val fingerprint = MessageDigest.getInstance("SHA-256")
                .digest(publicKey)
                .joinToString("") { "%02X".format(it.toInt() and 0xFF) }

            check(
                storedFingerprint.isBlank() ||
                    storedFingerprint == fingerprint
            ) {
                "La huella de identidad NEXO no coincide con la registrada. Se bloqueó el uso de esta identidad."
            }

            check(
                preferences.edit()
                    .putString(FINGERPRINT_KEY, fingerprint)
                    .putBoolean(INITIALIZED_KEY, true)
                    .commit()
            ) {
                "No se pudo guardar la protección de identidad NEXO."
            }

            val profile = NexoProfileManager.getProfile(appContext)

            NexoDeviceIdentity(
                userId = profile.userId,
                publicKeyBase64 = Base64.encodeToString(
                    publicKey,
                    Base64.NO_WRAP
                ),
                fingerprint = fingerprint
            )
            }
        } finally {
            initializationMutex.unlock()
        }
    }

    fun sign(data: ByteArray): ByteArray {
        require(data.size <= 65536) {
            "Los datos que se van a firmar superan el límite permitido."
        }

        synchronized(lock) {
            val keyPair = getOrCreateKeyPair(allowCreate = false)
            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initSign(keyPair.private)
            signer.update(data)
            return signer.sign()
        }
    }

    private fun isP256(publicKey: java.security.PublicKey): Boolean {
        return try {
            val ecKey = publicKey as? java.security.interfaces.ECPublicKey
                ?: return false

            val expected = java.security.AlgorithmParameters.getInstance("EC").apply {
                init(ECGenParameterSpec("secp256r1"))
            }.getParameterSpec(java.security.spec.ECParameterSpec::class.java)

            val actual = ecKey.params
            actual.curve == expected.curve &&
                actual.generator == expected.generator &&
                actual.order == expected.order &&
                actual.cofactor == expected.cofactor
        } catch (_: Exception) {
            false
        }
    }

    fun verify(
        publicKeyBase64: String,
        data: ByteArray,
        signatureBytes: ByteArray
    ): Boolean {
        if (publicKeyBase64.length > 1024 ||
            signatureBytes.isEmpty() ||
            signatureBytes.size > 256 ||
            data.size > 65536
        ) {
            return false
        }

        return try {
            val encodedKey = Base64.decode(
                publicKeyBase64,
                Base64.DEFAULT
            )
            if (encodedKey.size > 512) return false
            val publicKey = KeyFactory.getInstance("EC").generatePublic(
                X509EncodedKeySpec(encodedKey)
            )
            if (!isP256(publicKey)) return false

            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(data)
            verifier.verify(signatureBytes)
        } catch (_: Exception) {
            false
        }
    }

    private fun matchesKeyPair(
        publicKey: java.security.PublicKey,
        privateKey: java.security.PrivateKey
    ): Boolean {
        return try {
            val challenge = "NEXO-KEYPAIR-CHECK-v1".toByteArray(
                Charsets.US_ASCII
            )

            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initSign(privateKey)
            signer.update(challenge)
            val signatureBytes = signer.sign()

            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(challenge)
            verifier.verify(signatureBytes)
        } catch (_: Exception) {
            false
        }
    }

    private fun getOrCreateKeyPair(allowCreate: Boolean): KeyPair {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
            load(null)
        }

        val existingPrivateKey = keyStore.getKey(KEY_ALIAS, null)
        val existingCertificate = keyStore.getCertificate(KEY_ALIAS)

        if (existingPrivateKey != null && existingCertificate != null) {
            val privateKey = existingPrivateKey as? java.security.PrivateKey
                ?: error("La clave privada NEXO tiene un formato incompatible.")

            val publicKey = existingCertificate.publicKey
            require(privateKey.algorithm.equals("EC", ignoreCase = true)) {
                "La clave privada NEXO no es compatible."
            }
            require(isP256(publicKey)) {
                "La clave pública NEXO no utiliza la curva secp256r1."
            }
            require(publicKey.encoded != null) {
                "No se pudo recuperar la clave pública NEXO."
            }
            require(matchesKeyPair(publicKey, privateKey)) {
                "Las claves pública y privada NEXO no corresponden entre sí."
            }

            return KeyPair(publicKey, privateKey)
        }

        check(!keyStore.containsAlias(KEY_ALIAS)) {
            "La identidad criptográfica NEXO está incompleta. No se regeneró la clave para proteger los emparejamientos existentes."
        }
        check(allowCreate) {
            "No se puede crear una identidad nueva porque existen emparejamientos que deben volver a verificarse."
        }

        val generator = KeyPairGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_EC,
            KEYSTORE_PROVIDER
        )

        generator.initialize(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setAlgorithmParameterSpec(
                    ECGenParameterSpec("secp256r1")
                )
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
        )

        return generator.generateKeyPair()
    }
}
