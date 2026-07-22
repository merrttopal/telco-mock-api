package com.merrt.api.common.dynamic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal in-house template engine for the V2 dynamic mock layer.
 *
 * <h3>Placeholder grammar</h3>
 * <pre>
 *   {{path.to.field}}                  - lookup path in bindings
 *   {{path|defaultValue}}              - lookup with fallback when missing
 *   {{__uuid}}                         - newly generated UUID
 *   {{__now}}                          - current ISO-8601 offset datetime
 *   {{__today}}                        - current date (yyyy-MM-dd)
 *   {{__future:30d}}                   - now + N days (also h for hours, m for minutes)
 *   {{__past:7d}}                      - now - N days
 *   {{__random:1000-9999}}             - random integer in inclusive range
 * </pre>
 *
 * <h3>Semantics</h3>
 * <ul>
 *   <li>The engine walks the JSON tree and replaces placeholders <i>in place</i> on
 *       a deep copy of the template, leaving the source untouched.</li>
 *   <li>When a placeholder consumes the whole field value (e.g. {@code "id": "{{__uuid}}"}),
 *       the substitution can change the node type — for instance, {@code "{{quantity}}"}
 *       resolves to an integer node if the binding is numeric.</li>
 *   <li>Placeholders embedded in larger strings (e.g. {@code "Hello {{name}}"}) always
 *       yield a string node with the substitution.</li>
 * </ul>
 *
 * <p>The engine is intentionally tiny, dependency-free, native-image safe
 * (no reflection beyond Jackson), and side-effect free.</p>
 */
@Component
public class TemplateEngine {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([^}]+?)\\s*}}");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final ObjectMapper objectMapper;

    public TemplateEngine(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Render the given template JSON, substituting placeholders from {@code bindings}.
     *
     * @param template source JSON (not mutated)
     * @param bindings field map; entries with {@code null} values are treated as absent
     * @return a new JsonNode with placeholders resolved
     */
    public JsonNode render(JsonNode template, Map<String, Object> bindings) {
        Map<String, Object> safe = bindings == null ? new HashMap<>() : bindings;
        JsonNode copy = template.deepCopy();
        // Per-render memoization so the same builtin expression (e.g. {{__uuid}})
        // returns the same value each time it appears in this template.
        Map<String, Object> builtinCache = new HashMap<>();
        return walk(copy, safe, builtinCache);
    }

    /** Convenience: render starting from a Jackson tree representation of any pojo. */
    public JsonNode render(JsonNode template, Object source) {
        Map<String, Object> bindings = source == null
                ? new HashMap<>()
                : objectMapper.convertValue(source, new com.fasterxml.jackson.core.type.TypeReference<>() {});
        return render(template, bindings);
    }


    private JsonNode walk(JsonNode node, Map<String, Object> bindings, Map<String, Object> builtinCache) {
        if (node == null || node.isNull()) {
            return node;
        }
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            java.util.List<String> fieldNames = new java.util.ArrayList<>();
            obj.fieldNames().forEachRemaining(fieldNames::add);
            for (String name : fieldNames) {
                JsonNode child = obj.get(name);
                JsonNode replaced = walk(child, bindings, builtinCache);
                if (replaced != child) {
                    obj.set(name, replaced);
                }
            }
            return obj;
        }
        if (node.isArray()) {
            ArrayNode arr = (ArrayNode) node;
            for (int i = 0; i < arr.size(); i++) {
                JsonNode child = arr.get(i);
                JsonNode replaced = walk(child, bindings, builtinCache);
                if (replaced != child) {
                    arr.set(i, replaced);
                }
            }
            return arr;
        }
        if (node.isTextual()) {
            return substitute(node.asText(), bindings, builtinCache);
        }
        return node;
    }

    /**
     * Substitute placeholders inside a textual node. Returns a new node:
     * - the original text node (no placeholders)
     * - a TextNode with inline substitutions (mixed text + placeholders)
     * - a typed node (numeric, boolean, null, object, array) when the
     *   placeholder consumes the entire string and the binding is non-string
     */
    private JsonNode substitute(String text, Map<String, Object> bindings, Map<String, Object> builtinCache) {
        Matcher matcher = PLACEHOLDER.matcher(text);
        if (!matcher.find()) {
            return TextNode.valueOf(text);
        }
        matcher.reset();

        // Whole-string placeholder shortcut: preserve the original value type
        Matcher whole = PLACEHOLDER.matcher(text);
        if (whole.matches()) {
            Object value = resolve(whole.group(1), bindings, builtinCache);
            return value == null ? NullNode.getInstance() : objectMapper.valueToTree(value);
        }

        // Mixed text + placeholders -> always a string output
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (matcher.find()) {
            out.append(text, last, matcher.start());
            Object value = resolve(matcher.group(1), bindings, builtinCache);
            out.append(value == null ? "" : value.toString());
            last = matcher.end();
        }
        out.append(text, last, text.length());
        return TextNode.valueOf(out.toString());
    }

    /** Resolve a placeholder expression. */
    private Object resolve(String expression, Map<String, Object> bindings, Map<String, Object> builtinCache) {
        // Split path|default
        String path = expression;
        String defaultValue = null;
        int pipe = expression.indexOf('|');
        if (pipe >= 0) {
            path = expression.substring(0, pipe).trim();
            defaultValue = expression.substring(pipe + 1).trim();
        }

        Object resolved = path.startsWith("__")
                ? resolveBuiltin(path, builtinCache)
                : resolvePath(path, bindings);

        if (resolved == null || (resolved instanceof String s && s.isEmpty())) {
            if (defaultValue == null || defaultValue.isEmpty()) {
                return null;
            }
            // Default values starting with "__" trigger the builtin generator
            if (defaultValue.startsWith("__")) {
                return resolveBuiltin(defaultValue, builtinCache);
            }
            return defaultValue;
        }
        return resolved;
    }

    /** Handle {@code __uuid}, {@code __now}, {@code __today}, {@code __future:30d}, etc.
     *  Memoised within a single render — repeated occurrences of the same builtin
     *  expression yield the same value (so {@code id} and {@code href} stay aligned). */
    private Object resolveBuiltin(String token, Map<String, Object> cache) {
        if (cache != null && cache.containsKey(token)) {
            return cache.get(token);
        }
        Object value = computeBuiltin(token);
        if (cache != null && value != null) {
            cache.put(token, value);
        }
        return value;
    }

    private Object computeBuiltin(String token) {
        if ("__uuid".equals(token)) return UUID.randomUUID().toString();
        if ("__now".equals(token)) return ISO.format(OffsetDateTime.now());
        if ("__today".equals(token)) return DATE.format(OffsetDateTime.now().toLocalDate());

        if (token.startsWith("__future:") || token.startsWith("__past:")) {
            boolean past = token.startsWith("__past:");
            String suffix = token.substring(token.indexOf(':') + 1).trim();
            OffsetDateTime base = OffsetDateTime.now();
            long amount = parseLeadingLong(suffix);
            String unit = suffix.replaceAll("\\d+", "").trim();
            OffsetDateTime computed = switch (unit) {
                case "m", "min", "minutes" -> past ? base.minusMinutes(amount) : base.plusMinutes(amount);
                case "h", "hours" -> past ? base.minusHours(amount) : base.plusHours(amount);
                case "d", "days", "" -> past ? base.minusDays(amount) : base.plusDays(amount);
                case "w", "weeks" -> past ? base.minusWeeks(amount) : base.plusWeeks(amount);
                case "M", "months" -> past ? base.minusMonths(amount) : base.plusMonths(amount);
                case "y", "years" -> past ? base.minusYears(amount) : base.plusYears(amount);
                default -> base;
            };
            return ISO.format(computed);
        }

        if (token.startsWith("__random:")) {
            String range = token.substring(9);
            int dash = range.indexOf('-');
            if (dash > 0) {
                try {
                    long lo = Long.parseLong(range.substring(0, dash).trim());
                    long hi = Long.parseLong(range.substring(dash + 1).trim());
                    return lo + (long) (Math.random() * (hi - lo + 1));
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
            return null;
        }
        return null;
    }

    /** Resolve a dotted path like {@code customer.profile.email} or {@code items[0].id}. */
    @SuppressWarnings("unchecked")
    private Object resolvePath(String path, Map<String, Object> bindings) {
        Object cursor = bindings;
        for (String segment : path.split("\\.")) {
            if (cursor == null) return null;
            int br = segment.indexOf('[');
            if (br > 0) {
                String field = segment.substring(0, br);
                int idx = Integer.parseInt(segment.substring(br + 1, segment.indexOf(']')));
                cursor = step(cursor, field);
                if (cursor instanceof java.util.List<?> list) {
                    cursor = idx < list.size() ? list.get(idx) : null;
                }
            } else {
                cursor = step(cursor, segment);
            }
        }
        return cursor;
    }

    private Object step(Object cursor, String field) {
        if (cursor instanceof Map<?, ?> map) {
            return map.get(field);
        }
        if (cursor instanceof JsonNode jn) {
            JsonNode child = jn.get(field);
            return child == null || child.isNull() ? null : objectMapper.convertValue(child, Object.class);
        }
        return null;
    }

    private long parseLeadingLong(String s) {
        StringBuilder digits = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (Character.isDigit(c)) digits.append(c);
            else break;
        }
        return digits.isEmpty() ? 0 : Long.parseLong(digits.toString());
    }

    // Local Iterator alias to keep the walk method readable above
    private interface Iterator extends java.util.Iterator<String> {}
}
