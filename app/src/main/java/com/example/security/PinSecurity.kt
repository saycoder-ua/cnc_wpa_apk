package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Cryptographic helpers for PIN hashing, key generation, and CSV safety.
 * Plaintext PINs are never persisted to SQLite or exported in backups.
 */
object PinSecurity {
  private val secureRandom = SecureRandom()

  fun generateSalt(bytes: Int = 16): String {
    val buffer = ByteArray(bytes)
    secureRandom.nextBytes(buffer)
    return Base64.getEncoder().withoutPadding().encodeToString(buffer)
  }

  fun hashPin(pin: String, salt: String = generateSalt()): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val input = "$salt:$pin".toByteArray(Charsets.UTF_8)
    val hash = digest.digest(input)
    val encoded = Base64.getEncoder().withoutPadding().encodeToString(hash)
    return "$salt$$encoded"
  }

  fun verifyPin(candidatePin: String, storedHash: String): Boolean {
    if (candidatePin.isBlank() || storedHash.isBlank()) return false
    val parts = storedHash.split("$", limit = 2)
    if (parts.size != 2) return false
    val salt = parts[0]
    val expected = parts[1].toByteArray(Charsets.UTF_8)
    val digest = MessageDigest.getInstance("SHA-256")
    val actualBytes = digest.digest("$salt:$candidatePin".toByteArray(Charsets.UTF_8))
    val actualEncoded = Base64.getEncoder().withoutPadding().encode(actualBytes)
    return MessageDigest.isEqual(expected, actualEncoded)
  }

  fun generateAccessKeyToken(): String {
    val buffer = ByteArray(24)
    secureRandom.nextBytes(buffer)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer)
  }

  fun hashToken(token: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest(token.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }

  /**
   * Neutralizes spreadsheet formula injection for CSV exports opened in Excel/Sheets.
   */
  fun sanitizeCsvCell(raw: String): String {
    val cleaned = raw.replace("\r", " ").replace("\n", " ")
    val neutralized =
      if (
        cleaned.isNotEmpty() &&
          (cleaned[0] == '=' ||
            cleaned[0] == '+' ||
            cleaned[0] == '-' ||
            cleaned[0] == '@' ||
            cleaned[0] == '\t')
      ) {
        "'$cleaned"
      } else {
        cleaned
      }
    return "\"${neutralized.replace("\"", "\"\"")}\""
  }

  fun maskSecret(secret: String): String {
    if (secret.isBlank()) return ""
    if (secret.length <= 6) return "••••••"
    return "${secret.take(3)}••••••${secret.takeLast(3)}"
  }
}
