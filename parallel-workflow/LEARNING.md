# Learning guide — parallel-workflow (essay review)

Read [README.md](README.md) first. **One** graph in `workflow/essay/`.

## Files to study

| File | Focus |
|------|--------|
| `EssayGraphFactory.java` | Triple `addEdge(START, …)` and join on `final_evaluation` |
| `EssayState.java` | Appender channel `individual_scores` |
| `EssayLlmClient` | Three rubric prompts + summary |

## Exercise

Add a fourth parallel critic; extend `final_evaluation` to mention four feedback fields.

## Tests

`ParallelWorkflowServiceTest` expects three scores and average 8.0 in mock mode.