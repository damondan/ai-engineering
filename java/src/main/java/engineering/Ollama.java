package engineering;

import com.google.gson.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.util.*;

// Only the two inference operations cross this boundary. Tests can supply
// known vectors and assistant messages without running a model.
interface Model {
    double[][] embed(Object input) throws IOException, InterruptedException;
    JsonObject chat(List<JsonObject> messages, List<JsonObject> tools)
            throws IOException, InterruptedException;
}

record Ollama(AppConfig config, HttpClient http, URI base) implements Model {
    private static final Gson JSON = new Gson();

    // OLLAMA API — One batch for the document, one string per query.
    // Both must use the same embedding space for cosine scores to mean anything.
    public double[][] embed(Object input) throws IOException, InterruptedException {
        var response = post("/api/embed", Map.of("model", config.embeddingModel(), "input", input));
        return JSON.fromJson(response.get("embeddings"), double[][].class);
    }

    public JsonObject chat(List<JsonObject> messages, List<JsonObject> tools)
            throws IOException, InterruptedException {
        // A single non-streaming response retains the whole assistant message,
        // including any native tool calls required on the next iteration.
        return post("/api/chat", Map.of("model", config.model(), "stream", false,
                "messages", messages, "tools", tools,
                "options", Map.of("temperature", config.temperature()))).getAsJsonObject("message");
    }

    private JsonObject post(String path, Object body) throws IOException, InterruptedException {
        // Python's ollama SDK handles this exchange. Java uses Gson for JSON
        // and the JDK HTTP client to send each request to the local service.
        var request = HttpRequest.newBuilder(base.resolve(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.toJson(body))).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200)
            throw new IOException(path + " HTTP " + response.statusCode() + ": " + response.body());
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }
}
