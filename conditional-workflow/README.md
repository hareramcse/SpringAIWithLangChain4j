# conditional-workflow

A Spring Boot application on port **8084** that demonstrates **conditional routing** in LangGraph4j through one use case: **automated content moderation**. A post is formatted, classified, then sent down exactly one of three outcomes—publish, human review queue, or automatic rejection.

**Stack:** Spring Boot · LangGraph4j (`addConditionalEdges`) — no external LLM; rules are plain Java

---

## The use case: moderate before publish

Social and community products need a pipeline that:

1. **Normalizes** input (who posted, what they said).
2. **Classifies** risk (spam, new user, trusted user).
3. **Acts** with a different downstream effect per class—without running the other actions.

That is a **router** after a classifier node. Only one terminal branch executes; approve, flag, and reject are separate nodes so policy changes stay localized.

---

## Graph

```text
START → format_post → analyze_content ─┬→ approve_post ─────► END
                                         ├→ flag_for_review ► END
                                         └→ reject_post ─────► END
```

| Node | Role |
|------|------|
| `format_post` | Builds `formatted_post`: `User (reputation) says: …` |
| `analyze_content` | Sets `content_flag` from deterministic rules |
| `approve_post` / `flag_for_review` / `reject_post` | Sets human-readable `result` for that outcome |

**Router** `routeModeration` runs on a conditional edge after `analyze_content`. It returns the **next node name**; LangGraph4j maps that key via `addConditionalEdges`.

---

## Classification rules

Evaluated on lowercased `post_content` and `user_reputation`:

| Order | Condition | `content_flag` | Branch |
|-------|-----------|----------------|--------|
| 1 | Content contains `spam` or `buy now` | `rejected` | `reject_post` |
| 2 | Else `user_reputation` is `new_user` | `review` | `flag_for_review` |
| 3 | Else | `approved` | `approve_post` |

**Terminal messages**

| Branch | `result` (example) |
|--------|---------------------|
| Approve | Post published successfully to the timeline. |
| Flag | Post sent to the human moderation queue. |
| Reject | Post automatically deleted due to policy violation. |

---

## API

**Request**

```http
POST /api/moderation/run
Content-Type: application/json

{
  "postContent": "Check out this amazing new product!",
  "userReputation": "new_user"
}
```

**Response**

| Field | Meaning |
|-------|---------|
| `formattedPost` | Normalized line shown to moderators |
| `contentFlag` | `approved`, `review`, or `rejected` |
| `result` | Outcome message for the chosen branch |

**Walk-through:** A `new_user` posting benign marketing copy gets `review` (not auto-published). The same text from a `trusted` user with no spam keywords gets `approved`. A `trusted` user posting `spam buy now` still gets `rejected` because content rules run first.

No API keys or mock flags—behavior is entirely in `ModerationGraphFactory`.

---

## Run and test

```bash
mvn spring-boot:run
```

| Resource | URL |
|----------|-----|
| UI | http://localhost:8084/ |
| API | `POST /api/moderation/run` |

```bash
mvn test
```

Details: [LEARNING.md](LEARNING.md).

---

## Related demos

| App | Port | Pattern |
|-----|------|---------|
| sequential-workflow | 8082 | Fixed A → B chain |
| iterative-workflow | 8081 | Loop until approved |
| parallel-workflow | 8083 | Concurrent critics |
| **conditional-workflow** | 8084 | Branch on classifier |