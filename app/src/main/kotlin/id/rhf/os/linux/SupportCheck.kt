package id.rhf.os.linux

import android.content.Context
import android.os.Build

data class SupportReport(val text: String, val ready: Boolean)

object SupportCheck {
    fun run(ctx: Context): SupportReport {
        val app = ctx.applicationContext
        val out = StringBuilder()
        val abis = Build.SUPPORTED_ABIS.toList()
        val abiOk = "arm64-v8a" in abis
        out.append(if (abiOk) "✔ " else "✘ ")
            .append(abis.firstOrNull() ?: "ABI tidak terbaca")
            .append(", Android ").append(Build.VERSION.RELEASE)
            .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")")
        if (!abiOk) out.append("\n  rootfs hanya arm64, tidak bisa diperbaiki")

        val cands = StorageSettings.candidates(app)
        val results = cands.map { StorageProbe.run(app, it.root) }
        for (i in cands.indices) out.append("\n\n").append(StoragePrompt.describe(cands[i], results[i]))

        val currentPath = StorageSettings.selectedRoot(app).path
        val currentIndex = cands.indexOfFirst { it.root.path == currentPath }.coerceAtLeast(0)
        val pick = SupportPlan.pickIndex(results.map { it.usable }, currentIndex)
        val variant = results.firstOrNull()?.variant

        val fixes = ArrayList<String>()
        if (variant != null && variant != StorageSettings.variant(app).id && StorageSettings.saveVariant(app, variant)) {
            fixes += "varian proot dipilih: ${ProotVariants.byId(variant).label}"
        }
        if (pick != null && pick != currentIndex && StorageSettings.save(app, cands[pick].root)) {
            fixes += "lokasi data dipindah ke: ${cands[pick].label}"
        }

        val ready = abiOk && variant != null && pick != null
        out.append("\n\n")
        if (ready) {
            out.append("✔ Siap pasang.")
        } else {
            if (variant == null) {
                out.append("✘ proot belum bisa jalan dari tempat app terpasang. ")
                    .append("Lokasi data lain tidak membantu karena proot selalu jalan dari sana. ")
                    .append("Belum ada varian lain untuk dicoba.")
            }
            if (pick == null) out.append("\n✘ Belum ada lokasi data yang lolos uji.")
        }
        for (f in fixes) out.append("\nDiperbaiki otomatis: ").append(f)
        return SupportReport(out.toString().trim(), ready)
    }
}
