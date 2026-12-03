package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.CREATOR_EXACT_ANSWER
import com.example.data.local.ChatDatabase
import com.example.data.local.ChatRepository
import com.example.data.local.LocalAuthStore
import com.example.data.local.SecureApiKeyStore
import com.example.data.search.WebSearchRepository
import com.example.domain.WebSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Shivam`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Shivam", appName)
        assertEquals(CREATOR_EXACT_ANSWER, context.getString(R.string.creator_exact_answer))
    }

    @Test
    fun `web search auto detection works for current info queries`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = WebSearchRepository(context)
        assertTrue(repo.shouldAutoSearch("What is the latest ISRO mission?"))
        assertTrue(repo.shouldAutoSearch("वर्तमान भारत के प्रधानमंत्री कौन हैं?"))
        assertFalse(repo.shouldAutoSearch("Solve 2x + 5 = 15"))
    }

    @Test
    fun `sources json round trip preserves web sources`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = ChatDatabase.getInstance(context)
        val repo = ChatRepository(context, db.chatDao())
        val input = listOf(
            WebSource(
                title = "ISRO",
                url = "https://en.wikipedia.org/wiki/ISRO",
                snippet = "Indian Space Research Organisation",
                sourceName = "Wikipedia"
            )
        )
        val encoded = repo.encodeSources(input)
        val decoded = repo.decodeSources(encoded)
        assertEquals(input, decoded)
    }

    @Test
    fun `secure api key store saves loads and clears user key`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SecureApiKeyStore(context)
        val initial = store.loadConfig()
        assertFalse(initial.isCustomActive)

        val saved = store.saveConfig(
            useCustomKey = true,
            rawApiKey = "test-sample-key-1234",
            customModel = "gemini-2.5-flash"
        )
        assertTrue(saved.isCustomActive)
        assertEquals("test-sample-key-1234", store.loadConfig().apiKey)
        assertEquals("test••••••1234", saved.maskedKey)

        val cleared = store.clearKey()
        assertFalse(cleared.isCustomActive)
        assertEquals("", store.loadConfig().apiKey)
    }

    @Test
    fun `local auth store signs up signs in rejects wrong password and locks on sign out`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authStore = LocalAuthStore(context)

        assertFalse(authStore.loadInitialState().isUnlocked)
        assertTrue(authStore.signUp("Shivanshu", "bad-email", "secret12", false).isFailure)
        assertTrue(authStore.signUp("Shivanshu", "shivam@example.com", "123", false).isFailure)

        val created = authStore.signUp("Shivanshu", "shivam@example.com", "Pass1234", false).getOrThrow()
        assertTrue(created.isUnlocked)
        assertEquals("shivam@example.com", created.currentEmail)

        // When staySignedIn is false, fresh app launch requires email & password again
        assertFalse(authStore.loadInitialState().isUnlocked)

        // Wrong password fails
        assertTrue(authStore.signIn("shivam@example.com", "WrongPass", false).isFailure)

        // Correct password unlocks and staySignedIn=true persists
        val signedIn = authStore.signIn("shivam@example.com", "Pass1234", true).getOrThrow()
        assertTrue(signedIn.isUnlocked)
        assertTrue(authStore.loadInitialState().isUnlocked)

        // Sign out locks again
        val locked = authStore.signOut()
        assertFalse(locked.isUnlocked)
        assertFalse(authStore.loadInitialState().isUnlocked)
    }
}
