# conditional-workflow

**Content moderation** — format a post, classify it with rules, then run **exactly one** outcome branch: publish, human queue, or reject.

| | |
|---|---|
| **Port** | `8080` (`server.port` in `application.yml`) |
| **Pattern** | Conditional routing (no loop) |
| **API** | `POST /api/moderation/run` |
| **UI** | http://localhost:8080/ |
| **Stack** | Spring Boot · LangGraph4j · Java rules only (no LLM) |

> **One app at a time:** workflow demos share port **8080**. Stop other Spring Boot apps on 8080 before running this module.

---

## 1. What you learn here

Many pipelines are **if / else** at the product level:

1. Normalize input.
2. Set a **decision field** (`content_flag`).
3. Route to different **action** nodes.

LangGraph4j uses `addConditionalEdges` after `analyze_content`: the router returns the next **node name**; other branches are skipped. No API keys — logic lives in `ModerationGraphFactory`.

---

## 2. Graph

```text
START → format_post → analyze_content ─┬→ approve_post ─────► END
                                         ├→ flag_for_review ► END
                                         └→ reject_post ─────► END
```

| Node | Always runs? | Purpose |
|------|----------------|---------|
| `format_post` | Yes | `formatted_post` |
| `analyze_content` | Yes | Sets `content_flag` |
| `approve_post` / `flag_for_review` / `reject_post` | **One only** | Sets `result` message |

---

## 3. Classification rules

Checked on lowercased `post_content` and `user_reputation`:

| Priority | Rule | `content_flag` | Branch node |
|----------|------|----------------|-------------|
| 1 | Contains `spam` or `buy now` | `rejected` | `reject_post` |
| 2 | Else reputation is `new_user` | `review` | `flag_for_review` |
| 3 | Else | `approved` | `approve_post` |

**Outcome messages**

| Branch | `result` (summary) |
|--------|---------------------|
| Approve | Post published successfully to the timeline. |
| Flag | Post sent to the human moderation queue. |
| Reject | Post automatically deleted due to policy violation. |

---

## 4. Run path (matches the UI)

| UI section | Meaning |
|------------|---------|
| **Final outcome** | `result` — message from the branch that ran |
| **Meta** | `contentFlag` + `routedNode` |
| **How we got here** | `steps[]` table |

**Timeline rows (API `steps`)**

| Step | Phase | Node | Meaning |
|------|--------|------|---------|
| 1 | prepare | `format_post` | Display line: `User (reputation) says: …` |
| 2 | classify | `analyze_content` | Why `content_flag` was set |
| 3 | route | `approve_post` / `flag_for_review` / `reject_post` | Branch taken + final `result` |

---

## 5. API

### Request

```http
POST /api/moderation/run
Content-Type: application/json

{
  "postContent": "Check out this amazing new product!",
  "userReputation": "new_user"
}
```

`userReputation` — use `new_user` or `trusted` (other values follow the “trusted” path unless spam keywords match).

### Response fields

| Field | Description |
|-------|-------------|
| `postContent`, `userReputation` | Echo inputs |
| `formattedPost` | After step 1 |
| `contentFlag` | `approved`, `review`, or `rejected` |
| `routedNode` | Graph node that executed (e.g. `flag_for_review`) |
| `result` | **Final outcome** text |
| `steps` | UI timeline |

### Examples

| Input | `contentFlag` | `routedNode` |
|-------|---------------|--------------|
| Benign text, `new_user` | `review` | `flag_for_review` |
| Benign text, `trusted` | `approved` | `approve_post` |
| `spam buy now`, any reputation | `rejected` | `reject_post` |

---

## 6. Run and test

```bash
cd conditional-workflow
mvn spring-boot:run
```

No environment variables required.

```bash
mvn test
```

---

## 7. Code map

| Area | Role |
|------|------|
| `workflow/moderation/ModerationGraphFactory.java` | Rules + conditional router |
| `workflow/ConditionalWorkflowService.java` | Builds `steps` + `routedNode` |
| `domain/ContentFlag.java` | Flag values |

Details: [LEARNING.md](LEARNING.md).

---

## 8. Sibling workflow demos

| Application | Pattern |
|-------------|---------|
| sequential-workflow | Linear chain |
| iterative-workflow | Critic loop |
| parallel-workflow | Parallel + join |
| **conditional-workflow** | Router (this app) |

All default to **8080** in `application.yml`.