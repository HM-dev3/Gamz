package dev.obsidian.frameforge.privileged.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey
import java.util.Date
import javax.security.auth.x500.X500Principal

class AdbX509CertificateBuilderTest {

    @Test
    fun selfSignedCertificateMatchesRfc5280AndRsaKey() {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val keyPair = generator.generateKeyPair()
        val expectedPublic = keyPair.public as RSAPublicKey
        val digest = MessageDigest.getInstance("SHA-256").digest(expectedPublic.encoded)
        val hex = digest.joinToString("") { String.format("%02X", it) }
        val expectedDn = X500Principal("O=AdbKey-0, CN=$hex").getName(X500Principal.CANONICAL)
        val now = System.currentTimeMillis()
        val cert = AdbX509CertificateBuilder.createSelfSigned(
            keyPair = keyPair,
            subject = X500Principal(expectedDn),
            notBefore = Date(now - 86_400_000L),
            notAfter = Date(now + 315_360_000_000L)
        )
        assertEquals(3, cert.version)
        val certPublic = cert.publicKey as? RSAPublicKey
        assertNotNull(certPublic)
        assertEquals(expectedPublic.modulus, certPublic?.modulus)
        assertEquals(expectedPublic.publicExponent, certPublic?.publicExponent)
        cert.verify(keyPair.public)
        assertTrue(cert.basicConstraints >= 0)
        val usage = cert.keyUsage
        assertNotNull(usage)
        assertTrue(usage[0])
        assertTrue(usage[5])
        assertTrue(usage[6])
        assertEquals(expectedDn, cert.subjectX500Principal.getName(X500Principal.CANONICAL))
        assertEquals(expectedDn, cert.issuerX500Principal.getName(X500Principal.CANONICAL))
    }

    @Test
    fun pairingInputParserHandlesCommonFormats() {
        val plain = PairingInputParser.parse("123456")
        assertTrue(plain.valid)
        assertEquals("123456", plain.code)
        assertNull(plain.port)

        val spaced = PairingInputParser.parse("37421 123456")
        assertTrue(spaced.valid)
        assertEquals("123456", spaced.code)
        assertEquals(37421, spaced.port)

        val colon = PairingInputParser.parse("37421:123456")
        assertTrue(colon.valid)
        assertEquals("123456", colon.code)
        assertEquals(37421, colon.port)

        val invalid = PairingInputParser.parse("12ab")
        assertFalse(invalid.valid)
    }
}
