package ir.hfathi.setwise.contract

import java.util.UUID

class Page<T> internal constructor(val items: List<T>, val nextCursor: String?)

class PageRequest<K : Any> private constructor(val limit: Int, val after: K?) {
    /** Fetch at most limit + 1 authorized rows in stable order. Save only the last returned position. */
    fun <T : Any> page(rows: List<T>, remember: (UUID, T) -> Unit): Page<T> {
        require(rows.size <= limit + 1)
        val items = rows.take(limit)
        val next = if (rows.size > limit) {
            val handle = UUID.randomUUID()
            remember(handle, items.last())
            "v1.$handle"
        } else null
        return Page(items, next)
    }

    companion object {
        private val limitFormat = Regex("0|[1-9][0-9]{0,2}")
        private val cursorFormat = Regex("v1\\.[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")

        /** Resolve only live handles for this caller, collection, filter and order. */
        fun <K : Any> parse(
            limits: List<String>?,
            cursors: List<String>?,
            resolve: (UUID) -> K?,
        ): PageRequest<K> {
            val limit = if (limits == null) 20 else {
                val raw = limits.singleOrNull()
                if (raw == null || !limitFormat.matches(raw)) throw invalidLimit(FieldCode.INVALID_VALUE)
                val value = raw.toInt()
                if (value !in 1..100) throw invalidLimit(FieldCode.OUT_OF_RANGE)
                value
            }
            if (cursors == null) return PageRequest(limit, null)
            val token = cursors.singleOrNull() ?: throw invalidCursor()
            if (!cursorFormat.matches(token)) throw invalidCursor()
            val position = resolve(UUID.fromString(token.removePrefix("v1."))) ?: throw invalidCursor()
            return PageRequest(limit, position)
        }

        private fun invalidLimit(code: FieldCode) =
            ApiFailure(ApiErrorCode.VALIDATION_FAILED, FieldError(FieldPath.LIMIT, code))

        private fun invalidCursor() =
            ApiFailure(ApiErrorCode.INVALID_CURSOR, FieldError(FieldPath.CURSOR, FieldCode.INVALID_VALUE))
    }
}
