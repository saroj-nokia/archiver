package dev.saroj.archiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadTest {
    @Test fun findsPartitionsThatNeedOldImages() {
        val out = "Delta payload: minor version 7 (source images required, pass -old)\nFound partitions:\nboot (96 MB, delta), system_ext (1.2 GB, delta), vbmeta (8.2 kB)\n"
        assertEquals(setOf("boot", "system_ext"), Payload.deltaNames(out))
        assertTrue(Payload.deltaNames("Found partitions:\nboot (96 MB), system (3 GB)\n").isEmpty())
    }

    @Test fun explainsUnsupportedMethods() {
        val m = Payload.gapMessage("Error: payload: partitions use install operations that are not supported yet: product (PUFFDIFF); system (ZUCCHINI)")!!
        assertTrue(m.contains("product (PUFFDIFF), system (ZUCCHINI)."))
        assertNull(Payload.gapMessage("Error: payload: source image for partition \"boot\" not available"))
    }
}
