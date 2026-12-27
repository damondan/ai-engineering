python/main.py          Interactive application
python/evaluate.py      End-to-end evaluator
python/pyproject.toml   Python dependencies
python/mcp_test.py      Standalone MCP diagnostic
shared/engine_manual.txt  Fictional XR-400 reference document
shared/prompt.txt         Shared RAG prompt for chat and evaluation
shared/evaluation.json    Ordered evaluation cases
shared/mcp/server.py      Shared calculator MCP server
java/                    Java implementation and evaluator

Edit shared/prompt.txt to change the instructions for each turn. Keep
{context} for retrieved paragraphs and {question} for the user's input.
Reserve braces for these placeholders. Restart both applications after edits.
System messages and few-shot examples remain in each implementation.
