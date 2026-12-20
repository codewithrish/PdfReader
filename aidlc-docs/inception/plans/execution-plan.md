# Execution Plan

## Detailed Analysis Summary

### Transformation Scope
- **Type**: Multi-phase brownfield improvement — no architectural transformation
- **Primary Changes**:
  1. Dependency version upgrades across `gradle/libs.versions.toml` and `app/build.gradle.kts`
  2. Full test suite creation across all layers (domain, data, UI — 146 source files)
  3. Color-coded code audit report covering all known bugs, security concerns, and technical debt
- **Related Components**: All layers affected — build system, core/domain, core/data, ui/screen, core/designsystem

### Change Impact Assessment

| Impact Area | Affected? | Description |
|-------------|-----------|-------------|
| User-facing changes | No (phases 1-3) | Dependency upgrades and tests do not change behavior; audit is documentation only |
| Structural changes | No | No new architectural layers or patterns introduced |
| Data model changes | No | `DocumentEntity`, `UserData`, and related models unchanged |
| API changes | No | Repository interfaces and use case signatures unchanged |
| NFR impact | Yes (positive) | Security posture improves via dependency upgrades; maintainability improves via test coverage |
| Build system changes | Yes | `libs.versions.toml` and `app/build.gradle.kts` updated for upgraded + new test dependencies |

### Component Relationships

```
PRIMARY: gradle/libs.versions.toml + app/build.gradle.kts
         (Phase 1 - Upgrades)
         |
         v
ALL LAYERS AFFECTED BY TESTING (Phase 2):
  core/domain/usecase/    <-- Unit tests
  core/data/repository/   <-- Unit + integration tests
  core/data/room/         <-- Integration tests (in-memory Room DB)
  core/datastore/         <-- Integration tests
  ui/screen/              <-- Compose UI tests
  core/analytics/         <-- Unit tests
  core/common/            <-- Unit tests

ALL LAYERS ANALYZED FOR AUDIT (Phase 3):
  All 146 source files    <-- Reviewed; audit report generated
```

### Risk Assessment

| Area | Risk | Reason |
|------|------|--------|
| Dependency upgrades overall | Medium | Majority are stable; PdfBox upgrade carries regression risk for split/merge |
| PdfBox Android upgrade | High | PDF manipulation is core functionality; API changes between versions possible |
| Compose BOM upgrade | Low–Medium | BOM upgrades are managed; deprecation warnings likely but breaking changes rare |
| Kotlin / KSP upgrade | Low | KSP version must stay aligned with Kotlin; well-documented compatibility matrix |
| Test suite creation | Low | Additive work; no functional changes to production code |
| Code audit | Low | Documentation only; no production code changes |

- **Overall Risk Level**: **Medium**
- **Rollback Complexity**: Easy (version catalog makes reverting individual upgrades trivial)
- **Testing Complexity**: Complex (146 source files × 3 test types)

---

## Workflow Visualization

```
INCEPTION PHASE
+------------------------------------------------------------------+
| COMPLETED  Workspace Detection                                    |
| COMPLETED  Reverse Engineering                                    |
| COMPLETED  Requirements Analysis                                  |
| SKIP       User Stories   (no user-facing changes in phases 1-3) |
| COMPLETED  Workflow Planning  (current)                           |
| SKIP       Application Design (no new components needed)          |
| EXECUTE    Units Generation   (3 distinct work units)             |
+------------------------------------------------------------------+
                    |
                    v
CONSTRUCTION PHASE
+------------------------------------------------------------------+
| UNIT 1: Dependency Upgrades                                       |
|   SKIP   Functional Design   (no new business logic)             |
|   SKIP   NFR Requirements    (tech stack already determined)      |
|   SKIP   NFR Design          (no NFR patterns to incorporate)     |
|   SKIP   Infrastructure Design (no cloud/infra changes)           |
|   EXECUTE Code Generation    (upgrade build files, cleanup deps)  |
+------------------------------------------------------------------+
                    |
                    v
+------------------------------------------------------------------+
| UNIT 2: Test Suite Build-Out                                      |
|   SKIP   Functional Design   (no new business logic)             |
|   SKIP   NFR Requirements    (Kotest already selected)            |
|   SKIP   NFR Design          (no NFR patterns to incorporate)     |
|   SKIP   Infrastructure Design (no cloud/infra changes)           |
|   EXECUTE Code Generation    (write all unit/integration/UI/PBT)  |
+------------------------------------------------------------------+
                    |
                    v
+------------------------------------------------------------------+
| UNIT 3: Code Audit                                                |
|   SKIP   Functional Design   (audit only, no new code)           |
|   SKIP   NFR Requirements    (N/A for audit)                      |
|   SKIP   NFR Design          (N/A)                                |
|   SKIP   Infrastructure Design (N/A)                              |
|   EXECUTE Code Generation    (generate code-audit.md report)      |
+------------------------------------------------------------------+
                    |
                    v
+------------------------------------------------------------------+
| EXECUTE  Build and Test                                           |
+------------------------------------------------------------------+
                    |
                    v
OPERATIONS PHASE
+------------------------------------------------------------------+
| PLACEHOLDER  Operations                                           |
+------------------------------------------------------------------+
```

---

## Phases to Execute

### INCEPTION PHASE
- [x] Workspace Detection — COMPLETED
- [x] Reverse Engineering — COMPLETED
- [x] Requirements Analysis — COMPLETED
- [ ] User Stories — **SKIP**
  - **Rationale**: All three active phases (upgrades, tests, audit) are internal technical work with no user-facing behavior changes. No user personas, no acceptance criteria needed. Will revisit for Phase 4 (new features).
- [x] Workflow Planning — IN PROGRESS (this document)
- [ ] Application Design — **SKIP**
  - **Rationale**: No new components, services, or methods are being designed. All changes work within existing architectural boundaries.
- [ ] Units Generation — **EXECUTE**
  - **Rationale**: Three clearly distinct, sequentially ordered units of work (upgrades → tests → audit) benefit from explicit decomposition and per-unit tracking.

### CONSTRUCTION PHASE

#### Unit 1: Dependency Upgrades
- [ ] Functional Design — **SKIP** (no new business logic)
- [ ] NFR Requirements — **SKIP** (tech stack is existing; upgrade targets documented in requirements)
- [ ] NFR Design — **SKIP** (no new NFR patterns)
- [ ] Infrastructure Design — **SKIP** (no cloud/infrastructure components)
- [ ] Code Generation — **EXECUTE** (upgrade `libs.versions.toml`, `build.gradle.kts`, remove unused deps)

#### Unit 2: Test Suite Build-Out
- [ ] Functional Design — **SKIP** (tests written against existing behavior; no new logic designed)
- [ ] NFR Requirements — **SKIP** (Kotest PBT framework already decided in requirements)
- [ ] NFR Design — **SKIP** (no new NFR patterns)
- [ ] Infrastructure Design — **SKIP** (tests run locally/CI; no cloud infra)
- [ ] Code Generation — **EXECUTE** (write all unit, integration, UI, and PBT tests)

#### Unit 3: Code Audit
- [ ] Functional Design — **SKIP** (audit is analysis, not design)
- [ ] NFR Requirements — **SKIP** (N/A)
- [ ] NFR Design — **SKIP** (N/A)
- [ ] Infrastructure Design — **SKIP** (N/A)
- [ ] Code Generation — **EXECUTE** (produce `aidlc-docs/inception/code-audit.md` color-coded report)

### Build and Test — **EXECUTE** (always)
- Build instructions for the upgraded project
- Unit test execution guide (JVM tests)
- Integration test execution guide (instrumented)
- UI test execution guide (Compose UI tests on emulator/device)
- PBT execution guide with seed logging per PBT-08

### OPERATIONS PHASE
- [ ] Operations — **PLACEHOLDER** (future deployment/monitoring workflows)

---

## Unit Execution Sequence

```
Unit 1 (Dependency Upgrades)
  --> verify build
  --> Unit 2 (Test Suite)
        --> verify all tests pass
        --> Unit 3 (Code Audit)
              --> produce color-coded report
              --> Build and Test stage (comprehensive instructions)
```

**Why this order matters**:
- Tests must be written against the upgraded versions (not old APIs) — hence upgrades first
- The audit benefits from seeing the full test coverage picture — hence tests before audit
- Build and Test produces final instructions across all three units

---

## Package Update Sequence (Phase 1 Detail)

Recommended incremental upgrade order to minimize cascading failures:

| Step | Library / Group | Risk | Notes |
|------|----------------|------|-------|
| 1 | KSP | Low | Must align with Kotlin version; upgrade together |
| 2 | Kotlin (+ KSP realignment) | Low | Check KSP compatibility matrix first |
| 3 | Android Gradle Plugin | Low | Verify min Gradle wrapper version |
| 4 | Core AndroidX (core-ktx, lifecycle, activity-compose, splashscreen) | Low | Stable cadence |
| 5 | Compose BOM | Low–Medium | Check for deprecated API usage after upgrade |
| 6 | Navigation Compose | Low | Follow Compose BOM upgrade |
| 7 | Room | Low | Check for migration API changes |
| 8 | Hilt + hilt-navigation-compose | Low | KSP re-alignment needed |
| 9 | Proto DataStore + Protobuf | Low | Check proto lite API compat |
| 10 | Firebase BOM | Low | Stable; check crashlytics plugin version alignment |
| 11 | Accompanist Permissions | Low | May have Compose version constraints |
| 12 | Coil, Lottie, Timber, Gson, Joda Time | Low | Independent; remove Gson/Joda if unused |
| 13 | MixPanel | Low | Independent |
| 14 | PdfBox Android | **HIGH** | Run split/merge manual regression after upgrade |
| 15 | Cleanup (remove unused deps) | Low | Remove confirmed-unused dependencies |

---

## Success Criteria

| Phase | Success Criteria |
|-------|-----------------|
| Dependency Upgrades | Build compiles clean; release APK builds; no functional regressions in document browsing, viewing, split, merge |
| Test Suite | All written tests pass; min 80% line coverage on use cases; all 10 screens have at least one UI test |
| Code Audit | Comprehensive color-coded report with all known bugs flagged as critical and actionable fixes documented |
| Build and Test | Complete, runnable build + test instructions for the final state of the project |

---

## Estimated Complexity

| Unit | Estimated Effort |
|------|-----------------|
| Unit 1: Dependency Upgrades | Medium — ~15 incremental steps, each requiring build verification |
| Unit 2: Test Suite | High — 146 source files × 3 test types + PBT framework setup |
| Unit 3: Code Audit | Medium — systematic file review + structured report |
| Build and Test | Low — compile and structure instructions |
