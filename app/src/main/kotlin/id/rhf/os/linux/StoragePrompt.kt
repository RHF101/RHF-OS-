package id.rhf.os.linux

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import java.util.Locale
import kotlin.concurrent.thread

enum class StorageKind { INTERNAL, ADOPTABLE_SD, UNKNOWN }

object StoragePrompt {
    // ESTIMASI, bukan nilai terukur penuh: data app teramati 888 MB setelah rootfs terpasang.
    const val REQUIRED_BYTES_ESTIMATE = 1_000_000_000L

    fun classify(path: String): StorageKind = when {
        path.startsWith("/mnt/expand/") -> StorageKind.ADOPTABLE_SD
        path.startsWith("/data/user/") || path.startsWith("/data/data/") -> StorageKind.INTERNAL
        else -> StorageKind.UNKNOWN
    }

    fun formatBytes(bytes: Long): String {
        val mb = bytes / 1_000_000.0
        return if (mb >= 1000) String.format(Locale.US, "%.2f GB", mb / 1000)
        else String.format(Locale.US, "%.0f MB", mb)
    }

    /** Menguji tiap lokasi di thread latar, lalu menampilkan pilihan; onProceed dipanggil setelah pilihan disimpan. */
    fun show(activity: Activity, onProceed: () -> Unit) {
        val app = activity.applicationContext
        val ui = Handler(Looper.getMainLooper())
        Toast.makeText(activity, "Memeriksa penyimpanan...", Toast.LENGTH_SHORT).show()
        thread(name = "rhf-storage-probe") {
            val cands = StorageSettings.candidates(app)
            val results = cands.map { StorageProbe.run(app, it.root) }
            ui.post { if (!activity.isFinishing) dialog(activity, cands, results, onProceed) }
        }
    }

    fun describe(c: StorageCandidate, r: ProbeResult): String = buildString {
        append(if (r.usable) "✔ " else "✘ ").append(c.label).append('\n')
        val free = r.freeBytes
        append("sisa ").append(if (free == null) "tidak terbaca" else formatBytes(free))
        if (free != null && free < REQUIRED_BYTES_ESTIMATE) append(" (kemungkinan kurang)")
        for (l in r.lines) append('\n').append(l)
    }

    private fun dialog(
        activity: Activity,
        cands: List<StorageCandidate>,
        results: List<ProbeResult>,
        onProceed: () -> Unit,
    ) {
        val app = activity.applicationContext
        val current = StorageSettings.selectedRoot(app).path
        var picked = cands.indexOfFirst { it.root.path == current }.coerceAtLeast(0)
        val items: Array<CharSequence> = Array(cands.size) { describe(cands[it], results[it]) }
        AlertDialog.Builder(activity)
            .setTitle("Simpan data Linux di mana?")
            .setSingleChoiceItems(items, picked) { _, which -> picked = which }
            .setPositiveButton("Pakai dan lanjut") { _, _ ->
                val runnable = results.firstOrNull()?.variant
                if (!results[picked].usable) {
                    Toast.makeText(activity, "Lokasi ini tidak lolos uji, pilih yang lain.", Toast.LENGTH_LONG).show()
                    dialog(activity, cands, results, onProceed)
                } else if (runnable == null) {
                    Toast.makeText(activity, "proot belum bisa jalan dari tempat app terpasang.", Toast.LENGTH_LONG).show()
                    dialog(activity, cands, results, onProceed)
                } else if (!StorageSettings.save(app, cands[picked].root) || !StorageSettings.saveVariant(app, runnable)) {
                    Toast.makeText(activity, "Gagal menyimpan pilihan.", Toast.LENGTH_LONG).show()
                } else {
                    onProceed()
                }
            }
            .setNeutralButton("Pindahkan app") { _, _ ->
                activity.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:" + activity.packageName)),
                )
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
