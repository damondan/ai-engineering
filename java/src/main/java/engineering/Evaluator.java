package engineering;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

final class Evaluator {
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    static JsonArray cases(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonArray();
    }

    // Presence checks mirror evaluate.py. Numbers can have wrong units,
    // keywords can be negated and Top-K membership says nothing about faithfulness.
    static Map<String, Boolean> checks(JsonObject test, TurnResult result) {
        var checks = new LinkedHashMap<String, Boolean>();
        String answer = result.answer();
        if (test.has("expected_prefix"))
            checks.put("prefix", answer.strip().startsWith(test.get("expected_prefix").getAsString()));
        if (test.has("expected_values")) {
            // Match Python's math.isclose with both absolute and relative
            // tolerance so floating-point rounding does not fail a match.
            var numbers = NUMBER.matcher(answer).results().map(m -> Double.parseDouble(m.group())).toList();
            checks.put("values", test.getAsJsonArray("expected_values").asList().stream().allMatch(value -> {
                double expected = value.getAsDouble();
                return numbers.stream().anyMatch(n -> Double.isFinite(n) && Math.abs(n - expected)
                        <= Math.max(1e-6, 1e-6 * Math.max(Math.abs(n), Math.abs(expected))));
            }));
        }
        if (test.has("expected_chunks"))
            checks.put("retrieval", test.getAsJsonArray("expected_chunks").asList().stream()
                    .allMatch(i -> result.retrievedIndices().contains(i.getAsInt())));
        if (test.has("expected_keywords"))
            checks.put("keywords", test.getAsJsonArray("expected_keywords").asList().stream()
                    .allMatch(k -> answer.toLowerCase(Locale.ROOT).contains(k.getAsString().toLowerCase(Locale.ROOT))));
        if (test.has("expected_tool_calls")) {
            // An empty execution list passes noneMatch, just as all([]) does
            // in Python. Only tool_count catches a skipped call. Neither
            // check establishes the correct arguments or execution order.
            checks.put("tool_count", result.executions().size() == test.get("expected_tool_calls").getAsInt());
            checks.put("tool_success", result.executions().stream().noneMatch(Execution::error));
        }
        return checks;
    }

    static void run(Path file, Agent agent) throws IOException, InterruptedException {
        var cases = cases(file);
        int passed = 0;
        // As in evaluate.py, one conversation spans the ordered cases.
        // memory_02 can use memory_01, and agent_01 can see the answer from
        // mcp_01 even though it must perform both multiplications again.
        for (var element : cases) {
            var test = element.getAsJsonObject();
            String input = test.get("input").getAsString();
            System.out.printf("%nEvaluating: %s%nInput: %s%n", test.get("id").getAsString(), input);
            var result = agent.ask(input);
            System.out.printf("Answer: %s%nRetrieved chunks: %s%n", result.answer(), result.retrievedIndices());
            var checks = checks(test, result);
            checks.forEach((key, ok) -> System.out.printf("  %s: %s%n", key, ok ? "PASS" : "FAIL"));
            if (test.has("expected_meaning"))
                System.out.println("  meaning: MANUAL REVIEW REQUIRED\n  Expected: " + test.get("expected_meaning").getAsString());
            // Manual judgments stay outside the score. A weak acknowledgment
            // can pass the automated checks for memory_01.
            if (!checks.containsValue(false)) passed++;
        }
        System.out.printf("%n--- Evaluation Summary ---%nTotal cases: %d%nDeterministic passes: %d%nDeterministic failures: %d%n",
                cases.size(), passed, cases.size() - passed);
    }
}
