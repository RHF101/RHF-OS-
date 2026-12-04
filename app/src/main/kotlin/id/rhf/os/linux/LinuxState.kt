package id.rhf.os.linux

sealed interface LinuxState {
    /** Fitur terkunci: ada nilai atau berkas yang belum disediakan. */
    data class Gated(val missing: List<String>) : LinuxState
    object NeedsInstall : LinuxState
    object Ready : LinuxState
}
