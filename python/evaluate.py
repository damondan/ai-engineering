import asyncio
import json
import math
import re
from pathlib import Path

from main import (
    initialize_document,
    connect_tools,
    INITIAL_MESSAGES,
    TurnResult,
    process_question,
)


# 1. EVALUATION DATASET
# Locate the shared evaluation dataset used by both
# the Python and Java implementations.
EVALUATION_FILE = (
    Path(__file__).resolve().parent.parent
    / "shared"
    / "evaluation.json"
)


# 2. LOAD EVALUATION CASES
# Deserialize the JSON document into a Python list
# containing dictionaries representing test cases.
def load_evaluation_cases() -> list[dict]:
    return json.loads(
        EVALUATION_FILE.read_text(encoding="utf-8")
    )

# 3. NUMERICAL EVALUATION
# Extract numerical values from the LLM response.
# Compare them against the expected numerical values.
def evaluate_values(
    answer: str,
    expected_values: list[float],
) -> bool:

    # Core Python: regex extracts signed decimal numbers; isclose tolerates
    # floating-point rounding. Presence alone does not verify units or meaning.
    actual_values = [
        float(value)
        for value in re.findall(
            r"-?\d+(?:\.\d+)?",
            answer,
        )
    ]

    return all(
        any(
            math.isclose(
                actual,
                expected,
                rel_tol=1e-6,
                abs_tol=1e-6,
            )
            for actual in actual_values
        )
        for expected in expected_values
    )

# 4. DETERMINISTIC TEST CASE EVALUATION
# Only evaluate criteria defined in the current test case.
# Each criterion produces an independent Boolean result.
def evaluate_case(
    case: dict,
    result: TurnResult,
) -> dict[str, bool]:

    checks = {}

    # Only cases with expected_prefix check formatting. An unwanted "Function:"
    # on a numerical answer can pass the other checks.
    if "expected_prefix" in case:
        checks["prefix"] = result.answer.strip().startswith(
            case["expected_prefix"]
        )

    # Numerical accuracy
    if "expected_values" in case:
        checks["values"] = evaluate_values(
            result.answer,
            case["expected_values"],
        )

    # Retrieval evaluation is independent of generated answer accuracy.
    # Checks membership in Top-K, not ranking quality or irrelevant chunks.
    # Semantic retrieval accuracy
    if "expected_chunks" in case:
        checks["retrieval"] = all(
            index in result.retrieved_indices
            for index in case["expected_chunks"]
        )

    # Keyword presence does not establish correct semantic meaning.
    # Required keywords
    if "expected_keywords" in case:
        checks["keywords"] = all(
            keyword.lower() in result.answer.lower()
            for keyword in case["expected_keywords"]
        )

    # Actual MCP tool execution count
    if "expected_tool_calls" in case:
        checks["tool_count"] = (
            len(result.tool_executions)
            == case["expected_tool_calls"]
        )

        # Counts actual recorded executions, not all attempted requests.
        # Does not validate tool names, arguments or sequence.
        # all([]) is True. A skipped calculation can pass tool_success while
        # failing tool_count, even when the model supplied the correct number.
        checks["tool_success"] = all(
            not execution["is_error"]
            for execution in result.tool_executions
        )

    return checks

# 5. AUTOMATED EVALUATION EXECUTION
async def run_evaluation():

    cases = load_evaluation_cases()

    # Preserve dataset order and one history for the dependent memory test.
    # This also lets agent_01 see the earlier answer from mcp_01. Each
    # TurnResult counts only the calls made for the current question.
    # Initialize conversation memory using the original
    # system prompt and few-shot examples.
    messages = [
        message.copy()
        for message in INITIAL_MESSAGES
    ]

    passed = 0
    failed = 0

    # Reuse the same ingestion and MCP discovery as the interactive application.
    await asyncio.to_thread(initialize_document)
    async with connect_tools() as (session, tools, tool_names):
        # Execute each evaluation case in dataset order.
        for case in cases:

            print(f"\nEvaluating: {case['id']}")
            print(f"Input: {case['input']}")

            # Execute the actual AI application pipeline.
            result = await process_question(
                case["input"],
                session,
                tools,
                tool_names,
                messages,
            )

            # Evaluate the structured result.
            checks = evaluate_case(case, result)

            print(f"Answer: {result.answer}")
            print(f"Retrieved chunks: {result.retrieved_indices}")

            # Display individual evaluation criteria.
            for name, success in checks.items():
                status = "PASS" if success else "FAIL"
                print(f"  {name}: {status}")

            # Semantic evaluation is not yet automated.
            if "expected_meaning" in case:
                print("  meaning: MANUAL REVIEW REQUIRED")
                print(f"  Expected: {case['expected_meaning']}")

            # Meaning checks are excluded from this deterministic summary.
            # Determine whether all deterministic checks passed.
            if all(checks.values()):
                passed += 1
            else:
                failed += 1

    # Display the final deterministic evaluation summary.
    print("\n--- Evaluation Summary ---")
    print(f"Total cases: {len(cases)}")
    print(f"Deterministic passes: {passed}")
    print(f"Deterministic failures: {failed}")

# 6. APPLICATION ENTRY POINT
if __name__ == "__main__":
    asyncio.run(run_evaluation())
