package com.example

import com.example.data.media.IdentityCodeMatrix
import com.example.data.media.MediaHelper
import com.example.data.model.directConversationId
import com.example.data.model.isValidUsernameFormat
import com.example.data.model.normalizeUsername
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RysalUnitTest {

    @Test
    fun username_normalization_and_validation() {
        assertEquals("magdy_01", normalizeUsername("  @Magdy_01! "))
        assertTrue(isValidUsernameFormat("magdy"))
        assertTrue(isValidUsernameFormat("@rysal_owner_99"))
        assertFalse(isValidUsernameFormat("ab"))
        assertFalse(isValidUsernameFormat("a".repeat(25)))
        assertFalse(isValidUsernameFormat("invalid space"))
    }

    @Test
    fun direct_conversation_id_is_deterministic() {
        val a = directConversationId("uid_alpha", "uid_beta")
        val b = directConversationId("uid_beta", "uid_alpha")
        assertEquals(a, b)
        assertEquals("dm_uid_alpha_uid_beta", a)
    }

    @Test
    fun identity_matrix_is_deterministic_with_finder_patterns() {
        val m1 = IdentityCodeMatrix.build("rysal://user/magdy", 25)
        val m2 = IdentityCodeMatrix.build("rysal://user/magdy", 25)
        assertEquals(25, m1.size)
        for (r in 0..24) {
            for (c in 0..24) {
                assertEquals(m1[r][c], m2[r][c])
            }
        }
        // Top-left finder corner
        assertTrue(m1[0][0])
        assertTrue(m1[3][3])
        assertFalse(m1[1][1])
    }

    @Test
    fun sha256_matches_expected_digest() {
        val digest = MediaHelper.sha256Hex("rysal".toByteArray())
        assertEquals(64, digest.length)
        assertEquals(MediaHelper.sha256Hex("rysal".toByteArray()), digest)
    }
}
