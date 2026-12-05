package com.nexo.messenger

import android.content.Context
import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import java.io.StringReader
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

data class NexoPairingOffer(
    val version: Int,
    val userId: String,
    val publicKeyBase64: String,
    val fingerprint: String,
    val nonce: String,
    val expiresAt: Long
)

object NexoPairingProtocol {
    private const val VERSION = 1
    private const val VALIDITY_MS = 5 * 60 * 1000L
    private const val CLOCK_TOLERANCE_MS = 30 * 1000L
    private const val MAX_PAYLOAD_SIZE = 4096

    private val secureRandom = SecureRandom()
    private val allowedFields = setOf(
        "version",
        "userId",
        "publicKey",
        "fingerprint",
        "nonce",
        "expiresAt",
        "signature"
    )

    suspend fun createOffer(context: Context): String {
        val identity = NexoIdentityManager.getOrCreateIdentity(
            context.applicationContext
        )

        require(identity.userId.matches(Regex("NX-[A-F0-9]{12}"))) {
            "El identificador NEXO no es válido."
        }

        val nonceBytes = ByteArray(16)
        secureRandom.nextBytes(nonceBytes)

        val nonce = Base64.encodeToString(
            nonceBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )

        val expiresAt = System.currentTimeMillis() + VALIDITY_MS

        val canonical = canonicalData(
            VERSION,
            identity.userId,
            identity.publicKeyBase64,
            identity.fingerprint,
            nonce,
            expiresAt
        )

        val signature = NexoIdentityManager.sign(canonical)

        return JSONObject()
            .put("version", VERSION)
            .put("userId", identity.userId)
            .put("publicKey", identity.publicKeyBase64)
            .put("fingerprint", identity.fingerprint)
            .put("nonce", nonce)
            .put("expiresAt", expiresAt)
            .put(
                "signature",
                Base64.encodeToString(signature, Base64.NO_WRAP)
            )
            .toString()
            .also {
                require(it.length <= MAX_PAYLOAD_SIZE) {
                    "La invitación NEXO supera el tamaño permitido."
                }
            }
    }

    fun validateOffer(payload: String): NexoPairingOffer? {
        if (payload.isBlank() || payload.length > MAX_PAYLOAD_SIZE) {
            return null
        }

        return try {
            val values = mutableMapOf<String, String>()

            JsonReader(StringReader(payload)).use { reader ->
                reader.isLenient = false
                reader.beginObject()

                while (reader.hasNext()) {
                    val name = reader.nextName()

                    if (name !in allowedFields || values.containsKey(name)) {
                        return null
                    }

                    val token = reader.peek()

                    if (name == "version" || name == "expiresAt") {
                        if (token != JsonToken.NUMBER) return null

                        val raw = reader.nextString()
                        if (!raw.matches(Regex("0|[1-9][0-9]*"))) {
                            return null
                        }
                        values[name] = raw
                    } else {
                        if (token != JsonToken.STRING) return null
                        values[name] = reader.nextString()
                    }
                }

                reader.endObject()

                if (reader.peek() != JsonToken.END_DOCUMENT) return null
            }

            if (values.keys != allowedFields) return null

            val version = values["version"]?.toIntOrNull() ?: return null
            val expiresAt = values["expiresAt"]?.toLongOrNull() ?: return null
            val userId = values["userId"] ?: return null
            val publicKey = values["publicKey"] ?: return null
            val fingerprint = values["fingerprint"] ?: return null
            val nonce = values["nonce"] ?: return null
            val signatureBase64 = values["signature"] ?: return null

            if (version != VERSION) return null
            if (!userId.matches(Regex("NX-[A-F0-9]{12}"))) return null
            if (publicKey.isBlank() || publicKey.length > 1024) return null
            if (!fingerprint.matches(Regex("[A-F0-9]{64}"))) return null
            if (!nonce.matches(Regex("[A-Za-z0-9_-]{22}"))) return null
            if (signatureBase64.isBlank() || signatureBase64.length > 512) {
                return null
            }

            val now = System.currentTimeMillis()
            if (expiresAt <= now) return null
            if (expiresAt > now + VALIDITY_MS + CLOCK_TOLERANCE_MS) {
                return null
            }

            val decodedKey = Base64.decode(publicKey, Base64.DEFAULT)
            if (decodedKey.isEmpty() || decodedKey.size > 512) return null

            val calculatedFingerprint = MessageDigest.getInstance("SHA-256")
                .digest(decodedKey)
                .joinToString("") { "%02X".format(it.toInt() and 0xFF) }

            if (!MessageDigest.isEqual(
                    fingerprint.toByteArray(Charsets.US_ASCII),
                    calculatedFingerprint.toByteArray(Charsets.US_ASCII)
                )
            ) {
                return null
            }

            val signature = Base64.decode(
                signatureBase64,
                Base64.DEFAULT
            )

            val canonical = canonicalData(
                version,
                userId,
                publicKey,
                fingerprint,
                nonce,
                expiresAt
            )

            if (!NexoIdentityManager.verify(publicKey, canonical, signature)) {
                return null
            }

            NexoPairingOffer(
                version = version,
                userId = userId,
                publicKeyBase64 = publicKey,
                fingerprint = fingerprint,
                nonce = nonce,
                expiresAt = expiresAt
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun canonicalData(
        version: Int,
        userId: String,
        publicKey: String,
        fingerprint: String,
        nonce: String,
        expiresAt: Long
    ): ByteArray {
        return listOf(
            "NEXO-PAIRING-OFFER-v1",
            version.toString(),
            userId,
            publicKey,
            fingerprint,
            nonce,
            expiresAt.toString()
        ).joinToString("\n").toByteArray(Charsets.UTF_8)
    }
}
