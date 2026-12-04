# Typed Chat Flow Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Replace dynamic business payload maps with DTOs/records and remove unused state without changing the agreed transfer/topup demo behavior.

**Architecture:** Strict JSON ingress creates a typed request and the original canonical hash. Typed task state flows through one AI call, a task processor and two short JPA transactions. Presenters build typed public blocks directly; tolerant codecs read old persisted JSON without rewriting it.

**Tech Stack:** Java21, Spring Boot/JPA/Lombok/Liquibase, existing Spring AI HTTP adapter, React/TypeScript, Azure default and Ollama optional.

**Spec:** User explicitly retains transfer, mobile topup, text/images, corrections, history and retry. Existing AGENTS/API contracts define the behavior. This plan is the concrete design for that approved scope.

## Global constraints

- Preserve six POST outer fields and current useful public draft fields, IDs, cursor order and null semantics.
- Keep four tables, JPA entities, Liquibase history, short transactions, ownership, attempt/base/version fences. No schema migration required.
- Preserve raw request hash semantics: omitted/null, explicit/implicit selection type, numeric categories. Raw JsonNode is allowed only at ingress/upstream/persisted JSON boundaries.
- No Map<String,Object>, Json.map, dynamic metadata bags or map-backed DTO wrappers in production flow. Genuine typed lookup indexes such as Map<AccountKey,Recipient> may remain.
- Keep Spring AI integration and both configured providers; remove unused future answer/summarize DTO scaffolding, not supported runtime features.
- No secret/config/database reset. Use isolated feature branch in existing IDE workspace; main remains baseline db9caba.

## Shared interfaces (freeze before implementations)

Package `vn.sacompay.chat.model`:

- `Bank(String code,String name)`; `SourceAccount(String ref,String display)`.
- `SourceAccountOption(String ref,String display,long balance)` with `summary()`.
- `FieldStates(bank,accountNo,beneficiaryName,amount,sourceAccount,reference,phoneNumber)`, named String states and `state(String field)`/`with(String field,String state)`.
- `DraftProgress`: typed phase, missingFields, fieldStates, lastQuestion, policyCode, policyField; legacy JSON names retained where needed.
- `TaskDraft`: `draftId()`, `version()`, `status()`, `taskType()`, `amount()`, `sourceAccount()`, `progress()`, `copy()`, `withVersion(int)`, `withStatus(String)`.
- Concrete TransferDraft and MobileTopupDraft own known workflow fields and satisfy that interface. No arbitrary extension bag.

Package `vn.sacompay.chat.api.dto` (records, snake_case JSON):

- `MessageRequest(clientMsgId:String,type:MessageType,text:String,language:String,image:ImageInput,action:ActionInput)`.
- `ImageInput(mediaType:String,dataBase64:String)`.
- `ActionInput(type:ActionType,draftId:String,version:Integer,optionRef:String,changes:DraftChanges)`; omitted selection type defaults only through `effectiveType()`.
- `DraftChanges(bankCode:String,accountNo:String,amount:Long,reference:String,sourceAccountRef:String,phoneNumber:String)`.
- `InboundMessage(message:MessageRequest,payloadHash:String)` custom ingress decoder computes original hash before strict binding.
- `ChatMessage` typed role variants for user/Sami; public snapshots contain only fields currently whitelisted.
- `ChatBlock` text/notice/transfer_draft/topup_draft/option_list/amount_suggestions variants, immutable typed records. Options expose ref/label/detail only.
- `SendResponse(chatId,turnId,phase,userMessage,assistantMessage,imageEnabled)`; `OpenChatResponse(chatId,phase,messages,config)`; `HistoryPage(items,nextCursor,hasMore)`.
- Public draft view record construction via `DraftViews.from(TaskDraft)`; internal workflow never reaches FE.

`ProcessedTurn(TaskDraft draft,ChatPhase phase,List<ChatBlock> blocks,boolean closeDraft,boolean imageFailure)`.

## Review focus

1. Raw hash parity, strict numeric/string/enum input and omitted versus explicit null.
2. Legacy draft/replay/message read normalization without CLOB mutation or internal field leaks.
3. Final persisted version propagated into snapshot, options and amount chips; no-op typed edits do not advance version.
4. Rejected/ambiguous AI candidates, interrupted recipient/amount selection, image QR fallback after AI attempt.
5. Source/limits failures fail closed, task switches and stale actions remain fenced.

## Tasks

### 1. Shared models and characterization

- [ ] Add named common models; introduce typed generic JSON reading.
- [ ] Add hash parity, coercion/null, legacy read and public snapshot characterization tests before replacing boundaries.
- [ ] Confirm baseline suite and create refactor branch.

### 2. Typed transfer/topup domain

- [ ] Replace TransferDraft map wrapper with actual typed fields and known workflow state.
- [ ] Convert choices, policy, objections, verification, presenters and topup processor to typed models/blocks.
- [ ] Remove write-only sources/review_ready/is_new_recipient/source_options/action_button/_settings_fallback; keep field_states and pending selection/backlog.
- [ ] Make correction notice a per-turn flag; ignore retired/unknown old properties centrally.
- [ ] Adapt domain tests while retaining scenario assertions; replace arbitrary future_metadata wrapper test with known workflow copy tests.

### 3. Typed AI and banking adapters

- [ ] Construct UnderstandRequest directly; fixed candidate fields with Candidate<String>/Candidate<Long>.
- [ ] Preserve raw upstream validation, intent pruning, evidence and provider isolation; typed native Ollama request.
- [ ] Typed source accounts, banking envelopes and fixture snapshots; preserve meaningful lookup indexes and failure policies.
- [ ] Remove unused future API models and unused fixture helpers; retain Spring AI.
- [ ] Adapt AI/provider/banking tests and keep malformed wire cases.

### 4. Typed API, persistence and JSON compatibility

- [ ] Strict ingress DTO/hash; consolidate validators and delete redundant validator classes.
- [ ] Typed responses/messages/blocks and codecs for stored draft/message/replay JSON.
- [ ] Convert repository signatures and version finalization; retain all fences/transactions and old JSON bytes.
- [ ] Delete BasicChatPayload recursive whitelist and obsolete Json map helpers after consumers migrate.
- [ ] Adapt API/persistence/legacy tests, preserving assertions rather than weakening edge behavior.

### 5. Integrate, simplify frontend/contracts, verify

- [ ] Typed ChatService/ConversationOrchestrator/ProcessedTurn; remove duplicate mapper chains and transient helper code.
- [ ] Trim local FE draft types/branches for removed fields; isolate richer remote adapter models if needed.
- [ ] Update generators/contracts/Postman/docs only for deliberate redundant-field removals; retain public flow compatibility.
- [ ] Full Java/Node/FE tests and builds, architecture search forbidding dynamic payload maps.
- [ ] Copied DB read/replay/hash compatibility, Azure and Ollama smoke, Postman and browser verification.
- [ ] Fresh final review, fix important findings, commit verified result.
