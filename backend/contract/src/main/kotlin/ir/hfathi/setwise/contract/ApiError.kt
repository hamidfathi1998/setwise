package ir.hfathi.setwise.contract

/** Enum names are versioned wire codes. No exception text or rejected values cross this boundary. */
enum class ApiErrorCode(val status: Int) {
    INVALID_REQUEST(400),
    MALFORMED_JSON(400),
    INVALID_CURSOR(400),
    UNAUTHENTICATED(401),
    FORBIDDEN(403),
    NOT_FOUND(404),
    METHOD_NOT_ALLOWED(405),
    REVISION_CONFLICT(409),
    PAYLOAD_TOO_LARGE(413),
    UNSUPPORTED_MEDIA_TYPE(415),
    VALIDATION_FAILED(422),
    RATE_LIMITED(429),
    INTERNAL_ERROR(500),
    SERVICE_UNAVAILABLE(503),
}

/** Extend this allowlist with the owning endpoint's schema. Never copy a submitted key. */
enum class FieldPath(val wire: String) {
    BODY("body"),
    PRESCRIPTION_ID("body.prescriptionId"),
    PERFORMED_REPS("body.performedReps"),
    PERFORMED_WEIGHT_KG("body.performedWeightKg"),
    RECORDED_AT("body.recordedAt"),
    LIMIT("query.limit"),
    CURSOR("query.cursor"),
}

enum class FieldCode { REQUIRED, INVALID_VALUE, OUT_OF_RANGE }

data class FieldError(val path: FieldPath, val code: FieldCode)

class ApiFailure(val code: ApiErrorCode, vararg val fields: FieldError) : RuntimeException(code.name)

fun invalidField(path: FieldPath, code: FieldCode = FieldCode.INVALID_VALUE) =
    ApiFailure(ApiErrorCode.VALIDATION_FAILED, FieldError(path, code))
