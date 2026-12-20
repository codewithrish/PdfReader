# Unit of Work — Dependency Matrix

## Dependency Overview

```
Unit 1: Dependency Upgrades
        |
        | (Unit 2 must use upgraded APIs — cannot write tests against old versions)
        v
Unit 2: Test Suite Build-Out
        |
        | (Unit 3 audit benefits from full test coverage picture;
        |  red tests confirm which bugs are real and reproducible)
        v
Unit 3: Code Audit Report
        |
        v
Build and Test (always — final instructions and runnable script)
```

## Dependency Matrix

| | Unit 1 | Unit 2 | Unit 3 | Build & Test |
|---|--------|--------|--------|--------------|
| **Unit 1** | — | BLOCKS (must complete first) | BLOCKS | BLOCKS |
| **Unit 2** | depends on | — | BLOCKS (must complete first) | BLOCKS |
| **Unit 3** | depends on | depends on | — | BLOCKS |
| **Build & Test** | depends on | depends on | depends on | — |

**Legend**: BLOCKS = Unit in column cannot start until Unit in row is complete

## Dependency Details

### Unit 1 → Unit 2 (Hard Dependency)
- **Reason**: Test files must import and use upgraded library APIs. Writing tests against old Coil, Room, or Hilt APIs then upgrading risks breaking the tests themselves.
- **Verification gate**: `./gradlew assembleDebug` passes before Unit 2 starts
- **Blocking**: Yes — Unit 2 cannot start until Unit 1 exit criteria are fully met

### Unit 2 → Unit 3 (Soft Dependency — strongly recommended)
- **Reason**: The audit report is richer and more accurate when written after the test suite exists. Red tests provide machine-verified confirmation of bugs. Coverage gaps are observable only after tests are written.
- **Blocking**: Yes per approved plan (Q3: A — tests expose bugs; audit references them)
- **Verification gate**: All Unit 2 tests written (including red tests) and test report available

### Unit 1/2/3 → Build and Test (Hard Dependency)
- **Reason**: Build and Test produces final instructions for the complete upgraded + tested state. It cannot be written accurately before all production changes (Unit 1) and test files (Unit 2) are in place.
- **Blocking**: Yes

## Shared Resources

| Resource | Used By | Notes |
|----------|---------|-------|
| `gradle/libs.versions.toml` | Unit 1 (write), Unit 2 (read — adds Kotest) | Unit 2 adds `kotest-property` as a new entry |
| `app/build.gradle.kts` | Unit 1 (write), Unit 2 (read — adds testImplementation) | Unit 2 adds Kotest testImplementation block |
| `app/src/test/` | Unit 2 (write), Unit 3 (read — reference test coverage) | All JVM unit test files live here |
| `app/src/androidTest/` | Unit 2 (write), Unit 3 (read) | All instrumented/UI test files live here |
| Room `AppDatabase` | Unit 2 only (integration tests) | Real in-memory DB instance |
| `aidlc-docs/inception/code-audit.md` | Unit 3 (write), Build & Test (reference) | Final audit output |

## Risk Dependencies

| Risk | Triggered By | Mitigation |
|------|-------------|-----------|
| PdfBox API breaking change | Unit 1 Group G11 upgrade | Manual regression test of split/merge before completing Unit 1; roll back G11 if regression found |
| Compose BOM deprecation warnings | Unit 1 Group G4 upgrade | Review deprecation warnings; address in audit (Unit 3) not during upgrade |
| Kotest version incompatibility | Unit 2 setup | Pin Kotest to a version verified compatible with Kotlin 2.x |
| Red tests block CI | Unit 2 | Tag red tests with `@Ignore("KNOWN_BUG: #N")` so they don't fail the CI pipeline by default |
