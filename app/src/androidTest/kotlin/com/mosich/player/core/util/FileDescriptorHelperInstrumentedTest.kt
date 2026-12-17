package com.mosich.player.core.util

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FileDescriptorHelperInstrumentedTest {

    @Test
    fun useFd_opensARealAndroidFileDescriptorAndClosesItAfterTheBlock() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "fd-helper-test.bin").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }

        try {
            val result = FileDescriptorHelper.useFd(file.absolutePath) { fd ->
                assertTrue(fd >= 0)
                "descriptor-opened"
            }

            assertEquals("descriptor-opened", result)
        } finally {
            file.delete()
        }
    }

    @Test
    fun useFd_returnsNullForMissingFile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val missing = File(context.cacheDir, "does-not-exist-${System.nanoTime()}.bin")

        assertNull(FileDescriptorHelper.useFd(missing.absolutePath) { it })
    }

    @Test
    fun useFd_returnsNullWhenTheBlockThrows() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "fd-helper-exception-test.bin").apply {
            writeBytes(byteArrayOf(9, 8, 7))
        }

        try {
            val result = FileDescriptorHelper.useFd(file.absolutePath) {
                throw IllegalStateException("expected test exception")
            }
            assertNull(result)
        } finally {
            file.delete()
        }
    }
}
