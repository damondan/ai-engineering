package engineering;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

final class Conversation {
    private static final Pattern SLOT = Pattern.compile("\\{(context|question)\\}");
    private final String template;

    Conversation(Path promptFile) throws IOException {
        template = Files.readString(promptFile).replace("\r\n", "\n").stripTrailing();
    }

    // ICL — System instructions and example user/assistant pairs establish
    // the desired format before real history begins. Neither ICL nor RAG
    // changes model weights.
    private final List<JsonObject> history = new ArrayList<>(List.of(
            message("system", "You are a technical assistant. Explain concepts accurately and concisely. "
                    + "Follow the format demonstrated in the examples."),
            message("user", "Spark plug"),
            message("assistant", "Function: Ignites the fuel-air mixture."),
            message("user", "Flywheel"),
            message("assistant", "Function: Stores rotational energy.")));

    static JsonObject message(String role, String content) {
        var message = new JsonObject();
        message.addProperty("role", role);
        message.addProperty("content", content);
        return message;
    }

    List<JsonObject> request(String question, List<DocumentIndex.Chunk> chunks) {
        // RAG — Preserve relevance order. Instructions encourage grounding
        // and tool use but cannot enforce either behavior.
        String context = chunks.stream().map(DocumentIndex.Chunk::text).collect(Collectors.joining("\n\n"));
        // Expand only template slots. Treat document and user text as literal data.
        String prompt = SLOT.matcher(template).replaceAll(match ->
                java.util.regex.Matcher.quoteReplacement(match.group(1).equals("context") ? context : question));
        var temporary = new ArrayList<>(history);
        temporary.add(message("user", prompt));
        return temporary;
    }

    void remember(String question, String answer) {
        // Tool traffic and retrieved paragraphs expire at the end of a turn.
        history.add(message("user", question));
        history.add(message("assistant", answer));
    }
}
