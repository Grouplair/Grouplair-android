package org.thoughtcrime.securesms.logging

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LogFileTest {
    @get:Rule val tmp = TemporaryFolder()
    private val secret = ByteArray(32) { it.toByte() }

    private fun write(file: File, vararg lines: String) =
        LogFile.Writer(secret, file, true).run { lines.forEach { writeEntry(it, true) }; close() }

    private fun read(file: File) = LogFile.Reader(secret, file).use { r -> generateSequence { r.readEntryBytes() }.map { String(it) }.toList() }

    @Test fun `lines written after the app was killed stay readable`() {
        val file = tmp.newFile()
        for (cut in 1..35) {   // a record of one short line is 36 bytes
            file.writeBytes(ByteArray(0))
            write(file, "one", "two")
            file.writeBytes(file.readBytes().dropLast(cut).toByteArray())
            LogFile.repair(file)
            write(file, "after")
            assertEquals("cut $cut", listOf("one", "after"), read(file))
        }
    }

    @Test fun `a healthy log is left alone`() {
        val file = tmp.newFile()
        write(file, "one", "two".repeat(500))
        val before = file.readBytes()
        LogFile.repair(file)
        assertEquals(before.toList(), file.readBytes().toList())
    }

    @Test fun `a damaged record ends the log instead of filling the memory`() {
        val file = tmp.newFile()
        write(file, "one")
        file.appendBytes(ByteArray(200) { 0x41 })
        assertEquals(listOf("one"), read(file))
    }
}
