package ir.hfathi.setwise

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
