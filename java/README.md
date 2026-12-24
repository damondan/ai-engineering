# Java AI Engineering

## Step 1 — Startup and configuration

From the repository root on Linux with JDK 21 and Make installed, run

```sh
cd java
make test
make run
```

The test checks six settings against the Python baseline. The entry point
prints the active model and exits. Neither command calls Ollama or MCP.

- `AppConfig.baseline()` groups the module constants and chat temperature
  from `python/main.py`. Java records supply a constructor and accessors
  such as `model()`. The settings control AI behavior in later steps.
- `Main.main(String[] args)` owns startup, corresponding to Python's
  explicit entry point. The model line comes from Python's document initialization.

The Makefile uses the installed JDK directly. `--release 21` selects the
Java language and API level, `-d` separates compiled output from source,
`-cp` locates compiled classes and `-ea` enables test assertions.
Dependency management for the MCP SDK remains open.

## Shared service for later integration

From the repository root, with the existing server virtual environment, run

```sh
cd shared/mcp
.venv/bin/python server.py
```

Keep that terminal open during integration tests. The server exposes
`multiply` over Streamable HTTP at `http://127.0.0.1:8000/mcp`.
Stop it with Ctrl+C.
