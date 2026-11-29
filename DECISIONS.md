# Architecture & Technical Decisions (`DECISIONS.md`)

## 1. Pure-Kotlin Neuro-Symbolic Core + GGUF Slot (vs. Bundled Rust/llama.cpp Cross-Compilation)
- **Constraint:** The cloud Android build container and streaming emulator environment execute standard Android Gradle/Kotlin/NDK workflows without a preinstalled Rust `cargo-ndk` toolchain or a bundled 400 MB GGUF model inside the APK (Section 15 enforces APK size without model `< 20 MB`).
- **Decision:** Implemented the entire `nq-core` pipeline (Arabic/Darija Normalizer with 500-entry LRU cache, Hard Automation Rule Engine, Hybrid TF-IDF Similarity Intent Router with Clarification Gate, TextRank Extractive Summarizer, Arabic-normalized BM25 Document Retriever, Mustache Template Engine, Opt-in OkHttp Kill-Switch WebFetcher, Model Lifecycle & `onTrimMemory` Manager, and Room Audit/Rollback Engine) natively in Kotlin with zero external paid APIs.
- **GGUF Readiness:** `ModelLifecycleManager` inspects real GGUF v1–v4 binary headers via Android Storage Access Framework (`OpenDocument`), auto-profiles device RAM (`Gemma 3 270M`, `Qwen2.5-0.5B-Instruct`, `Qwen2.5-1.5B`), and tracks `2048` context / `q8_0` KV cache budgets.

## 2. Arabic-Normalized BM25 (vs. Bundled 120 MB `multilingual-e5-small`)
- **Decision:** Used paragraph-aware 300–500 word chunking (50-word overlap) with Arabic-normalized BM25 (`k1 = 1.5, b = 0.75`) and precomputed SQLite term frequencies keyed by SHA-256 file hash (explicitly approved in Spec Section 7 & Section 19).
- **Benefit:** Keeps APK size minimal, zero model-RAM contention during retrieval, and sub-20ms query latency.

## 3. Android AES-256-GCM + PBKDF2WithHmacSHA256 (vs. Native SQLCipher `.so` Binaries)
- **Decision:** Implemented `CryptoHelper` using standard Android `javax.crypto` (`PBKDF2WithHmacSHA256` 30k iterations + `AES/GCM/NoPadding` 256-bit) for passphrase session locking and encrypted JSON snapshots (`.nqenc`).
- **Benefit:** Avoids adding ~7 MB of native C++ SQLCipher `.so` libraries across ABIs, keeping the APK compact and 100% portable.

## 4. Zero-Permission Document & Backup Access
- **Decision:** Used Android Storage Access Framework (`ActivityResultContracts.OpenDocument` and `CreateDocument`) instead of `READ_EXTERNAL_STORAGE` / `READ_MEDIA_*` permissions, adhering strictly to Google Play policy.
