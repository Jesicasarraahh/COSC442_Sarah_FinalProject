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

### Running the Tests

The tests were executed using Maven and I entered this command in the VS code terminal

```bash
mvn clean test
```
I also executed the tests using the Testing panel (beaker guy) in VS code and all the tests passed.

###  Initial Test Results

| Metric | Result |
|---|---|
| Total Tests Executed | 14 |
| Tests Passed | 14 |
| Failures | 0 |
| Errors | 0 |
| Skipped | 0 |

---

##  Initial Code Coverage

### Coverage Tool

The project uses **JaCoCo (Java Code Coverage)** to measure how much of the project is covered by the initial automated tests provided, and JaCoCo was already configured in the project's Maven build. In the maven test I did on the terminal towards the end of it te output included:

```text
jacoco:0.8.12:report
Analyzed bundle 'The Halls of 7800' with 146 classes
```
In order to view the Jacoco report for coverage I entered this command in the terminal.

```bash
open target/site/jacoco/index.html
```

### Coverage Analysis

The initial JaCoCo report shows that the application has relatively low overall automated test coverage.

**Instruction Coverage: 30%**

Approximately 30% of the application's instructions were executed during automated testing. This indicates that a large portion of the code is not being used or covered by the existing test suite.

**Branch Coverage: 20%**

Only 20% of the application's branches were covered by automated tests. This suggests that many conditional paths are not being tested.


## Software Quality Assessment

### Strengths

- All 14 existing automated tests passed.
- The project already includes JUnit automated testing.
- JaCoCo is configured to generate code coverage reports.
- The `util` and `world` packages have relatively high instruction coverage.
- The project includes documented player feedback that can guide defect investigation.

### 3.2 Weaknesses

- Overall instruction coverage is only 30%.
- Overall branch coverage is only 20%.
- Several important gameplay packages have limited automated test coverage.
- UI-related packages have no recorded automated test coverage.
- Five player-reported issues remain unverified.
- Passing existing tests does not guarantee that untested functionality works correctly.

## Initial Integration Workflow

The project includes a GitHub Actions workflow located at
`.github/workflows/quality.yml`.

The test command used by the workflow is:

`./mvnw -B clean test`

This automatically builds and tests the project on pushes and pull requests. 

### Limitations

- Coverage reports are not uploaded as CI artifacts.
- No coverage thresholds are enforced.
- No static analysis or mutation testing is explicitly configured.
- Local testing used Java 21, while CI uses Java 17.




