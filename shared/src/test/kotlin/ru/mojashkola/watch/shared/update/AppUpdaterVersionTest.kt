package ru.mojashkola.watch.shared.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Сравнение версий не зависит от Android, поэтому проверяется обычным JUnit. */
class AppUpdaterVersionTest {

    @Test
    fun newerPatchIsNewer() {
        assertTrue(AppUpdater.isNewer("1.1.1", "1.1.0"))
    }

    @Test
    fun equalVersionIsNotNewer() {
        assertFalse(AppUpdater.isNewer("1.1.0", "1.1.0"))
    }

    @Test
    fun olderVersionIsNotNewer() {
        assertFalse(AppUpdater.isNewer("1.0.9", "1.1.0"))
    }

    @Test
    fun tagPrefixAndSuffixAreIgnored() {
        assertTrue(AppUpdater.isNewer("v1.2.0-beta", "1.1.0"))
    }

    @Test
    fun unparsableRemoteVersionIsNotNewer() {
        assertFalse(AppUpdater.isNewer("nightly", "1.1.0"))
    }

    @Test
    fun unparsableCurrentVersionAllowsUpdate() {
        assertTrue(AppUpdater.isNewer("1.1.0", "dev"))
    }
}
