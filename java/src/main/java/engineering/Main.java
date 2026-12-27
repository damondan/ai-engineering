package engineering;

import java.io.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Path;
import reactor.core.scheduler.Schedulers;

public final class Main {
    public static void main(String[] args) throws Exception {
        // CORE JAVA — TERMINAL INPUT HANDLING
        // Disable bracketed paste mode to prevent unwanted
        // terminal escape sequences from entering user input.
        System.out.print("\u001B[?2004l");
        System.out.flush();
        // Study path alongside python/main.py: main() prepares the session,
        // interact() corresponds to conversation(), and Agent.ask handles one
        // question for either the terminal or the ordered evaluation cases.
        var config = AppConfig.baseline();
        // Maven loads Main from java/target/classes. Resolve shared files
        // relative to that directory so the launch directory can vary.
        var shared = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .resolve("../../../shared").normalize();
        System.out.println("LLM model: " + config.model());
        // Build the index and discover tools once per run. Try-with-resources
        // closes the MCP session and HTTP client even if a turn fails.
        try (var http = HttpClient.newHttpClient()) {
            var model = new Ollama(config, http, URI.create("http://127.0.0.1:11434"));
            var index = DocumentIndex.load(shared.resolve("engine_manual.txt"), model);
            try (var tools = McpTools.connect(config.mcpEndpoint())) {
                var agent = new Agent(config, model, index, tools, new Conversation(shared.resolve("prompt.txt")));
                if (args.length > 0 && args[0].equals("evaluate"))
                    Evaluator.run(shared.resolve("evaluation.json"), agent);
                else interact(agent);
            }
        } finally {
            // The MCP client leaves Reactor's shared workers running. Only the
            // standalone CLI should stop them, after all clients have closed.
            Schedulers.shutdownNow();
        }
    }

    private static void interact(Agent agent) throws IOException, InterruptedException {
        var input = new BufferedReader(new InputStreamReader(System.in));
        while (true) {
            System.out.print("You: ");
            String question = input.readLine();
            if (question == null || question.strip().equalsIgnoreCase("exit")) return;
            if (!question.isBlank()) System.out.println("AI: " + agent.ask(question).answer());
        }
    }
}
