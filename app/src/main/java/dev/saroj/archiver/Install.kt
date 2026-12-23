package dev.saroj.archiver

import android.app.NotificationChannel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

private val ALL_ABIS = setOf("arm64_v8a", "armeabi_v7a", "armeabi", "x86", "x86_64", "mips", "mips64")

/** Picks the .apk entries to install: bundletool "splits/", else everything except "standalones/"; other-ABI splits are dropped. */
private fun wanted(all: List<ZipEntry>): List<ZipEntry> {
    val apks = all.filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
    val splits = apks.filter { it.name.startsWith("splits/") }
    val pool = splits.ifEmpty { apks.filter { !it.name.startsWith("standalones/") }.ifEmpty { apks } }
    val mine = Build.SUPPORTED_ABIS.map { it.replace('-', '_') }.toSet()
    return pool.filter { e ->
        val tokens = e.name.substringAfterLast('/').removeSuffix(".apk").split('.', '-')
        tokens.none { it in ALL_ABIS && it !in mine }
    }
}

/**
 * Installs a plain .apk, or a split bundle (.apks/.xapk/.apkm) as ONE session, then asks the system to confirm.
 * The result arrives in [InstallReceiver]. shortcut: .xapk OBB expansion files are not copied; add if a user needs them.
 */
fun installPackage(ctx: Context, f: File) {
    val pi = ctx.packageManager.packageInstaller
    val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
    try {
        pi.openSession(id).use { s ->
            fun add(name: String, size: Long, src: java.io.InputStream) =
                s.openWrite(name, 0, size).use { o -> src.use { it.copyTo(o) }; s.fsync(o) }
            if (f.extension.lowercase() == "apk") {
                add("base.apk", f.length(), f.inputStream())
            } else {
                ZipFile(f).use { z ->
                    val use = wanted(z.entries().toList())
                    require(use.isNotEmpty()) { "No APK files found inside ${f.name}" }
                    require(use.map { it.name.substringAfterLast('/') }.toSet().size == use.size) { "Bundle has duplicate APK names" }
                    use.forEach { add(it.name.substringAfterLast('/'), it.size, z.getInputStream(it)) }
                }
            }
            val result = PendingIntent.getBroadcast(
                ctx, id, Intent(ctx, InstallReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            s.commit(result.intentSender)
        }
    } catch (e: Throwable) {
        pi.abandonSession(id); throw e
    }
}

/** Latest install result (title, details), shown as a popup in the app and cleared when dismissed. */
object InstallStatus { var result by mutableStateOf<Pair<String, String>?>(null) }

@Composable
fun InstallResultDialog() {
    InstallStatus.result?.let { (t, d) ->
        AlertDialog(
            onDismissRequest = { InstallStatus.result = null },
            title = { Text(t) },
            text = { Text(d) },
            confirmButton = { TextButton({ InstallStatus.result = null }) { Text("OK") } },
        )
    }
}

class InstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(c: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> {
                val pkg = i.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
                val label = pkg?.let { runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(it, 0)) }.getOrNull() }
                val ver = pkg?.let { runCatching { c.packageManager.getPackageInfo(it, 0) }.getOrNull() }?.let { "Version ${it.versionName} (${it.longVersionCode})" }
                notify(c, "Installed ${label ?: pkg ?: "app"}", listOfNotNull(ver, pkg).joinToString("\n"), true)
            }
            else -> {
                val st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
                val raw = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                notify(c, if (st == PackageInstaller.STATUS_FAILURE_ABORTED) "Install cancelled" else "Install failed", "${reason(st)}\n$raw".trim(), false)
            }
        }
    }

    private fun reason(status: Int) = when (status) {
        PackageInstaller.STATUS_FAILURE_ABORTED -> "You cancelled it, or the system install screen was dismissed."
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "Blocked by the device: Play Protect, a parental/work policy, or a user restriction."
        PackageInstaller.STATUS_FAILURE_CONFLICT -> "Conflicts with an installed app: it has a different signature or the same package. Uninstall the old one first (this deletes its data)."
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Not compatible: needs a newer Android version, a missing CPU type (ABI) or hardware feature, or is an older version than the installed one."
        PackageInstaller.STATUS_FAILURE_INVALID -> "The package is corrupt, incomplete (missing split parts) or has an invalid signature."
        PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough free storage."
        PackageInstaller.STATUS_FAILURE_TIMEOUT -> "The install timed out."
        else -> "Unknown reason."
    }

    /** Falls back to a toast when notifications are switched off. */
    private fun notify(c: Context, title: String, text: String, ok: Boolean) {
        InstallStatus.result = title to text.ifEmpty { "Done" }
        val nm = c.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) {
            Toast.makeText(c, "$title. $text", Toast.LENGTH_LONG).show(); return
        }
        nm.createNotificationChannel(NotificationChannel("install", "Install results", NotificationManager.IMPORTANCE_DEFAULT))
        val n = android.app.Notification.Builder(c, "install")
            .setSmallIcon(if (ok) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setContentTitle(title).setContentText(text.lineSequence().first())
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true).build()
        nm.notify(System.nanoTime().toInt(), n)
    }
}

/** Hands a file to another app (audio/PDF/anything we have no viewer for). */
fun openWith(ctx: Context, f: File) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        ctx.startActivity(Intent.createChooser(view, f.name))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "No app can open this file", Toast.LENGTH_SHORT).show()
    }
}
