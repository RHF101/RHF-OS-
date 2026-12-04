package id.rhf.os.linux

import android.app.Activity
import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlin.concurrent.thread

object RootfsDiagPrompt {
    fun show(activity: Activity) {
        val app = activity.applicationContext
        val ui = Handler(Looper.getMainLooper())
        Toast.makeText(activity, "Mendiagnosa rootfs...", Toast.LENGTH_SHORT).show()
        thread(name = "rhf-rootfs-diag") {
            val text = try {
                RootfsDiag.run(app)
            } catch (e: Exception) {
                "✘ ${e.message ?: e.javaClass.simpleName}"
            }
            ui.post { if (!activity.isFinishing) dialog(activity, text) }
        }
    }

    private fun dialog(activity: Activity, text: String) {
        AlertDialog.Builder(activity)
            .setTitle("Diagnosa rootfs")
            .setMessage(text)
            .setPositiveButton("Tutup", null)
            .setNeutralButton("Ulangi") { _, _ -> show(activity) }
            .show()
    }
}
