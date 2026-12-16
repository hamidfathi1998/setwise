package ir.hfathi.setwise.client

import kotlin.uuid.Uuid

/** Inject alongside kotlin.time.Clock. Generate a mutation ID once and reuse it on retry. */
fun interface IdGenerator {
    fun nextId(): String
}

object RandomIdGenerator : IdGenerator {
    override fun nextId(): String = Uuid.random().toString()
}
