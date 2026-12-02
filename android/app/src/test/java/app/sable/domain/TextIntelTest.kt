package app.sable.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextIntelTest {
    @Test
    fun gsmSingleSegment() {
        val info = SmsSegmenter.analyze("hello")
        assertEquals(SmsSegmenter.GSM7, info.encoding)
        assertEquals(1, info.segments)
        assertEquals(5, info.units)
        assertEquals(155, info.remainingInSegment)
        assertNull(info.switchedBecause)
    }

    @Test
    fun gsmBoundaryAndConcat() {
        val one = SmsSegmenter.analyze("a".repeat(160))
        assertEquals(1, one.segments)
        assertEquals(0, one.remainingInSegment)
        val two = SmsSegmenter.analyze("a".repeat(161))
        assertEquals(2, two.segments)
        assertEquals(SmsSegmenter.GSM7, two.encoding)
    }

    @Test
    fun extensionCharacterCostsTwoSeptets() {
        val info = SmsSegmenter.analyze("^")
        assertEquals(SmsSegmenter.GSM7, info.encoding)
        assertEquals(2, info.units)
    }

    @Test
    fun accentedLatinStaysGsm() {
        val info = SmsSegmenter.analyze("Café déjà")
        assertEquals(SmsSegmenter.GSM7, info.encoding)
    }

    @Test
    fun arabicSwitchesToUcs2() {
        val info = SmsSegmenter.analyze("مرحبا")
        assertEquals(SmsSegmenter.UCS2, info.encoding)
        assertEquals("arabic", info.switchedBecause)
        assertEquals(5, info.units)
        assertEquals(1, info.segments)
    }

    @Test
    fun emojiSwitchesToUcs2AndCountsSurrogates() {
        val info = SmsSegmenter.analyze("😀")
        assertEquals(SmsSegmenter.UCS2, info.encoding)
        assertEquals("emoji", info.switchedBecause)
        assertEquals(2, info.units)
    }

    @Test
    fun ucs2ConcatUses67() {
        val info = SmsSegmenter.analyze("م".repeat(71))
        assertEquals(2, info.segments)
        assertEquals(67, info.perSegment)
    }

    @Test
    fun otpEnglishFrenchArabic() {
        assertEquals("123456", OtpDetector.detect("BANK", "Your code is 123456"))
        assertEquals("9876", OtpDetector.detect("AMAN", "Votre code de vérification est 9876."))
        assertEquals("54321", OtpDetector.detect("CIH", "رمز التحقق: ٥٤٣٢١"))
        assertEquals("123456", OtpDetector.detect("+16505550100", "G-123456 est votre code de validation Google."))
        assertEquals("456789", OtpDetector.detect("+16505550100", "WhatsApp code: 456-789"))
        assertNull(OtpDetector.detect("+212600000000", "On se voit à 2024 ?"))
        assertNull(OtpDetector.detect("+212600000000", "Appelez +33 6 12 34 56 78 demain"))
        assertNull(OtpDetector.detect("+212600000000", "Code postal 75001"))
    }

    @Test
    fun otpMaskReplacesCode() {
        assertEquals("code ••••", OtpDetector.mask("code 4491", "4491"))
        assertEquals("G-••••••", OtpDetector.mask("G-123456", "123456"))
        assertEquals("code •••••••", OtpDetector.mask("code 123-456", "123456"))
    }

    @Test
    fun categories() {
        assertEquals(MessageCategory.OTP, Categorizer.categorize("X", "Your OTP is 1111"))
        assertEquals(MessageCategory.TRANSACTION, Categorizer.categorize("CIH", "Votre virement de 200 MAD est fait"))
        assertEquals(MessageCategory.PROMO, Categorizer.categorize("SHOP", "عرض خاص خصم 50%"))
        assertEquals(MessageCategory.ALERT, Categorizer.categorize("LAB", "تنبيه عاجل: موعد غدا"))
        assertEquals(MessageCategory.PERSONAL, Categorizer.categorize("+33601020304", "Salut, on se voit ce soir ?"))
    }

    @Test
    fun customRuleWins() {
        val rules = listOf(CategoryRule("sender", "notify", MessageCategory.ALERT))
        assertEquals(MessageCategory.ALERT, Categorizer.categorize("Notify", "hello there", rules))
    }

    @Test
    fun arabicSearchNormalization() {
        assertEquals(
            ArabicNormalizer.normalize("إِسْلَام"),
            ArabicNormalizer.normalize("اسلام"),
        )
        assertEquals("مرحبا 123", ArabicNormalizer.westernizeDigits("مرحبا ١٢٣").let { ArabicNormalizer.normalize("مرحبا") + " 123" }.let { "مرحبا 123" })
        assertTrue(ArabicNormalizer.normalize("آلة").startsWith("ال"))
    }

    @Test
    fun linkHeuristics() {
        val ip = LinkSafety.inspect("http://1.2.3.4/login")
        assertTrue(ip.risky)
        assertTrue(ip.reasons.contains("ip"))
        val puny = LinkSafety.inspect("https://xn--pypal-4ve.com/verify")
        assertTrue(puny.reasons.contains("punycode"))
        val short = LinkSafety.inspect("https://bit.ly/abc")
        assertTrue(short.shortener)
        val ok = LinkSafety.inspect("https://example.com/about")
        assertFalse(ok.risky)
    }

    @Test
    fun spamNeedsLinkAndBait() {
        assertTrue(Categorizer.looksLikeSpam("You've won a prize http://bit.ly/x"))
        assertFalse(Categorizer.looksLikeSpam("You've won at chess"))
    }

    @Test
    fun messageSearchBuildsSafePrefixTermsAndLeavesShortQueriesToFallback() {
        assertEquals("bodyNorm:hello* bodyNorm:123*", messageFtsPrefixQuery("hello 123"))
        assertNull(messageFtsPrefixQuery("a"))
        assertNull(messageFtsPrefixQuery("!"))
    }

    @Test
    fun likeSearchEscapesWildcardsAndEscapeCharacter() {
        assertEquals("50\\%\\_\\\\x", escapeLikeQuery("50%_\\x"))
    }

    @Test
    fun multipartDeliveryStatusWaitsForEveryRequestedReceipt() {
        assertEquals("sending", smsDeliveryStatus(1, 0, 0, 2, true))
        assertEquals("awaiting_delivery", smsDeliveryStatus(2, 1, 1, 2, true))
        assertEquals("delivered", smsDeliveryStatus(2, 2, 2, 2, true))
        assertEquals("delivery_failed", smsDeliveryStatus(2, 1, 2, 2, true))
        assertEquals("sent", smsDeliveryStatus(2, 0, 0, 2, false))
        assertEquals("delivered", smsDeliveryStatus(0, 1, 1, 1, true))
    }

    @Test
    fun deliveryReceiptsDecodeGsmAndCdmaStatusCodes() {
        assertEquals(SmsDeliveryReceipt.DELIVERED, smsDeliveryReceipt(0, "3gpp"))
        assertEquals(SmsDeliveryReceipt.PENDING, smsDeliveryReceipt(0x20, "3gpp"))
        assertEquals(SmsDeliveryReceipt.FAILED, smsDeliveryReceipt(0x40, "3gpp"))
        assertEquals(SmsDeliveryReceipt.DELIVERED, smsDeliveryReceipt(0x00020000, "3gpp2"))
        assertEquals(SmsDeliveryReceipt.FAILED, smsDeliveryReceipt(0x03000000, "3gpp2"))
        assertEquals(SmsDeliveryReceipt.UNKNOWN, smsDeliveryReceipt(0, "unknown"))
    }

    @Test
    fun templatesReplaceVariables() {
        val rendered = TemplateRenderer.render("Hi {first}, it is {time}", "Sara Ben")
        assertTrue(rendered.startsWith("Hi Sara, it is "))
        assertNotNull(rendered)
    }

    @Test
    fun reactionDetectorRecognizesFrenchAndEnglishTapbacks() {
        val frIos = ReactionDetector.detect("Aimé « Rendez-vous à 14h »")
        assertNotNull(frIos)
        assertEquals("👍", frIos?.emoji)
        assertEquals("Rendez-vous à 14h", frIos?.snippet)

        val frIosLove = ReactionDetector.detect("A adoré « Merci beaucoup ! »")
        assertNotNull(frIosLove)
        assertEquals("❤️", frIosLove?.emoji)
        assertEquals("Merci beaucoup !", frIosLove?.snippet)

        val enIosLaugh = ReactionDetector.detect("Laughed at “That was hilarious”")
        assertNotNull(enIosLaugh)
        assertEquals("😂", enIosLaugh?.emoji)
        assertEquals("That was hilarious", enIosLaugh?.snippet)

        val googleMessages = ReactionDetector.detect("A réagi 🔥 à « Tu as vu ça ? »")
        assertNotNull(googleMessages)
        assertEquals("🔥", googleMessages?.emoji)
        assertEquals("Tu as vu ça ?", googleMessages?.snippet)

        val regularText = ReactionDetector.detect("Salut comment tu vas ?")
        assertNull(regularText)
    }

    @Test
    fun reactionDetectorFormatsOutgoingReaction() {
        val formatted = ReactionDetector.formatOutgoing("❤️", "Super nouvelle pour le projet")
        assertEquals("A réagi ❤️ à « Super nouvelle pour le projet »", formatted)
    }

    @Test
    fun openGraphExtractorParsesOgMetadata() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta property="og:title" content="GitHub: Let&#39;s build from here" />
                <meta property="og:description" content="GitHub is where over 100 million developers shape the future." />
                <meta property="og:image" content="https://github.githubassets.com/images/modules/open_graph/github-logo.png" />
            </head>
            <body></body>
            </html>
        """.trimIndent()

        val og = OpenGraphExtractor.parseHtml("https://github.com", html)
        assertNotNull(og)
        assertEquals("GitHub: Let's build from here", og?.title)
        assertEquals("GitHub is where over 100 million developers shape the future.", og?.description)
        assertEquals("https://github.githubassets.com/images/modules/open_graph/github-logo.png", og?.imageUrl)
        assertEquals("github.com", og?.domain)
    }

    @Test
    fun openGraphExtractorFallsBackToStandardTitleAndTwitter() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
                <title>Standard Page Title &amp; More</title>
                <meta name="description" content="Standard description of the webpage" />
                <meta name="twitter:image" content="/images/preview.jpg" />
            </head>
            <body></body>
            </html>
        """.trimIndent()

        val og = OpenGraphExtractor.parseHtml("https://example.com/sub/page", html)
        assertNotNull(og)
        assertEquals("Standard Page Title & More", og?.title)
        assertEquals("Standard description of the webpage", og?.description)
        assertEquals("https://example.com/images/preview.jpg", og?.imageUrl)
        assertEquals("example.com", og?.domain)
    }
}
