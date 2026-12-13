package ir.hfathi.setwise.backend

import ir.hfathi.setwise.contract.CatalogTextDto
import ir.hfathi.setwise.contract.ExerciseDto
import ir.hfathi.setwise.contract.FieldCode
import ir.hfathi.setwise.contract.FieldPath
import ir.hfathi.setwise.contract.ProgramVersionSummaryDto
import ir.hfathi.setwise.contract.RecordSetDto
import ir.hfathi.setwise.contract.SetLogDto
import ir.hfathi.setwise.contract.invalidField
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val recordSetFields = setOf("prescriptionId", "performedReps", "performedWeightKg", "recordedAt")

/** Decode only the client-owned fields. Never reflect a submitted key in a field error. */
internal fun JsonObject.toRecordSetDto(): RecordSetDto {
    if (!recordSetFields.containsAll(keys)) throw invalidField(FieldPath.BODY)
    return RecordSetDto(
        prescriptionId = string(FieldPath.PRESCRIPTION_ID),
        performedReps = repetitions(),
        performedWeightKg = string(FieldPath.PERFORMED_WEIGHT_KG),
        recordedAt = string(FieldPath.RECORDED_AT),
    )
}

private fun JsonObject.required(path: FieldPath): JsonPrimitive {
    val value = get(path.wire.removePrefix("body.")) ?: throw invalidField(path, FieldCode.REQUIRED)
    return value as? JsonPrimitive ?: throw invalidField(path)
}

private fun JsonObject.string(path: FieldPath): String {
    val value = required(path)
    if (!value.isString) throw invalidField(path)
    return value.content
}

private val integer = Regex("0|-?[1-9][0-9]*")

private fun JsonObject.repetitions(): Int {
    val path = FieldPath.PERFORMED_REPS
    val value = required(path)
    if (value.isString || !integer.matches(value.content)) throw invalidField(path)
    return value.content.toIntOrNull() ?: throw invalidField(path, FieldCode.OUT_OF_RANGE)
}

private fun CatalogTextDto.toJson() = buildJsonObject {
    put("en", en)
    put("fa", fa)
}

internal fun ExerciseDto.toJson() = buildJsonObject {
    put("exerciseId", exerciseId)
    put("categoryId", categoryId)
    put("name", name.toJson())
    put("instructions", instructions.toJson())
    put("categoryLabel", categoryLabel.toJson())
}

internal fun ProgramVersionSummaryDto.toJson() = buildJsonObject {
    put("programId", programId)
    put("programVersionId", programVersionId)
    put("title", title)
    put("notes", notes)
    put("publishedAt", publishedAt)
}

private fun JsonObjectBuilder.putRecordedSet(set: RecordSetDto) {
    put("prescriptionId", set.prescriptionId)
    put("performedReps", set.performedReps)
    put("performedWeightKg", set.performedWeightKg)
    put("recordedAt", set.recordedAt)
}

internal fun RecordSetDto.toJson() = buildJsonObject { putRecordedSet(this@toJson) }

internal fun SetLogDto.toJson() = buildJsonObject {
    put("sessionId", sessionId)
    put("clientSetId", clientSetId)
    put("revision", revision)
    putRecordedSet(recorded)
}
