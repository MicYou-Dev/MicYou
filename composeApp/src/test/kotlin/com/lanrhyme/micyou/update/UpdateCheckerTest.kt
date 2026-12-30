// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun compareSemverNewerHandlesPrefixesAndPrereleases() {
        assertTrue(compareSemverNewer("2.5.0", "2.5.1"))
        assertTrue(compareSemverNewer("v2.5.0", "v2.6.0-beta.1"))
        assertTrue(compareSemverNewer("2.5", "2.5.1"))
        assertFalse(compareSemverNewer("2.5.1", "2.5.1"))
        assertFalse(compareSemverNewer("2.6.0", "2.5.9"))
    }

    @Test
    fun resolveAndroidUpdateFileNameDefaultsToApkExtension() {
        assertEquals(
            "MicYou-3.0.0-android.apk",
            resolveAndroidUpdateFileName(
                targetUrl = "https://mirrorchyan.com/download/12345",
                fallbackAssetName = null,
                versionName = "v3.0.0",
            ),
        )
        assertEquals(
            "MicYou-Android-v3.0.0.apk",
            resolveAndroidUpdateFileName(
                targetUrl = "https://example.com/dl?filename=MicYou-Android-v3.0.0.apk",
                fallbackAssetName = null,
                versionName = "3.0.0",
            ),
        )
    }
}
