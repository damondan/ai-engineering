package engineering;

import java.io.IOException;
import java.util.*;

record TurnResult(String answer, List<Integer> retrievedIndices, List<Execution> executions) {}

record Agent(AppConfig config, Model model, DocumentIndex index, Tools tools, Conversation memory) {
    TurnResult ask(String question) throws IOException, InterruptedException {
        var chunks = index.retrieve(model.embed(question)[0], config.topK());
        var messages = memory.request(question, chunks);
        var executions = new ArrayList<Execution>();
        String answer = "Agent reached its maximum iteration limit.";

        // Bound inference rounds, not individual calls. A single assistant
        // message can request several operations before the next inference.
        for (int i = 1; i <= config.maxAgentIterations(); i++) {
            System.out.println("Agent iteration: " + i);
            var reply = model.chat(messages, tools.schemas());
            var calls = reply.get("tool_calls");
            if (calls == null || calls.isJsonNull() || calls.getAsJsonArray().isEmpty()) {
                answer = reply.get("content").getAsString();
                break;
            }
            messages.add(reply);
            for (var call : calls.getAsJsonArray()) {
                System.out.println("Tool call: " + call);
                var function = call.getAsJsonObject().getAsJsonObject("function");
                String name = function.get("name").getAsString();
                var execution = tools.invoke(name, function.getAsJsonObject("arguments"));
                // Unknown requests yield feedback but count as zero executions.
                String content = "Error: unknown MCP tool " + name;
                if (execution.isPresent()) {
                    executions.add(execution.get());
                    content = execution.get().result();
                    System.out.println("MCP tool execution result: " + content);
                }
                // The tool role supplies evidence for the model's next decision.
                var feedback = Conversation.message("tool", content);
                feedback.addProperty("tool_name", name);
                messages.add(feedback);
            }
        }
        memory.remember(question, answer);
        return new TurnResult(answer, chunks.stream().map(DocumentIndex.Chunk::index).toList(),
                List.copyOf(executions));
    }
}
