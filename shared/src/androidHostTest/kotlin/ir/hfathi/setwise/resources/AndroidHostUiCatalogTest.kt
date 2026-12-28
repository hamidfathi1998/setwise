package ir.hfathi.setwise.resources

import java.io.File

/** A host test has no Android AssetManager; use the very same source assets. */
class AndroidHostUiCatalogTest : UiCatalogContractTest() {
    override suspend fun read(path: String): ByteArray = File("src/commonMain/composeResources", path).readBytes()
}
