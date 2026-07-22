package com.merrt.api.common.dynamic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Nested;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression tests for the {@link TemplateEngine} — the heart of the V2 echo layer.
 */
class TemplateEngineTest {

    private ObjectMapper mapper;
    private TemplateEngine engine;

    @BeforeEach
    void setup() {
        mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        engine = new TemplateEngine(mapper);
    }

    private JsonNode parse(String json) {
        try {
            return mapper.readTree(json);
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
    }

    // -------------------- field echo --------------------

    @Test
    @DisplayName("Replaces a whole-string placeholder with the binding value")
    void simpleEcho() {
        JsonNode tpl = parse("{ \"name\": \"{{customerName}}\" }");
        JsonNode out = engine.render(tpl, Map.of("customerName", "Alice"));
        assertThat(out.get("name").asText()).isEqualTo("Alice");
    }

    @Test
    @DisplayName("Inline substitution preserves surrounding text")
    void inlineEcho() {
        JsonNode tpl = parse("{ \"greeting\": \"Hello, {{firstName}}!\" }");
        JsonNode out = engine.render(tpl, Map.of("firstName", "Bob"));
        assertThat(out.get("greeting").asText()).isEqualTo("Hello, Bob!");
    }

    @Test
    @DisplayName("Whole-string placeholder preserves numeric type")
    void numericEcho() {
        JsonNode tpl = parse("{ \"amount\": \"{{value}}\" }");
        JsonNode out = engine.render(tpl, Map.of("value", 1234));
        assertThat(out.get("amount").isNumber()).isTrue();
        assertThat(out.get("amount").asInt()).isEqualTo(1234);
    }

    @Test
    @DisplayName("Whole-string placeholder preserves boolean type")
    void booleanEcho() {
        JsonNode tpl = parse("{ \"flag\": \"{{enabled}}\" }");
        JsonNode out = engine.render(tpl, Map.of("enabled", true));
        assertThat(out.get("flag").isBoolean()).isTrue();
        assertThat(out.get("flag").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("Missing binding without default returns null")
    void missingBindingProducesNull() {
        JsonNode tpl = parse("{ \"x\": \"{{missing}}\" }");
        JsonNode out = engine.render(tpl, Map.of());
        assertThat(out.get("x").isNull()).isTrue();
    }

    @Test
    @DisplayName("Missing binding uses literal default after pipe")
    void literalDefault() {
        JsonNode tpl = parse("{ \"x\": \"{{missing|fallback-value}}\" }");
        JsonNode out = engine.render(tpl, Map.of());
        assertThat(out.get("x").asText()).isEqualTo("fallback-value");
    }

    @Test
    @DisplayName("Missing binding triggers __builtin default")
    void builtinDefaultUuid() {
        JsonNode tpl = parse("{ \"id\": \"{{missing|__uuid}}\" }");
        JsonNode out = engine.render(tpl, Map.of());
        assertThat(out.get("id").asText()).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    // -------------------- builtins --------------------

    @Test
    @DisplayName("__uuid generates a UUID v4")
    void uuidBuiltin() {
        JsonNode tpl = parse("{ \"id\": \"{{__uuid}}\" }");
        JsonNode out = engine.render(tpl, Map.of());
        assertThat(out.get("id").asText()).matches("[0-9a-f-]{36}");
    }

    @Test
    @DisplayName("__now produces a parseable ISO-8601 offset date-time")
    void nowBuiltin() {
        JsonNode tpl = parse("{ \"ts\": \"{{__now}}\" }");
        JsonNode out = engine.render(tpl, Map.of());
        OffsetDateTime parsed = OffsetDateTime.parse(out.get("ts").asText());
        assertThat(parsed).isCloseTo(OffsetDateTime.now(),
                org.assertj.core.api.Assertions.within(5, java.time.temporal.ChronoUnit.SECONDS));
    }

    @Test
    @DisplayName("__today produces a yyyy-MM-dd local date")
    void todayBuiltin() {
        JsonNode tpl = parse("{ \"d\": \"{{__today}}\" }");
        JsonNode out = engine.render(tpl, Map.of());
        assertThat(out.get("d").asText()).matches("\\d{4}-\\d{2}-\\d{2}");
    }

    @Test
    @DisplayName("__future:30d returns a timestamp ~30 days ahead")
    void futureBuiltin() {
        JsonNode tpl = parse("{ \"d\": \"{{__future:30d}}\" }");
        JsonNode out = engine.render(tpl, Map.of());
        OffsetDateTime parsed = OffsetDateTime.parse(out.get("d").asText());
        OffsetDateTime expected = OffsetDateTime.now().plusDays(30);
        long diffSeconds = java.time.Duration.between(parsed, expected).abs().getSeconds();
        assertThat(diffSeconds).isLessThan(10);
    }

    @Test
    @DisplayName("__past:7d returns a timestamp ~7 days behind")
    void pastBuiltin() {
        JsonNode tpl = parse("{ \"d\": \"{{__past:7d}}\" }");
        JsonNode out = engine.render(tpl, Map.of());
        OffsetDateTime parsed = OffsetDateTime.parse(out.get("d").asText());
        OffsetDateTime expected = OffsetDateTime.now().minusDays(7);
        long diffSeconds = java.time.Duration.between(parsed, expected).abs().getSeconds();
        assertThat(diffSeconds).isLessThan(10);
    }

    @Test
    @DisplayName("__random:N-M yields a value inside the inclusive range")
    void randomBuiltin() {
        JsonNode tpl = parse("{ \"r\": \"{{__random:100-200}}\" }");
        for (int i = 0; i < 50; i++) {
            JsonNode out = engine.render(tpl, Map.of());
            long value = out.get("r").asLong();
            assertThat(value).isBetween(100L, 200L);
        }
    }

    // -------------------- nested paths --------------------

    @Nested
    class PathResolution {

        @Test
        @DisplayName("Dotted paths walk nested maps")
        void dottedPath() {
            JsonNode tpl = parse("{ \"email\": \"{{customer.profile.email}}\" }");
            JsonNode out = engine.render(tpl, Map.of(
                    "customer", Map.of("profile", Map.of("email", "a@b.c"))));
            assertThat(out.get("email").asText()).isEqualTo("a@b.c");
        }

        @Test
        @DisplayName("Bracket indices read array elements")
        void arrayIndex() {
            JsonNode tpl = parse("{ \"first\": \"{{items[0].id}}\" }");
            JsonNode out = engine.render(tpl, Map.of(
                    "items", List.of(Map.of("id", "X"), Map.of("id", "Y"))));
            assertThat(out.get("first").asText()).isEqualTo("X");
        }

        @Test
        @DisplayName("Out-of-bounds array index resolves to null")
        void arrayOutOfBounds() {
            JsonNode tpl = parse("{ \"x\": \"{{items[99].id}}\" }");
            JsonNode out = engine.render(tpl, Map.of("items", List.of(Map.of("id", "X"))));
            assertThat(out.get("x").isNull()).isTrue();
        }
    }

    // -------------------- tree traversal --------------------

    @Test
    @DisplayName("Recursively walks nested objects and arrays")
    void recursiveWalk() {
        JsonNode tpl = parse("""
                {
                  "id": "{{__uuid}}",
                  "items": [
                    { "name": "{{name1}}" },
                    { "name": "{{name2}}" }
                  ],
                  "child": { "label": "{{label}}" }
                }
                """);
        JsonNode out = engine.render(tpl, Map.of(
                "name1", "first", "name2", "second", "label", "hello"));
        assertThat(out.get("items").get(0).get("name").asText()).isEqualTo("first");
        assertThat(out.get("items").get(1).get("name").asText()).isEqualTo("second");
        assertThat(out.get("child").get("label").asText()).isEqualTo("hello");
        assertThat(out.get("id").asText()).matches("[0-9a-f-]{36}");
    }

    @Test
    @DisplayName("The original template is never mutated")
    void originalIsImmutable() {
        JsonNode tpl = parse("{ \"name\": \"{{customerName}}\" }");
        engine.render(tpl, Map.of("customerName", "Alice"));
        assertThat(tpl.get("name").asText()).isEqualTo("{{customerName}}");
    }

    @Test
    @DisplayName("Renders from a POJO source via convertValue")
    void renderFromPojo() {
        record Person(String name, int age) {}
        JsonNode tpl = parse("{ \"who\": \"{{name}}\", \"years\": \"{{age}}\" }");
        JsonNode out = engine.render(tpl, new Person("Carol", 42));
        assertThat(out.get("who").asText()).isEqualTo("Carol");
        assertThat(out.get("years").asInt()).isEqualTo(42);
    }

    @Test
    @DisplayName("Empty bindings map is accepted")
    void emptyBindings() {
        JsonNode tpl = parse("{ \"id\": \"{{__uuid}}\", \"name\": \"{{missing|default}}\" }");
        JsonNode out = engine.render(tpl, Map.of());
        assertThat(out.get("id").asText()).matches("[0-9a-f-]{36}");
        assertThat(out.get("name").asText()).isEqualTo("default");
    }

    @Test
    @DisplayName("Non-textual fields pass through unchanged")
    void numericFieldUntouched() {
        JsonNode tpl = parse("{ \"static\": 42, \"echo\": \"{{value}}\" }");
        JsonNode out = engine.render(tpl, Map.of("value", "x"));
        assertThat(out.get("static").asInt()).isEqualTo(42);
        assertThat(out.get("echo").asText()).isEqualTo("x");
    }

    @Test
    @DisplayName("Null binding values fall back to default")
    void nullBindingTriggersDefault() {
        JsonNode tpl = parse("{ \"x\": \"{{nullable|fallback}}\" }");
        java.util.HashMap<String, Object> bindings = new java.util.HashMap<>();
        bindings.put("nullable", null);
        JsonNode out = engine.render(tpl, bindings);
        assertThat(out.get("x").asText()).isEqualTo("fallback");
    }

    @Test
    @DisplayName("Empty string binding falls back to default")
    void emptyStringTriggersDefault() {
        JsonNode tpl = parse("{ \"x\": \"{{empty|fallback}}\" }");
        JsonNode out = engine.render(tpl, Map.of("empty", ""));
        assertThat(out.get("x").asText()).isEqualTo("fallback");
    }

    // -------------------- builtin memoization --------------------

    @Test
    @DisplayName("Repeated {{__uuid}} in same render yields the same UUID (memoised)")
    void uuidMemoised() {
        JsonNode tpl = parse("""
                {
                  "id": "{{__uuid}}",
                  "href": "/resource/{{__uuid}}",
                  "another": "{{__uuid}}"
                }
                """);
        JsonNode out = engine.render(tpl, Map.of());
        String idValue = out.get("id").asText();
        assertThat(out.get("href").asText()).isEqualTo("/resource/" + idValue);
        assertThat(out.get("another").asText()).isEqualTo(idValue);
    }

    @Test
    @DisplayName("Repeated {{__random:N-M}} in same render yields the same number")
    void randomMemoised() {
        JsonNode tpl = parse("""
                {
                  "id": "cust-{{__random:100000-999999}}",
                  "href": "/customer/cust-{{__random:100000-999999}}"
                }
                """);
        JsonNode out = engine.render(tpl, Map.of());
        String idSuffix = out.get("id").asText().substring("cust-".length());
        String hrefSuffix = out.get("href").asText().substring("/customer/cust-".length());
        assertThat(hrefSuffix).isEqualTo(idSuffix);
    }

    @Test
    @DisplayName("Memoization is scoped to a single render — separate renders yield different builtin values")
    void memoisationIsPerRender() {
        JsonNode tpl = parse("{ \"v\": \"{{__uuid}}\" }");
        String first = engine.render(tpl, Map.of()).get("v").asText();
        String second = engine.render(tpl, Map.of()).get("v").asText();
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    @DisplayName("Memoisation works for builtin defaults too")
    void defaultBuiltinMemoised() {
        JsonNode tpl = parse("""
                { "id": "{{missing|__uuid}}", "href": "/r/{{missing|__uuid}}" }
                """);
        JsonNode out = engine.render(tpl, Map.of());
        String id = out.get("id").asText();
        assertThat(out.get("href").asText()).isEqualTo("/r/" + id);
    }
}
