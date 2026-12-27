package engineering;

import java.io.IOException;
import java.util.*;

// Like Python's TurnResult dataclass, this record lets the evaluator inspect
// what was retrieved and executed independently of the model's final wording.
record TurnResult(String answer, List<Integer> retrievedIndices, List<Execution> executions) {}

record Agent(AppConfig config, Model model, DocumentIndex index, Tools tools, Conversation memory) {
    TurnResult ask(String question) throws IOException, InterruptedException {
        // QUERY EMBEDDING AND RETRIEVAL — Ollama returns a batch even for
        // one question. Only the current input determines the Top-K chunks.
        // Conversation.request adds history later, when building chat messages.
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
            // A direct answer ends the loop even when the prompt requested
            // multiplication. Evaluator.checks detects missing executions.
            if (calls == null || calls.isJsonNull() || calls.getAsJsonArray().isEmpty()) {
                answer = reply.get("content").getAsString();
                break;
            }
            // Keep the assistant's request before its tool results so the
            // next inference can see which operation produced each result.
            messages.add(reply);
            for (var call : calls.getAsJsonArray()) {
                System.out.println("Tool call: " + call);
                var function = call.getAsJsonObject().getAsJsonObject("function");
                String name = function.get("name").getAsString();
                // The model proposes arguments. McpTools invokes the server.
                // In agent_01 the model can use 8.45 from the first call to
                // request multiply(8.45, 7) on the next inference.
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
