package project.alan.aichat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpdateSignatureTest {

    private fun dir(): File = File(System.getProperty("java.io.tmpdir"), "aichat-sig-test")
        .apply { mkdirs() }

    /** APK tiruan: hanya entri META-INF seperti APK asli. */
    private fun zip(name: String, entries: Map<String, ByteArray>): File {
        val f = File(dir(), name)
        ZipOutputStream(f.outputStream()).use { out ->
            entries.forEach { (path, bytes) ->
                out.putNextEntry(ZipEntry(path))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return f
    }

    @Test fun certsAreComparedByFingerprint() {
        val a = byteArrayOf(1, 2, 3, 4, 5)
        val b = byteArrayOf(9, 8, 7)
        assertTrue(Updates.sameCert(a, a))
        assertFalse(Updates.sameCert(a, b))
        assertFalse(Updates.sameCert(null, a))
        assertFalse(Updates.sameCert(a, null))
        // byte berbeda tapi isi hash sama tidak dianggap cocok
        assertFalse(Updates.sameCert(a, a.copyOf().also { it[0] = 42 }))
    }

    @Test fun apkWithoutSignatureEntryIsRejected() {
        val noSig = zip("no-sig.apk", mapOf("classes.dex" to byteArrayOf(1, 2, 3)))
        assertNull(Updates.certBytesInApk(noSig))
        // META-INF ada tapi bukan sertifikat -> tetap null, bukan crash
        val notCert = zip("bad-sig.apk", mapOf("META-INF/CERT.RSA" to byteArrayOf(0, 1, 2)))
        assertNull(Updates.certBytesInApk(notCert))
        assertEquals(false, Updates.sameCert(null, byteArrayOf(0)))
    }
}
