package id.rhf.os.linux

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class StorageSettingsTest {
    private val app = File("/data/user/0/id.rhf.os/files")
    private val sd = File("/storage/ABCD-1234/Android/data/id.rhf.os/files")

    @Test
    fun noSavedUsesDefault() {
        assertEquals(app, StorageSettings.resolve(null, listOf(app, sd), app))
    }

    @Test
    fun savedCandidateIsUsed() {
        assertEquals(sd, StorageSettings.resolve(sd.path, listOf(app, sd), app))
    }

    @Test
    fun savedButGoneFallsBackToDefault() {
        assertEquals(app, StorageSettings.resolve(sd.path, listOf(app), app))
    }
}
