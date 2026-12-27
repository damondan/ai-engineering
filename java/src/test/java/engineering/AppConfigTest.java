package engineering;

public final class AppConfigTest {
    @org.junit.jupiter.api.Test
    void matchesPythonBaseline() {
        if (!AppConfigTest.class.desiredAssertionStatus()) {
            throw new IllegalStateException("Run with -ea to enable assertions");
        }
        AppConfig config = AppConfig.baseline();
        assert config.model().equals("deepseek-qwen-uncensored:latest");
        assert config.embeddingModel().equals("nomic-embed-text:latest");
        assert config.mcpEndpoint().toString().equals("http://127.0.0.1:8000/mcp");
        assert config.temperature() == 0;
        assert config.topK() == 2;
        assert config.maxAgentIterations() == 5;
        System.out.println("Python baseline settings passed");
    }
}
