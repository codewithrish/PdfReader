# Requirements Clarification Questions

Please answer each question below by filling in your choice after the `[Answer]:` tag.
If none of the options match your needs, choose the last option (Other / X) and describe your preference.

Let me know when you're done by replying "done" or "answered".

---

## Question 1
What do you want to work on in this project?

A) Add a new feature (e.g., a new tool, screen, or capability)
B) Fix a bug or incorrect behavior
C) Improve / refactor existing code (performance, code quality, architecture)
D) Upgrade dependencies or migrate to a newer library/API
E) Build out the test suite (unit tests, integration tests, UI tests)
F) Multiple things — I will describe below
X) Other (please describe after [Answer]: tag below)

[Answer]: All A, B, C, D and E

---

## Question 2
How would you describe the scope of the change you want?

A) Small — affects a single screen or component
B) Medium — affects a few screens or a full feature area
C) Large — cross-cutting change affecting multiple layers (data, domain, UI)
D) Not sure yet — help me figure it out
X) Other (please describe after [Answer]: tag below)

[Answer]: C

---

## Question 3
Please describe in your own words what you want to build or change.
(Write freely in the space after [Answer]:)

[Answer]: First upgrade all the dependencies follow incremental approach then write all test cases unit tests, integration tests, UI tests after that we please do the audit of my code and suggest me improvements color coded like critical medium could be ignored. Then we will start with adding new features

---

## Question 4
Are there any specific UX or UI requirements for this change?

A) No specific UI requirements — functional correctness is the priority
B) Yes — must match existing app design system (CwrText, CwrButton, etc.)
C) Yes — I have a specific design or mockup in mind (describe below)
D) Not applicable (backend/data change only)
X) Other (please describe after [Answer]: tag below)

[Answer]: X not for now but yes in future

---

## Question 5
What is your priority for this work?

A) Correctness / bug-free behavior
B) Speed of implementation (get it working fast)
C) Code quality and maintainability
D) All of the above (balanced approach)
X) Other (please describe after [Answer]: tag below)

[Answer]: D

---

## Question 6
Should security extension rules be enforced for this project?

A) Yes — enforce all SECURITY rules as blocking constraints (recommended for production-grade applications)
B) No — skip all SECURITY rules (suitable for PoCs, prototypes, and experimental projects)
X) Other (please describe after [Answer]: tag below)

[Answer]: A

---

## Question 7
Should property-based testing (PBT) rules be enforced for this project?

A) Yes — enforce all PBT rules as blocking constraints (recommended for projects with business logic, data transformations, serialization, or stateful components)
B) Partial — enforce PBT rules only for pure functions and serialization round-trips
C) No — skip all PBT rules (suitable for simple CRUD applications or UI-only projects)
X) Other (please describe after [Answer]: tag below)

[Answer]: A
