package com.flowstrap.mobile.data.real

import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Manages a persistent local RSA-2048 signing identity (PKCS#12) and signs APKs
 * using Google's official `apksig` library (V1/V2/V3) with post-sign `ApkVerifier`
 * validation. Avoids AndroidKeyStore TEE inconsistencies and BouncyCastle bloat.
 */
internal class LocalApkSigner(private val dir: File) {

    private companion object {
        const val KEYSTORE_FILE = "mod-signer.p12"
        const val KEY_ALIAS = "flowstrap_mod_signer"
        const val SIGNER_NAME = "FLOWSTRAP"
        const val COMMON_NAME = "Flowstrap Mobile Mod Signer"
        val STORE_PASS = charArrayOf('f', 'l', 'o', 'w', 's', 't', 'r', 'a', 'p', '_', 'l', 'o', 'c', 'a', 'l')
        val OID_SHA256_WITH_RSA = byteArrayOf(
            0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B
        )
        val OID_COMMON_NAME = byteArrayOf(0x55, 0x04, 0x03)
        val OID_BASIC_CONSTRAINTS = byteArrayOf(0x55, 0x1D, 0x13)
        val OID_KEY_USAGE = byteArrayOf(0x55, 0x1D, 0x0F)
    }

    private data class SigningMaterial(
        val privateKey: PrivateKey,
        val cert: X509Certificate,
        val certSha256Hex: String
    )

    @Volatile
    private var cached: SigningMaterial? = null

    private fun keystoreFile(): File = File(dir, KEYSTORE_FILE)

    @Synchronized
    private fun loadOrCreate(): SigningMaterial {
        cached?.let { return it }
        dir.mkdirs()
        val file = keystoreFile()
        if (file.isFile && file.length() > 0) {
            runCatching { loadExisting(file) }.getOrNull()?.let {
                cached = it
                return it
            }
        }
        val created = generateAndStore(file)
        cached = created
        return created
    }

    private fun loadExisting(file: File): SigningMaterial {
        val ks = KeyStore.getInstance("PKCS12")
        file.inputStream().use { ks.load(it, STORE_PASS) }
        val key = ks.getKey(KEY_ALIAS, STORE_PASS) as? PrivateKey
            ?: error(AppStrings.get(R.string.data_localapksigner_66af44, "本地签名密钥缺失"))
        val cert = ks.getCertificate(KEY_ALIAS) as? X509Certificate
            ?: error(AppStrings.get(R.string.data_localapksigner_37323c, "本地签名证书缺失"))
        return SigningMaterial(key, cert, sha256Hex(cert.encoded))
    }

    private fun generateAndStore(file: File): SigningMaterial {
        val keyGen = KeyPairGenerator.getInstance("RSA")
        keyGen.initialize(2048, SecureRandom())
        val pair = keyGen.generateKeyPair()
        val cert = buildSelfSignedX509V3(pair)

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry(KEY_ALIAS, pair.private, STORE_PASS, arrayOf(cert))

        val tmp = File(dir, "$KEYSTORE_FILE.tmp")
        try {
            tmp.outputStream().use { ks.store(it, STORE_PASS) }
            tmp.setReadable(false, false)
            tmp.setReadable(true, true)
            tmp.setWritable(false, false)
            tmp.setWritable(true, true)
            if (file.exists()) file.delete()
            check(tmp.renameTo(file)) { AppStrings.get(R.string.data_localapksigner_a548b0, "无法保存本地签名密钥") }
            file.setReadable(false, false)
            file.setReadable(true, true)
            file.setWritable(false, false)
            file.setWritable(true, true)
        } finally {
            if (tmp.exists()) tmp.delete()
        }
        return SigningMaterial(pair.private, cert, sha256Hex(cert.encoded))
    }

    fun certSha256(): String = loadOrCreate().certSha256Hex

    fun signApk(inputApk: File, outputApk: File, minSdkVersion: Int = 24) {
        val mat = loadOrCreate()
        val effectiveMinSdk = minSdkVersion.coerceAtLeast(24)
        val signerConfig = ApkSigner.SignerConfig.Builder(
            SIGNER_NAME,
            mat.privateKey,
            listOf(mat.cert)
        ).build()

        outputApk.parentFile?.mkdirs()
        if (outputApk.exists()) outputApk.delete()

        ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(inputApk)
            .setOutputApk(outputApk)
            .setMinSdkVersion(effectiveMinSdk)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setOtherSignersSignaturesPreserved(false)
            .build()
            .sign()

        val verification = ApkVerifier.Builder(outputApk)
            .setMinCheckedPlatformVersion(effectiveMinSdk)
            .build()
            .verify()
        if (!verification.isVerified) {
            val detail = verification.errors.firstOrNull()?.toString() ?: AppStrings.get(R.string.data_localapksigner_66ffb2, "未知校验错误")
            outputApk.delete()
            error(AppStrings.get(R.string.data_localapksigner_652342, "重签名校验失败：$detail", detail))
        }
    }

    private fun buildSelfSignedX509V3(pair: KeyPair): X509Certificate {
        val now = Date()
        val notBefore = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            time = now
            add(Calendar.DAY_OF_MONTH, -1)
        }.time
        val notAfter = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            time = now
            add(Calendar.YEAR, 25)
        }.time

        val serialBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val serial = BigInteger(1, serialBytes).let { if (it.signum() == 0) BigInteger.ONE else it }

        val sigAlgId = derSeq(derOid(OID_SHA256_WITH_RSA), byteArrayOf(0x05, 0x00))
        val nameDer = derSeq(
            derSet(
                derSeq(
                    derOid(OID_COMMON_NAME),
                    derUtf8String(COMMON_NAME)
                )
            )
        )
        val validityDer = derSeq(derTime(notBefore), derTime(notAfter))
        val versionDer = derTlv(0xA0, derInteger(BigInteger.valueOf(2)))

        // BasicConstraints (cA = false, critical = true) + KeyUsage (digitalSignature, critical = true)
        val basicConstraintsExt = derSeq(
            derOid(OID_BASIC_CONSTRAINTS),
            byteArrayOf(0x01, 0x01, 0xFF.toByte()),
            derOctetString(derSeq())
        )
        val keyUsageExt = derSeq(
            derOid(OID_KEY_USAGE),
            byteArrayOf(0x01, 0x01, 0xFF.toByte()),
            derOctetString(derTlv(0x03, byteArrayOf(0x07, 0x80.toByte())))
        )
        val extensionsDer = derTlv(0xA3, derSeq(basicConstraintsExt, keyUsageExt))

        val tbsDer = derSeq(
            versionDer,
            derInteger(serial),
            sigAlgId,
            nameDer,
            validityDer,
            nameDer,
            pair.public.encoded,
            extensionsDer
        )

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(pair.private)
        signer.update(tbsDer)
        val sigBytes = signer.sign()

        val sigBitString = derTlv(0x03, byteArrayOf(0x00) + sigBytes)
        val certDer = derSeq(tbsDer, sigAlgId, sigBitString)

        val parsed = CertificateFactory.getInstance("X.509")
            .generateCertificate(certDer.inputStream()) as X509Certificate
        parsed.verify(pair.public)
        return parsed
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun derLength(len: Int): ByteArray {
        if (len < 128) return byteArrayOf(len.toByte())
        val buf = mutableListOf<Byte>()
        var rem = len
        while (rem > 0) {
            buf.add(0, (rem and 0xFF).toByte())
            rem = rem ushr 8
        }
        return byteArrayOf((0x80 or buf.size).toByte()) + buf.toByteArray()
    }

    private fun derTlv(tag: Int, value: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(2 + value.size)
        out.write(tag)
        out.write(derLength(value.size))
        out.write(value)
        return out.toByteArray()
    }

    private fun derSeq(vararg items: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        items.forEach { body.write(it) }
        return derTlv(0x30, body.toByteArray())
    }

    private fun derSet(vararg items: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        items.forEach { body.write(it) }
        return derTlv(0x31, body.toByteArray())
    }

    private fun derOid(encodedOid: ByteArray): ByteArray = derTlv(0x06, encodedOid)

    private fun derOctetString(value: ByteArray): ByteArray = derTlv(0x04, value)

    private fun derUtf8String(text: String): ByteArray = derTlv(0x0C, text.toByteArray(Charsets.UTF_8))

    private fun derInteger(value: BigInteger): ByteArray = derTlv(0x02, value.toByteArray())

    private fun derTime(date: Date): ByteArray {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time = date }
        val year = cal.get(Calendar.YEAR)
        return if (year < 2050) {
            val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.ROOT).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            derTlv(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
        } else {
            val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.ROOT).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            derTlv(0x18, fmt.format(date).toByteArray(Charsets.US_ASCII))
        }
    }
}
