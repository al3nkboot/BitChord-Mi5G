package com.music.bitchord

import com.music.bitchord.auth.EphemeralPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fail-closed credential store must never persist or share values. */
class EphemeralPrefsTest {

    @Test
    fun valuesLiveOnlyInThisInstance() {
        val prefs = EphemeralPrefs()
        prefs.edit().putString("cookie", "secret").putLong("expiresAt", 42L).apply()
        assertEquals("secret", prefs.getString("cookie", null))
        assertEquals(42L, prefs.getLong("expiresAt", 0L))
        // A fresh instance (the next launch) starts empty: sign in again.
        assertNull(EphemeralPrefs().getString("cookie", null))
    }

    @Test
    fun removeAndClearWork() {
        val prefs = EphemeralPrefs()
        prefs.edit().putString("a", "1").putBoolean("b", true).commit()
        assertTrue(prefs.contains("a"))
        prefs.edit().remove("a").apply()
        assertFalse(prefs.contains("a"))
        prefs.edit().clear().apply()
        assertTrue(prefs.all.isEmpty())
    }
}
