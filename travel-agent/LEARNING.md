# Travel agent — learning guide

Single-module demo: **LangGraph4j** orchestrates the trip, **LangChain4j** optionally parses natural language, **Postgres** stores graph checkpoints.

## 1. End-to-end flow (what to click)

```text
UI / POST /api/travel/start  (trip notes)
        │
        ▼
NaturalLanguageTravelParser  →  TripTextRules (always) + ChatModel (if LLM_ENABLED)
        │
        ▼
TravelWorkflowService.start  →  LangGraph invoke (new thread id = workflow id)
        │
        ▼
Graph nodes (see §2)  →  TravelAgents  →  Flight / Weather / Hotel / Invoice providers
        │
        ▼
interruptBefore (HITL)  →  graph pauses  →  JSON response with pendingHitl
        │
        ▼
POST …/flight/approve  →  TravelWorkflowService.resume  →  graph continues
        … hotel steps …
        ▼
COMPLETED  →  final invoice in state; checkpoint + HITL row updated in Postgres
```

## 2. LangGraph4j (read these files in order)

| Step | File | Idea |
|------|------|------|
| 1 | `workflow/TravelWorkflowState.java` | All keys the graph reads/writes (`AgentState` + `Channels`) |
| 2 | `workflow/TravelWorkflowGraphFactory.java` | `StateGraph`: nodes, edges, `interruptBefore` for each human step |
| 3 | `config/LangGraphCheckpointConfig.java` | `PostgresSaverV2` — state survives restarts |
| 4 | `workflow/TravelWorkflowService.java` | `graph.invokeSync`, `updateState`, resume after approve |

**HITL breakpoints** (graph stops *before* the node runs; user input is merged via `updateState` + resume):

- `flightApproval` → pick flight  
- `hotelRequirements` → NL hotel preferences (or skip — no separate opt-in step)  
- `hotelApproval` → pick hotel  
- `finalBookingApproval` → pay  

## 3. “Agents” (not separate LLMs — plain Java services)

`service/TravelAgents.java` is a thin façade the graph calls:

| Method | Provider interface | Default (learning) | Live backend |
|--------|-------------------|--------------------|--------------|
| `searchFlightOptions` | `FlightSearchProvider` | `MockFlightSearchProvider` | `AviationStackFlightSearchProvider` (REST) |
| `forecast` | `WeatherProvider` | `MockWeatherProvider` | `WeatherApiComProvider` (REST) |
| `searchHotels` | `HotelSearchProvider` | `MockHotelSearchProvider` | `TavilyHotelSearchProvider` (MCP) |
| `quotation` / `finalInvoice` | — | `InvoiceCalculator` (in-app) | same |

Wiring is in `config/TravelProviderConfiguration.java` via `app.integrations.flights|hotels|weather` = `mock` | `aviationstack` | `tavily` | `weatherapi`.

## 4. LangChain4j (optional NL parsing)

| File | Role |
|------|------|
| `llm/TripTextRules.java` | Regex/rules — works without any API key |
| `llm/NaturalLanguageTravelParser.java` | If `app.llm.enabled=true` and `OPENAI_API_KEY` set, merges LLM JSON on top of rules |
| `config/TravelLlmProperties.java` | `app.llm.enabled` |

**Learning default:** LLM off; trip text still parses (“Bangalore to Delhi…”) via rules only.

## 5. MCP (one hotel tool)

Tavily exposes MCP at HTTP URL with tool `tavily_search`.

```text
TavilyHotelSearchProvider.search()
    → McpHttpClient.callTool(url, "tavily_search", { query, max_results, … })
    → JSON results[]  →  map to HotelOption
```

Only class you need for MCP: `mcp/McpHttpClient.java` (initialize + tools/call + parse SSE/JSON).

Flights and weather are **not** MCP here — they use straight REST (`AviationStackHttpClient`, `WeatherApiComProvider`) so you can compare “HTTP tool” vs “MCP tool” patterns.

## 6. Run for learning (no external API keys)

```bash
set SPRING_PROFILES_ACTIVE=development
mvn spring-boot:run
```

`application-development.yml` uses **mock** flight/hotel/weather and **LLM off**. Postgres via Docker Compose (or set `DB_*`).

Open http://localhost:8080/ and run a full trip with HITL.

## 7. Turn on live integrations

In `application.yml` or `application-development.yml`:

```yaml
app:
  integrations:
    flights: aviationstack
    hotels: tavily
    weather: weatherapi
```

Set keys in `.env`: `AVIATIONSTACK_API_KEY`, `TAVILY_API_KEY`, `WEATHER_API_KEY`. Restart.

## 8. REST map (minimal)

| Action | Endpoint |
|--------|----------|
| Start | `POST /api/travel/start` `{ "tripNotes": "…" }` |
| Status | `GET /api/travel/{id}` |
| Approve flight / hotel / booking | `POST …/flight/approve`, `…/hotel/requirements`, `…/hotel/skip`, `…/hotel/approve`, `…/booking/approve` |

More detail: `HELP.md`.