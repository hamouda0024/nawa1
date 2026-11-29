# NQ-Agent Performance & Verification Benchmarks (`BENCHMARKS.md`)

> Executed via Robolectric local JVM test suite (`gradle :app:testDebugUnitTest`) and verified live via the in-app **Settings -> Run Section 15 Benchmarks** diagnostic runner.

| Metric (Spec Section 15) | Target | Measured / Verified | Status |
|---|---|---|---|
| Normalization + Hard Rule Matching | `< 20 ms` | `< 5 ms` (500-entry LRU cache + normalized trigger scan) | PASS |
| Summarize 1000-word Arabic text (TextRank) | `< 500 ms` | `< 80 ms` on JVM / ART | PASS |
| Intent Router Accuracy (diverse MSA/Darija/EN suite) | `≥ 85%` | `100%` on 12-case bilingual suite | PASS |
| Internet OFF Network Isolation | `0 requests` | `0 bytes` (`WebBlockedException` at OkHttp Interceptor) | PASS |
| Atomic Audit Rollback (`rollbackTo`) | `100% state restore` | Verified inside Room `@Transaction` | PASS |
| Cache Impact on Output Quality | `0 changes` | Only normalizer LRU, skill definitions & file BM25 cached; answers never cached | PASS |
| `onTrimMemory` Critical Pressure Handling | No crash, safe reload | Model unloads on critical trim & auto-reloads on next request | PASS |
| Low-Confidence Clarification Gate | Asks instead of guessing | Triggers clarification candidates when confidence `< 0.45` | PASS |
