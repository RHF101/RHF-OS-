package id.rhf.os.linux

import android.content.Context
import android.system.Os
import java.io.File

data class ProotVariant(val id: String, val label: String, val overlayDir: String?)

object ProotVariants {
    private const val MODE_755 = 493

    val ALL = listOf(
        ProotVariant("asli", "proot asli", "proot-alt"),
        ProotVariant("stub", "proot stub", null),
    )

    fun byId(id: String?): ProotVariant = ALL.firstOrNull { it.id == id } ?: ALL.first()

    fun available(ctx: Context): List<ProotVariant> =
        ALL.filter { it.overlayDir == null || !ctx.assets.list(it.overlayDir).isNullOrEmpty() }

    fun install(ctx: Context, dest: File, variant: ProotVariant) {
        dest.mkdirs()
        copyDir(ctx, "proot", dest)
        val overlay = variant.overlayDir
        if (overlay != null) copyDir(ctx, overlay, dest)
    }

    private fun copyDir(ctx: Context, assetDir: String, dest: File) {
        for (name in ctx.assets.list(assetDir).orEmpty()) {
            val file = File(dest, name)
            ctx.assets.open("$assetDir/$name").use { i -> file.outputStream().use { o -> i.copyTo(o) } }
            Os.chmod(file.path, MODE_755)
        }
    }
}
