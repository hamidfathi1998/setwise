package ir.hfathi.setwise

import kotlin.test.Test
import kotlin.test.assertEquals

class GreetingTest {
    @Test
    fun greetingUsesTheCurrentPlatformName() {
        val platformName = getPlatform().name

        assertEquals("Java ${System.getProperty("java.version")}", platformName)
        assertEquals("Hello, $platformName!", Greeting().greet())
        assertEquals("Hello, coach!", sayHello("coach"))
    }
}
