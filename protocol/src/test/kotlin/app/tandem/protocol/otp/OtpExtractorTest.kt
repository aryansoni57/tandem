// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.protocol.otp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OtpExtractorTest {
    private fun code(text: String) = OtpExtractor.extract(text)?.code

    @Test
    fun findsPlainDigitCodes() {
        val cases =
            mapOf(
                "Your verification code is 483920" to "483920",
                "483920 is your Google verification code." to "483920",
                "<#> Your OTP for login is 7731. Do not share it." to "7731",
                "Use 5519 as your one-time password to log in" to "5519",
                "G-482913 is your Google verification code" to "482913",
                "Your Uber code: 8841" to "8841",
                "Amazon: 261340 is your security code. Do not share." to "261340",
                "Enter code 90412 to verify your account" to "90412",
                "Your login PIN is 1357 and is valid for 10 minutes" to "1357",
                "WhatsApp code 123-456. You can also tap this link" to "123456",
                "Your Stripe verification code is: 123 456" to "123456",
                "Dein Bestätigungscode lautet 664208" to "664208",
                "Tu código de verificación es 305519" to "305519",
                "Votre code de confirmation : 718204" to "718204",
                "您的验证码是 394017，5分钟内有效" to "394017",
                "OTP 483920 for payment of Rs 5000 at Shop" to "483920",
                "Your code is 12345678" to "12345678",
            )
        for ((text, expected) in cases) assertEquals(expected, code(text), text)
    }

    @Test
    fun findsLettersAndDigitsRightAfterAKeyword() {
        assertEquals("A1B2C3", code("Your verification code: A1B2C3"))
        assertEquals("X7K2P9QR", code("Use code X7K2P9QR to sign in"))
    }

    @Test
    fun acceptsAYearShapedCodeOnlyRightAfterAKeyword() {
        assertEquals("2024", code("Your code is 2024"))
        assertNull(code("Your verification was received on 2024 by the bank"))
    }

    @Test
    fun picksTheCodeNearestTheKeyword() {
        assertEquals("483920", code("Rs 5000 debited. OTP is 483920"))
        assertEquals("483920", code("Ref 99812 | Your code is 483920"))
    }

    @Test
    fun rejectsMessagesWithoutAKeyword() {
        assertNull(code("Your order 483920 has shipped"))
        assertNull(code("See you at 5519 Main Street"))
        assertNull(code("Meeting moved to 10:30, room 4411"))
    }

    @Test
    fun rejectsAmountsDatesTimesAndPhoneNumbers() {
        assertNull(code("Your code balance is Rs 5000"))
        assertNull(code("Verification due on 2024-01-15"))
        assertNull(code("Verification call from +1 555 123 4567"))
        assertNull(code("Verify your account at 12.50 USD"))
        assertNull(code("Your pin was changed at 10:45"))
        assertNull(code("Code valid for 10000 minutes"))
    }

    @Test
    fun rejectsPromoMessages() {
        assertNull(code("Use promo code SAVE2024 for 20% off"))
        assertNull(code("Coupon code: WIN12345"))
        assertNull(code("Referral code 483920 gives you cashback"))
    }

    @Test
    fun rejectsRepeatedDigitFiller() {
        assertNull(code("Your code is 000000"))
    }

    @Test
    fun rejectsVeryLongMessages() {
        assertNull(code("verification code 483920 " + "x".repeat(700)))
    }

    @Test
    fun emptyAndBlankGiveNothing() {
        assertNull(code(""))
        assertNull(code("   "))
    }
}
