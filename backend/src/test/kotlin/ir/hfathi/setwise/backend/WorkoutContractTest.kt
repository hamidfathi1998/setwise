package ir.hfathi.setwise.backend

import ir.hfathi.setwise.contract.ApiErrorCode
import ir.hfathi.setwise.contract.ApiFailure
import ir.hfathi.setwise.contract.CatalogTextDto
import ir.hfathi.setwise.contract.ExerciseDto
import ir.hfathi.setwise.contract.FieldCode
import ir.hfathi.setwise.contract.FieldError
import ir.hfathi.setwise.contract.FieldPath
import ir.hfathi.setwise.contract.PageRequest
import ir.hfathi.setwise.contract.ProgramVersionSummaryDto
import ir.hfathi.setwise.contract.RecordSetDto
import ir.hfathi.setwise.contract.SetLogDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.fail

private val schemas = Json.parseToJsonElement(
    requireNotNull(WorkoutContractTest::class.java.getResource("/openapi/v1.json")).readText(),
).jsonObject.getValue("components").jsonObject.getValue("schemas").jsonObject

internal fun openApiExample(name: String) = schemas.getValue(name).jsonObject
    .getValue("examples").jsonArray.first().jsonObject

class WorkoutContractTest {
    private val input = openApiExample("RecordSet")
    private val recorded = RecordSetDto("set-۰۰۱۲", 10, "12.5", "2026-01-01T12:01:00.025Z")

    @Test
    fun wireVocabularyMatchesTheErrorBoundary() {
        fun codes(name: String) = schemas.getValue(name).jsonObject.getValue("enum").jsonArray
            .map { it.jsonPrimitive.content }.toSet()
        assertEquals(ApiErrorCode.entries.map { it.name }.toSet(), codes("ErrorCode"))
        assertEquals(FieldCode.entries.map { it.name }.toSet(), codes("FieldCode"))
        assertEquals(FieldPath.entries.map { it.wire }.toSet(), codes("FieldPath"))
    }

    @Test
    fun requestRoundTripsWithOpaqueUnicodeIdsAndExactNumericBounds() {
        assertEquals(recorded, input.toRecordSetDto())
        assertEquals(input, recorded.toJson())
        for (id in listOf("0012", "ID-١٢", "id-۰۰۱۲", "e\u0301", "é", " A ")) {
            for ((reps, kg) in listOf(0 to "0", 1 to "0.001", Int.MAX_VALUE to "999999.999")) {
                val dto = RecordSetDto(id, reps, kg, "2024-02-29T23:59:59Z")
                val wire = Json.parseToJsonElement(dto.toJson().toString()).jsonObject
                assertEquals(JsonPrimitive(kg), wire["performedWeightKg"])
                assertEquals(JsonPrimitive(reps), wire["performedReps"])
                assertEquals(JsonPrimitive(id), wire["prescriptionId"])
                assertEquals(dto, wire.toRecordSetDto())
            }
        }
    }

    @Test
    fun writesRequireAllFourFieldsAndRejectServerOrPresentationFields() {
        for (path in listOf(FieldPath.PRESCRIPTION_ID, FieldPath.PERFORMED_REPS,
            FieldPath.PERFORMED_WEIGHT_KG, FieldPath.RECORDED_AT)) {
            val key = path.wire.substringAfter('.')
            rejected(JsonObject(input - key), path, FieldCode.REQUIRED)
            rejected(JsonObject(input + (key to JsonNull)), path)
            rejected(JsonObject(input + (key to JsonObject(emptyMap()))), path)
        }
        for (key in listOf("athleteId", "sessionId", "clientSetId", "revision", "targetReps", "language", "theme")) {
            rejected(JsonObject(input + (key to JsonPrimitive("extra"))), FieldPath.BODY)
        }
        for (blank in listOf("", " \t", "\u00a0\u2007", "\u0085", "\ufeff")) {
            rejected(JsonObject(input + ("prescriptionId" to JsonPrimitive(blank))), FieldPath.PRESCRIPTION_ID)
        }
        rejected(JsonObject(input + ("prescriptionId" to JsonPrimitive(12))), FieldPath.PRESCRIPTION_ID)
    }

    @Test
    fun badNumbersAndTimestampsFailWithoutRoundingOrLocaleConversion() {
        for (literal in listOf("\"10\"", "\"۱۲\"", "true", "-0", "1.0", "1.5", "1e2", "-1", "2147483648")) {
            val body = JsonObject(input + ("performedReps" to Json.parseToJsonElement(literal)))
            val reason = if (literal in listOf("-1", "2147483648")) FieldCode.OUT_OF_RANGE else FieldCode.INVALID_VALUE
            rejected(body, FieldPath.PERFORMED_REPS, reason)
        }
        for (kg in listOf("", "-1", "-0", "+2", "00", "01.1", "1.", "1.0", "0.0311", "1000000", "1e3",
            "۱۲٫۵", "١٢.٥", "12,5", "12 kg", " 12", "12\n", "NaN", "Infinity")) {
            rejected(JsonObject(input + ("performedWeightKg" to JsonPrimitive(kg))), FieldPath.PERFORMED_WEIGHT_KG)
        }
        rejected(JsonObject(input + ("performedWeightKg" to JsonPrimitive(12.5))), FieldPath.PERFORMED_WEIGHT_KG)
        for (time in listOf("0000-01-01T00:00:00Z", "2026-02-29T12:00:00Z", "2026-01-01T24:00:00Z", "2026-01-01T23:59:60Z",
            "2026-01-01T12:00:00", "2026-01-01T12:00:00+00:00", "2026-01-01T12:00:00.0001Z", "۲۰۲۶")) {
            rejected(JsonObject(input + ("recordedAt" to JsonPrimitive(time))), FieldPath.RECORDED_AT)
        }
    }

    @Test
    fun onlyReviewedCatalogFieldsAndBothLanguagesLeaveTheServer() {
        val exercise = ExerciseDto(
            "exercise-۰۰۱۲", "category-A", CatalogTextDto("Example exercise", "حرکت نمونه"),
            CatalogTextDto("Example instruction.", "راهنمای نمونه."), CatalogTextDto("Example category", "دستهٔ نمونه"),
        )
        assertEquals(openApiExample("Exercise"), exercise.toJson())
        val request = PageRequest.parse<Int>(null, null) { fail("First page") }
        val page = request.page(emptyList<ExerciseDto>()) { _, _ -> fail("Empty result") }
        assertEquals(openApiExample("ExercisePage"), page.toJson(ExerciseDto::toJson))
        assertFailsWith<IllegalArgumentException> { exercise.name.copy(en = "") }
        assertFailsWith<IllegalArgumentException> { exercise.instructions.copy(fa = " ") }
        assertFailsWith<IllegalArgumentException> { exercise.copy(exerciseId = "") }
        assertFailsWith<IllegalArgumentException> { exercise.copy(categoryId = "") }
    }

    @Test
    fun authoredTextIsVerbatimAndOnlyResponseCarriesRevisionAndPathIds() {
        val summary = ProgramVersionSummaryDto(
            "program-a", "version-1", "قدرت A", "  روز ۱ / Day 1\nتمرین ۱۲  ", "2026-01-01T11:00:00Z",
        )
        assertEquals(openApiExample("ProgramVersionSummary"), summary.toJson())
        assertEquals(JsonNull, summary.copy(notes = null).toJson()["notes"])
        assertFailsWith<IllegalArgumentException> { summary.copy(programId = "") }
        assertFailsWith<IllegalArgumentException> { summary.copy(programVersionId = "") }
        assertFailsWith<IllegalArgumentException> { summary.copy(title = "\t") }
        assertFailsWith<IllegalArgumentException> { summary.copy(publishedAt = "yesterday") }
        val log = SetLogDto("session-a", "0012", 1, recorded)
        assertEquals(openApiExample("SetLog"), log.toJson())
        rejected(log.toJson(), FieldPath.BODY)
        assertFailsWith<IllegalArgumentException> { log.copy(sessionId = "") }
        assertFailsWith<IllegalArgumentException> { log.copy(clientSetId = "") }
        assertFailsWith<IllegalArgumentException> { log.copy(revision = 0) }
    }

    private fun rejected(body: JsonObject, path: FieldPath, reason: FieldCode = FieldCode.INVALID_VALUE) {
        val error = assertFailsWith<ApiFailure> { body.toRecordSetDto() }
        assertEquals(ApiErrorCode.VALIDATION_FAILED, error.code)
        assertEquals(FieldError(path, reason), error.fields.single())
    }
}
