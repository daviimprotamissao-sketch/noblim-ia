package com.xtra.noblimservice.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OnepipeApiClientTest {
    @Test
    fun buildsOnlyTheExpectedApiPath() {
        val url = onepipeGenerateUrl("https://noblim-api.onrender.com/")
        assertEquals("https://noblim-api.onrender.com/v1/generate", url.toString())
    }

    @Test
    fun rejectsPlainHttp() {
        assertThrows(IllegalArgumentException::class.java) {
            onepipeGenerateUrl("http://noblim-api.onrender.com")
        }
    }

    @Test
    fun rejectsCredentialsInUrl() {
        assertThrows(IllegalArgumentException::class.java) {
            onepipeGenerateUrl("https://user:pass@noblim-api.onrender.com")
        }
    }

    @Test
    fun rejectsPathAndQueryOverrides() {
        assertThrows(IllegalArgumentException::class.java) {
            onepipeGenerateUrl("https://noblim-api.onrender.com/proxy?target=attacker")
        }
    }
}
