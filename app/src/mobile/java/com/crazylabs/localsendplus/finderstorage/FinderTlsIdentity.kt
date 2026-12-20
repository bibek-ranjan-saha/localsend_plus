package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.net.Inet4Address
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocketFactory

/**
 * Generates and persists a per-install self-signed EC P-256 X.509 certificate in PKCS12 format
 * for HTTPS WebDAV between the mobile device and macOS Finder.
 */
class FinderTlsIdentity private constructor(
    val serverSocketFactory: SSLServerSocketFactory,
    val certificate: X509Certificate,
) {
    companion object {
        private const val KEYSTORE_NAME = "finder_webdav_tls.p12"
        private const val ALIAS = "finder"
        private val STORE_PASS = "localsend-finder-tls".toCharArray()

        @Synchronized
        fun loadOrCreate(context: Context, address: Inet4Address): FinderTlsIdentity {
            val file = File(context.filesDir, KEYSTORE_NAME)
            val keyStore = KeyStore.getInstance("PKCS12")

            if (file.exists()) {
                runCatching {
                    file.inputStream().use { keyStore.load(it, STORE_PASS) }
                    val cert = keyStore.getCertificate(ALIAS) as? X509Certificate
                    val key = keyStore.getKey(ALIAS, STORE_PASS) as? PrivateKey
                    if (cert != null && key != null &&
                        cert.notAfter.after(Date(System.currentTimeMillis() + 86_400_000L)) &&
                        cert.subjectAlternativeNames?.any { it == listOf(7, address.hostAddress) } == true
                    ) {
                        return buildIdentity(keyStore, cert)
                    }
                }
            }

            val kpGen = KeyPairGenerator.getInstance("EC")
            kpGen.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
            val keyPair = kpGen.generateKeyPair()
            val cert = generateSelfSignedCertificate(keyPair, address)

            keyStore.load(null, null)
            keyStore.setKeyEntry(ALIAS, keyPair.private, STORE_PASS, arrayOf(cert))
            file.outputStream().use { keyStore.store(it, STORE_PASS) }
            return buildIdentity(keyStore, cert)
        }

        private fun buildIdentity(keyStore: KeyStore, cert: X509Certificate): FinderTlsIdentity {
            val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            kmf.init(keyStore, STORE_PASS)
            val ssl = SSLContext.getInstance("TLS")
            ssl.init(kmf.keyManagers, null, SecureRandom())

            return FinderTlsIdentity(ssl.serverSocketFactory, cert)
        }

        internal fun generateSelfSignedCertificate(keyPair: KeyPair, address: Inet4Address): X509Certificate {
            val now = System.currentTimeMillis()
            val notBefore = Date(now - 60_000L)
            val notAfter = Date(now + 365L * 24L * 3600L * 1000L)
            val serial = BigInteger(64, SecureRandom()).abs().max(BigInteger.ONE)

            val cn = derSequence(
                derSet(
                    derSequence(
                        derOid(intArrayOf(2, 5, 4, 3)), // CN
                        derUtf8String(address.hostAddress ?: error("Missing WebDAV address")),
                    )
                )
            )

            // OID 1.2.840.10045.4.3.2 = ecdsaWithSHA256
            val sigAlgId = derSequence(derOid(intArrayOf(1, 2, 840, 10045, 4, 3, 2)))
            val validity = derSequence(derUtcTime(notBefore), derUtcTime(notAfter))
            val version = derExplicitTag(0, derInteger(BigInteger.valueOf(2))) // v3

            val tbsCert = derSequence(
                version,
                derInteger(serial),
                sigAlgId,
                cn, // issuer
                validity,
                cn, // subject
                keyPair.public.encoded, // SubjectPublicKeyInfo already DER encoded
                derExplicitTag(3, derSequence(
                    // The TLS endpoint is opened by its IPv4 address, which must match the SAN.
                    derSequence(derOid(intArrayOf(2, 5, 29, 17)),
                        derTag(0x04, derSequence(derTag(0x87, address.address)))),
                    // Extended Key Usage: TLS server authentication.
                    derSequence(derOid(intArrayOf(2, 5, 29, 37)),
                        derTag(0x04, derSequence(derOid(intArrayOf(1, 3, 6, 1, 5, 5, 7, 3, 1))))),
                )),
            )

            val signature = Signature.getInstance("SHA256withECDSA").apply {
                initSign(keyPair.private)
                update(tbsCert)
            }.sign()

            val fullDer = derSequence(
                tbsCert,
                sigAlgId,
                derBitString(signature),
            )

            val factory = CertificateFactory.getInstance("X.509")
            return factory.generateCertificate(ByteArrayInputStream(fullDer)) as X509Certificate
        }

        private fun derSequence(vararg items: ByteArray): ByteArray = derTag(0x30, concat(*items))
        private fun derSet(vararg items: ByteArray): ByteArray = derTag(0x31, concat(*items))
        private fun derExplicitTag(tagNumber: Int, content: ByteArray): ByteArray =
            derTag(0xA0 or tagNumber, content)

        private fun derInteger(value: BigInteger): ByteArray = derTag(0x02, value.toByteArray())
        private fun derUtf8String(value: String): ByteArray = derTag(0x0C, value.toByteArray(Charsets.UTF_8))

        private fun derBitString(bytes: ByteArray): ByteArray {
            val out = ByteArray(bytes.size + 1)
            out[0] = 0x00 // unused bits
            System.arraycopy(bytes, 0, out, 1, bytes.size)
            return derTag(0x03, out)
        }

        private fun derUtcTime(date: Date): ByteArray {
            val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return derTag(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
        }

        private fun derOid(parts: IntArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(parts[0] * 40 + parts[1])
            for (i in 2 until parts.size) {
                var v = parts[i]
                val stack = ArrayList<Int>()
                stack.add(v and 0x7F)
                v = v ushr 7
                while (v > 0) {
                    stack.add((v and 0x7F) or 0x80)
                    v = v ushr 7
                }
                for (j in stack.size - 1 downTo 0) {
                    out.write(stack[j])
                }
            }
            return derTag(0x06, out.toByteArray())
        }

        private fun derTag(tag: Int, content: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(tag)
            val len = content.size
            if (len < 128) {
                out.write(len)
            } else {
                val lenBytes = mutableListOf<Byte>()
                var temp = len
                while (temp > 0) {
                    lenBytes.add(0, (temp and 0xFF).toByte())
                    temp = temp ushr 8
                }
                out.write(0x80 or lenBytes.size)
                lenBytes.forEach { out.write(it.toInt() and 0xFF) }
            }
            out.write(content)
            return out.toByteArray()
        }

        private fun concat(vararg arrays: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            arrays.forEach { out.write(it) }
            return out.toByteArray()
        }
    }
}
