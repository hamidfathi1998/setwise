package ir.hfathi.setwise.resources

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertNotNull

class JvmUiCatalogTest : UiCatalogContractTest() {
    @Test
    fun defaultReaderLoadsThePackagedCatalog() = runTest {
        assertNotNull(loadBundledCatalog())
    }
}
