"""Initial AI engineering application: local LLM, ICL, memory and semantic RAG.

Ollama performs embedding and language-model inference. Python manages the
text, retrieval algorithm, prompts and conversation history. Native tool calling and repeated agent execution are implemented.
MCP provides dynamic tool discovery and remote execution through a shared server.
"""

import asyncio
import json
import math
import readline
# CORE PYTHON — TERMINAL INPUT HANDLING
# Enable readline support while disabling bracketed paste
# to prevent terminal escape sequences from entering user input.
readline.parse_and_bind("set enable-bracketed-paste off")
from pathlib import Path
from dataclasses import dataclass
from contextlib import asynccontextmanager

import ollama  # Third-party SDK for communicating with the Ollama service.
from mcp import ClientSession
from mcp.client.streamable_http import streamable_http_client


# Study path: start at main() for startup, then follow conversation() into
# process_question() for one turn. Java splits these responsibilities between
# Main.main, Main.interact and Agent.ask. Both evaluators reuse the turn logic.

# 1. CONFIGURATION
# Load the same RAG instructions as Java for interactive and evaluation turns.
PROMPT_TEMPLATE = (
    Path(__file__).resolve().parents[1] / "shared" / "prompt.txt"
).read_text(encoding="utf-8").rstrip()

# The LLM generates answers; the embedding model represents text as vectors.
# These names identify models registered with the local Ollama service.
MODEL = "deepseek-qwen-uncensored:latest"
#MODEL = "qwen3.5:9b"
EMBEDDING_MODEL = "nomic-embed-text:latest"
MCP_URL = "http://127.0.0.1:8000/mcp"
TOP_K = 2  # Maximum number of document chunks retrieved per question.
MAX_AGENT_ITERATIONS = 5  # Maximum LLM inference calls per question.

# __file__ identifies this script. resolve() produces its absolute path.
# parent.parent navigates from python/main.py to the project root.
# Path's / operator joins path components, independent of the working directory.
DOCUMENT = Path(__file__).resolve().parent.parent / "shared" / "engine_manual.txt"


# Explicit startup avoids document I/O and embedding inference on import.
# The caller initializes the shared in-memory index once per application run.
def initialize_document():
    # Java's DocumentIndex.load returns an object. Here the two module-level
    # lists let every turn reuse the same index across the life of this run.
    global chunks, embeddings
    print(f"LLM model: {MODEL}")
    # 2. DOCUMENT INGESTION (ordinary Python)
    # Load external knowledge into a string. This does not train or modify the LLM.
    document = DOCUMENT.read_text(encoding="utf-8")

    # 3. CHUNKING (AI engineering design, implemented with ordinary Python)
    # Split on blank lines, strip surrounding whitespace, and exclude empty strings.
    # Each paragraph in our test manual concerns a relatively self-contained topic.
    # This is structural chunking: it does not analyze the meaning of the text.
    chunks = [
        paragraph.strip()
        for paragraph in document.split("\n\n")
        if paragraph.strip()
    ]

    # Prevent an empty document from producing an empty embedding list and an
    # IndexError when accessing its first vector.
    if not chunks:
        raise ValueError(f"Document contains no nonempty chunks: {DOCUMENT}")

    # 4. DOCUMENT EMBEDDINGS (AI-specific API)
    # ollama.embed() sends all chunks to Nomic in one request. The embedding model
    # returns a numerical vector for each input, encoding learned textual features.
    # Similar meanings tend to have similar vector directions. Individual dimensions
    # do not necessarily correspond to human-readable concepts.
    embedding_response = ollama.embed(
        model=EMBEDDING_MODEL,
        input=chunks,
    )

    # 5. IN-MEMORY VECTOR STORAGE (ordinary Python lists)
    # The index connects each vector to its original text: embeddings[i] represents
    # chunks[i]. We retrieve the original text later, not the numerical vector.
    # These vectors are generated once at startup and are not persisted to disk.
    embeddings = embedding_response.embeddings

    if len(embeddings) != len(chunks) or not embeddings[0]:
        raise ValueError("Expected one nonempty embedding per document chunk.")

    # Keep a concise startup summary to verify ingestion and embedding generation.
    print(f"Document loaded: {DOCUMENT.name}")
    print(f"Chunks created: {len(chunks)}")
    print(f"Embeddings created: {len(embeddings)}")
    print(f"Vector dimensions: {len(embeddings[0])}")


# 6. SYSTEM PROMPT, IN-CONTEXT LEARNING AND CONVERSATION MEMORY
# INITIAL_MESSAGES is an ordinary list of dictionaries using Ollama's chat message format.
# The system role supplies behavioral instructions (prompt engineering).
# The initial user/assistant pairs are developer-written few-shot examples (ICL).
# They demonstrate the desired answer format without changing model weights.
# Each conversation copies these examples before appending actual turns.
# The application resends this history on every chat request; the list is not
# permanent model memory and disappears when the program exits.
INITIAL_MESSAGES = [
    {
        "role": "system",
        "content": (
            "You are a technical assistant. "
            "Explain concepts accurately and concisely. "
            "Follow the format demonstrated in the examples."
        ),
    },
    {"role": "user", "content": "Spark plug"},
    {"role": "assistant", "content": "Function: Ignites the fuel-air mixture."},
    {"role": "user", "content": "Flywheel"},
    {"role": "assistant", "content": "Function: Stores rotational energy."},
]


# 7. COSINE SIMILARITY (mathematical retrieval algorithm)
# Compare the directions of two vectors: dot product / (magnitude_a * magnitude_b).
# Scores range mathematically from -1 to 1; higher means more similar directions.
# These scores are not probabilities or percentages of relevance.
def cosine_similarity(a: list[float], b: list[float]) -> float:
    # zip pairs corresponding vector dimensions; unequal lengths would otherwise
    # be silently truncated. Both vectors should come from the same model.
    if len(a) != len(b):
        raise ValueError("Cannot compare vectors with different dimensions.")

    # Multiply corresponding components and sum the products.
    dot_product = sum(x * y for x, y in zip(a, b))

    # Euclidean magnitude: square each component, sum, then take the square root.
    magnitude_a = math.sqrt(sum(x * x for x in a))
    magnitude_b = math.sqrt(sum(y * y for y in b))

    # Cosine similarity is undefined for a zero-length (zero-magnitude) vector.
    if magnitude_a == 0 or magnitude_b == 0:
        raise ValueError("Cosine similarity requires nonzero vectors.")

    return dot_product / (magnitude_a * magnitude_b)


# 8. MCP SDK — CONNECTION AND DYNAMIC TOOL DISCOVERY
# This shared context manager owns the transport and protocol session.
# Both the CLI and evaluator use it; resources close even on exceptions.
@asynccontextmanager
async def connect_tools():
    async with streamable_http_client(MCP_URL) as (read_stream, write_stream):
        async with ClientSession(read_stream, write_stream) as session:
            # MCP SDK: negotiate protocol capabilities, then discover tools.
            await session.initialize()
            discovered = await session.list_tools()

            # AI integration: adapt MCP JSON schemas to Ollama function tools.
            # The LLM receives descriptions, not executable Python functions.
            tools = [
                {
                    "type": "function",
                    "function": {
                        "name": tool.name,
                        "description": tool.description or "",
                        "parameters": tool.input_schema,
                    },
                }
                for tool in discovered.tools
            ]
            # Core Python: a set supports membership checks before invocation.
            tool_names = {tool.name for tool in discovered.tools}
            print(f"MCP tools discovered: {', '.join(sorted(tool_names))}")
            yield session, tools, tool_names


async def main():
    # The index and MCP session live across questions. The async context
    # manager pauses at yield while conversation() uses the open session.
    await asyncio.to_thread(initialize_document)
    async with connect_tools() as (session, tools, tool_names):
        await conversation(session, tools, tool_names)


# 9. STRUCTURED TURN RESULT (ordinary Python)
# A dataclass generates an initializer for these fields. The evaluator can
# inspect retrieval and actual tool executions without parsing terminal output.
@dataclass
class TurnResult:
    answer: str
    retrieved_indices: list[int]
    tool_executions: list[dict]


async def process_question(question, session, tools, tool_names, messages) -> TurnResult:
    # Process exactly one turn. The caller owns the conversation history and
    # supplies an initialized MCP session and discovered tool definitions.
    # 10. QUERY EMBEDDING (AI-specific API)
    # Use the same embedding model so query and document vectors are comparable.
    # Only the current question is embedded, not the conversation history.
    # The embedding model neither summarizes nor verifies document claims.
    # A single input produces a list containing one vector; [0] selects it.
    query_embedding = (await asyncio.to_thread(
        ollama.embed,
        model=EMBEDDING_MODEL,
        input=question,
    )).embeddings[0]

    # 11. SEMANTIC RETRIEVAL
    # Compare the query against every document vector (exhaustive vector search).
    # enumerate supplies the index and vector; each tuple stores index and score.
    scores = []
    for index, embedding in enumerate(embeddings):
        score = cosine_similarity(query_embedding, embedding)
        scores.append((index, score))

    # Sort in place by tuple element 1 (the score), highest first.
    # Python's stable sort preserves manual order for equal scores, matching
    # DocumentIndex.retrieve in Java.
    scores.sort(key=lambda item: item[1], reverse=True)

    # TOP-K: slice the ranked list, then use each index to recover original text.
    # The underscore indicates that the score is not needed at this point.
    # No relevance threshold is applied, so even weak matches may be retrieved.
    # Preserve the ranked indices for retrieval evaluation.
    retrieved_indices = [index for index, _ in scores[:TOP_K]]
    retrieved_chunks = [chunks[index] for index in retrieved_indices]

    # 12. RAG CONTEXT ASSEMBLY AND PROMPT AUGMENTATION
    # Join the retrieved paragraphs into one string, separated by blank lines.
    # The LLM receives original document text, not vectors or similarity scores.
    context = "\n\n".join(retrieved_chunks)

    # Like Java's Conversation.request, fill the two slots in shared/prompt.txt.
    # The examples in INITIAL_MESSAGES demonstrate the "Function:" format.
    # The template restricts it to standalone component names such as "Governor".
    # For "What is my name?", evidence comes from earlier messages. For an
    # XR-400 specification, the model should rely on the retrieved manual text.
    # Even a relevant paragraph cannot guarantee a faithful answer.
    augmented_prompt = PROMPT_TEMPLATE.format(context=context, question=question)

    # 13. AGENT EXECUTION LOOP (Python orchestration of AI-specific APIs)
    # Build a temporary history so retrieved paragraphs and intermediate tool
    # messages do not become permanent conversation memory.
    request_messages = messages + [
        {"role": "user", "content": augmented_prompt},
    ]

    # Fallback if every permitted inference requests more tools rather than
    # producing a final answer. The limit counts inference calls, not tools.
    answer = "Agent reached its maximum iteration limit."

    # The outer conversation loop handles questions; this inner loop handles
    # repeated model inference and tool execution for one question.
    # Record actual remote executions, not merely model requests.
    tool_executions = []
    for iteration in range(MAX_AGENT_ITERATIONS):
        print(f"Agent iteration: {iteration + 1}")

        # AI API: ollama.chat performs generative inference using the supplied
        # history, augmented prompt and tool schemas. Temperature zero reduces
        # sampling variability but does not guarantee identical answers.
        # Supply tool schemas on every inference so the model can request another
        # action based on previous results. The model sees the converted
        # MCP schemas; the application routes requests to the server.
        # to_thread keeps synchronous Ollama I/O off the MCP event loop.
        response = await asyncio.to_thread(
            ollama.chat,
            model=MODEL,
            messages=request_messages,
            tools=tools,
            options={"temperature": 0},
        )

        # No tool request signals the end of this agent loop. This checks
        # actual model output, not whether the prompt required a tool.
        # An empty textual response is not handled separately in this prototype.
        if not response.message.tool_calls:
            answer = response.message.content
            break

        # Preserve the assistant's structured requests so the next inference
        # can associate the tool results with the requested actions.
        request_messages.append(response.message)

        # One inference can request multiple tools. Route each discovered
        # tool by name to MCP instead of executing a local Python function.
        for tool_call in response.message.tool_calls:
            print(f"Tool call: {tool_call}")
            name = tool_call.function.name
            arguments = tool_call.function.arguments

            if name not in tool_names:
                content = f"Error: unknown MCP tool {name}"
            else:
                # MCP SDK: call_tool is remote execution, not LLM inference.
                # MCP sends the name and arguments to the shared server.
                # The server executes the function and returns its result.
                result = await session.call_tool(name=name, arguments=arguments)

                # The tested calculator returns structured_content and
                # text content. Prefer structured data when available.
                if result.is_error:
                    content = "Tool error: " + str(result.content)
                elif result.structured_content is not None:
                    content = json.dumps(result.structured_content)
                else:
                    content = "\n".join(
                        item.text for item in result.content
                        if item.type == "text"
                    )
                tool_executions.append({
                    "name": name,
                    "arguments": dict(arguments),
                    "result": content,
                    "is_error": result.is_error,
                })
                print(f"MCP tool execution result: {content}")

            # Translate the MCP result into an Ollama tool-role message.
            # The next inference receives it and may request another tool.
            request_messages.append({
                "role": "tool",
                "tool_name": name,
                "content": content,
            })

        # Trace agent_01: the first result (8.45) lets the model request
        # multiply(8.45, 7) on the second inference and answer on the third.
        # The template asks for this sequence. The loop follows actual calls,
        # so the evaluator must detect a correct number produced without tools.

    # 14. UPDATE CONVERSATION MEMORY
    # Store the original question and final answer (or iteration-limit fallback).
    # On the next iteration, both will be included in the chat request.
    # History grows without a limit in this initial implementation.
    messages.append({"role": "user", "content": question})
    messages.append({"role": "assistant", "content": answer})

    return TurnResult(answer, retrieved_indices, tool_executions)


# 15. INTERACTIVE CONVERSATION LOOP (ordinary Python)
async def conversation(session, tools, tool_names):
    # Start a fresh history for each conversation; copy the example dictionaries.
    messages = [message.copy() for message in INITIAL_MESSAGES]
    while True:
        question = await asyncio.to_thread(input, "You: ")
        if question.strip().lower() == "exit":
            break
        if not question.strip():
            continue
        # The evaluator will call the same function with its own history.
        result = await process_question(question, session, tools, tool_names, messages)
        print(f"AI: {result.answer}")



# 16. APPLICATION ENTRY POINT
# asyncio.run creates the event loop and closes it when main finishes.
# Exiting the conversation also closes the MCP session and transport.
if __name__ == "__main__":
    asyncio.run(main())
