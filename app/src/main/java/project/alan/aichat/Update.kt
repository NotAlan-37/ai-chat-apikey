package project.alan.aichat

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateRelease(val version: String, val url: String, val notes: String)

object Updates {
    const val REPO = "NotAlan-37/ai-chat-apikey"
    private const val API = "https://api.github.com/repos/" + REPO + "/releases/latest"

    fun apkFile(ctx: Context): File = File(File(ctx.filesDir, "update").apply { mkdirs() }, "update.apk")

    fun tmpFile(ctx: Context): File = File(File(ctx.filesDir, "update").apply { mkdirs() }, "update.apk.tmp")

    fun clearDownload(ctx: Context) {
        runCatching { apkFile(ctx).delete() }
        runCatching { tmpFile(ctx).delete() }
        runCatching {
            val dir = File(ctx.filesDir, "update")
            dir.listFiles()?.forEach { f ->
                if (f.isFile && (f.name.startsWith("update-") || f.name == "update.apk.new")) f.delete()
            }
        }
    }

    /** true kalau [candidate] lebih baru dari [current]. */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String): List<Int> = v.trim()
            .removePrefix("v").removePrefix("V")
            .split('.', '-', '+')
            .map { s -> s.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun latest(cb: (UpdateRelease?, String?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        Thread {
            var result: UpdateRelease? = null
            var error: String? = null
            try {
                val conn = (URL(API).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "AI-Chat-Android")
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    error = "GitHub membalas HTTP " + code
                } else {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    val o = JSONObject(text)
                    val version = o.optString("tag_name", "").removePrefix("v").removePrefix("V")
                    val notes = o.optString("body", "")
                    val assets = o.optJSONArray("assets")
                    var url = ""
                    var fallback = ""
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.optJSONObject(i) ?: continue
                            val name = a.optString("name", "")
                            val dl = a.optString("browser_download_url", "")
                            if (!name.endsWith(".apk", true)) continue
                            if (fallback.isBlank()) fallback = dl
                            if (name.contains("release", true)) { url = dl; break }
                        }
                    }
                    if (url.isBlank()) url = fallback
                    if (version.isBlank() || url.isBlank()) {
                        error = "Rilis terbaru tidak menyertakan APK."
                    } else {
                        result = UpdateRelease(version, url, notes)
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                error = e.message ?: "Gagal menghubungi GitHub."
            }
            main.post { cb(result, error) }
        }.start()
    }

    fun startDownload(ctx: Context, rel: UpdateRelease) {
        val i = Intent(ctx, UpdateService::class.java).apply {
            putExtra(UpdateService.EXTRA_URL, rel.url)
            putExtra(UpdateService.EXTRA_VERSION, rel.version)
            putExtra(UpdateService.EXTRA_NOTES, rel.notes)
        }
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
    }

    /** Ambil sertifikat penandatangan dari berkas .RSA di META-INF di dalam APK (DER). */
    fun certBytesInApk(file: File): ByteArray? = runCatching {
        java.util.zip.ZipFile(file).use { zip ->
            val entry = zip.entries().toList()
                .firstOrNull { it.name.startsWith("META-INF/") && it.name.endsWith(".RSA", true) }
                ?: return@use null
            zip.getInputStream(entry).use { input ->
                java.security.cert.CertificateFactory.getInstance("X.509")
                    .generateCertificates(input).firstOrNull()?.encoded
            }
        }
    }.getOrNull()

    /** Sertifikat app yang sedang terpasang (DER). */
    fun installedCert(ctx: Context): ByteArray? = runCatching {
        val pm = ctx.packageManager
        if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.GET_SIGNATURES)
                .signatures?.firstOrNull()?.toByteArray()
        }
    }.getOrNull()

    /**
     * Verifikasi utuh APK pembaruan sebelum dipasang:
     * 1) seluruh isi ditandatangani dan lolos verifikasi JAR v1 (deteksi isi diubah),
     * 2) sertifikat penanda tangan sama dengan aplikasi terpasang,
     * 3) nama paket, versi, dan sertifikat menurut PackageManager cocok.
     * Mengembalikan pesan error, atau null kalau valid.
     */
    fun verifyApk(ctx: Context, file: File, expectedVersion: String? = null): String? {
        if (!file.exists() || file.length() < 1024) return "APK pembaruan belum diunduh."
        verifyJarSignature(file)?.let { return it }
        if (!signatureMatchesInstalled(ctx, file)) return "Tanda tangan APK belum cocok dengan aplikasi ini."
        val pm = ctx.packageManager
        if (Build.VERSION.SDK_INT >= 28) {
            val flags = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            val info = pm.getPackageArchiveInfo(file.absolutePath, flags)
                ?: return "APK pembaruan rusak atau tidak bisa dibaca."
            if (info.packageName != ctx.packageName) return "APK pembaruan bukan untuk aplikasi ini."
            val apkCert = info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            if (!sameCert(apkCert, installedCert(ctx))) return "Tanda tangan APK belum cocok dengan aplikasi ini."
            if (info.versionCode <= BuildConfig.VERSION_CODE) return "APK pembaruan bukan versi yang lebih baru."
            if (expectedVersion != null && info.versionName != expectedVersion) return "Versi APK pembaruan tidak sesuai."
        } else {
            @Suppress("DEPRECATION")
            val flags = android.content.pm.PackageManager.GET_SIGNATURES
            @Suppress("DEPRECATION")
            val info = pm.getPackageArchiveInfo(file.absolutePath, flags)
                ?: return "APK pembaruan rusak atau tidak bisa dibaca."
            if (info.packageName != ctx.packageName) return "APK pembaruan bukan untuk aplikasi ini."
            @Suppress("DEPRECATION")
            val apkCert = info.signatures?.firstOrNull()?.toByteArray()
            if (!sameCert(apkCert, installedCert(ctx))) return "Tanda tangan APK belum cocok dengan aplikasi ini."
            @Suppress("DEPRECATION")
            if (info.versionCode <= BuildConfig.VERSION_CODE) return "APK pembaruan bukan versi yang lebih baru."
            if (expectedVersion != null && info.versionName != expectedVersion) return "Versi APK pembaruan tidak sesuai."
        }
        return null
    }

    /** Verifikasi JAR v1 atas seluruh entri non-META-INF; SecurityException berarti isi diubah. */
    private fun verifyJarSignature(file: File): String? {
        return try {
            java.util.jar.JarFile(file, true).use { jar ->
                val entries = jar.entries()
                val buf = ByteArray(16 * 1024)
                var signedEntries = 0
                while (entries.hasMoreElements()) {
                    val e = entries.nextElement()
                    if (e.isDirectory || e.name.startsWith("META-INF/")) continue
                    jar.getInputStream(e).use { input ->
                        while (input.read(buf) > 0) { }
                    }
                    val certs = e.certificates
                    if (certs.isNullOrEmpty()) return "APK pembaruan tidak ditandatangani dengan lengkap."
                    signedEntries++
                }
                if (signedEntries == 0) "APK pembaruan tidak memiliki isi yang ditandatangani." else null
            }
        } catch (e: SecurityException) {
            "Tanda tangan APK pembaruan tidak valid atau berkas rusak."
        } catch (e: Exception) {
            "APK pembaruan rusak atau tidak bisa dibaca."
        }
    }

    /** True kalau APK ditandatangani kunci yang sama dengan app terpasang. */
    fun signatureMatchesInstalled(ctx: Context, file: File): Boolean {
        val a = certBytesInApk(file) ?: return false
        val b = installedCert(ctx) ?: return false
        return sameCert(a, b)
    }

    /** Dibandingkan lewat sidik jari SHA-256 supaya tahan perbedaan encoding DER. */
    fun sameCert(a: ByteArray?, b: ByteArray?): Boolean {
        if (a == null || b == null) return false
        if (a.contentEquals(b)) return true
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return md.digest(a).contentEquals(md.digest(b))
    }

    fun install(ctx: Context) {
        val f = apkFile(ctx)
        if (!f.exists() || f.length() < 1024) {
            Toast.makeText(ctx, "APK pembaruan belum diunduh.", Toast.LENGTH_SHORT).show()
            return
        }
        val expected = Store(ctx).updateVersion.ifBlank { null }
        val err = verifyApk(ctx, f, expected)
        if (err != null) {
            clearDownload(ctx)
            Store(ctx).clearDownloadedUpdate()
            Toast.makeText(ctx, "APK pembaruan ditolak: " + err, Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
        }.onFailure {
            Toast.makeText(ctx, "Tidak bisa membuka pemasang: " + (it.message ?: "error"), Toast.LENGTH_LONG).show()
        }
    }
}

class UpdateService : Service() {
    companion object {
        const val CHANNEL = "updates"
        const val NOTIF_ID = 771
        const val EXTRA_URL = "url"
        const val EXTRA_VERSION = "version"
        const val EXTRA_NOTES = "notes"
        const val EXTRA_OPEN_UPDATE = "open_update"
        const val EXTRA_PROGRESS = "progress"
        const val EXTRA_DOWNLOADING = "downloading"
        const val ACTION_DOWNLOADED = "project.alan.aichat.action.UPDATE_DOWNLOADED"
        const val ACTION_PROGRESS = "project.alan.aichat.action.UPDATE_PROGRESS"

        // Hidup selama layanan unduhan berjalan di proses ini. Dipakai UI untuk
        // membedakan unduhan aktif dari sisa progres lama setelah proses dimatikan.
        @Volatile
        private var active = false
        fun isActive(): Boolean = active
    }

    private val jobLock = Any()
    private var jobSeq = 0
    private var runningJob = 0
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL)
        val version = intent?.getStringExtra(EXTRA_VERSION) ?: ""
        val notes = intent?.getStringExtra(EXTRA_NOTES) ?: ""
        if (url.isNullOrBlank()) {
            val running = synchronized(jobLock) { runningJob != 0 }
            if (!running) stopSelf(startId)
            return START_NOT_STICKY
        }
        var jobId = 0
        val alreadyRunning: Boolean
        synchronized(jobLock) {
            lastStartId = startId
            alreadyRunning = runningJob != 0
            if (!alreadyRunning) {
                jobSeq += 1
                runningJob = jobSeq
                jobId = runningJob
            }
        }
        active = true
        createChannel()
        val nm = NotificationManagerCompat.from(this)
        val start = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Mengunduh pembaruan " + version)
            .setContentText("Berjalan di latar belakang")
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, start, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, start)
        }
        // Permintaan ganda saat unduhan masih berjalan tidak memulai job baru; tetap
        // panggil startForeground agar permintaan startForegroundService terpenuhi.
        if (!alreadyRunning) {
            publishProgress(0, true, version)
            Thread { download(nm, url, version, notes, jobId) }.start()
        }
        return START_NOT_STICKY
    }

    private fun download(nm: NotificationManagerCompat, url: String, version: String, notes: String, jobId: Int) {
        var ok = false
        try {
            val dir = File(filesDir, "update").apply { mkdirs() }
            // Bersihkan sisa berkas sementara lama; APK lama yang sudah siap tidak dihapus
            // sampai pengganti baru selesai diunduh dan lolos verifikasi.
            dir.listFiles()?.forEach { f ->
                if (f.isFile && (f.name.endsWith(".tmp") || f.name.endsWith(".new"))) f.delete()
            }
            val tmp = File(dir, "update-" + jobId + ".apk.tmp")
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AI-Chat-Android")
            }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - last > 700) {
                            last = now
                            val pct = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 99) else 0
                            showProgress(nm, version, pct)
                            publishProgress(pct, true, version)
                        }
                    }
                }
            }
            conn.disconnect()
            if (tmp.length() < 1024) throw IllegalStateException("Berkas kosong")
            // Hanya APK utuh bertanda tangan kunci app ini dengan paket & versi yang benar.
            val err = Updates.verifyApk(this, tmp, version)
            if (err != null) {
                tmp.delete()
                throw IllegalStateException(err)
            }
            val apk = Updates.apkFile(this)
            // Terbitkan atomik: rename menimpa APK lama hanya setelah unduhan baru valid.
            if (!tmp.renameTo(apk)) {
                val staged = File(dir, "update.apk.new")
                runCatching { staged.delete() }
                tmp.copyTo(staged, overwrite = true)
                tmp.delete()
                if (!staged.renameTo(apk)) {
                    runCatching { apk.delete() }
                    if (!staged.renameTo(apk)) throw IllegalStateException("Gagal menyimpan APK pembaruan")
                }
            }
            val store = Store(this)
            store.updateVersion = version
            store.updateNotes = notes
            ok = true
        } catch (e: Exception) {
            failNotification(nm, e.message ?: "Unduhan gagal")
            publishProgress(-1, false, version)
        }
        if (ok) {
            doneNotification(nm, version)
            publishProgress(100, false, version)
            runCatching { sendBroadcast(Intent(ACTION_DOWNLOADED).setPackage(packageName)) }
        }
        val stopId = synchronized(jobLock) {
            if (runningJob == jobId) runningJob = 0
            lastStartId
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (stopId > 0) stopSelf(stopId) else stopSelf()
        synchronized(jobLock) { if (runningJob == 0) active = false }
    }

    override fun onDestroy() {
        synchronized(jobLock) { if (runningJob == 0) active = false }
        super.onDestroy()
    }

    /** Simpan progres ke Store + broadcast supaya bar progres di atas header ikut hidup. */
    private fun publishProgress(pct: Int, downloading: Boolean, version: String) {
        runCatching {
            val s = Store(this)
            s.updateProgress = pct
            s.updateDownloading = downloading
            if (version.isNotBlank()) s.updateDownVersion = version
        }
        val i = Intent(ACTION_PROGRESS).setPackage(packageName)
            .putExtra(EXTRA_PROGRESS, pct)
            .putExtra(EXTRA_DOWNLOADING, downloading)
            .putExtra(EXTRA_VERSION, version)
        runCatching { sendBroadcast(i) }
    }

    private fun showProgress(nm: NotificationManagerCompat, version: String, pct: Int) {
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Mengunduh pembaruan " + version)
            .setProgress(100, pct, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { nm.notify(NOTIF_ID, n) }
    }

    private fun doneNotification(nm: NotificationManagerCompat, version: String) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_OPEN_UPDATE, true)
        }
        val open = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Pembaruan " + version + " siap dipasang")
            .setContentText("Ketuk untuk memasang")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { nm.notify(NOTIF_ID + 1, n) }
    }

    private fun failNotification(nm: NotificationManagerCompat, message: String) {
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Gagal mengunduh pembaruan")
            .setContentText(message)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { nm.notify(NOTIF_ID + 2, n) }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Pembaruan aplikasi", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Unduhan pembaruan bloom"
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }
}

@Composable
fun UpdatePrompt(state: ChatState) {
    val p = ai()
    val context = LocalContext.current
    val rel = state.updateRelease ?: return
    val downloaded = state.updateReadyVersion == rel.version
    AlertDialog(
        onDismissRequest = { state.dismissUpdate() },
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Pembaruan " + rel.version + " tersedia", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text("Versi terpasang: " + BuildConfig.VERSION_NAME, fontSize = 12.5.sp, color = p.muted)
                if (rel.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(rel.notes.take(500), fontSize = 13.sp, lineHeight = 19.sp, color = p.ink2)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (downloaded) "Pembaruan sudah diunduh dan siap dipasang."
                    else "Unduhan berjalan di latar belakang; kamu bisa menutup aplikasi.",
                    fontSize = 12.5.sp, lineHeight = 18.sp, color = p.accent
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (downloaded) {
                    Updates.install(context)
                } else {
                    state.beginUpdateDownload(rel.version)
                    Updates.startDownload(context, rel)
                    Toast.makeText(context, "Mengunduh di latar belakang", Toast.LENGTH_SHORT).show()
                    state.dismissUpdate()
                }
            }) {
                Text(if (downloaded) "Pasang" else "Unduh & pasang", fontWeight = FontWeight.SemiBold, color = p.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = { state.dismissUpdate() }) { Text("Nanti", color = p.muted) }
        }
    )
}