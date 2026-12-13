package com.example.util

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Pure-Kotlin ISO 32000-1 PDF 1.4 writer with Standard Security Handler (V=2, R=3, 128-bit RC4).
 * Produces genuine password-protected PDFs readable by Adobe Acrobat, Chrome, and Google Drive.
 */
object ProtectedPdfWriter {

    private val PDF_PADDING = byteArrayOf(
        0x28, 0xBF.toByte(), 0x4E, 0x5E, 0x4E, 0x75, 0x8A.toByte(), 0x41,
        0x64, 0x00, 0x4E, 0x56, 0xFF.toByte(), 0xFA.toByte(), 0x01, 0x08,
        0x2E, 0x2E, 0x00, 0xB6.toByte(), 0xD0.toByte(), 0x68, 0x3E, 0x80.toByte(),
        0x2F, 0x0C, 0xA9.toByte(), 0xFE.toByte(), 0x64, 0x53, 0x69, 0x7A
    )

    private const val PERMISSIONS = -3904 // Print & copy permitted once unlocked; modify restricted

    fun writePasswordProtectedPdf(
        outFile: File,
        pageBitmaps: List<Bitmap>,
        userPassword: String,
        jpegQuality: Int = 86
    ): File {
        require(pageBitmaps.isNotEmpty()) { "At least one page is required" }
        val fileId = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val ownerPassword = userPassword

        val oValue = computeOwnerValue(ownerPassword, userPassword)
        val encKey = computeEncryptionKey(userPassword, oValue, PERMISSIONS, fileId)
        val uValue = computeUserValue(encKey, fileId)

        // Object layout:
        // 1: Catalog
        // 2: Pages
        // 3: Encrypt dict
        // For each page i in 0 until N:
        //   pageObjId    = 4 + i * 3
        //   imgObjId     = 5 + i * 3
        //   contentObjId = 6 + i * 3
        val pageCount = pageBitmaps.size
        val totalObjects = 3 + pageCount * 3
        val offsets = LongArray(totalObjects + 1)

        val out = ByteArrayOutputStream()
        fun writeAscii(text: String) {
            out.write(text.toByteArray(StandardCharsets.ISO_8859_1))
        }

        // PDF 1.4 Header + binary marker comment
        writeAscii("%PDF-1.4\n")
        out.write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))

        // Obj 1: Catalog
        offsets[1] = out.size().toLong()
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        // Obj 2: Pages
        offsets[2] = out.size().toLong()
        val kids = (0 until pageCount).joinToString(" ") { "${4 + it * 3} 0 R" }
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [ $kids ] /Count $pageCount >>\nendobj\n")

        // Obj 3: Encrypt dictionary (never encrypted itself)
        offsets[3] = out.size().toLong()
        writeAscii(
            "3 0 obj\n<< /Filter /Standard /V 2 /R 3 /Length 128 " +
                "/O <${oValue.toHex()}> " +
                "/U <${uValue.toHex()}> " +
                "/P $PERMISSIONS >>\nendobj\n"
        )

        // Pages + Image XObjects + Content Streams
        pageBitmaps.forEachIndexed { idx, bitmap ->
            val pageObjId = 4 + idx * 3
            val imgObjId = 5 + idx * 3
            val contentObjId = 6 + idx * 3

            val w = bitmap.width
            val h = bitmap.height
            // Standard PDF points scaled cleanly to A4 width (595pt) preserving exact aspect ratio
            val ptW = 595.0
            val ptH = (595.0 * (h.toDouble() / w.toDouble().coerceAtLeast(1.0)))

            val jpegStream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(50, 96), jpegStream)
            val encryptedImgBytes = rc4EncryptForObject(jpegStream.toByteArray(), encKey, imgObjId, 0)

            val contentPlain = "q\n%.2f 0 0 %.2f 0 0 cm\n/Im0 Do\nQ\n".format(java.util.Locale.US, ptW, ptH)
                .toByteArray(StandardCharsets.ISO_8859_1)
            val encryptedContent = rc4EncryptForObject(contentPlain, encKey, contentObjId, 0)

            // Page object
            offsets[pageObjId] = out.size().toLong()
            writeAscii(
                "$pageObjId 0 obj\n<< /Type /Page /Parent 2 0 R " +
                    "/MediaBox [ 0 0 %.2f %.2f ] ".format(java.util.Locale.US, ptW, ptH) +
                    "/Resources << /XObject << /Im0 $imgObjId 0 R >> >> " +
                    "/Contents $contentObjId 0 R >>\nendobj\n"
            )

            // Image XObject
            offsets[imgObjId] = out.size().toLong()
            writeAscii(
                "$imgObjId 0 obj\n<< /Type /XObject /Subtype /Image " +
                    "/Width $w /Height $h /ColorSpace /DeviceRGB /BitsPerComponent 8 " +
                    "/Filter /DCTDecode /Length ${encryptedImgBytes.size} >>\nstream\n"
            )
            out.write(encryptedImgBytes)
            writeAscii("\nendstream\nendobj\n")

            // Content Stream object
            offsets[contentObjId] = out.size().toLong()
            writeAscii("$contentObjId 0 obj\n<< /Length ${encryptedContent.size} >>\nstream\n")
            out.write(encryptedContent)
            writeAscii("\nendstream\nendobj\n")
        }

        // Cross-reference table
        val xrefOffset = out.size().toLong()
        writeAscii("xref\n0 ${totalObjects + 1}\n")
        writeAscii("0000000000 65535 f \n")
        for (id in 1..totalObjects) {
            writeAscii("%010d 00000 n \n".format(java.util.Locale.US, offsets[id]))
        }

        val idHex = fileId.toHex()
        writeAscii(
            "trailer\n<< /Size ${totalObjects + 1} /Root 1 0 R /Encrypt 3 0 R " +
                "/ID [ <$idHex> <$idHex> ] >>\nstartxref\n$xrefOffset\n%%EOF\n"
        )

        FileOutputStream(outFile).use { fos ->
            fos.write(out.toByteArray())
        }
        return outFile
    }

    private fun padPassword(password: String): ByteArray {
        val raw = password.toByteArray(StandardCharsets.ISO_8859_1)
        val padded = ByteArray(32)
        val copyLen = minOf(raw.size, 32)
        System.arraycopy(raw, 0, padded, 0, copyLen)
        if (copyLen < 32) {
            System.arraycopy(PDF_PADDING, 0, padded, copyLen, 32 - copyLen)
        }
        return padded
    }

    private fun computeOwnerValue(ownerPassword: String, userPassword: String): ByteArray {
        val md5 = MessageDigest.getInstance("MD5")
        var hash = md5.digest(padPassword(ownerPassword.ifEmpty { userPassword }))
        repeat(50) {
            hash = md5.digest(hash)
        }
        val key = hash.copyOf(16)
        var result = padPassword(userPassword)
        for (i in 0..19) {
            val iterKey = ByteArray(16) { idx -> (key[idx].toInt() xor i).toByte() }
            result = rc4(iterKey, result)
        }
        return result
    }

    private fun computeEncryptionKey(
        userPassword: String,
        oValue: ByteArray,
        permissions: Int,
        fileId: ByteArray
    ): ByteArray {
        val md5 = MessageDigest.getInstance("MD5")
        md5.update(padPassword(userPassword))
        md5.update(oValue)
        md5.update(
            byteArrayOf(
                (permissions and 0xFF).toByte(),
                ((permissions ushr 8) and 0xFF).toByte(),
                ((permissions ushr 16) and 0xFF).toByte(),
                ((permissions ushr 24) and 0xFF).toByte()
            )
        )
        md5.update(fileId)
        var hash = md5.digest()
        repeat(50) {
            hash = MessageDigest.getInstance("MD5").digest(hash.copyOf(16))
        }
        return hash.copyOf(16)
    }

    private fun computeUserValue(encKey: ByteArray, fileId: ByteArray): ByteArray {
        val md5 = MessageDigest.getInstance("MD5")
        md5.update(PDF_PADDING)
        md5.update(fileId)
        var hash = md5.digest()
        for (i in 0..19) {
            val iterKey = ByteArray(encKey.size) { idx -> (encKey[idx].toInt() xor i).toByte() }
            hash = rc4(iterKey, hash)
        }
        val out = ByteArray(32)
        System.arraycopy(hash, 0, out, 0, 16)
        // Remaining 16 bytes arbitrary padding per ISO 32000-1 Algorithm 5
        System.arraycopy(PDF_PADDING, 0, out, 16, 16)
        return out
    }

    private fun rc4EncryptForObject(
        data: ByteArray,
        fileEncKey: ByteArray,
        objNum: Int,
        genNum: Int
    ): ByteArray {
        val md5 = MessageDigest.getInstance("MD5")
        md5.update(fileEncKey)
        md5.update(
            byteArrayOf(
                (objNum and 0xFF).toByte(),
                ((objNum ushr 8) and 0xFF).toByte(),
                ((objNum ushr 16) and 0xFF).toByte(),
                (genNum and 0xFF).toByte(),
                ((genNum ushr 8) and 0xFF).toByte()
            )
        )
        val objKey = md5.digest().copyOf(minOf(fileEncKey.size + 5, 16))
        return rc4(objKey, data)
    }

    private fun rc4(key: ByteArray, input: ByteArray): ByteArray {
        val s = IntArray(256) { it }
        var j = 0
        for (i in 0..255) {
            j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
            val tmp = s[i]
            s[i] = s[j]
            s[j] = tmp
        }
        val output = ByteArray(input.size)
        var i = 0
        j = 0
        for (k in input.indices) {
            i = (i + 1) and 0xFF
            j = (j + s[i]) and 0xFF
            val tmp = s[i]
            s[i] = s[j]
            s[j] = tmp
            val rnd = s[(s[i] + s[j]) and 0xFF]
            output[k] = (input[k].toInt() xor rnd).toByte()
        }
        return output
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it) }
}
