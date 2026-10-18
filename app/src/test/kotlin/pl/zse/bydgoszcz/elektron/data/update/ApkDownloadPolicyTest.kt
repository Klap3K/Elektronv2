package pl.zse.bydgoszcz.elektron.data.update

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ApkDownloadPolicyTest {
    @Test fun restrictsAssetsAfterUrlNormalization() {
        val base = "https://github.com/Klap3K/Elektronv2/releases/download/"
        assertTrue(ApkDownloadPolicy.isReleaseAsset(base + "v2.1.3/Elektron.apk"))
        listOf(base + "../../../../evil/repo/app.apk", base + "%2e%2e/x.apk",
            base + "v2/x.apk?redirect=evil", base + "v2/x.apk#fragment",
            base.replace("github.com", "github.com.evil.test") + "v2/x.apk",
            base.replace("https:", "http:") + "v2/x.apk",
            base.replace("github.com", "user@github.com") + "v2/x.apk"
        ).forEach { assertFalse(it, ApkDownloadPolicy.isReleaseAsset(it)) }
    }

    @Test fun rejectsOversizeEvenWhenContentLengthIsUnknownOrMetadataLies() {
        ApkDownloadPolicy.checkSize(-1)
        ApkDownloadPolicy.checkSize(ApkDownloadPolicy.MAX_BYTES)
        assertThrows(IOException::class.java) { ApkDownloadPolicy.checkSize(ApkDownloadPolicy.MAX_BYTES + 1) }
        assertThrows(IOException::class.java) { ApkDownloadPolicy.checkSize(101, 100) }
        assertThrows(IOException::class.java) { ApkDownloadPolicy.checkSize(Long.MAX_VALUE) }
    }
}
