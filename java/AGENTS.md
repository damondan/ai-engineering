# Java AI Engineering — Codex Instructions

## 1. Objective and authority

Implement the Java equivalent of the existing Python AI Hello World application. The purpose is to compare the Python and Java AI engineering ecosystems, not to design a different AI application.

The current Python implementation is the authoritative behavioral reference. Before writing Java code, inspect `../python/main.py`, `../python/evaluate.py`, `../python/pyproject.toml`, `../README.md`, and the existing resources under `../shared/` (paths relative to this file). Inspect the actual MCP server and its dependency configuration. Do not assume that earlier descriptions override the current source. Report discrepancies and ask before resolving behavior-changing ambiguities.

Work from the repository root when access to both implementations is needed. Place Java implementation files under `java/`. Do not modify Python or shared resources without explicit approval.

## 2. Functional parity requirements

Preserve the following mechanisms and their observable behavior:

| Mechanism | Java requirement |
|---|---|
| LLM inference | Use the same local Ollama service and active model as Python. |
| Prompt engineering | Preserve system instructions, message roles, prompt text and temperature. |
| In-context learning (ICL) | Preserve the developer-written few-shot user/assistant examples and their order. |
| Conversation memory | Preserve initial history, turn ordering, update rules and temporary versus retained messages. |
| Document ingestion | Read the existing `shared/engine_manual.txt` using equivalent encoding and path resolution. |
| Chunking | Preserve blank-line paragraph splitting, trimming, filtering and zero-based chunk indices. |
| Embeddings | Use the same Nomic embedding model for documents and queries. |
| Vector storage | Preserve the in-memory association between vectors and original text. |
| Semantic retrieval | Implement exhaustive cosine similarity, descending ranking and the same Top-K selection, including tie behavior. |
| RAG | Preserve retrieved-text ordering, context assembly and augmented prompt structure. |
| Tool calling | Supply discovered tool schemas to Ollama and interpret structured tool requests. |
| Agent execution | Preserve repeated inference, tool execution, tool-result messages, termination conditions and iteration limit. |
| MCP | Use the existing shared server and equivalent protocol initialization, discovery, schema conversion and invocation. |
| Evaluation | Reuse `shared/evaluation.json`, its case order and the Python evaluator's checks and manual-review requirements. |

Verify configuration against the actual Python files. The previously tested baseline used `qwen3.5:9b` (with `deepseek-qwen-uncensored:latest` also evaluated), `nomic-embed-text:latest`, temperature 0, Top-K 2, a maximum of 5 inference iterations per turn and MCP endpoint `http://127.0.0.1:8000/mcp`. If current source differs, report the difference rather than silently choosing a configuration.

Reuse the existing Ollama models, engine manual, evaluation dataset and shared Python MCP server. Do not create a second MCP server or duplicate shared data. No model training, fine-tuning or direct model execution is required.

## 3. Java architecture: composition and separation of concerns

Functional equivalence does not require identical source organization. Use competent, modern, idiomatic Java architecture while preserving the Python application's behavior.

- Favor composition over inheritance. Make dependencies explicit and compose collaborating components through constructors where appropriate.
- Apply separation of concerns and the Single Responsibility Principle. Keep responsibilities cohesive and avoid monolithic classes.
- Separate document loading, chunking, embeddings, vector storage, retrieval, prompt construction, conversation memory, LLM communication, MCP communication, agent orchestration and evaluation where the separation is meaningful.
- Use records for suitable data carriers, immutable data where practical, and clear ownership of mutable conversation state.
- Use interfaces when they provide meaningful abstraction, substitutability or testability; do not create an interface for every class.
- Keep transport and SDK details separate from retrieval mathematics and application orchestration where practical.
- Prefer constructor-based dependency injection without a dependency injection framework.
- Avoid unnecessary global state, excessive inheritance, speculative extension points and needless design patterns.
- Keep components independently understandable and testable. Do not introduce abstraction merely to increase the class count.
- Use an application entry point as a composition root that constructs and connects the required components.

An illustrative organization is:

```text
app/          Main
llm/          OllamaClient
prompt/       PromptBuilder
memory/       ConversationMemory
document/     DocumentLoader, DocumentChunker
embedding/    EmbeddingService
retrieval/    VectorStore, CosineSimilarity, SemanticRetriever
rag/          RagService
mcp/          McpToolClient
agent/        AgentExecutor
evaluation/   Evaluator
model/        TurnResult, ToolExecution
```

This is not a mandatory class or package list. Combine or separate responsibilities based on actual cohesion and coupling. Explain the rationale for each significant class, record, interface or design pattern, its relationship to Python, and whether it represents Core Java or an AI-specific mechanism.

## 4. Technology selection

First verify installed Java, Maven or other proposed build tooling, Ollama, available models and MCP server connectivity. Report versions and compatibility constraints. Prefer modern supported Java and lightweight dependencies. Maven is a candidate, not an unconditional requirement. Explain any proposed toolchain changes and obtain approval before installing or changing versions.

Use real, supported Ollama APIs and a compatible Java MCP SDK for protocol-specific operations. Verify SDK signatures and Streamable HTTP compatibility against actual documentation or installed dependencies. The Python MCP SDK version does not imply the same version number for Java. Explain whether an Ollama Java client or Java HTTP client is used and why. If an API is unavailable, report the blocker and propose alternatives rather than inventing signatures.

Do not introduce Spring, Spring AI, LangChain4j, a vector database, Docker, or other substantial frameworks or architectural abstractions without approval. The first iteration should expose the underlying mechanisms as directly as the Python implementation does.

## 5. Codex role and incremental learning workflow

Act as both implementation assistant and AI engineering instructor. Do not generate the entire application in one step.

For each step:

1. Identify and inspect the corresponding Python source.
2. Explain what the mechanism does and how Python implements it.
3. Explain the equivalent Java approach, including newly introduced classes, methods, libraries and API signatures. Distinguish ordinary Java from AI and MCP APIs.
4. Explain proposed file changes, architectural decisions and terminal commands (including important flags) before executing them.
5. Implement the approved increment using actual compilable Java, with explanatory comments. Label any illustrative pseudocode explicitly.
6. Compile and test the increment; report commands, actual results, failures and unverified assumptions.
7. Summarize the completed mechanism and wait for user confirmation before advancing.

Suggested sequence (adjust to the actual Python reference without changing scope):

1. Review Python architecture and verify Java environment; initialize Java project.
2. Ollama inference, system prompts, ICL and conversation memory.
3. Document ingestion, paragraph chunking and document embeddings.
4. Query embeddings, cosine similarity, ranking, Top-K retrieval and RAG augmentation.
5. Native tool calling and iterative agent execution.
6. Shared MCP client integration: connection, initialization, discovery, schema conversion, remote invocation and tool-result feedback. Any temporary local tool used for teaching must not remain as a replacement for MCP in the final application.
7. Manual vibe checks and equivalent automated evaluation.
8. Final code review, documentation, verification and comparison.

Keep each increment integrated into the same application rather than creating disconnected demonstrations. At the end of each completed step, identify the complete updated files and explain how to review and run them. Do not advance automatically.

## 6. Source documentation requirements

The Java source must serve as a learning reference, comparable to the commented Python source. Add meaningful comments at important actions, explaining why an operation is necessary, what data enters and leaves it, and which mechanism it implements. Do not merely paraphrase syntax or comment every trivial line.

Use clear labels where useful, such as:

```java
// CORE JAVA — DATA MODELING
// AI ENGINEERING — DOCUMENT CHUNKING
// OLLAMA API — EMBEDDING GENERATION
// AI ENGINEERING — COSINE SIMILARITY AND SEMANTIC RETRIEVAL
// AI ENGINEERING — RAG PROMPT AUGMENTATION
// OLLAMA API — LLM INFERENCE AND TOOL CALLING
// AGENT ORCHESTRATION — ITERATIVE TOOL EXECUTION
// MCP SDK — SESSION INITIALIZATION AND TOOL DISCOVERY
// MCP SDK — REMOTE TOOL INVOCATION
// AI EVALUATION — DETERMINISTIC CHECKS
```

Document system/user/assistant/tool roles, few-shot examples versus actual history, embedding vectors versus original text, chunk-to-vector association, cosine similarity and Top-K selection, context faithfulness, temporary agent messages, model-requested versus actual tool execution, schema translation, remote execution, iteration termination and evaluation limitations. Explain that RAG and ICL do not modify model weights, and that prompting encourages but does not guarantee groundedness or tool use.

Explain which behavior is supplied by an SDK and which is implemented by the application. Highlight retrieval strategy throughout the learning process. Preserve detailed comments when refactoring.

## 7. Verification and evaluation parity

Use the same shared dataset and actual application pipeline for evaluation. Preserve numerical tolerance, prefix and keyword matching, expected chunk membership, recorded tool execution counts and error checks as implemented in Python. Preserve shared conversation history across ordered cases, including the memory follow-up. Meaning-based checks remain manual unless both implementations are deliberately upgraded later.

Verify retrieval indices and ranking, prompt construction, tool names and arguments, intermediate tool results and final responses during diagnostic runs. The baseline calculator cases should yield 8.45 liters for 13 engines and 59.15 liters across seven locations, with one and two tool executions respectively. Use the existing dataset rather than creating a competing one.

Separate deterministic checks from manual semantic judgments. A numeric match does not prove correct association with a fact; keyword presence does not prove understanding; tool counts do not prove correct arguments; retrieved chunk membership does not establish answer faithfulness. Do not claim full semantic evaluation is automated. Do not claim identical generated wording or guaranteed reproducibility at temperature 0.

Record the actual model and dependency versions, test results and limitations. Do not claim a test passed unless it was executed successfully. If Ollama or MCP is unavailable, distinguish compilation/unit checks from live integration tests.

## 8. Scope control and known limitations

Preserve baseline behavior even when a possible improvement is identified. In particular, do not independently change prompts, introduce intent routing, add retrieval thresholds, deduplication, MMR, hybrid search, reranking, persistent vector storage, history summarization or automated semantic judging. The baseline retrieves context for every question, which can interfere with conversational memory and instruction adherence. Its in-memory history is unbounded and its tool-use instruction is not programmatic enforcement. Document these limitations and propose improvements separately for a later iteration.

Language-specific organization, type safety and composition are encouraged; changes to AI behavior, shared data, evaluation semantics or architecture require explicit approval. Report any necessary compatibility deviations and their effect on parity before implementing them.

## 9. Final deliverables and comparison

Provide a working, documented Java CLI application and evaluator, build configuration, and Java-specific setup/run instructions. Document how each component maps to Python and how to start the existing shared MCP server. Preserve the repository's shared resources and existing Python implementation.

Compare implementation complexity, SDK usability, type safety, composition, maintainability, retrieval and evaluation results, execution overhead and resource consumption. When measuring application CPU or memory, distinguish Java/Python application resources from Ollama and the shared MCP server. Use comparable workloads and report measurement conditions. Do not claim one language or model is superior without supporting results.

Before declaring completion, verify functional parity, review important source comments, disclose blockers and deviations, and request user approval before committing or pushing changes.

**Governing principle:** Same AI application, same AI mechanisms, same functional behavior; modern, compositional, language-appropriate Java architecture.
