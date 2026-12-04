package id.rhf.os.linux

import android.content.Context
import java.io.File

class LinuxPaths(context: Context) {
    val base = File(context.applicationContext.filesDir, "linux")
    val rootfs = File(base, "rootfs")
    val rootfsTmp = File(base, "rootfs.tmp")
    val download = File(base, "rootfs.download")
    val downloadMeta = File(base, "rootfs.download.meta")
    val prootDir = File(base, "proot")
    val tmpDir = File(base, "tmp")
    val marker = File(base, "installed.json")
    val prootBin = File(prootDir, "proot")
    val prootLoader = File(prootDir, "loader")
}
