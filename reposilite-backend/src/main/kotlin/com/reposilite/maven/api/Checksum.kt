package com.reposilite.maven.api

import java.io.InputStream
import java.security.MessageDigest
import org.apache.commons.codec.binary.Hex
import org.apache.commons.codec.digest.DigestUtils

enum class Checksum(val extension: String, private val algorithm: String, val generate: (InputStream) -> String) {
    MD5("md5", "MD5", { DigestUtils.md5Hex(it) }),
    SHA1("sha1", "SHA-1", { DigestUtils.sha1Hex(it) }),
    SHA256("sha256", "SHA-256", { DigestUtils.sha256Hex(it) }),
    SHA512("sha512", "SHA-512", { DigestUtils.sha512Hex(it) });

    internal companion object {

        /** Every checksum of [input], computed while it is read once. The caller closes [input]. */
        fun generateAll(input: InputStream): Map<Checksum, String> {
            val digests = entries.associateWith { MessageDigest.getInstance(it.algorithm) }
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digests.values.forEach { it.update(buffer, 0, read) }
            }
            return digests.mapValues { (_, digest) -> Hex.encodeHexString(digest.digest()) }
        }

    }

}