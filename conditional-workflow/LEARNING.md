# Learning guide — conditional-workflow (moderation)

Read [README.md](README.md) first. **One** graph in `workflow/moderation/`; no LLM package.

## Files to study

| File | Focus |
|------|--------|
| `ModerationGraphFactory.java` | `addConditionalEdges` + `routeModeration` |
| `ContentFlag.java` | Wire values for API |
| `ConditionalWorkflowServiceTest.java` | Three routing scenarios |

## Exercise

Add rule: posts over 280 characters → `review` regardless of reputation.

## Compare

Same conditional API as `PostWorkflowGraphFactory.routeEvaluation` in **iterative-workflow**, but routes to sibling nodes instead of looping.