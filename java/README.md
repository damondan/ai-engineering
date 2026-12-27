# Java AI Engineering

Use Maven and JDK 21 or newer. Maven compiles for Java 21 even when running
on JDK 25. Run the following commands from the repository root.

## Build and test

```sh
mvn -f java/pom.xml clean test
```

The first build downloads plugins and libraries into the Maven cache.
The compiler builds the application and Surefire runs two JUnit tests with
assertions enabled. The tests use scripted model and tool responses and
require no running services.

## Run with local services

Start Ollama with deepseek-qwen-uncensored:latest and nomic-embed-text:latest installed.
In a separate terminal, start the shared calculator server if needed.

```sh
cd shared/mcp
.venv/bin/python server.py
```

Leave the server running at http://127.0.0.1:8000/mcp. From the repository
root in another terminal, start the interactive CLI. Type `exit` to quit.

```sh
mvn -f java/pom.xml compile exec:java
```

To run the ordered cases in shared/evaluation.json through the same agent, use

```sh
mvn -f java/pom.xml compile exec:java -Dexec.args=evaluate
```

Review meaning checks manually. The summary counts deterministic checks only.

## Build configuration

The POM declares Gson for Ollama JSON, the MCP SDK for tool discovery and
invocation, and Jackson 3 as the SDK's runtime JSON provider. JUnit is
available only in tests. The exec plugin launches engineering.Main.
