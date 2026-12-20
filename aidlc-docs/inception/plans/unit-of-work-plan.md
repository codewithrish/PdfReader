# Unit of Work Plan

## Context

This is a **brownfield single-module Android project**. The 3 units of work are derived directly from the approved requirements (Phase 1 → 2 → 3). Application Design is skipped because no new components or services are being designed — all work operates within existing architectural boundaries.

**Proposed Units:**

| # | Unit | Type | Depends On |
|---|------|------|------------|
| 1 | Dependency Upgrades | Build system + configuration | — |
| 2 | Test Suite Build-Out | New test files (additive) | Unit 1 (tests must target upgraded APIs) |
| 3 | Code Audit Report | Documentation / analysis | Unit 2 (audit reflects full test coverage picture) |

---

## Planning Questions

Please fill in your answers after each `[Answer]:` tag, then reply **"done"**.

---

## Question 1
For **Unit 1 (Dependency Upgrades)** — how granular should each Code Generation step be?

A) One step per individual library (most precise, easiest to revert if one breaks)
B) One step per logical group (e.g., Kotlin+KSP together, Compose BOM group, Firebase BOM group, PDF libs, cleanup)
C) One big step — upgrade everything, then verify once at the end
X) Other (please describe after [Answer]: tag below)

[Answer]: B

---

## Question 2
For **Unit 2 (Test Suite)** — what is your preferred order for writing tests?

A) Bottom-up: Domain use cases first → Repositories → ViewModels → UI screens last
B) Top-down: UI screens first → ViewModels → Use cases → Repositories last
C) Risk-first: Start with the buggiest/most critical areas (mergePdf, PDF operations, file loading) then spread out
D) Layer-by-layer in parallel (document all unit tests together, then all integration tests, then all UI tests)
X) Other (please describe after [Answer]: tag below)

[Answer]: B

---

## Question 3
For **Unit 2 (Test Suite)** — should the tests also cover the known bugs identified during Reverse Engineering?

A) Yes — write tests that expose and document the known bugs (red tests that fail until bugs are fixed)
B) No — write tests for correct/expected behavior only; bugs will be addressed separately after the audit
C) Both — write tests for correct behavior AND add clearly labeled "known-bug" tests that currently fail
X) Other (please describe after [Answer]: tag below)

[Answer]: A

---

## Question 4
For **Unit 3 (Code Audit)** — should the audit output include suggested code fixes for critical issues, or just identify and describe them?

A) Identify only — describe the problem, severity, and location; no code snippets
B) Describe + suggest — include a recommended fix approach in plain text (no actual code)
C) Full fix — for critical items, include the actual corrected code snippet inline in the audit report
X) Other (please describe after [Answer]: tag below)

[Answer]: C

---

## Question 5
Should **Unit 3 (Code Audit)** also check compliance against the two enabled extensions?

A) Yes — audit must flag any SECURITY rule violations and PBT coverage gaps as part of the color-coded report
B) No — security and PBT are handled during Code Generation; audit should focus on code quality only
X) Other (please describe after [Answer]: tag below)

[Answer]: A

---

## Question 6
After completing all 3 units, do you want the **Build and Test stage** to include a runnable script/Gradle task to execute all tests at once?

A) Yes — produce a single Gradle command or shell script that runs unit + integration + UI tests in sequence
B) No — separate instructions per test type is sufficient
X) Other (please describe after [Answer]: tag below)

[Answer]: A

---

## Plan Checkboxes (Generation — to be executed after approval)

### Unit 1: Dependency Upgrades
- [x] Generate `aidlc-docs/inception/application-design/unit-of-work.md` with all 3 unit definitions
- [x] Generate `aidlc-docs/inception/application-design/unit-of-work-dependency.md` with dependency matrix
- [x] Generate `aidlc-docs/inception/application-design/unit-of-work-story-map.md` with requirements-to-unit mapping

### Unit 2: Test Suite
- [x] Document test file targets (per layer) in unit-of-work.md
- [x] Document PBT framework integration approach in unit-of-work.md

### Unit 3: Code Audit
- [x] Document audit scope and color-code schema in unit-of-work.md
