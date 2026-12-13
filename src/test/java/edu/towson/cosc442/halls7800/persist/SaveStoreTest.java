package edu.towson.cosc442.halls7800.persist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.towson.cosc442.halls7800.engine.Difficulty;
import edu.towson.cosc442.halls7800.engine.GamePhase;
import edu.towson.cosc442.halls7800.progression.Achievement;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SaveStoreTest {

    @TempDir
    Path tempDirectory;

    private SaveStore store;

    @BeforeEach
    void setUp() {
        store = new SaveStore(tempDirectory.resolve("saves"));
    }

    @Test
    void savesAndReloadsRunRecordFieldsAndActions() {
        // Arrange
        RunRecord expected = new RunRecord(
                7_801_234L,
                Difficulty.GRADUATE,
                "Ada",
                List.of("M:NORTH", "W", "U:3"));

        // Act
        store.saveRun(expected);
        RunRecord actual = store.loadRun().orElseThrow();

        // Assert
        assertEquals(expected.seed(), actual.seed());
        assertEquals(expected.difficulty(), actual.difficulty());
        assertEquals(expected.playerName(), actual.playerName());
        assertEquals(expected.actions(), actual.actions());
        assertTrue(store.hasSavedRun());
    }

    @Test
    void savingAnotherRunReplacesThePreviouslySavedRun() {
        // Arrange
        RunRecord original = new RunRecord(1L, Difficulty.FRESHMAN, "First", List.of("W"));
        RunRecord replacement = new RunRecord(2L, Difficulty.UNDERGRADUATE, "Second", List.of("M:EAST", "W"));
        store.saveRun(original);

        // Act
        store.saveRun(replacement);

        // Assert
        assertEquals(replacement, store.loadRun().orElseThrow());
    }

    @Test
    void hasSavedRunTracksSaveAndDeletion() {
        // Arrange
        assertFalse(store.hasSavedRun());

        // Act
        store.saveRun(new RunRecord(3L, Difficulty.UNDERGRADUATE, "Tester", List.of()));

        // Assert
        assertTrue(store.hasSavedRun());

        // Act
        store.deleteRun();

        // Assert
        assertFalse(store.hasSavedRun());
        assertTrue(store.loadRun().isEmpty());
    }

    @Test
    void deletingRunMoreThanOnceIsSafe() {
        // Arrange
        store.saveRun(new RunRecord(4L, Difficulty.UNDERGRADUATE, "Tester", List.of("W")));

        // Act
        store.deleteRun();
        store.deleteRun();

        // Assert
        assertFalse(store.hasSavedRun());
        assertTrue(store.loadRun().isEmpty());
    }

    @Test
    void missingRunFileReturnsEmpty() {
        // Arrange
        assertFalse(Files.exists(store.directory().resolve(SaveStore.CURRENT_RUN)));

        // Act
        var result = store.loadRun();

        // Assert
        assertTrue(result.isEmpty());
        assertFalse(store.hasSavedRun());
    }

    @Test
    void emptyRunFileIsPresentButRejectedAsInvalid() throws IOException {
        // Arrange
        Files.createDirectories(store.directory());
        Files.writeString(store.directory().resolve(SaveStore.CURRENT_RUN), "");

        // Act / Assert
        assertTrue(store.hasSavedRun());
        assertThrows(IllegalArgumentException.class, () -> store.loadRun());
    }

    @Test
    void malformedRunFileIsRejected() throws IOException {
        // Arrange
        Files.createDirectories(store.directory());
        Files.writeString(
                store.directory().resolve(SaveStore.CURRENT_RUN),
                "HALLS7800-RUN 1\nseed=not-a-number\ndifficulty=GRADUATE\nname=Ada\n");

        // Act / Assert
        assertThrows(IllegalArgumentException.class, () -> store.loadRun());
    }

    @Test
    void unsupportedRunVersionIsRejected() throws IOException {
        // Arrange
        Files.createDirectories(store.directory());
        Files.writeString(
                store.directory().resolve(SaveStore.CURRENT_RUN),
                "HALLS7800-RUN 2\nseed=5\ndifficulty=UNDERGRADUATE\nname=Ada\n");

        // Act / Assert
        assertThrows(IllegalArgumentException.class, () -> store.loadRun());
    }

    @Test
    void savesAndLoadsLastRunRecord() {
        // Arrange
        RunRecord expected = new RunRecord(5L, Difficulty.FRESHMAN, "Mina", List.of("M:WEST", "W"));

        // Act
        store.saveLastRun(expected);
        RunRecord actual = store.loadLastRun().orElseThrow();

        // Assert
        assertEquals(expected, actual);
    }

    @Test
    void savesAndLoadsHighScoresAndLifetimeStatistics() {
        // Arrange
        HighScoreTable scores = new HighScoreTable();
        HighScoreTable.Entry first = new HighScoreTable.Entry(
                900, "Ada", 4, GamePhase.VICTORY, Difficulty.GRADUATE, 800, 17L, "2026-12-01");
        HighScoreTable.Entry second = new HighScoreTable.Entry(
                400, "Mina", 2, GamePhase.DEAD, Difficulty.UNDERGRADUATE, 1_200, 21L, "2026-12-02");
        scores.add(second);
        scores.add(first);
        LifetimeStats lifetime = LifetimeStats.parse(
                "runs=4\nwins=2\ndeaths=2\ntotalTurns=3500\ntotalKills=18\nbossesDefeated=3\n"
                        + "goldCollected=700\ndeepestDepth=8\nbestScore=1200\npotionsDrunk=9\nscrollsRead=5\n"
                        + "cause:overcome by poison=2\ndifficulty:GRADUATE=1\n");

        // Act
        store.saveScores(scores);
        store.saveLifetimeStats(lifetime);
        HighScoreTable loadedScores = store.loadScores();
        LifetimeStats loadedLifetime = store.loadLifetimeStats();

        // Assert
        assertEquals(List.of(first, second), loadedScores.entries());
        assertEquals(4, loadedLifetime.runs());
        assertEquals(2, loadedLifetime.wins());
        assertEquals(2, loadedLifetime.deaths());
        assertEquals(3_500L, loadedLifetime.totalTurns());
        assertEquals(18, loadedLifetime.totalKills());
        assertEquals(3, loadedLifetime.bossesDefeated());
        assertEquals(700L, loadedLifetime.goldCollected());
        assertEquals(8, loadedLifetime.deepestDepth());
        assertEquals(1_200, loadedLifetime.bestScore());
        assertEquals(9, loadedLifetime.potionsDrunk());
        assertEquals(5, loadedLifetime.scrollsRead());
        assertEquals(2, loadedLifetime.causesOfDeath().get("overcome by poison"));
        assertEquals(1, loadedLifetime.runsByDifficulty().get(Difficulty.GRADUATE));
    }

    @Test
    void malformedScoreAndLifetimeLinesDoNotDiscardValidNeighboringRecords() throws IOException {
        // Arrange
        Files.createDirectories(store.directory());
        HighScoreTable.Entry lower = new HighScoreTable.Entry(
                100, "Mina", 2, GamePhase.DEAD, Difficulty.UNDERGRADUATE, 600, 8L, "2026-12-03");
        HighScoreTable.Entry higher = new HighScoreTable.Entry(
                500, "Ada", 3, GamePhase.VICTORY, Difficulty.GRADUATE, 500, 9L, "2026-12-04");
        Files.writeString(
                store.directory().resolve(SaveStore.SCORES),
                lower.toLine() + "\nmalformed score row\n" + higher.toLine() + "\n");
        Files.writeString(
                store.directory().resolve(SaveStore.LIFETIME),
                "runs=7\nwins=4\ntotalTurns=not-a-number\nunknownField=99\n"
                        + "difficulty:GRADUATE=2\ndifficulty:FUTURE=9\n");

        // Act
        HighScoreTable scores = store.loadScores();
        LifetimeStats lifetime = store.loadLifetimeStats();

        // Assert
        assertEquals(List.of(higher, lower), scores.entries());
        assertEquals(7, lifetime.runs());
        assertEquals(4, lifetime.wins());
        assertEquals(0L, lifetime.totalTurns());
        assertEquals(2, lifetime.runsByDifficulty().get(Difficulty.GRADUATE));
        assertFalse(lifetime.runsByDifficulty().containsKey(Difficulty.UNDERGRADUATE));
    }

    @Test
    void achievementRecordingIsPersistentAndIdempotent() {
        // Arrange
        Set<Achievement> earned = EnumSet.of(Achievement.HELLO_WORLD, Achievement.UNTANGLED);

        // Act
        Set<Achievement> firstRecorded = store.recordAchievements(earned);
        Set<Achievement> repeated = store.recordAchievements(earned);
        Set<Achievement> loaded = store.loadAchievements();

        // Assert
        assertEquals(earned, firstRecorded);
        assertTrue(repeated.isEmpty());
        assertEquals(earned, loaded);
    }

    @Test
    void unknownAchievementNamesAndBlankLinesAreIgnored() throws IOException {
        // Arrange
        Files.createDirectories(store.directory());
        Files.writeString(
                store.directory().resolve(SaveStore.ACHIEVEMENTS),
                "HELLO_WORLD\n\nFUTURE_ACHIEVEMENT\n   \nUNTANGLED\n");

        // Act
        Set<Achievement> loaded = store.loadAchievements();

        // Assert
        assertEquals(EnumSet.of(Achievement.HELLO_WORLD, Achievement.UNTANGLED), loaded);
    }

    @Test
    void writeFailureIsReportedAsUncheckedIoException() throws IOException {
        // Arrange: the requested save directory is a regular file, not a directory.
        Path blockedDirectory = tempDirectory.resolve("not-a-directory");
        Files.writeString(blockedDirectory, "occupied");
        SaveStore blockedStore = new SaveStore(blockedDirectory);

        // Act
        UncheckedIOException error = assertThrows(
                UncheckedIOException.class,
                () -> blockedStore.saveRun(new RunRecord(6L, Difficulty.UNDERGRADUATE, "Tester", List.of())));

        // Assert
        assertInstanceOf(IOException.class, error.getCause());
    }

    @Test
    void deleteFailureIsReportedAsUncheckedIoException() throws IOException {
        // Arrange: deleting a non-empty directory at the run-file path must fail.
        Path runPath = store.directory().resolve(SaveStore.CURRENT_RUN);
        Files.createDirectories(runPath.resolve("child"));

        // Act
        UncheckedIOException error = assertThrows(UncheckedIOException.class, store::deleteRun);

        // Assert
        assertInstanceOf(IOException.class, error.getCause());
        assertTrue(Files.isDirectory(runPath));
        assertTrue(Files.isDirectory(runPath.resolve("child")));
    }

    @Test
    void failedOverwritePreservesPreviouslySavedRun() throws IOException {
        // Arrange
        RunRecord previous = new RunRecord(7L, Difficulty.FRESHMAN, "Previous", List.of("W"));
        store.saveRun(previous);
        Files.createDirectory(store.directory().resolve(SaveStore.CURRENT_RUN + ".tmp"));
        RunRecord replacement = new RunRecord(8L, Difficulty.GRADUATE, "Replacement", List.of("M:EAST"));

        // Act
        assertThrows(UncheckedIOException.class, () -> store.saveRun(replacement));

        // Assert
        assertTrue(store.hasSavedRun());
        assertEquals(previous, store.loadRun().orElseThrow());
    }
}
