package com.example.data.local

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private const val AUTH_PREFS_NAME = "shivam_local_auth_prefs"
private const val KEY_ACCOUNTS_JSON = "registered_accounts_json"
private const val KEY_STAY_SIGNED_IN = "stay_signed_in"
private const val KEY_ACTIVE_EMAIL = "active_email"
private const val KEY_LAST_EMAIL = "last_email"

private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
private const val PBKDF2_ITERATIONS = 120_000
private const val KEY_LENGTH_BITS = 256
private const val SALT_BYTES = 16

data class LocalAuthState(
    val isUnlocked: Boolean = false,
    val currentEmail: String? = null,
    val currentDisplayName: String? = null,
    val hasRegisteredAccount: Boolean = false,
    val staySignedIn: Boolean = false,
    val lastEmail: String = ""
)

private data class StoredAccount(
    val email: String,
    val displayName: String,
    val saltBase64: String,
    val hashBase64: String
)

class LocalAuthStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        AUTH_PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val emailRegex = Regex(
        "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    )

    fun loadInitialState(): LocalAuthState {
        val accounts = loadAccounts()
        val staySignedIn = prefs.getBoolean(KEY_STAY_SIGNED_IN, false)
        val activeEmail = prefs.getString(KEY_ACTIVE_EMAIL, null).orEmpty()
        val lastEmail = prefs.getString(KEY_LAST_EMAIL, null).orEmpty()
        val matchedAccount = if (staySignedIn && activeEmail.isNotBlank()) {
            accounts.firstOrNull { it.email.equals(activeEmail, ignoreCase = true) }
        } else {
            null
        }

        return LocalAuthState(
            isUnlocked = matchedAccount != null,
            currentEmail = matchedAccount?.email,
            currentDisplayName = matchedAccount?.displayName,
            hasRegisteredAccount = accounts.isNotEmpty(),
            staySignedIn = staySignedIn,
            lastEmail = lastEmail.ifBlank { accounts.firstOrNull()?.email.orEmpty() }
        )
    }

    fun isValidEmail(email: String): Boolean = emailRegex.matches(email.trim())

    fun signUp(
        displayName: String,
        rawEmail: String,
        password: String,
        staySignedIn: Boolean
    ): Result<LocalAuthState> {
        val normalizedEmail = rawEmail.trim().lowercase()
        val cleanName = displayName.trim().ifBlank { normalizedEmail.substringBefore("@") }

        if (!isValidEmail(normalizedEmail)) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (password.length < 6) {
            return Result.failure(
                IllegalArgumentException("Password must be at least 6 characters long.")
            )
        }

        val accounts = loadAccounts().toMutableList()
        if (accounts.any { it.email.equals(normalizedEmail, ignoreCase = true) }) {
            return Result.failure(
                IllegalStateException("An account with this email already exists. Please Sign In.")
            )
        }

        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = hashPassword(password, salt)

        val newAccount = StoredAccount(
            email = normalizedEmail,
            displayName = cleanName,
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP)
        )
        accounts.add(newAccount)
        saveAccounts(accounts)

        prefs.edit()
            .putBoolean(KEY_STAY_SIGNED_IN, staySignedIn)
            .putString(KEY_ACTIVE_EMAIL, if (staySignedIn) normalizedEmail else null)
            .putString(KEY_LAST_EMAIL, normalizedEmail)
            .apply()

        return Result.success(
            LocalAuthState(
                isUnlocked = true,
                currentEmail = newAccount.email,
                currentDisplayName = newAccount.displayName,
                hasRegisteredAccount = true,
                staySignedIn = staySignedIn,
                lastEmail = newAccount.email
            )
        )
    }

    fun signIn(
        rawEmail: String,
        password: String,
        staySignedIn: Boolean
    ): Result<LocalAuthState> {
        val normalizedEmail = rawEmail.trim().lowercase()
        if (!isValidEmail(normalizedEmail)) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter your password."))
        }

        val accounts = loadAccounts()
        val account = accounts.firstOrNull { it.email.equals(normalizedEmail, ignoreCase = true) }
            ?: return Result.failure(
                IllegalArgumentException("Invalid email or password.")
            )

        val salt = Base64.decode(account.saltBase64, Base64.NO_WRAP)
        val expectedHash = Base64.decode(account.hashBase64, Base64.NO_WRAP)
        val actualHash = hashPassword(password, salt)

        if (!MessageDigest.isEqual(expectedHash, actualHash)) {
            return Result.failure(IllegalArgumentException("Invalid email or password."))
        }

        prefs.edit()
            .putBoolean(KEY_STAY_SIGNED_IN, staySignedIn)
            .putString(KEY_ACTIVE_EMAIL, if (staySignedIn) account.email else null)
            .putString(KEY_LAST_EMAIL, account.email)
            .apply()

        return Result.success(
            LocalAuthState(
                isUnlocked = true,
                currentEmail = account.email,
                currentDisplayName = account.displayName,
                hasRegisteredAccount = true,
                staySignedIn = staySignedIn,
                lastEmail = account.email
            )
        )
    }

    fun signOut(): LocalAuthState {
        prefs.edit()
            .putBoolean(KEY_STAY_SIGNED_IN, false)
            .remove(KEY_ACTIVE_EMAIL)
            .apply()
        val accounts = loadAccounts()
        val lastEmail = prefs.getString(KEY_LAST_EMAIL, null).orEmpty()
        return LocalAuthState(
            isUnlocked = false,
            currentEmail = null,
            currentDisplayName = null,
            hasRegisteredAccount = accounts.isNotEmpty(),
            staySignedIn = false,
            lastEmail = lastEmail.ifBlank { accounts.firstOrNull()?.email.orEmpty() }
        )
    }

    fun resetAccount(rawEmail: String): LocalAuthState {
        val normalizedEmail = rawEmail.trim().lowercase()
        val remaining = loadAccounts().filterNot {
            normalizedEmail.isNotBlank() && it.email.equals(normalizedEmail, ignoreCase = true)
        }
        saveAccounts(remaining)
        prefs.edit()
            .putBoolean(KEY_STAY_SIGNED_IN, false)
            .remove(KEY_ACTIVE_EMAIL)
            .putString(KEY_LAST_EMAIL, remaining.firstOrNull()?.email.orEmpty())
            .apply()
        return LocalAuthState(
            isUnlocked = false,
            currentEmail = null,
            currentDisplayName = null,
            hasRegisteredAccount = remaining.isNotEmpty(),
            staySignedIn = false,
            lastEmail = remaining.firstOrNull()?.email.orEmpty()
        )
    }

    private fun hashPassword(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun loadAccounts(): List<StoredAccount> {
        val raw = prefs.getString(KEY_ACCOUNTS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val email = obj.optString("email")
                val salt = obj.optString("salt")
                val hash = obj.optString("hash")
                if (email.isBlank() || salt.isBlank() || hash.isBlank()) return@mapNotNull null
                StoredAccount(
                    email = email,
                    displayName = obj.optString("name", email.substringBefore("@")),
                    saltBase64 = salt,
                    hashBase64 = hash
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAccounts(accounts: List<StoredAccount>) {
        val arr = JSONArray()
        accounts.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("email", acc.email)
                    put("name", acc.displayName)
                    put("salt", acc.saltBase64)
                    put("hash", acc.hashBase64)
                }
            )
        }
        prefs.edit().putString(KEY_ACCOUNTS_JSON, arr.toString()).apply()
    }
}
