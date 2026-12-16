package ir.hfathi.setwise.client

enum class ErrorCategory { Network, Authentication, Authorization, Validation, Conflict, Unavailable, Unknown }

/** Names and resource groups are machine values, never translated business state. */
enum class ClientError(val category: ErrorCategory, val resourceGroup: String = "errors") {
    NETWORK(ErrorCategory.Network, "clientErrors"),
    TIMEOUT(ErrorCategory.Network, "clientErrors"),
    INVALID_RESPONSE(ErrorCategory.Unknown, "clientErrors"),
    UNKNOWN(ErrorCategory.Unknown, "clientErrors"),
    INVALID_REQUEST(ErrorCategory.Validation),
    MALFORMED_JSON(ErrorCategory.Validation),
    INVALID_CURSOR(ErrorCategory.Validation),
    UNAUTHENTICATED(ErrorCategory.Authentication),
    FORBIDDEN(ErrorCategory.Authorization),
    NOT_FOUND(ErrorCategory.Unavailable),
    METHOD_NOT_ALLOWED(ErrorCategory.Unavailable),
    REVISION_CONFLICT(ErrorCategory.Conflict),
    PAYLOAD_TOO_LARGE(ErrorCategory.Validation),
    UNSUPPORTED_MEDIA_TYPE(ErrorCategory.Validation),
    VALIDATION_FAILED(ErrorCategory.Validation),
    RATE_LIMITED(ErrorCategory.Unavailable),
    INTERNAL_ERROR(ErrorCategory.Unknown),
    SERVICE_UNAVAILABLE(ErrorCategory.Unavailable);

    companion object {
        /** Only the versioned server vocabulary is accepted; unknown input is discarded. */
        fun fromApiCode(code: String?): ClientError = when (code) {
            "INVALID_REQUEST" -> INVALID_REQUEST
            "MALFORMED_JSON" -> MALFORMED_JSON
            "INVALID_CURSOR" -> INVALID_CURSOR
            "UNAUTHENTICATED" -> UNAUTHENTICATED
            "FORBIDDEN" -> FORBIDDEN
            "NOT_FOUND" -> NOT_FOUND
            "METHOD_NOT_ALLOWED" -> METHOD_NOT_ALLOWED
            "REVISION_CONFLICT" -> REVISION_CONFLICT
            "PAYLOAD_TOO_LARGE" -> PAYLOAD_TOO_LARGE
            "UNSUPPORTED_MEDIA_TYPE" -> UNSUPPORTED_MEDIA_TYPE
            "VALIDATION_FAILED" -> VALIDATION_FAILED
            "RATE_LIMITED" -> RATE_LIMITED
            "INTERNAL_ERROR" -> INTERNAL_ERROR
            "SERVICE_UNAVAILABLE" -> SERVICE_UNAVAILABLE
            else -> UNKNOWN
        }
    }
}
