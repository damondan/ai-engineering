# December 26, 2026

- [ ] Fix same-session conversation recall in the XR-400 assistant.

In a fresh session, enter “My name is Damon.” followed by “What is my name ?”
Both turns returned “The context does not contain the answer.”
The assistant should acknowledge the introduction and recall Damon on the second turn.

Compare Java and Python. Inspect the history sent to Ollama and check whether
document grounding instructions interfere with recall. The cause is unconfirmed.
Add a regression test, retain the faulty-governor follow-up, and verify the
assistant still declines to invent a compression ratio missing from the manual.
