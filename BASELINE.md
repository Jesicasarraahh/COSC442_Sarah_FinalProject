# Initial Software Quality 
## Project name: The Halls of 7800

## Existing Tests of the project
### 1.1 Testing Tools

The project uses the following tools for automated testing:

- **Java:** Version 21.0.12.1
- **Apache Maven:** Version 3.10.2
- **JUnit:** For executing automated tests
- **JaCoCo:** For measuring code coverage
- **Visual Studio Code:** Development environment

### 1.2 Running the Tests

The tests were executed using Maven and I entered this command in the VS code terminal

```bash
mvn clean test
```
I also executed the tests using the Testing panel (beaker guy) in VS code and all the tests passed.

### 1.3 Initial Test Results

| Metric | Result |
|---|---|
| Total Tests Executed | 14 |
| Tests Passed | 14 |
| Failures | 0 |
| Errors | 0 |
| Skipped | 0 |

---

## 2. Initial Code Coverage

### 2.1 Coverage Tool

The project uses **JaCoCo (Java Code Coverage)** to measure how much of the project is covered by the initial automated tests provided, and JaCoCo was already configured in the project's Maven build. In the maven test I did on the terminal towards the end of it te output included:

```text
jacoco:0.8.12:report
Analyzed bundle 'The Halls of 7800' with 146 classes
```
In order to view the Jacoco report for coverage I entered this command in the terminal.

```bash
open target/site/jacoco/index.html
```

### 2.3 Initial Coverage Results

| Metric | Initial Result |
|---|---|
| Instruction Coverage | 30% |
| Branch Coverage | 20% |
| Total Instructions | 35,427 |
| Missed Instructions | 24,627 |
| Total Branches | 3,228 |
| Missed Branches | 2,563 |
| Total Classes Analyzed | 146 |
| Missed Classes | 50 |
| Total Methods | 1,168 |
| Missed Methods | 740 |
| Total Lines | 6,056 |
| Missed Lines | 4,209 |

### 2.4 Coverage by Package

The JaCoCo report provided the following instruction and branch coverage percentages:

| Package | Instruction Coverage | Branch Coverage |
|---|---|---|
| ui | 0% | 0% |
| engine | 30% | 16% |
| entity | 41% | 8% |
| ui.audio | 0% | 0% |
| gen | 50% | 40% |
| item | 38% | 21% |
| quest | 21% | 7% |
| persist | 23% | 14% |
| world | 74% | 54% |
| app | 0% | 0% |
| combat | 35% | 14% |
| progression | 48% | 18% |
| effect | 60% | 38% |
| util | 83% | 63% |

All packages belong to the `edu.towson.cosc442.halls7800` namespace.

### 2.5 Coverage Analysis

The initial JaCoCo report shows that the application has relatively low overall automated test coverage.

**Instruction Coverage: 30%**

Approximately 30% of the application's instructions were executed during automated testing. This indicates that a large portion of the code is not being used or covered by the existing test suite.

**Branch Coverage: 20%**

Only 20% of the application's branches were covered by automated tests. This suggests that many conditional paths are not being tested.

**Packages with Low Coverage:**

- `ui`, `ui.audio`, and `app` have 0% instruction coverage.
- `quest` has 21% instruction coverage and 7% branch coverage.
- `persist` has 23% instruction coverage and 14% branch coverage.
- `engine` has 30% instruction coverage and 16% branch coverage.
- `combat` has 35% instruction coverage and 14% branch coverage.


**Packages with Higher Coverage:**

- `util` has 83% instruction coverage and 63% branch coverage.
- `world` has 74% instruction coverage and 54% branch coverage.
- `effect` has 60% instruction coverage and 38% branch coverage.

---

## 3. Preliminary Software Quality Assessment

### 4.1 Strengths

- All 14 existing automated tests passed.
- The project already includes JUnit automated testing.
- JaCoCo is configured to generate code coverage reports.
- The `util` and `world` packages have relatively high instruction coverage.
- The project includes documented player feedback that can guide defect investigation.

### 4.2 Weaknesses

- Overall instruction coverage is only 30%.
- Overall branch coverage is only 20%.
- Several important gameplay packages have limited automated test coverage.
- UI-related packages have no recorded automated test coverage.
- Five player-reported issues remain unverified.
- Passing existing tests does not guarantee that untested functionality works correctly.

---

