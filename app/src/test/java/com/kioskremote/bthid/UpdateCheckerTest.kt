package com.kioskremote.bthid

import com.kioskremote.bthid.data.UpdateChecker
import com.kioskremote.bthid.data.UpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateCheckerTest {
    private val base = "https://github.com/link7311/bt-kiosk-remote/releases/download"
    private fun body(tag: String, url: String = "$base/$tag/app.apk") =
        """{"tag_name":"$tag","draft":false,"assets":[{"name":"app.apk","size":1,"browser_download_url":"$url"}]}"""

    @Test fun newerReleaseIsOffered() {
        assertEquals(UpdateStatus.Available("1.1.0", "$base/v1.1.0/app.apk"), UpdateChecker.evaluate(body("v1.1.0"), "1.0.0"))
        assertEquals(UpdateStatus.Available("1.10.0", "$base/v1.10.0/app.apk"), UpdateChecker.evaluate(body("v1.10.0"), "1.9.0"))
    }

    @Test fun sameOrOlderReleaseIsNotOffered() {
        listOf("v1.0.0", "V1.0", "v0.9.9").forEach {
            assertEquals(UpdateStatus.UpToDate, UpdateChecker.evaluate(body(it), "1.0.0"))
        }
    }

    @Test fun unusableReplyIsReportedAsUnavailable() {
        listOf(
            "not json", "{}", body("latest"),
            """{"tag_name":"v2.0.0","assets":[]}""",
            body("v2.0.0", "https://example.com/app.apk"),
        ).forEach { assertEquals(UpdateStatus.Unavailable, UpdateChecker.evaluate(it, "1.0.0")) }
    }
}
