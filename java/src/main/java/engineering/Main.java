package engineering;

public final class Main {
    public static void main(String[] args) {
        // Keep startup explicit so tests and the evaluator can reuse configuration
        // without opening a conversation or contacting external services.
        AppConfig config = AppConfig.baseline();
        System.out.println("LLM model: " + config.model());
    }
}
