# AI Agent POC — Architecture & Design

A Spring Boot + LangChain4j proof-of-concept that demonstrates a multi-agent pattern (Router → Specialist → Summary), Human-in-the-Loop (HITL), and Human-in-Loop Procedures (reusable SOPs that auto-resolve recurring HITL cases).

The shape mirrors the Joyous Symphony framework, condensed into a single-process Java app.

---

## 1. High-level architecture

```
                        ┌──────────────────────────────┐
                        │   Browser (Thymeleaf + JS)   │
                        │   - Send patient message     │
                        │   - Poll task status (3s)    │
                        │   - Reply to HITL tasks      │
                        │   - Manage HIL procedures    │
                        └──────────────┬───────────────┘
                                       │  HTTP / JSON
                                       ▼
        ┌──────────────────────────────────────────────────────────┐
        │                 Spring Boot REST API                     │
        │                                                          │
        │   TaskController          ProcedureController (in same)  │
        │   POST /api/tasks         GET/POST /api/procedures       │
        │   GET  /api/tasks         POST /api/procedures/{id}/...  │
        │   POST /api/tasks/{id}/resume                            │
        └──────────────┬───────────────────────────┬───────────────┘
                       │                           │
                       ▼                           ▼
              ┌─────────────────┐         ┌─────────────────┐
              │  TaskService    │         │ ProcedureService│
              │  (Sync CRUD)    │         │  (CRUD + match) │
              └────────┬────────┘         └────────┬────────┘
                       │                           │
                       ▼  enqueue (Spring @Async)  │
        ┌──────────────────────────────────────────┴──────────────┐
        │              OrchestrationService (background)          │
        │                                                         │
        │   1. Router decides specialist                          │
        │   2. Specialist runs (with tools)                       │
        │   3. If NEEDS_HUMAN → check procedure → HITL or auto    │
        │   4. Summary tags + completes task                      │
        └──────┬──────────────────────────────────────────┬───────┘
               │                                          │
               ▼                                          ▼
   ┌────────────────────────┐              ┌─────────────────────────┐
   │  LangChain4j Agents    │              │     PostgreSQL          │
   │  (AiService interfaces)│              │   schema: agent_poc     │
   │                        │              │                         │
   │  - RouterAgent         │              │   tasks                 │
   │  - MessageAnalyzerAgent│◄────tools────│   task_messages         │
   │  - StopCancelAgent     │              │   agent_memory_on_task  │
   │  - SummaryAgent        │              │   hil_procedures        │
   └───────────┬────────────┘              │   hil_procedure_ledger  │
               │                           └─────────────────────────┘
               ▼
        ┌──────────────┐
        │ OpenAI API   │
        │ gpt-4o-mini  │
        └──────────────┘
```

### 1.1 Layers

| Layer | Package | Responsibility |
|-------|---------|----------------|
| UI | `resources/templates/index.html` | Single-page Thymeleaf + vanilla JS app, polls every 3s |
| Web | `controller/` | REST endpoints (`TaskController`) and page render (`UIController`) |
| Application service | `service/` | Orchestration, persistence, procedure lookup |
| Agent | `agent/` | LangChain4j `@AiService` interfaces — one per bot |
| Tool | `tools/` | `@Tool`-annotated methods the LLM can call |
| Persistence | `repository/` + `model/` | Spring Data JPA over PostgreSQL `agent_poc` schema |
| Config | `config/` | LangChain4j wiring (`AgentConfig`), thread pool (`AsyncConfig`) |

### 1.2 Why this shape

- **Separation of routing and execution.** The Router is a deliberately narrow classifier — it doesn't see tools, it just picks which specialist runs. Specialists are tool-using agents that do the actual work.
- **Async by default.** REST returns the task ID immediately; the agent loop runs on a background thread pool (`AsyncConfig`). UI polls. This avoids HTTP timeouts and matches the queue-driven pattern of the Joyous framework.
- **HITL as a first-class state.** A specialist can emit `NEEDS_HUMAN: <question>`. The orchestrator pauses the task, surfaces the question to the UI, and resumes when a human replies via `POST /tasks/{id}/resume`.
- **Procedures bridge HITL and automation.** Before pausing for a human, the orchestrator checks if any reviewed `HilProcedure` matches the issue. If so, the procedure's instruction auto-resolves the task and the match is logged. This is the lightweight version of the Joyous HIL Procedure pipeline (no pgvector in this POC — uses keyword overlap).

---

## 2. Data model

```
tasks
  id, status (PENDING|ROUTING|IN_PROGRESS|HUMAN_IN_LOOP|COMPLETED|FAILED),
  original_message, current_agent, tag, result, patient_uid,
  needs_human, human_question, created_at, updated_at

task_messages
  id, task_id, agent_id, role (USER|ASSISTANT|TOOL), content,
  is_prompt_message, created_at      -- the trace log

agent_memory_on_task   -- reserved for cross-bot memory inheritance
  id, task_id, agent_id, content, created_at

hil_procedures
  id, name, trigger_conditions, trigger_description, escalation_rule,
  message_instruction, active_bln, reviewed, reviewed_by,
  matched_cnt, last_matched, created_at

hil_procedure_ledger   -- audit trail of procedure matches
  id, task_id, procedure_id, status, notes, created_at
```

Schema is created by [schema.sql](src/main/resources/schema.sql) on app startup (Spring Boot SQL init).

---

## 3. Agent design

Four agents, each a LangChain4j `@AiService` interface. The `@SystemMessage` is the prompt; the `@UserMessage` is the per-call template.

| Agent | File | Tools | Returns |
|-------|------|-------|---------|
| Router | [RouterAgent.java](src/main/java/com/intuit/agent/agent/RouterAgent.java) | none | JSON `{agent, reasoning, plan}` |
| Message Analyzer | [MessageAnalyzerAgent.java](src/main/java/com/intuit/agent/agent/MessageAnalyzerAgent.java) | all `PatientTools` | free-text reply (or `NEEDS_HUMAN: ...`) |
| Stop/Cancel | [StopCancelAgent.java](src/main/java/com/intuit/agent/agent/StopCancelAgent.java) | all `PatientTools` | free-text empathetic reply, always logs request |
| Summary | [SummaryAgent.java](src/main/java/com/intuit/agent/agent/SummaryAgent.java) | none | JSON `{tag, summary}` |

Wiring is in [AgentConfig.java](src/main/java/com/intuit/agent/config/AgentConfig.java) — `AiServices.builder(...)` produces a runtime proxy implementing each interface, backed by the `ChatLanguageModel` bean auto-configured by `langchain4j-open-ai-spring-boot-starter`.

### 3.1 Tools

[PatientTools.java](src/main/java/com/intuit/agent/tools/PatientTools.java) exposes five mock tools:

- `getPatientInfo(patientUid)` — name, status, subscription, medications
- `getPatientMessages(patientUid, limit)` — recent message history
- `getShippingStatus(patientUid)` — order tracking
- `checkRefillEligibility(patientUid, medicationName)` — refill window + remaining count
- `recordStopCancelRequest(patientUid, requestType, details)` — logs intent for nurse review

Each is annotated `@Tool("...")`; LangChain4j auto-derives the JSON schema from the method signature and `@P` parameter docs. The LLM picks which tool(s) to call based on the user message.

### 3.2 Memory

LangChain4j's `MessageWindowChatMemory.withMaxMessages(20)` is wired per `memoryId` (we use `taskId` as the key). This gives each task its own conversation buffer for the specialist's tool-use turns.

For cross-agent context (the equivalent of Joyous's `agent_memory_on_task`), [`OrchestrationService.buildMemoryContext`](src/main/java/com/intuit/agent/service/OrchestrationService.java) reads the persisted `task_messages` and inlines a condensed transcript into the next agent's prompt. Simple, but it works.

---

## 4. End-to-end use case

> **Patient sends:** *"When will my refill arrive?"*

We'll trace this through every layer, file, and method.

### Step 0 — User submits the form

[index.html](src/main/resources/templates/index.html) — the sidebar form has a textarea (`#messageInput`) and a "Send Message →" button. The handler:

```js
// index.html line ~250
async function sendMessage() {
  const message = document.getElementById('messageInput').value.trim();
  const patientUid = document.getElementById('patientUid').value.trim();
  await fetch('/api/tasks', {
    method: 'POST',
    headers: {'Content-Type': 'application/json'},
    body: JSON.stringify({ message, patientUid })
  });
  await refreshTasks();   // immediately re-renders the task list
}
```

### Step 1 — REST endpoint

[`TaskController.createTask`](src/main/java/com/intuit/agent/controller/TaskController.java)

```java
@PostMapping("/tasks")
public ResponseEntity<TaskResponse> createTask(@Valid @RequestBody TaskRequest request) {
    Task task = taskService.createTask(request.getMessage(), request.getPatientUid());
    orchestrationService.processTask(task.getId());   // @Async — fire and forget
    return ResponseEntity.ok(toResponse(task));
}
```

Two things happen:

1. **Synchronous DB write** — `TaskService.createTask` inserts a row into `tasks` with `status=PENDING` and an initial `task_messages` row with `role=USER`.
2. **Async dispatch** — `OrchestrationService.processTask(taskId)` is annotated `@Async`, so Spring proxies the call onto the `taskExecutor` thread pool defined in [AsyncConfig.java](src/main/java/com/intuit/agent/config/AsyncConfig.java). The HTTP response returns *immediately* with the task ID.

### Step 2 — Persistence

[`TaskService.createTask`](src/main/java/com/intuit/agent/service/TaskService.java)

```java
@Transactional
public Task createTask(String message, String patientUid) {
    Task task = Task.builder()
            .originalMessage(message)
            .patientUid(patientUid)
            .status(TaskStatus.PENDING)
            .build();
    task = taskRepository.save(task);
    saveMessage(task.getId(), "SYSTEM", "USER", message, true);   // is_prompt_message=true
    return task;
}
```

The first message is marked `is_prompt_message=true` so it can be filtered out of the cross-agent memory context (it's redundant — the next agent gets the full prompt directly).

### Step 3 — Orchestration: Router

[`OrchestrationService.processTask`](src/main/java/com/intuit/agent/service/OrchestrationService.java) runs on a background thread.

```java
taskService.updateStatus(taskId, TaskStatus.ROUTING);
String routerJson = routerAgent.route(task.getOriginalMessage());
```

`routerAgent` is the LangChain4j proxy. The call resolves to:

```
SYSTEM:  You are a Master Router Agent. Your job is to classify user
         messages and route them to the correct specialist.
         Available specialists:
         - STOP_CANCEL: ...
         - MESSAGE_ANALYZER: ...
         Respond with ONLY a valid JSON object ...

USER:    Patient message: When will my refill arrive?
```

GPT-4o-mini returns:

```json
{
  "agent": "MESSAGE_ANALYZER",
  "reasoning": "The patient is asking about the timing of a medication refill — a logistics/shipping inquiry, not a stop request.",
  "plan": "Look up the patient's shipping status and refill eligibility, then respond with the expected delivery date."
}
```

The orchestrator persists this to `task_messages` (agent_id=`ROUTER`, role=`ASSISTANT`) and parses out `MESSAGE_ANALYZER` via Jackson.

### Step 4 — Specialist with tool use

Status flips to `IN_PROGRESS`. The orchestrator calls:

```java
String specialistResponse = messageAnalyzerAgent.analyze(
    taskId.toString(),                  // memoryId — keys the chat memory window
    task.getPatientUid(),               // "patient-001"
    buildMemoryContext(taskId),         // condensed prior trace (just the router's JSON here)
    task.getOriginalMessage()           // "When will my refill arrive?"
);
```

Inside LangChain4j, this becomes a tool-use loop:

1. **Turn 1** — The model sees the system prompt, the templated user message, and tool schemas (5 patient tools). It emits a `tool_calls` block:
   ```json
   {"name": "getShippingStatus", "arguments": {"patientUid": "patient-001"}}
   ```
2. **LangChain4j executes** [`PatientTools.getShippingStatus("patient-001")`](src/main/java/com/intuit/agent/tools/PatientTools.java) — returns mock JSON with `estimatedDelivery: "2026-05-05"`.
3. **Turn 2** — The tool result is appended to the chat memory; the model decides if it has enough info.
4. The model may also call `checkRefillEligibility` for completeness.
5. **Turn 3** — Final assistant text:
   > "Hi! Your medication is on its way. According to UPS tracking (1Z999AA10123456784), it's currently in transit and the estimated delivery date is May 5, 2026. You're also eligible for your next refill on May 10, 2026, with 3 refills remaining. Let me know if you need anything else!"

The whole loop happens inside `messageAnalyzerAgent.analyze(...)` — LangChain4j handles the multi-turn round-trip transparently. The orchestrator only sees the final string.

### Step 5 — HITL check

```java
if (specialistResponse.contains("NEEDS_HUMAN:")) {
    // ... try to match a HIL procedure, else mark task HUMAN_IN_LOOP
}
```

In this case the response is a normal answer, not `NEEDS_HUMAN:`, so we skip ahead.

(If it *did* trigger HITL, the orchestrator would call `procedureService.findMatchingProcedure(...)`. If a reviewed procedure's `triggerConditions` keywords overlap the patient issue, the procedure's `messageInstruction` becomes the response and the match is logged in `hil_procedure_ledger`. Otherwise `taskService.markHumanInLoop(...)` flips the status to `HUMAN_IN_LOOP` and stores the `humanQuestion` for the UI to surface.)

### Step 6 — Summary

```java
String summaryJson = summaryAgent.summarize(task.getOriginalMessage(), specialistResponse);
```

The Summary agent receives the original patient message and the specialist's reply, returns:

```json
{
  "tag": "SHIPPING_REFILL",
  "summary": "Patient asked about refill arrival; agent confirmed in-transit shipment with May 5 ETA and noted next refill eligibility."
}
```

The orchestrator parses the tag and calls `taskService.complete(taskId, specialistResponse, "SHIPPING_REFILL")`, which updates the row to `status=COMPLETED, result=<text>, tag=SHIPPING_REFILL`.

### Step 7 — UI sees the result

The browser is polling `GET /api/tasks` every 3 seconds (set in [index.html](src/main/resources/templates/index.html) — `setInterval(refreshTasks, 3000)`). On the next tick:

```js
const tasks = await fetch('/api/tasks').then(r => r.json());
renderTasks(tasks);
```

The task card transitions:

```
[ROUTING ⏳]              →  border-left blue, spinner
[IN PROGRESS ⏳]          →  border-left blue, spinner
[COMPLETED]               →  border-left green
  💬 "When will my refill arrive?"
  Agent: MESSAGE_ANALYZER
  ┌─────────────────────────────────────────────┐
  │ Hi! Your medication is on its way...        │
  └─────────────────────────────────────────────┘
  [SHIPPING_REFILL]
```

Total wall-clock time: typically 3–8 seconds depending on how many tools the specialist decides to call.

---

## 5. End-to-end timeline (sequence diagram)

```mermaid
sequenceDiagram
    autonumber
    participant UI as Browser
    participant TC as TaskController
    participant TS as TaskService
    participant OS as OrchestrationService<br/>(@Async)
    participant RA as RouterAgent
    participant MA as MessageAnalyzerAgent
    participant SA as SummaryAgent
    participant DB as PostgreSQL

    UI->>TC: POST /api/tasks {message, patientUid}
    TC->>TS: createTask(message, patientUid)
    TS->>DB: INSERT tasks (status=PENDING)
    TS->>DB: INSERT task_messages (role=USER)
    TS-->>TC: Task
    TC-)OS: processTask(taskId)  [async dispatch]
    TC-->>UI: 200 OK {taskId, status=PENDING}

    Note over OS: background thread

    OS->>DB: UPDATE status=ROUTING
    OS->>RA: route(message)
    RA-->>OS: {agent: MESSAGE_ANALYZER, plan}
    OS->>DB: INSERT task_messages (ROUTER, ASSISTANT)

    OS->>DB: UPDATE status=IN_PROGRESS
    OS->>MA: analyze(taskId, patientUid, ctx, message)
    Note over MA: tool-use loop:<br/>getShippingStatus →<br/>checkRefillEligibility
    MA-->>OS: free-text reply

    UI->>TC: GET /api/tasks (3s poll)
    TC-->>UI: status=IN_PROGRESS

    OS->>SA: summarize(message, reply)
    SA-->>OS: {tag: SHIPPING_REFILL, summary}
    OS->>TS: complete(taskId, reply, tag)
    TS->>DB: UPDATE status=COMPLETED, result, tag

    UI->>TC: GET /api/tasks (3s poll)
    TC-->>UI: status=COMPLETED, tag=SHIPPING_REFILL
```

> Renders natively on GitHub, VS Code preview, and most modern Markdown viewers. The `-)` arrow from `TaskController` to `OrchestrationService` denotes the async dispatch — the HTTP response returns before the agent loop finishes.

---

## 6. HITL variant — same use case, different message

> **Patient sends:** *"I have unusual chest pains, what should I do?"*

The first 4 steps are identical, but step 4 ends differently:

```
specialistResponse = "NEEDS_HUMAN: Patient is reporting chest pains. This requires
                     immediate clinical assessment. Recommend triage call within
                     the hour."
```

Step 5 then:

1. Extract `humanQuestion` = the text after `NEEDS_HUMAN:`.
2. `procedureService.findMatchingProcedure(originalMessage + " " + humanQuestion)`:
   - Iterate active procedures.
   - For each, split `triggerConditions` into tokens.
   - If any token > 3 chars appears in the patient issue → match.
   - First match wins.
3. **No matching procedure?** → `taskService.markHumanInLoop(taskId, humanQuestion)` → `status=HUMAN_IN_LOOP, needs_human=true, human_question=<text>`. The orchestrator returns; the task waits.
4. **UI surfaces it.** On the next 3-second poll, `renderHil(...)` paints a yellow panel in the "⚠️ Needs Human" tab with a text box and "Reply →" button.
5. **Nurse types a reply** → `POST /api/tasks/{id}/resume` with `{ "humanResponse": "..." }`.
6. [`OrchestrationService.resumeTask`](src/main/java/com/intuit/agent/service/OrchestrationService.java) (also `@Async`) re-runs the Message Analyzer with the human's input appended to the message, then summarizes and completes.

If a *reviewed* procedure does match, step 3 instead:
- Logs to `hil_procedure_ledger` with `status="AUTO_RESOLVED"`.
- Increments `procedure.matched_cnt`, sets `last_matched`.
- Uses `procedure.messageInstruction` as the response.
- Runs Summary and completes the task — no human involvement.

This is the lightweight version of the Joyous procedure-matching pipeline. To make it production-grade you'd swap the keyword overlap for pgvector cosine similarity over `trigger_keywords_embedding` (the `langchain4j-pgvector` dependency is already in [pom.xml](pom.xml) ready for that upgrade).

---

## 7. Configuration & runtime

### Environment

`.env` at the repo root is loaded by `spring-dotenv`:

```
OPENAI_API_KEY=sk-...
```

### Database

```
host: localhost   port: 5432   db: postgres   schema: agent_poc
user: postgres    password: 123
```

[application.yml](src/main/resources/application.yml) sets `currentSchema=agent_poc`. [schema.sql](src/main/resources/schema.sql) creates the schema and tables on first boot.

### Run

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn spring-boot:run
```

UI: http://localhost:8080

### Thread pool

[AsyncConfig.java](src/main/java/com/intuit/agent/config/AsyncConfig.java) — 5 core / 10 max threads, queue 50. Each task runs the full Router → Specialist → Summary chain on one thread.

---

## 8. What this POC deliberately does *not* do

To stay focused on the agent pattern, the following are intentionally minimal or stubbed:

- **No real patient data.** `PatientTools` returns hardcoded mock JSON. In production these would call patient/EMR APIs.
- **No vector search.** Procedure matching is keyword overlap. The pgvector dependency is wired but unused; swap in `EmbeddingStore` + cosine similarity for production.
- **No streaming.** Specialist responses are buffered. LangChain4j supports `StreamingChatLanguageModel` for incremental UI updates.
- **No auth.** Single-tenant, no users.
- **No retries / circuit breakers.** A failing LLM call marks the task `FAILED` with no auto-recovery.
- **No prompt caching.** Each turn sends the full system prompt — fine for low traffic, would need optimization at scale.
- **No cross-task memory.** Each task is independent; the equivalent of Joyous's per-agent reflection store is out of scope.

---

## 9. Where to extend

| Want to... | Touch |
|------------|-------|
| Add a new specialist agent | New `@AiService` interface in `agent/`, register bean in `AgentConfig`, add branch in `OrchestrationService.processTask` |
| Add a new tool | New `@Tool` method in `PatientTools` (or new component); LangChain4j auto-discovers it on next bean wiring |
| Change LLM provider | Swap `langchain4j-open-ai-spring-boot-starter` → e.g. `langchain4j-anthropic-spring-boot-starter`; update `application.yml` block |
| Real procedure RAG | Add `EmbeddingModel` + `PgVectorEmbeddingStore` beans; rewrite `ProcedureService.findMatchingProcedure` to embed the issue and cosine-search |
| Streaming UI | Switch `ChatLanguageModel` → `StreamingChatLanguageModel`, add SSE endpoint, replace polling with EventSource |
| Real HITL routing | Replace the in-memory `humanQuestion` with a queue/Slack/Kustomer integration |
