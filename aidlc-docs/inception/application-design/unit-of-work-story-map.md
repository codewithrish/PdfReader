# Unit of Work — Requirements-to-Unit Story Map

> **Note**: User Stories stage was SKIPPED (no user-facing changes in phases 1–3). This file maps **requirements** (from `requirements.md`) to units instead of user stories.

## Requirements Coverage Map

### Unit 1: Dependency Upgrades

| Requirement ID | Description | Unit 1 Coverage |
|---------------|-------------|-----------------|
| FR-1.1 | Incremental dependency upgrade approach | Covered — 13 logical groups, each verified |
| FR-1.2 | Kotlin + AGP upgrade | Group G1 (Kotlin+KSP) + G2 (AGP) |
| FR-1.3 | Compose BOM upgrade | Group G4 |
| FR-1.4 | Firebase + third-party upgrades | Groups G8, G9, G10, G11, G12 |
| FR-1.5 | Remove deprecated/redundant dependencies | Group G13 (Gson, joda-time, evaluate firebase-messaging/remote-config) |
| NFR-1.1 | Build compatibility — zero errors after upgrades | Exit criteria: assembleDebug + assembleRelease pass |

### Unit 2: Test Suite Build-Out

| Requirement ID | Description | Unit 2 Coverage |
|---------------|-------------|-----------------|
| FR-2.1 | Unit tests for domain + data layers | Layer 3 (13 use cases) + Layer 4 (4 repositories) + Layer 5 (utilities) |
| FR-2.2 | Integration tests (Room DB, DataStore) | Layer 4 integration: DocumentDaoTest, AppDatabaseTest, CwrPreferencesDataSourceTest |
| FR-2.3 | Compose UI tests for all screens | Layer 1: 10 screen tests in androidTest/ |
| FR-2.4 | Property-based tests (Kotest + PBT-09) | 6 PBT classes in `test/pbt/`: Document round-trips, invariants, idempotency |
| NFR-2.1 | Coverage targets (80% use cases, all screens) | Verified via JaCoCo after Unit 2 generation |
| NFR-2.2 | Test organization (unit/integration/PBT separated) | Enforced by directory + file naming conventions |

**Red Tests (known bugs — FR-2.3 + Q3: A):**

| Red Test | Requirement Reference | Bug # |
|----------|----------------------|-------|
| `MergePdfUseCaseTest.mergePdf_shouldReturnMergedDocument()` | FR-2.1 (use case tests) | Bug #1: mergePdf returns null |
| `FileRepositoryImplTest.loadFiles_shouldSetIsLockedTrue_forPasswordProtectedPdf()` | FR-2.1 (repository tests) | Bug #2: isLocked always false |
| `DocumentTypeTest.csv_shouldHaveCorrectMimeType()` | FR-2.1 (utility tests) | Bug #3: CSV MIME type wrong |
| `HomeViewModelTest.getAllDocuments_shouldShowErrorState_onFailure()` | FR-2.1 (ViewModel tests) | Bug #4: error states silent |
| `DocumentEntityTest.numberOfPages_shouldBePopulated()` | FR-2.1 (model tests) | Bug #5: numberOfPages always 0 |

### Unit 3: Code Audit

| Requirement ID | Description | Unit 3 Coverage |
|---------------|-------------|-----------------|
| FR-3.1 | Color-coded audit report (🔴/🟡/🟢) | `code-audit.md` with all findings |
| FR-3.2 | Audit scope (bugs, duplication, dead code, security, PBT) | All 9 audit categories covered |
| FR-3.3 | Actionable suggestions with corrected code for 🔴 Critical | Each critical finding includes corrected Kotlin snippet |

**Extension Compliance (Q5: A — both extensions checked in audit):**

| Extension | Rules Audited | Findings Expected |
|-----------|--------------|-------------------|
| SECURITY-03 | Timber configured, no PII in logs | Likely 🟢 |
| SECURITY-09 | No hardcoded credentials, error messages generic | Partial — 🟡 error handling gaps |
| SECURITY-10 | Version catalog exists; vulnerability scanning missing | 🟡 MEDIUM — add dependency vulnerability scanner |
| SECURITY-13 | Proto DataStore deserialization, nav arg serialization | Likely 🟢 |
| SECURITY-15 | Exception handling in repositories | 🔴 CRITICAL — mergePdf exception handling gap |
| PBT-09 | Kotest framework in place (after Unit 2) | 🟢 after Unit 2 |
| PBT-10 | Complementary testing strategy (example + PBT) | 🟢 after Unit 2 |

### Build and Test

| Requirement | Description | Coverage |
|-------------|-------------|----------|
| NFR-G2 | Working buildable state at each phase exit | Verified at end of each unit |
| Q6: A | Single Gradle command / shell script for all tests | `./gradlew testAll` custom task or equivalent |

---

## Full Requirements Coverage Summary

| Requirement | Covered By | Status |
|-------------|-----------|--------|
| FR-1.1 through FR-1.5 | Unit 1 | Fully covered |
| NFR-1.1 | Unit 1 exit criteria | Fully covered |
| FR-2.1 through FR-2.4 | Unit 2 | Fully covered |
| NFR-2.1, NFR-2.2 | Unit 2 exit criteria | Fully covered |
| FR-3.1 through FR-3.3 | Unit 3 | Fully covered |
| FR-4.1 (New Features) | Future session | Not in current scope |
| NFR-G1 to NFR-G5 | Cross-cutting across all units | Enforced throughout |
| SECURITY rules (applicable) | Unit 3 audit + Unit 2 tests | Covered |
| PBT rules (full) | Unit 2 (PBT tests) + Unit 3 (audit) | Covered |

**Coverage**: 100% of in-scope requirements (FR-1 through FR-3 + NFRs) mapped to units. FR-4 (New Features) is deferred to a future AI-DLC session.
