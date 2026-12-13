# PMD Static Code Analysis

##  Why I Selected PMD

For Task 4, I selected PMD because I wanted to identify  quality issues that might not be detected by the existing JUnit tests or JaCoCo coverage reports.

PMD can identify issues such as unused parameters, unnecessary code, and potentially problematic exception handling.


##  Investigation of Findings

**SaveStore.java — Empty Catch Block**

This method is ignoring any achievement names which may not be recognised by teh game version and I think this is an intentional implementation of that code to allow older files to be read without crashing.


**HallsApp.java — Empty Catch Block**

Here the game was ignoring errors when savig acheivements so players can exit the gamem failures not being reported makes it difficult to investigate.


**HighScoreTable.java — Empty Catch Block**

Invalid high-score entries are skipped when loading saved scores. This prevents one damaged entry from stopping the entire file from loading, but it could result in missing scores without any warning.

**LifetimeStats.java — Empty Catch Block**

Unknown difficulty names are ignored when loading statistics. This appears to support compatibility between game versions, but some statistics may be skipped.

**MonsterAi.java — Unused Parameter**

## 5. What I Learned

PMD helped me identify potential maintainability and reliability problems in the existing code.

After reviewing the findings, I determined that several warnings were caused by intentional behavior. This showed me that static analysis results need to be evaluated instead of automatically treating every warning as a bug.

The most useful finding was the silent error handling in `HallsApp.java`, which could make achievement-saving failures difficult to detect.

## 7. Improvement and Verification

After reviewing the PMD findings, I decided to improve the error handling in `HallsApp.java`.

Previously, the game ignored exceptions when saving achievements. I changed the catch block to print an error message to the console while still allowing the player to exit.

Before this PMD was reporting an EmptyCatchBlock violation in HallsApp.java at lines 198-200 where acheivement saving errors were silently being ignored. So after the change I made the catch block now reports saving errors using System.err.println(), I ran PMD and the violation is gone.This improvement makes saving failures easier to identify and debug. 