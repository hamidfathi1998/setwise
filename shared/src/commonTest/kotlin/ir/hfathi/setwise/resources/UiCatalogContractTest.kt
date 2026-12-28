package ir.hfathi.setwise.resources

import ir.hfathi.setwise.client.ClientError
import ir.hfathi.setwise.video.VideoFailure
import ir.hfathi.setwise.video.VideoLabPlatform
import ir.hfathi.setwise.video.VideoPhase
import ir.hfathi.setwise.video.VideoPlayerLabels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.jetbrains.compose.resources.ExperimentalResourceApi
import setwise.shared.generated.resources.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Runs against actual bundled files, not a second hand-maintained translation fixture. */
abstract class UiCatalogContractTest {
    @OptIn(ExperimentalResourceApi::class)
    protected open suspend fun read(path: String): ByteArray = Res.readBytes(path)

    private suspend fun fixture() = Fixture(
        read("files/ui-strings.json").decodeToString(), read("files/api-errors.json").decodeToString(),
    )

    private data class Fixture(val ui: String, val errors: String) {
        fun catalog(): UiCatalog = UiCatalog.parse(ui, errors)
        fun ui(vararg path: String, value: JsonElement?): Fixture = copy(ui = replace(ui, path.toList(), value))
        fun errors(vararg path: String, value: JsonElement?): Fixture = copy(errors = replace(errors, path.toList(), value))
    }

    @Test
    fun everyRequiredKeyHasCompleteReadableTextInExactlyTwoLanguages() = runTest {
        val catalog = fixture().catalog()
        assertEquals(listOf("en", "fa"), UiLanguage.entries.map { it.tag })
        assertEquals(UiText.entries.size, UiText.entries.map { it.key }.toSet().size)
        for (language in UiLanguage.entries) {
            for (key in UiText.entries) {
                val arguments = key.arguments.mapValues { (_, type) -> when (type) {
                    ArgumentType.Text -> UiArgument.Text("synthetic")
                    ArgumentType.Count -> UiArgument.Count(2)
                } }
                val text = catalog.text(key, language, arguments)
                assertTrue(text.isNotBlank(), key.key)
                assertFalse(text == key.key, key.key)
            }
        }
        assertEquals("Play", catalog.text(UiText.VideoPlay, UiLanguage.English))
        assertEquals("پخش", catalog.text(UiText.VideoPlay, UiLanguage.Persian))
        assertEquals("مکث‌شده", catalog.text(UiText.VideoPaused, UiLanguage.Persian))
        assertEquals("A -> B", catalog.text(UiText.VideoMarker, UiLanguage.Persian))
    }

    @Test
    fun integerPluralsFollowPinnedEnglishAndPersianRulesIncludingZero() = runTest {
        val catalog = fixture().catalog()
        for ((count, en, fa) in listOf(Triple(0L, "other", "one"), Triple(1L, "one", "one"),
            Triple(2L, "other", "other"), Triple(100L, "other", "other"), Triple(Long.MAX_VALUE, "other", "other"))) {
            assertEquals(en, UiCatalog.cardinalCategory(UiLanguage.English, count))
            assertEquals(fa, UiCatalog.cardinalCategory(UiLanguage.Persian, count))
        }
        assertEquals("\u20660\u2069 sets recorded", catalog.text(UiText.RecordedSets, UiLanguage.English,
            mapOf("count" to UiArgument.Count(0))))
        assertEquals("\u20661\u2069 set recorded", catalog.text(UiText.RecordedSets, UiLanguage.English,
            mapOf("count" to UiArgument.Count(1))))
        assertEquals("\u2066۲\u2069 ست ثبت شده", catalog.text(UiText.RecordedSets, UiLanguage.Persian,
            mapOf("count" to UiArgument.Count(2))))
        for (language in UiLanguage.entries) {
            assertFailsWith<IllegalArgumentException> { UiCatalog.cardinalCategory(language, -1) }
        }
        assertFailsWith<IllegalArgumentException> { UiArgument.Count(-1) }
    }

    @Test
    fun interpolationIsTypedNamedLiteralSinglePassAndDirectionIsolated() = runTest {
        val catalog = fixture().catalog()
        val original = "<b>{language}</b> · id-۰۰۱۲ · ست"
        assertEquals("Language: \u2068$original\u2069", catalog.text(UiText.LanguageChoice, UiLanguage.English,
            mapOf("language" to UiArgument.Text(original))))
        assertEquals("ظاهر: \u2068Dark\u2069", catalog.text(UiText.AppearanceChoice, UiLanguage.Persian,
            mapOf("appearance" to UiArgument.Text("Dark"))))
        assertEquals("\u20660\u2069 / \u20669223372036854775807\u2069 ms",
            catalog.text(UiText.VideoPosition, UiLanguage.English, mapOf(
                "duration" to UiArgument.Count(Long.MAX_VALUE), "position" to UiArgument.Count(0))))
        assertEquals("\u2066۹۲۲۳۳۷۲۰۳۶۸۵۴۷۷۵۸۰۷\u2069 ست ثبت شده",
            catalog.text(UiText.RecordedSets, UiLanguage.Persian, mapOf("count" to UiArgument.Count(Long.MAX_VALUE))))
        assertEquals("<b>{language}</b> · id-۰۰۱۲ · ست", original)
    }

    @Test
    fun absentExtraAndWrongTypeArgumentsFailRatherThanRenderTemplates() = runTest {
        val catalog = fixture().catalog()
        for (arguments in listOf(emptyMap(), mapOf("wrong" to UiArgument.Text("x")),
            mapOf("language" to UiArgument.Count(1)),
            mapOf("language" to UiArgument.Text("en"), "extra" to UiArgument.Text("x")))) {
            assertFailsWith<IllegalArgumentException> { catalog.text(UiText.LanguageChoice, UiLanguage.English, arguments) }
        }
        assertFailsWith<IllegalArgumentException> {
            catalog.text(UiText.RecordedSets, UiLanguage.English, mapOf("count" to UiArgument.Text("1")))
        }
        assertFailsWith<IllegalArgumentException> {
            catalog.text(UiText.VideoPlay, UiLanguage.English, mapOf("extra" to UiArgument.Count(0)))
        }
    }

    @Test
    fun dynamicUnknownKeysAndUnformattedMessagesUseSafeSelectedLanguageCopy() = runTest {
        val catalog = fixture().catalog()
        for (language in UiLanguage.entries) {
            for (key in listOf("sensitive-server-prose", "", "sets.recorded_count", "preferences.language_choice")) {
                assertEquals(catalog.text(UiText.Unexpected, language), catalog.text(key, language))
            }
            assertEquals(catalog.text(UiText.VideoPlay, language), catalog.text("video.play", language))
        }
    }

    @Test
    fun allMachineErrorsReuseTheExistingCanonicalResource() = runTest {
        val fixture = fixture()
        val catalog = fixture.catalog()
        val raw = Json.parseToJsonElement(fixture.errors).jsonObject
        for (error in ClientError.entries) for (language in UiLanguage.entries) {
            assertEquals(raw.getValue(error.resourceGroup).jsonObject.getValue(error.name).jsonObject
                .getValue(language.tag), JsonPrimitive(catalog.error(error, language)))
        }
        assertEquals("Sign in again to continue.", catalog.apiError("UNAUTHENTICATED", UiLanguage.English))
        assertEquals("برای ادامه دوباره وارد شوید.", catalog.apiError("UNAUTHENTICATED", UiLanguage.Persian))
        for (language in UiLanguage.entries) for (unknown in listOf(null, "", "NETWORK", "private backend prose")) {
            assertEquals(catalog.error(ClientError.UNKNOWN, language), catalog.apiError(unknown, language))
        }
    }

    @Test
    fun validationUsesOnlyAllowlistedLabelsAndNeverEchoesUnknownPathsOrReasons() = runTest {
        val fixture = fixture()
        val catalog = fixture.catalog()
        val raw = Json.parseToJsonElement(fixture.errors).jsonObject
        for (language in UiLanguage.entries) {
            for (path in raw.getValue("paths").jsonObject.keys) for (reason in raw.getValue("fields").jsonObject.keys) {
                val message = catalog.validation(path, reason, language)
                assertTrue(message.contains((raw.getValue("paths").jsonObject.getValue(path).jsonObject
                    .getValue(language.tag) as JsonPrimitive).content))
                assertTrue(message.contains((raw.getValue("fields").jsonObject.getValue(reason).jsonObject
                    .getValue(language.tag) as JsonPrimitive).content))
            }
            assertEquals(catalog.validation("body", "INVALID_VALUE", language), catalog.validation(null, null, language))
            assertEquals(catalog.validation("body", "INVALID_VALUE", language),
                catalog.validation("body.private-secret", "sensitive prose", language))
        }
        assertEquals("\u2068Repetitions performed\u2069: \u2068This field is required.\u2069",
            catalog.validation("body.performedReps", "REQUIRED", UiLanguage.English))
    }

    @Test
    fun invalidCatalogShapeVersionOrRequiredKeySetFails() = runTest {
        val valid = fixture()
        for (invalid in listOf(
            valid.copy(ui = "not json"), valid.copy(ui = "[]"),
            valid.ui("version", value = JsonPrimitive(2)), valid.ui("version", value = JsonPrimitive("1")),
            valid.ui("extra", value = JsonPrimitive(1)), valid.ui("entries", value = JsonNull),
            valid.ui("entries", "video.play", value = null),
            valid.ui("entries", "unused.key", value = JsonPrimitive("unexpected")),
        )) assertFailsWith<IllegalArgumentException> { invalid.catalog() }
    }

    @Test
    fun missingBlankWrongTypeOrThirdLanguageTranslationsFail() = runTest {
        val valid = fixture()
        for (language in listOf("en", "fa")) {
            for (value in listOf(null, JsonNull, JsonPrimitive(""), JsonPrimitive(" \t"), JsonPrimitive(3), JsonObject(emptyMap()))) {
                assertFailsWith<IllegalArgumentException> { valid.ui("entries", "video.play", language, value = value).catalog() }
            }
        }
        assertFailsWith<IllegalArgumentException> {
            valid.ui("entries", "video.play", "ar", value = JsonPrimitive("third language")).catalog()
        }
    }

    @Test
    fun placeholderAndPluralCategoryDefectsFailInEitherLanguage() = runTest {
        val valid = fixture()
        for (language in listOf("en", "fa")) {
            for (bad in listOf("Language", "{wrong}", "{language} {extra}", "{language", "{language} }", "{{language}", "{Language}")) {
                assertFailsWith<IllegalArgumentException> {
                    valid.ui("entries", "preferences.language_choice", language, value = JsonPrimitive(bad)).catalog()
                }
            }
            assertFailsWith<IllegalArgumentException> {
                valid.ui("entries", "video.play", language, value = JsonPrimitive("{extra}")).catalog()
            }
            for (category in listOf("one", "other")) {
                assertFailsWith<IllegalArgumentException> {
                    valid.ui("entries", "sets.recorded_count", language, category, value = null).catalog()
                }
                assertFailsWith<IllegalArgumentException> {
                    valid.ui("entries", "sets.recorded_count", language, category, value = JsonPrimitive("No count")).catalog()
                }
            }
            assertFailsWith<IllegalArgumentException> {
                valid.ui("entries", "sets.recorded_count", language, "few", value = JsonPrimitive("{count}")).catalog()
            }
            assertFailsWith<IllegalArgumentException> {
                valid.ui("entries", "sets.recorded_count", language, value = JsonPrimitive("{count}")).catalog()
            }
        }
    }

    @Test
    fun machineResourceDefectsFailAsAWholeNotAsPartialEnglishFallback() = runTest {
        val valid = fixture()
        for (invalid in listOf(valid.copy(errors = "[]"), valid.errors("fallback", value = JsonPrimitive("UNKNOWN")),
            valid.errors("extra", value = JsonPrimitive("x")))) {
            assertFailsWith<IllegalArgumentException> { invalid.catalog() }
        }
        for ((group, key) in listOf("errors" to "UNAUTHENTICATED", "clientErrors" to "NETWORK",
            "fields" to "REQUIRED", "paths" to "body")) {
            assertFailsWith<IllegalArgumentException> { valid.errors(group, key, value = null).catalog() }
            for (language in listOf("en", "fa")) {
                for (value in listOf(null, JsonPrimitive(""), JsonPrimitive(7), JsonPrimitive("{raw}"))) {
                    assertFailsWith<IllegalArgumentException> { valid.errors(group, key, language, value = value).catalog() }
                }
            }
        }
    }

    @Test
    fun bundledLoaderReadsBothAssetsAndRejectsIoJsonAndInvalidUtf8WithoutDetails() = runTest {
        val requests = mutableListOf<String>()
        assertNotNull(loadBundledCatalog { path -> requests += path; read(path) })
        assertEquals(listOf("files/ui-strings.json", "files/api-errors.json"), requests)
        assertNull(loadBundledCatalog { throw IllegalStateException("synthetic-secret") })
        assertNull(loadBundledCatalog { "not json".encodeToByteArray() })
        assertNull(loadBundledCatalog { byteArrayOf(0xc3.toByte(), 0x28) })
        assertNull(loadBundledCatalog { path ->
            if (path.endsWith("api-errors.json")) throw IllegalArgumentException("synthetic-secret") else read(path)
        })
    }

    @Test
    fun cancellationAndFatalFailuresAreNotConvertedIntoResourceDefects() = runTest {
        val cancelled = CancellationException("test cancellation")
        assertSame(cancelled, assertFailsWith<CancellationException> { loadBundledCatalog { throw cancelled } })
        val fatal = object : Error("test fatal failure") {}
        assertSame(fatal, assertFailsWith<Error> { loadBundledCatalog { throw fatal } })
    }

    @Test
    fun bootstrapCopyIsAvailableWithoutAnyResourceReader() {
        assertEquals("Loading…", ResourceBootstrap.loading(UiLanguage.English))
        assertEquals("در حال بارگذاری…", ResourceBootstrap.loading(UiLanguage.Persian))
        assertEquals("SetWise could not load its text. Reopen the app to try again.", ResourceBootstrap.failure(UiLanguage.English))
        assertEquals("بارگذاری متن‌های ست‌وایز ممکن نشد. برای تلاش دوباره برنامه را باز کنید.", ResourceBootstrap.failure(UiLanguage.Persian))
        assertEquals("SetWise could not load its fonts. Reopen the app to try again.", ResourceBootstrap.fontFailure(UiLanguage.English))
        assertEquals("بارگذاری قلم‌های ست‌وایز ممکن نشد. برای تلاش دوباره برنامه را باز کنید.", ResourceBootstrap.fontFailure(UiLanguage.Persian))
    }

    @Test
    fun playerLabelsUseTheSelectedCatalogForEveryStateActionAndPlatform() = runTest {
        val catalog = fixture().catalog()
        for (language in UiLanguage.entries) {
            val labels = VideoPlayerLabels(catalog, language)
            val actions = mapOf(labels.title to UiText.VideoTitle, labels.simulation to UiText.VideoSimulation,
                labels.open to UiText.VideoOpen, labels.back to UiText.Back, labels.prepare to UiText.VideoPrepare,
                labels.ready to UiText.VideoReady, labels.advance to UiText.VideoAdvance,
                labels.simulateFailure to UiText.VideoSimulateFailure, labels.play to UiText.VideoPlay,
                labels.pause to UiText.VideoPause, labels.retry to UiText.Retry, labels.dispose to UiText.VideoDispose,
                labels.seek to UiText.VideoSeek, labels.light to UiText.Light, labels.dark to UiText.Dark,
                labels.system to UiText.System, labels.mediaDescription to UiText.VideoMediaDescription,
                labels.platformOpen to UiText.VideoPlatformOpen)
            for ((value, key) in actions) assertEquals(catalog.text(key, language), value)
            assertEquals(VideoPhase.entries.toSet(), labels.phases.keys)
            assertEquals(VideoFailure.entries.toSet(), labels.failures.keys)
            for (value in labels.phases.values + labels.failures.values) assertTrue(value.isNotBlank())
            assertEquals(catalog.text(UiText.VideoPaused, language), labels.phases.getValue(VideoPhase.Paused))
            assertEquals(catalog.text(UiText.VideoDenied, language), labels.failures.getValue(VideoFailure.PlaybackDenied))
            for (platform in VideoLabPlatform.entries) {
                val native = labels.forPlatform(platform)
                assertEquals(language, native.language)
                assertEquals(catalog.text(platform.title, language), native.title)
                assertEquals(catalog.text(platform.description, language), native.mediaDescription)
                assertEquals(labels.play, native.play)
            }
        }
        assertEquals("Play", VideoPlayerLabels(catalog, UiLanguage.English).play)
        assertEquals("پخش", VideoPlayerLabels(catalog, UiLanguage.Persian).play)
    }

    @Test
    fun playerPhrasesAreCompleteIsolatedAndDoNotUseStaticCopyBundles() = runTest {
        val catalog = fixture().ui("entries", "video.play", "fa", value = JsonPrimitive("پخش آزمایشی")).catalog()
        val english = VideoPlayerLabels(catalog, UiLanguage.English)
        val persian = VideoPlayerLabels(catalog, UiLanguage.Persian)
        assertEquals("پخش آزمایشی", persian.play)
        assertEquals("Language: \u2068English\u2069", english.languageChoice)
        assertEquals("زبان: \u2068فارسی\u2069", persian.languageChoice)
        assertEquals("Appearance: \u2068Dark\u2069", english.appearanceChoice(english.dark))
        assertEquals("ظاهر: \u2068روشن\u2069", persian.appearanceChoice(persian.light))
        assertEquals("\u2066123\u2069 / \u20661000\u2069 ms", english.position(123, 1_000))
        assertEquals("\u2066۱۲۳\u2069 / \u2066۱۰۰۰\u2069 میلی‌ثانیه", persian.position(123, 1_000))
        assertFailsWith<IllegalArgumentException> { english.position(-1, 0) }
        assertFailsWith<IllegalArgumentException> { persian.position(0, -1) }
    }

    companion object {
        private fun replace(json: String, path: List<String>, value: JsonElement?): String {
            fun visit(node: JsonElement, remaining: List<String>): JsonObject {
                val entries = node.jsonObject.toMutableMap()
                val key = remaining.first()
                if (remaining.size > 1) entries[key] = visit(entries.getValue(key), remaining.drop(1))
                else if (value == null) entries.remove(key) else entries[key] = value
                return JsonObject(entries)
            }
            return visit(Json.parseToJsonElement(json), path).toString()
        }
    }
}
