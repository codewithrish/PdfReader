package com.codewithrish.pdfreader.multiplatform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertNull

class OneSendProtocolTest {
    @Test
    fun appQrCarriesLocalAddressAndSixDigitCode() {
        val encoded = OneSendProtocol.pairingQr("192.168.1.7", 45455, "012345")
        assertEquals(OneSendPairAddress("192.168.1.7", 45455, "012345"), OneSendProtocol.parsePairingQr(encoded))
        assertNull(OneSendProtocol.parsePairingQr("https://example.com/012345"))
        assertNull(OneSendProtocol.parsePairingQr("oneapp://onesend/192.168.1.7/45455/12345"))
        assertNull(OneSendProtocol.parsePairingQr("oneapp://onesend/8.8.8.8/45455/012345"))
        assertNull(OneSendProtocol.parsePairingQr("oneapp://onesend/192.168.1.7/0/012345"))
    }

    @Test
    fun pairingExchangesBothDeviceAddressesAndHandlesInvalidMessages() {
        val request = OneSendPairRequest("android-1", "Android", "Android", 45455, "012345")
        assertEquals(request, OneSendProtocol.parsePairRequest(OneSendProtocol.encodePairRequest(request)))
        val apple = OneSendDevice("iphone-1", "iPhone", "iPhone", "192.168.1.8", 45456)
        val response = OneSendPairResponse(true, apple, "session-1")
        assertEquals(response, OneSendProtocol.parsePairResponse(OneSendProtocol.encodePairResponse(response)))
        assertNull(OneSendProtocol.parsePairResponse("<html>"))
        assertNull(OneSendProtocol.parseOfferResponse("Unavailable"))
        assertNull(OneSendProtocol.parseUploadAck(""))
    }

    @Test
    fun onlyCompletePhotoMetadataCanBeAccepted() {
        val file = OneSendFileMeta("photo-1", "recent.jpg", "image/jpeg", 10, "a".repeat(64))
        val offer = OneSendOffer("transfer-1", "sender-1", "Sender", "iPhone", files = listOf(file))
        assertTrue(OneSendProtocol.isValidOffer(offer))
        assertFalse(OneSendProtocol.isValidOffer(offer.copy(files = listOf(file.copy(sizeBytes = -1)))))
        assertFalse(OneSendProtocol.isValidOffer(offer.copy(files = listOf(file.copy(sha256Hex = "")))))
        assertFalse(OneSendProtocol.isValidOffer(offer.copy(files = listOf(file, file))))
    }

    @Test
    fun routesAndSanitizesFilesSafely() {
        assertEquals(OneSendRoute.LIBRARY, OneSendProtocol.classifyRoute("SSC-Form-Pack.zip", "application/zip"))
        assertEquals(OneSendRoute.LIBRARY, OneSendProtocol.classifyRoute("notes.pdf", "application/pdf"))
        assertEquals(OneSendRoute.GALLERY, OneSendProtocol.classifyRoute("photo.JPG", "application/octet-stream"))
        assertEquals(OneSendRoute.GALLERY, OneSendProtocol.classifyRoute("clip.bin", "video/mp4"))
        assertEquals(OneSendRoute.TEXT, OneSendProtocol.classifyRoute("", "", isTextOnly = true))
        assertEquals("secret.pdf", OneSendProtocol.sanitizeFileName("../../evil/secret.pdf"))
        assertEquals("onesend-file", OneSendProtocol.sanitizeFileName("..."))
    }

    @Test
    fun formatsPinSpeedResumeAndRangeHeaders() {
        assertEquals("482 913", OneSendProtocol.formatPin("482913"))
        assertEquals(128L, OneSendProtocol.computeResumeOffset(128L, 1024L))
        assertEquals(0L, OneSendProtocol.computeResumeOffset(1024L, 1024L))
        assertEquals(512L, OneSendProtocol.parseRangeStart("bytes=512-", 2048L))
        assertEquals(0L, OneSendProtocol.parseRangeStart("bytes=9999-", 2048L))
        val speed = OneSendProtocol.formatSpeedAndEta(412_000_000L, 606_000_000L, 38_000_000.0)
        assertTrue(speed.contains("412.0 MB / 606.0 MB"))
        assertTrue(speed.contains("38.0 MB/s"))
        assertTrue(speed.contains("5 sec left"))
    }

    @Test
    fun roundTripsOfferAndTrustStateAndBrowserHtml() {
        val offer = OneSendOffer(
            transferId = "t1",
            senderId = "dev-a",
            senderName = "Varsha iPhone",
            senderOs = "iPhone",
            files = listOf(OneSendFileMeta("f0", "SSC-Form-Pack.zip", "application/zip", 2_400_000L, "abc123")),
            pin = "482913",
        )
        val decoded = OneSendProtocol.decodeOffer(OneSendProtocol.encodeOffer(offer))
        assertEquals(offer, decoded)
        val trust = OneSendTrustState(setOf("dev-a"), OneSendVisibility.TRUSTED_ONLY)
        assertEquals(trust, OneSendProtocol.decodeTrustState(OneSendProtocol.encodeTrustState(trust)))
        val html = OneSendProtocol.browserShareHtml("Rishabh Phone", "482913", offer.files, "Hello")
        assertTrue(html.contains("482 913"))
        assertTrue(html.contains("SSC-Form-Pack.zip"))
        assertTrue(html.contains("Hello"))
        assertTrue(html.contains("encodeURIComponent(tid)"))
    }
}
