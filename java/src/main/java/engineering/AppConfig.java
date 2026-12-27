package engineering;

import java.net.URI;

// CORE JAVA — A record passes immutable settings to components without global state.
record AppConfig(String model, String embeddingModel, URI mcpEndpoint,
                 int temperature, int topK, int maxAgentIterations) {
    static AppConfig baseline() {
        //String model = "qwen3.5:9b";
        String modelUncensored = "deepseek-qwen-uncensored:latest";
        // Mirror python/main.py. Top-K limits retrieved paragraphs, while the
        // iteration limit counts inference requests, including the first one.
        return new AppConfig(modelUncensored, "nomic-embed-text:latest",
                URI.create("http://127.0.0.1:8000/mcp"), 0, 2, 5);
    }
}
