package ir.hfathi.setwise.contract

import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

// Kotlin, JSON Schema validators and browsers disagree on whether NEL and BOM are blank.
// Only check for content. Trimming would change opaque IDs and authored text.
private fun String.hasContent() = any { !it.isWhitespace() && it != '\u0085' && it != '\ufeff' }

/** Reviewed system content. Authored titles and notes keep their original text. */
data class CatalogTextDto(val en: String, val fa: String) {
    init {
        require(en.hasContent())
        require(fa.hasContent())
    }
}

data class ExerciseDto(
    val exerciseId: String,
    val categoryId: String,
    val name: CatalogTextDto,
    val instructions: CatalogTextDto,
    val categoryLabel: CatalogTextDto,
) {
    init {
        require(exerciseId.hasContent())
        require(categoryId.hasContent())
    }
}

data class ProgramVersionSummaryDto(
    val programId: String,
    val programVersionId: String,
    val title: String,
    val notes: String?,
    val publishedAt: String,
) {
    init {
        require(programId.hasContent())
        require(programVersionId.hasContent())
        require(title.hasContent())
        require(isUtcTimestamp(publishedAt))
    }
}

private val utcTimestamp = Regex("""(?!0000)[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\.[0-9]{3})?Z""")

private fun isUtcTimestamp(text: String): Boolean {
    if (!utcTimestamp.matches(text)) return false
    return try {
        OffsetDateTime.parse(text)
        true
    } catch (_: DateTimeParseException) {
        false
    }
}

// Exact decimal(9, 3) transport range. Reject noncanonical input before any conversion.
private val kilograms = Regex("""(?:0|[1-9][0-9]{0,5})(?:\.[0-9]{0,2}[1-9])?""")

/** Session and client set IDs come from the path. The server owns the revision. */
data class RecordSetDto(
    val prescriptionId: String,
    val performedReps: Int,
    val performedWeightKg: String,
    val recordedAt: String,
) {
    init {
        if (!prescriptionId.hasContent()) throw invalidField(FieldPath.PRESCRIPTION_ID)
        if (performedReps < 0) throw invalidField(FieldPath.PERFORMED_REPS, FieldCode.OUT_OF_RANGE)
        if (!kilograms.matches(performedWeightKg)) throw invalidField(FieldPath.PERFORMED_WEIGHT_KG)
        if (!isUtcTimestamp(recordedAt)) throw invalidField(FieldPath.RECORDED_AT)
    }
}

data class SetLogDto(val sessionId: String, val clientSetId: String, val revision: Int, val recorded: RecordSetDto) {
    init {
        require(sessionId.hasContent())
        require(clientSetId.hasContent())
        require(revision > 0)
    }
}
