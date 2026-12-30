# Learning guide — parallel-workflow

Companion to [README.md](README.md). Read this when you want to trace parallel compilation in code or extend the graphs.

## Parallel edges in code

Open `EmployeeGraphFactory` or `EssayGraphFactory` and notice:

```java
.addEdge(START, branchA)
.addEdge(START, branchB)
.addEdge(START, branchC)
.addEdge(branchA, joinNode)
.addEdge(branchB, joinNode)
.addEdge(branchC, joinNode)
.addEdge(joinNode, END)
```

If branch targets pointed to **different** successors, compilation would fail. The join node must be identical for all branches.

Under the hood (LangGraph4j 1.9.x), the compiler replaces the multi-target source with `__PARALLEL__(<sourceId>)` and runs branch actions concurrently before merging maps into state.

## State channels and parallel merges

- **Employee** — branches write **different keys** (`yearly_salary`, `bonus_amount`, `project_status`). `Channels.bare()` last-write wins per key; each branch touches disjoint keys so merge is safe.
- **Essay** — branches write different feedback keys but **share** `individual_scores` via `Channels.appender(ArrayList::new)`. Each branch returns `List.of(score)`; the reducer concatenates into one list.

When adding parallel nodes, either use disjoint keys or an appender/reducer suited to concurrent updates.

## Employee workflow study order

1. `EmployeeState.SCHEMA` — eight fields.
2. Three branch methods — pure arithmetic / `if`.
3. `summary` — depends on all branch outputs; runs only after parallel completion.
4. `ParallelWorkflowServiceTest.employeeParallelBranchesJoinInSummary` — expected numbers for salary 50_000 and 7 projects.

**Exercise:** Use `working_days` in a fourth parallel branch (e.g. daily rate) and extend `summary`. Add a fourth `addEdge(START, …)` and matching join edge.

## Essay workflow study order

1. `EssayGraphFactory` — parallel critics + `final_evaluation`.
2. `MockEssayLlmClient` — predictable scores for tests.
3. `OpenAiEssayLlmClient` — JSON criterion parsing.

**Exercise:** Add a fourth critic (e.g. structure) with another parallel edge from `START` and update `final_evaluation` to mention four feedback blocks.

## LLM vs in-graph parallelism

| Approach | When |
|----------|------|
| Graph parallel nodes | Independent steps with clear names and separate state keys |
| Single node + `CompletableFuture` | Tight coupling, shared private logic, no need to expose branches |

Both are valid; this module teaches the graph-native style.

## Tests

`ParallelWorkflowServiceTest`:

- Employee — 600_000 yearly, 100_000 bonus, `Excellent`, summary contains name.
- Essay — three scores, average 8.0 with mock client.

Run `mvn test` after graph or channel changes.

## Where to go next

| App | Port | Focus |
|-----|------|--------|
| parallel-workflow | 8083 | Fan-out / join |
| sequential-workflow | 8082 | Simple pipelines |
| iterative-workflow | 8081 | Loops and conditional edges |
| travel-agent | 8080 | HITL checkpoints and resume |