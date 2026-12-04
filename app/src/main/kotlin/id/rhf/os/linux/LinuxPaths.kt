package id.rhf.os.linux

import android.content.Context
import java.io.File

/**
 * Dua tempat, dengan alasan berbeda:
 * - base (selalu penyimpanan app): proot, loader, tmp. Harus bisa dieksekusi.
 * - dataBase (pilihan pengguna, default sama dengan base): rootfs, unduhan, penanda pasang.
 * Default tidak mengubah tata letak lama, jadi instalasi yang sudah ada tetap dikenali.
 */
class LinuxPaths(context: Context) {
    private val ctx = context.applicationContext

    val base = File(ctx.filesDir, "linux")
    val prootDir = File(base, "proot")
    val tmpDir = File(base, "tmp")
    val prootBin = File(prootDir, "proot")
    val prootLoader = File(prootDir, "loader")

    val dataBase: File get() = StorageSettings.dataBase(ctx)
    val rootfs: File get() = File(dataBase, "rootfs")
    val rootfsTmp: File get() = File(dataBase, "rootfs.tmp")
    val download: File get() = File(dataBase, "rootfs.download")
    val downloadMeta: File get() = File(dataBase, "rootfs.download.meta")
    val marker: File get() = File(dataBase, "installed.json")
}
