package ir.hfathi.setwise.backend

import ir.hfathi.setwise.backend.fixtures.IsolatedPostgres
import java.util.UUID
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FixtureConfigurationTest {
    @Test
    fun containerFactoryKeepsThePinnedImageWithoutInheritingTheBaseImageConstant() {
        val passwords = List(3) { UUID.randomUUID().toString().replace("-", "").repeat(2) }
        val container = IsolatedPostgres.createContainer(passwords)
        // RemoteDockerImage.toString describes configuration without pulling an image
        // or connecting to Docker; getDockerImageName would resolve/pull it here.
        val image = container.image.toString()
        assertTrue(image.contains("postgres@sha256:47f917f7409eacd22fc5dfb1dee634e1b55cf0c01d1a7eb701be2227a03e0641"), image)
        assertFalse(image.contains("postgres:latest"), image)
    }
}
