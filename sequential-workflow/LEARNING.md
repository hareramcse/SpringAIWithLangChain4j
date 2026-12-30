# Learning guide — sequential-workflow (blog chaining)

Read [README.md](README.md) first. This app contains **one** graph in `workflow/blog/`.

## Files to study

| File | Focus |
|------|--------|
| `BlogState.java` | `title`, `outline`, `content` schema |
| `BlogGraphFactory.java` | Two nodes, linear edges |
| `SequentialLlmClient` | Outline + blog prompts |
| `SequentialWorkflowService.java` | Seeds `title`, maps response |

## Exercise

Add node `shorten_title` before `create_outline` that writes a `working_title` field—practice extending schema and edges while keeping a single forward path.

## Tests

`SequentialWorkflowServiceTest` runs with `app.llm.mock=true`.