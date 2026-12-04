package id.rhf.os.linux

import android.app.Activity
import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlin.concurrent.thread

object SupportPrompt {
    fun show(activity: Activity, onDone: () -> Unit) {
        val app = activity.applicationContext
        val ui = Handler(Looper.getMainLooper())
        Toast.makeText(activity, "Memeriksa dukungan...", Toast.LENGTH_SHORT).show()
        thread(name = "rhf-support-check") {
            val report = try {
                SupportCheck.run(app)
            } catch (e: Exception) {
                SupportReport("✘ ${e.message ?: e.javaClass.simpleName}", false)
            }
            ui.post { if (!activity.isFinishing) dialog(activity, report, onDone) }
        }
    }

    private fun dialog(activity: Activity, report: SupportReport, onDone: () -> Unit) {
        AlertDialog.Builder(activity)
            .setTitle("Cek dukungan")
            .setMessage(report.text)
            .setPositiveButton("Tutup") { _, _ -> onDone() }
            .setNeutralButton("Ulangi") { _, _ -> show(activity, onDone) }
            .show()
    }
}
