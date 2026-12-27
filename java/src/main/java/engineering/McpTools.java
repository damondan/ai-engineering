package engineering;

import com.google.gson.*;
import io.modelcontextprotocol.client.*;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.*;
import java.net.URI;
import java.util.*;
import java.util.stream.Collectors;

interface Tools {
    List<JsonObject> schemas();
    Optional<Execution> invoke(String name, JsonObject arguments);
}

record Execution(String name, JsonObject arguments, String result, boolean error) {}

record McpTools(McpSyncClient client, List<JsonObject> schemas, Set<String> names)
        implements Tools, AutoCloseable {
    private static final Gson JSON = new GsonBuilder()
            .setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE).create();

    static McpSyncClient clientFor(URI endpoint) {
        // The SDK owns Streamable HTTP, session negotiation and JSON-RPC.
        var transport = HttpClientStreamableHttpTransport.builder(endpoint.resolve("/").toString()
                .replaceFirst("/$", "")).endpoint(endpoint.getPath()).build();
        return McpClient.sync(transport).build();
    }

    static McpTools connect(URI endpoint) {
        var client = clientFor(endpoint);
        try {
            client.initialize();
            var names = new TreeSet<String>();
            var schemas = new ArrayList<JsonObject>();
            for (var tool : client.listTools().tools()) {
                names.add(tool.name());
                schemas.add(schema(tool));
            }
            System.out.println("MCP tools discovered: " + String.join(", ", names));
            return new McpTools(client, List.copyOf(schemas), Set.copyOf(names));
        } catch (RuntimeException e) {
            client.close();
            throw e;
        }
    }

    static JsonObject schema(Tool tool) {
        // Ollama calls MCP's inputSchema "parameters". Preserve the server's
        // argument types and required fields without hardcoding a calculator.
        return JSON.toJsonTree(Map.of("type", "function", "function", Map.of(
                "name", tool.name(), "description", Objects.toString(tool.description(), ""),
                "parameters", tool.inputSchema()))).getAsJsonObject();
    }

    public Optional<Execution> invoke(String name, JsonObject arguments) {
        if (!names.contains(name)) return Optional.empty();
        Map<String, Object> values = JSON.fromJson(arguments, new com.google.gson.reflect.TypeToken<Map<String, Object>>() {});
        var response = client.callTool(CallToolRequest.builder(name).arguments(values).build());
        return Optional.of(execution(name, arguments, response));
    }

    static Execution execution(String name, JsonObject arguments, CallToolResult response) {
        boolean error = Boolean.TRUE.equals(response.isError());
        String content;
        if (error) content = "Tool error: " + response.content();
        else if (response.structuredContent() != null) content = JSON.toJson(response.structuredContent());
        else content = response.content().stream().filter(TextContent.class::isInstance)
                .map(TextContent.class::cast).map(TextContent::text).collect(Collectors.joining("\n"));
        return new Execution(name, arguments, content, error);
    }

    public void close() {
        client.closeGracefully();
    }
}
