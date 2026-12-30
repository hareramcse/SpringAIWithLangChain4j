# Learning guide — iterative-workflow

Companion to [README.md](README.md): how the graph is wired in code and how to experiment safely.

## Graph wiring

`PostWorkflowGraphFactory` registers three async nodes and one conditional edge from `evaluate`:

- To `END` when `routeEvaluation` returns true.
- To `optimize` when false, then a fixed edge `optimize → evaluate`.

`routeEvaluation` logic (conceptually):

1. If `iteration >= maxIteration` → stop.
2. If verdict is `APPROVED` and `maxIteration > 1` → stop only if `postHistory` has at least two entries.
3. If verdict is `APPROVED` and `maxIteration == 1` → stop immediately.
4. Otherwise continue to `optimize`.

Read the factory method body when you change stopping rules—tests in `PostWorkflowServiceTest` encode the expected mock behavior.

## State channels

`PostWorkflowState` uses:

- `Channels.bare()` for scalars like `topic`, `iteration`, `evaluation`.
- `Channels.appender()` for `postHistory`, `feedbackHistory`, and `evaluationHistory`.

Nodes return `Map<String, Object>` partial updates; appenders merge new list items rather than replacing the whole history.

## LLM responsibilities

| Operation | Typical output |
|-----------|----------------|
| Generate | Plain text post |
| Evaluate | JSON with outcome + feedback (`EvaluationOutcome`) |
| Optimize | Revised post text |

`MockPostLlmClient` simulates a strict two-step approve path for tests and demos.

`OpenAiPostLlmClient` uses `ChatModel` and parses evaluation JSON; strict parsing avoids treating malformed critic output as `APPROVED`.

## Service entrypoint

`PostWorkflowService.run`:

1. Validates `topic`.
2. Sets `iteration` to 1 and `maxIteration` from request (default 5 if omitted or invalid).
3. Invokes the compiled graph with a UUID `threadId` for checkpoint isolation.

Response mapping lives in `PostWorkflowResponse.from(...)`.

## Suggested exercises

1. **Tighter critic** — Adjust prompts so `NEEDS_IMPROVEMENT` is more common; watch `evaluationHistory` grow.
2. **Max iteration = 1** — Confirm the graph can end on first `APPROVED` without forcing optimize.
3. **New node** — Insert a `shorten` node before `evaluate` that enforces max length; practice editing edges without breaking the loop.

## Tests

`PostWorkflowServiceTest` with `app.llm.mock=true` expects:

- Final `evaluation` = `APPROVED`.
- At least two posts in `postHistory`.
- `evaluationHistory` = `[NEEDS_IMPROVEMENT, APPROVED]`.

Run `mvn test` after graph changes.

## Related applications in this repository

| App | Focus |
|-----|--------|
| iterative-workflow | Critic loop (this project) |
| sequential-workflow | Linear graphs |
| parallel-workflow | Parallel + join |
| conditional-workflow | Conditional router |
| travel-agent | Human-in-the-loop interrupts |

Each module defaults to **port 8080** in `application.yml` — run one at a time.