package engineering;

import com.google.gson.*;
import io.modelcontextprotocol.spec.McpSchema.*;
import java.nio.file.Path;
import java.util.*;

public final class PipelineTest {
    private static final AppConfig CONFIG = AppConfig.baseline();

    // Script only the external boundaries. Production code owns the ranking,
    // message history, iteration loop and checks, even in these offline tests.
    private static final class Script implements Model, Tools {
        final Queue<JsonObject> replies = new ArrayDeque<>();
        final List<List<JsonObject>> requests = new ArrayList<>();
        final Queue<Double> results = new ArrayDeque<>(List.of(8.45, 8.45, 59.15));

        public double[][] embed(Object input) {
            if (input instanceof String) return new double[][]{{1, 0}};
            assert ((List<?>) input).size() == 6;
            return new double[][]{{2,0}, {0,1}, {-1,0}, {1,1}, {1,1}, {0,-1}};
        }

        public List<JsonObject> schemas() {
            var tool = Tool.builder("multiply", Map.of("type", "object")).build();
            return List.of(McpTools.schema(tool));
        }

        public JsonObject chat(List<JsonObject> messages, List<JsonObject> tools) {
            assert tools.getFirst().getAsJsonObject("function").getAsJsonObject("parameters")
                    .get("type").getAsString().equals("object");
            requests.add(List.copyOf(messages));
            return replies.remove();
        }

        public Optional<Execution> invoke(String name, JsonObject args) {
            if (!name.equals("multiply")) return Optional.empty();
            var result = new CallToolResult(List.of(), false, Map.of("result", results.remove()), null);
            return Optional.of(McpTools.execution(name, args, result));
        }

        void call(String name, double a, double b) {
            replies.add(JsonParser.parseString("""
                    {"role":"assistant","content":"","tool_calls":[{"function":{
                    "name":"%s","arguments":{"a":%s,"b":%s}}}]}""".formatted(name, a, b)).getAsJsonObject());
        }
    }

    @org.junit.jupiter.api.Test
    void sendsIntroductionWithFollowUp() throws Exception {
        var script = new Script();
        var index = DocumentIndex.load(Path.of("../shared/engine_manual.txt"), script);
        var agent = new Agent(CONFIG, script, index, script, new Conversation(Path.of("../shared/prompt.txt")));
        // Simulate the reported refusal. The original user fact must survive it.
        String refusal = "The context does not contain the answer.";
        script.replies.add(Conversation.message("assistant", refusal));
        script.replies.add(Conversation.message("assistant", refusal));
        agent.ask("My name is Damon.");
        agent.ask("What is my name ?");
        var request = script.requests.getLast();
        assert request.get(request.size() - 3).equals(Conversation.message("user", "My name is Damon."));
        assert request.get(request.size() - 2).equals(Conversation.message("assistant", refusal));
        assert request.getLast().get("content").getAsString().endsWith("What is my name ?");
    }

    @org.junit.jupiter.api.Test
    void exercisesOfflinePipeline() throws Exception {
        var script = new Script();
        var index = DocumentIndex.load(Path.of("../shared/engine_manual.txt"), script);
        assert index.retrieve(new double[]{1,0}, 3).stream().map(DocumentIndex.Chunk::index)
                .toList().equals(List.of(0,3,4));
        assert DocumentIndex.cosine(new double[]{1}, new double[]{-2}) == -1;
        for (double[] bad : List.of(new double[]{0}, new double[]{1,2})) {
            try {
                DocumentIndex.cosine(new double[]{1}, bad);
                throw new AssertionError("Invalid vector accepted");
            } catch (IllegalArgumentException expected) { }
        }
        var agent = new Agent(CONFIG, script, index, script, new Conversation(Path.of("../shared/prompt.txt")));
        var cases = Evaluator.cases(Path.of("../shared/evaluation.json"));
        assert cases.size() == 8;
        for (int i : List.of(6,7)) {
            var test = cases.get(i).getAsJsonObject();
            script.call("multiply", 0.65, 13);
            if (i == 7) script.call("multiply", 8.45, 7);
            script.replies.add(Conversation.message("assistant", i == 6 ? "8.45 liters" : "59.15 liters"));
            var turn = agent.ask(test.get("input").getAsString());
            assert !Evaluator.checks(test, turn).containsValue(false);
            assert turn.executions().getLast().arguments().get("b").getAsInt() == (i == 6 ? 13 : 7);
        }
        var first = script.requests.getFirst();
        assert first.size() == 6;
        assert first.getLast().get("content").getAsString().contains("Document context:\nThe XR-400 engine");
        var second = script.requests.get(2);
        assert second.size() == 8;
        assert second.get(5).get("content").getAsString().equals(cases.get(6).getAsJsonObject().get("input").getAsString());
        assert second.get(6).equals(Conversation.message("assistant", "8.45 liters"));
        var feedback = script.requests.getLast().getLast();
        assert feedback.get("role").getAsString().equals("tool");
        assert feedback.get("content").getAsString().contains("59.15");
        for (int i = 0; i < 5; i++) script.call("unknown", 1, 2);
        var limit = agent.ask("loop");
        assert limit.executions().isEmpty() && script.replies.isEmpty();
        assert limit.answer().equals("Agent reached its maximum iteration limit.");
        var failure = McpTools.execution("multiply", new JsonObject(),
                new CallToolResult(List.of(new TextContent("bad")), true, null, null));
        var failed = Evaluator.checks(cases.get(6).getAsJsonObject(),
                new TurnResult("8.450001", List.of(1), List.of(failure)));
        assert failed.get("values") && !failed.get("retrieval") && !failed.get("tool_success");
        assert Evaluator.checks(cases.get(3).getAsJsonObject(), limit).size() == 2;
        assert Evaluator.checks(cases.get(5).getAsJsonObject(),
                new TurnResult("GOVERNOR", List.of(), List.of())).get("keywords");
        System.out.println("Offline pipeline checks passed");
        McpTools.clientFor(CONFIG.mcpEndpoint()).close();
        System.out.println("MCP client construction passed");
    }
}
