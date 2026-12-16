package ir.hfathi.setwise.client

/** Empty collections are Ready values. Loading and failure never imply a confirmed mutation. */
sealed interface LoadState<out T> {
    data object Idle : LoadState<Nothing>
    data object Loading : LoadState<Nothing>
    data class Ready<T>(val value: T) : LoadState<T>
    data class Failed(val error: ClientError) : LoadState<Nothing>
}
