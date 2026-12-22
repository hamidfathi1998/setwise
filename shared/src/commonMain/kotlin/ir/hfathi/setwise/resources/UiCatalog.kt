package ir.hfathi.setwise.resources

import ir.hfathi.setwise.client.ClientError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** Immutable, fully validated bundled resources. No partial-language or resource-ID fallback. */
class UiCatalog private constructor(
    private val entries: Map<UiText, Map<UiLanguage, Map<String, String>>>,
    private val errors: Map<String, Map<String, Map<UiLanguage, String>>>,
) {
    fun text(key: UiText, language: UiLanguage, arguments: Map<String, UiArgument> = emptyMap()): String {
        require(arguments.keys == key.arguments.keys)
        for ((name, type) in key.arguments) {
            val value = arguments.getValue(name)
            require(when (type) {
                ArgumentType.Text -> value is UiArgument.Text
                ArgumentType.Count -> value is UiArgument.Count
            })
        }
        val forms = entries.getValue(key).getValue(language)
        val category = if (key.plural) {
            cardinalCategory(language, (arguments.getValue("count") as UiArgument.Count).value)
        } else "other"
        val template = forms.getValue(category)
        // One pass: braces/markup inside an argument cannot become another interpolation.
        return placeholder.replace(template) { match ->
            when (val value = arguments.getValue(match.groupValues[1])) {
                is UiArgument.Text -> "\u2068${value.value}\u2069"
                is UiArgument.Count -> "\u2066${displayCount(value.value, language)}\u2069"
            }
        }
    }

    /** Unknown dynamic identifiers are discarded, never echoed to the screen. */
    fun text(key: String, language: UiLanguage): String {
        val known = UiText.entries.firstOrNull { it.key == key && it.arguments.isEmpty() }
        return text(known ?: UiText.Unexpected, language)
    }

    fun error(error: ClientError, language: UiLanguage): String =
        errors.getValue(error.resourceGroup).getValue(error.name).getValue(language)

    fun apiError(code: String?, language: UiLanguage): String = error(ClientError.fromApiCode(code), language)

    /** Only allowlisted wire paths/reasons can become labels; raw server text is not accepted. */
    fun validation(path: String?, reason: String?, language: UiLanguage): String = text(
        UiText.Validation, language, mapOf(
            "field" to UiArgument.Text(errors.getValue("paths")[path]?.getValue(language)
                ?: errors.getValue("paths").getValue("body").getValue(language)),
            "reason" to UiArgument.Text(errors.getValue("fields")[reason]?.getValue(language)
                ?: errors.getValue("fields").getValue("INVALID_VALUE").getValue(language)),
        ),
    )

    companion object {
        private val placeholder = Regex("\\{([a-z]+)\\}")
        private val fieldCodes = setOf("REQUIRED", "INVALID_VALUE", "OUT_OF_RANGE")
        private val fieldPaths = setOf("body", "body.prescriptionId", "body.performedReps", "body.performedWeightKg",
            "body.recordedAt", "query.limit", "query.cursor")

        fun parse(uiJson: String, errorJson: String): UiCatalog {
            val ui = Json.parseToJsonElement(uiJson).jsonObject
            require(ui.keys == setOf("version", "entries"))
            require(ui.getValue("version") == JsonPrimitive(1))
            val rawEntries = ui.getValue("entries").jsonObject
            require(rawEntries.keys == UiText.entries.map { it.key }.toSet())
            val entries = UiText.entries.associateWith { key ->
                languages(rawEntries.getValue(key.key)) { value ->
                    val forms = if (key.plural) value.jsonObject else JsonObject(mapOf("other" to value))
                    require(forms.keys == if (key.plural) setOf("one", "other") else setOf("other"))
                    forms.mapValues { (_, form) -> validatedText(form, key.arguments.keys) }
                }
            }
            val rawErrors = Json.parseToJsonElement(errorJson).jsonObject
            require(rawErrors.keys == setOf("fallback", "errors", "fields", "clientErrors", "paths"))
            require(rawErrors.getValue("fallback") == JsonPrimitive("INTERNAL_ERROR"))
            val groups = mapOf(
                "errors" to ClientError.entries.filter { it.resourceGroup == "errors" }.map { it.name }.toSet(),
                "clientErrors" to ClientError.entries.filter { it.resourceGroup == "clientErrors" }.map { it.name }.toSet(),
                "fields" to fieldCodes, "paths" to fieldPaths,
            )
            val errors = groups.mapValues { (group, keys) ->
                val values = rawErrors.getValue(group).jsonObject
                require(values.keys == keys)
                values.mapValues { (_, pair) -> languages(pair) { validatedText(it, emptySet()) } }
            }
            return UiCatalog(entries, errors)
        }

        private fun <T> languages(value: JsonElement, read: (JsonElement) -> T): Map<UiLanguage, T> {
            val pair = value.jsonObject
            require(pair.keys == UiLanguage.entries.map { it.tag }.toSet())
            return UiLanguage.entries.associateWith { read(pair.getValue(it.tag)) }
        }

        private fun validatedText(value: JsonElement, arguments: Set<String>): String {
            require(value is JsonPrimitive && value.isString)
            val text = value.content
            require(text.isNotBlank())
            require(placeholder.findAll(text).map { it.groupValues[1] }.toSet() == arguments)
            val literal = placeholder.replace(text, "")
            require(literal.none { it == '{' || it == '}' })
            return text
        }

        /** CLDR 48 cardinal rules restricted to nonnegative integer counts (no fractional input). */
        fun cardinalCategory(language: UiLanguage, count: Long): String {
            require(count >= 0)
            val one = when (language) {
                UiLanguage.English -> count == 1L
                UiLanguage.Persian -> count == 0L || count == 1L
            }
            return if (one) "one" else "other"
        }

        private fun displayCount(value: Long, language: UiLanguage): String {
            val latin = value.toString()
            return if (language == UiLanguage.Persian) latin.map { '۰' + (it - '0') }.joinToString("") else latin
        }
    }
}
