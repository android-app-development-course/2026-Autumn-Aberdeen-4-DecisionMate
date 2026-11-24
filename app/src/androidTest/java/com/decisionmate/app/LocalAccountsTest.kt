package com.decisionmate.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalAccountsTest {
    @Test fun lockAndSessionPersistAcrossStoreInstances() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storageName = "account_test_${newId()}"
        val password = "localTest123"
        val email = "test@example.com"
        val now = 10_000_000L
        try {
            val accounts = LocalAccounts(context, storageName)
            assertTrue(accounts.login("未注册", password, now) is AccountResult.Failure)
            assertTrue(accounts.register("小林", email, password, "wrong") is AccountResult.Failure)
            val profile = (accounts.register("小林", email, password, password) as AccountResult.Success).profile
            assertTrue(accounts.register("小林", email, password, password) is AccountResult.Failure)
            assertNull(accounts.activeProfile())

            repeat(3) { assertTrue(accounts.login("小林", "wrong", now) is AccountResult.Failure) }
            val restored = LocalAccounts(context, storageName)
            assertEquals(60, restored.lockSeconds("小林", now))
            assertTrue(restored.login("小林", password, now + 1) is AccountResult.Failure)
            assertEquals(AccountResult.Success(profile), restored.login("小林", password, now + 60_000))

            val signedIn = LocalAccounts(context, storageName)
            assertEquals(profile, signedIn.activeProfile())
            val raw = context.getSharedPreferences(storageName, 0).getString("data", "").orEmpty()
            assertFalse(raw.contains(password))
            assertTrue(signedIn.logout())
            assertNull(LocalAccounts(context, storageName).activeProfile())
        } finally {
            context.deleteSharedPreferences(storageName)
        }
    }
}
