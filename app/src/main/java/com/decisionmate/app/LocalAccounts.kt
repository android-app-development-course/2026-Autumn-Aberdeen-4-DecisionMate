package com.decisionmate.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal data class AccountProfile(val id: String, val name: String, val email: String)

private data class Account(
    val profile: AccountProfile,
    val salt: String,
    val passwordHash: String,
    val failures: Int = 0,
    val lockedUntil: Long = 0
)

internal sealed interface AccountResult {
    data class Success(val profile: AccountProfile) : AccountResult
    data class Failure(val message: String) : AccountResult
}

internal class LocalAccounts(context: Context, storageName: String = "decisionmate_accounts") {
    private data class Snapshot(val accounts: List<Account> = emptyList(), val activeId: String? = null) {
        fun find(name: String) = accounts.find { canonical(it.profile.name) == canonical(name) }
    }

    private val preferences = context.getSharedPreferences(storageName, Context.MODE_PRIVATE)
    private val initial = runCatching { load() }

    @Volatile
    private var snapshot = initial.getOrDefault(Snapshot())

    fun activeProfile(): AccountProfile? =
        snapshot.let { state -> state.accounts.find { it.profile.id == state.activeId }?.profile }

    fun lockSeconds(name: String, now: Long = System.currentTimeMillis()): Int {
        val until = snapshot.find(name)?.lockedUntil ?: return 0
        return ((until - now).coerceIn(0, lockDuration) + 999L).toInt() / 1000
    }

    @Synchronized
    fun register(name: String, email: String, password: String, confirmation: String): AccountResult {
        if (initial.isFailure) return AccountResult.Failure(unavailable)
        val username = name.trim()
        val address = email.trim()
        val error = when {
            username.length !in 2..30 -> "用户名需要 2 至 30 个字符。"
            address.length > 254 || !emailPattern.matches(address) -> "请输入有效的邮箱地址。"
            password.length !in 6..64 || password.isBlank() -> "密码需要 6 至 64 个字符，且不能全为空白。"
            password != confirmation -> "两次输入的密码不一致。"
            snapshot.find(username) != null -> "这个用户名已经注册。"
            snapshot.accounts.any { canonical(it.profile.email) == canonical(address) } -> "这个邮箱已经登记。"
            else -> null
        }
        if (error != null) return AccountResult.Failure(error)

        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val profile = AccountProfile(newId(), username, address)
        val account = Account(
            profile, Base64.getEncoder().encodeToString(salt),
            Base64.getEncoder().encodeToString(derive(password, salt))
        )
        return if (persist(snapshot.copy(accounts = snapshot.accounts + account))) AccountResult.Success(profile)
        else AccountResult.Failure(unavailable)
    }

    @Synchronized
    fun login(name: String, password: String, now: Long = System.currentTimeMillis()): AccountResult {
        if (initial.isFailure) return AccountResult.Failure(unavailable)
        val account = snapshot.find(name) ?: return AccountResult.Failure("请先注册账号。")
        if (account.lockedUntil > now) return AccountResult.Failure("登录暂时锁定，请稍后再试。")

        val decoder = Base64.getDecoder()
        val matches = MessageDigest.isEqual(
            decoder.decode(account.passwordHash), derive(password, decoder.decode(account.salt))
        )
        val failures = if (account.lockedUntil != 0L) 0 else account.failures
        val updated = when {
            matches -> account.copy(failures = 0, lockedUntil = 0)
            failures + 1 >= maxAttempts -> account.copy(failures = maxAttempts, lockedUntil = now + lockDuration)
            else -> account.copy(failures = failures + 1)
        }
        val accounts = snapshot.accounts.map { if (it.profile.id == account.profile.id) updated else it }
        val next = Snapshot(accounts, if (matches) account.profile.id else snapshot.activeId)
        if (!persist(next)) return AccountResult.Failure(unavailable)
        return when {
            matches -> AccountResult.Success(account.profile)
            updated.lockedUntil != 0L -> AccountResult.Failure("已输错三次，登录暂时锁定。")
            else -> AccountResult.Failure("密码错误，还可尝试 ${maxAttempts - updated.failures} 次。")
        }
    }

    @Synchronized
    fun logout(): Boolean = initial.isSuccess && persist(snapshot.copy(activeId = null))

    private fun load(): Snapshot {
        val raw = preferences.getString("data", null) ?: return Snapshot()
        val root = JSONObject(raw)
        require(root.getInt("version") == 1)
        val entries = root.getJSONArray("accounts")
        val accounts = List(entries.length()) { index ->
            val account = entries.getJSONObject(index)
            Account(
                AccountProfile(account.getString("id"), account.getString("name"), account.getString("email")),
                account.getString("salt"), account.getString("hash"), account.getInt("failures"),
                account.getLong("lockedUntil")
            )
        }
        return Snapshot(accounts, if (root.isNull("activeId")) null else root.getString("activeId"))
    }

    private fun persist(next: Snapshot): Boolean {
        val raw = JSONObject().apply {
            put("version", 1)
            put("activeId", next.activeId ?: JSONObject.NULL)
            put("accounts", JSONArray(next.accounts.map { account ->
                JSONObject().apply {
                    put("id", account.profile.id)
                    put("name", account.profile.name)
                    put("email", account.profile.email)
                    put("salt", account.salt)
                    put("hash", account.passwordHash)
                    put("failures", account.failures)
                    put("lockedUntil", account.lockedUntil)
                }
            }))
        }.toString()
        if (!preferences.edit().putString("data", raw).commit()) return false
        snapshot = next
        return true
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, 600_000, 256)
        chars.fill('\u0000')
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private companion object {
        const val maxAttempts = 3
        const val lockDuration = 60_000L
        const val unavailable = "暂时无法读写本机账号，请稍后重试。"
        val emailPattern = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        fun canonical(value: String) = value.trim().lowercase(Locale.ROOT)
    }
}
