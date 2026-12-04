package id.rhf.os.linux

import android.content.Context
import java.io.File

data class StorageCandidate(val root: File, val kind: StorageKind, val label: String)

object StorageSettings {
    private const val PREFS = "rhf_storage"
    private const val KEY_ROOT = "data_root"
    private const val KEY_VARIANT = "proot_variant"

    /** Murni: path tersimpan hanya dipakai bila masih salah satu kandidat; selain itu default. */
    fun resolve(saved: String?, candidates: List<File>, default: File): File {
        if (saved == null) return default
        return candidates.firstOrNull { it.path == saved } ?: default
    }

    fun candidates(ctx: Context): List<StorageCandidate> {
        val app = ctx.applicationContext
        val files = app.filesDir
        val kind = StoragePrompt.classify(files.absolutePath)
        val list = ArrayList<StorageCandidate>()
        list += StorageCandidate(
            files,
            kind,
            when (kind) {
                StorageKind.ADOPTABLE_SD -> "Kartu SD (adoptable), tempat app terpasang"
                StorageKind.INTERNAL -> "Penyimpanan internal, tempat app terpasang"
                StorageKind.UNKNOWN -> "Penyimpanan app"
            },
        )
        try {
            // Indeks 0 = penyimpanan bersama utama; sisanya volume sekunder (mis. SD portabel).
            for (d in app.getExternalFilesDirs(null).filterNotNull().drop(1)) {
                list += StorageCandidate(d, StorageKind.UNKNOWN, "Volume eksternal (SD portabel?)")
            }
        } catch (e: Exception) {
            // volume sekunder tidak terbaca: hanya lokasi app yang ditawarkan
        }
        return list
    }

    fun selectedRoot(ctx: Context): File {
        val app = ctx.applicationContext
        val saved = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ROOT, null)
        return resolve(saved, candidates(app).map { it.root }, app.filesDir)
    }

    fun dataBase(ctx: Context): File = File(selectedRoot(ctx), "linux")

    fun variant(ctx: Context): ProotVariant =
        ProotVariants.byId(
            ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_VARIANT, null),
        )

    fun saveVariant(ctx: Context, id: String): Boolean =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_VARIANT, id).commit()

    fun save(ctx: Context, root: File): Boolean =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ROOT, root.path).commit()
}
