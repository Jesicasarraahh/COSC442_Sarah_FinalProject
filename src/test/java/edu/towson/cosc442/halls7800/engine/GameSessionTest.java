package edu.towson.cosc442.halls7800.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.towson.cosc442.halls7800.effect.EffectType;
import edu.towson.cosc442.halls7800.entity.Monster;
import edu.towson.cosc442.halls7800.entity.MonsterType;
import edu.towson.cosc442.halls7800.gen.FixedFloorSource;
import edu.towson.cosc442.halls7800.item.Potion;
import edu.towson.cosc442.halls7800.util.RandomStream;
import edu.towson.cosc442.halls7800.util.ScriptedRng;
import edu.towson.cosc442.halls7800.world.Direction;
import edu.towson.cosc442.halls7800.world.Position;
import edu.towson.cosc442.halls7800.world.Terrain;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GameSessionTest {

    private GameSession game;

    @BeforeEach
    void setUp() {
        FixedFloorSource source = new FixedFloorSource()
                .add("Hub",
                        "#######",
                        "#@.+.>#",
                        "#######")
                .add("Below",
                        "#####",
                        "#<..#",
                        "#####");
        game = new GameSession(1L, source, "Tester");
    }

    @Test
    void movingIntoOpenFloorTakesATurn() {
        // Arrange
        assertEquals(0, game.turn());

        // Act
        CommandResult result = game.submit(new MoveCommand(Direction.EAST));

        // Assert
        assertTrue(result.performed());
        assertEquals(new Position(2, 1), game.player().position());
        assertEquals(1, game.turn());
    }

    @Test
    void rejectedCommandDoesNotAdvanceTheTurn() {
        // Arrange
        Position startingPosition = game.player().position();
        assertFalse(game.floor().canStep(startingPosition, Direction.WEST, false));

        // Act
        CommandResult result = game.submit(new MoveCommand(Direction.WEST));

        // Assert
        assertFalse(result.performed());
        assertEquals(0, result.timeCost());
        assertEquals(startingPosition, game.player().position());
        assertEquals(0, game.turn());
    }

    @Test
    void stunnedPlayerCannotMoveButStillUsesATurn() {
        // Arrange
        Position startingPosition = game.player().position();
        game.player().applyEffect(EffectType.STUNNED, 2, 0);
        assertTrue(game.player().effects().has(EffectType.STUNNED));

        // Act
        CommandResult result = game.submit(new MoveCommand(Direction.EAST));

        // Assert
        assertTrue(result.performed());
        assertEquals(startingPosition, game.player().position());
        assertEquals(1, game.turn());
        assertEquals(1, game.player().effects().remaining(EffectType.STUNNED));
    }

    @Test
    void completedGameRejectsFurtherCommandsWithoutAdvancingTurns() {
        // Arrange
        Position startingPosition = game.player().position();
        game.endGame(GamePhase.VICTORY, "Test run complete.");

        // Act
        CommandResult result = game.submit(new MoveCommand(Direction.EAST));

        // Assert
        assertFalse(result.performed());
        assertEquals(GamePhase.VICTORY, game.phase());
        assertEquals(startingPosition, game.player().position());
        assertEquals(0, game.turn());
    }

    @Test
    void walkingIntoAClosedDoorOpensIt() {
        game.submit(new MoveCommand(Direction.EAST));
        game.submit(new MoveCommand(Direction.EAST));

        assertEquals(Terrain.DOOR_OPEN, game.floor().terrainAt(new Position(3, 1)));
        assertEquals(new Position(2, 1), game.player().position());
    }

    @Test
    void playerAndEnvironmentalMonsterDeathsUpdateRemovalAndCreditDifferently() {
        // Arrange
        Monster playerDefeated = new Monster(MonsterType.GIANT_RAT, new Position(4, 1), false);
        Monster environmentallyDefeated = new Monster(MonsterType.GIANT_RAT, new Position(5, 1), false);
        game.addMonster(playerDefeated);
        game.addMonster(environmentallyDefeated);
        ScriptedRng lootRng = new ScriptedRng(99, 99);
        game.setRng(RandomStream.LOOT, lootRng);
        List<GameEvent> events = new ArrayList<>();
        game.events().subscribe(events::add);
        int startingExperience = game.player().experience();

        // Arrange: both monsters are alive and scheduled, with no prior player kills.
        assertSame(playerDefeated, game.monsterAt(playerDefeated.position()));
        assertSame(environmentallyDefeated, game.monsterAt(environmentallyDefeated.position()));
        assertTrue(game.scheduler().contains(playerDefeated));
        assertTrue(game.scheduler().contains(environmentallyDefeated));
        assertEquals(0, game.stats().totalKills());
        assertEquals(0, game.player().kills());
        assertEquals(0, startingExperience);

        // Act: the player defeats the first monster.
        game.killMonster(playerDefeated, game.player());

        // Assert: the player receives kill credit and the other monster is untouched.
        assertNull(game.monsterAt(playerDefeated.position()));
        assertFalse(game.scheduler().contains(playerDefeated));
        assertSame(environmentallyDefeated, game.monsterAt(environmentallyDefeated.position()));
        assertTrue(game.scheduler().contains(environmentallyDefeated));
        assertEquals(1, game.stats().totalKills());
        assertEquals(1, game.player().kills());
        assertEquals(startingExperience + MonsterType.GIANT_RAT.experience(), game.player().experience());
        assertEquals(
                List.of(playerDefeated.position()),
                events.stream()
                        .filter(event -> event.type() == GameEvent.Type.CREATURE_DIED)
                        .map(GameEvent::position)
                        .toList());

        // Act: the second monster dies to an environmental cause, not the player.
        int experienceAfterPlayerKill = game.player().experience();
        game.killMonster(environmentallyDefeated, null);

        // Assert: removal and the death event occur, without additional player credit.
        assertNull(game.monsterAt(environmentallyDefeated.position()));
        assertFalse(game.scheduler().contains(environmentallyDefeated));
        assertEquals(1, game.stats().totalKills());
        assertEquals(1, game.player().kills());
        assertEquals(experienceAfterPlayerKill, game.player().experience());
        assertEquals(
                List.of(playerDefeated.position(), environmentallyDefeated.position()),
                events.stream()
                        .filter(event -> event.type() == GameEvent.Type.CREATURE_DIED)
                        .map(GameEvent::position)
                        .toList());
        assertEquals(0, lootRng.remaining());
    }

    @Test
    void floorTransitionsReturnToThePreviousFloorsStaircase() {
        // Arrange
        assertEquals(0, game.depth());
        Position hubDownStairs = game.floor().exit();

        // Act
        game.changeFloor(1);

        // Assert
        assertEquals(1, game.depth());
        assertEquals(game.floor().entrance(), game.player().position());
        assertEquals(1, game.deepestReached());
        assertTrue(game.visitedDepths().containsAll(List.of(0, 1)));

        // Act: climbing back up arrives at the hub's downward staircase.
        game.changeFloor(0);

        // Assert
        assertEquals(0, game.depth());
        assertEquals(hubDownStairs, game.player().position());
        assertEquals(1, game.deepestReached());
        assertTrue(game.visitedDepths().containsAll(List.of(0, 1)));
    }

    @Test
    void floorContentsArePreservedAfterLeavingAndRevisiting() {
        // Arrange
        Position itemPosition = new Position(2, 1);
        Position monsterPosition = new Position(4, 1);
        Potion potion = new Potion(Potion.Kind.HEALING, 1);
        Monster monster = new Monster(MonsterType.GIANT_RAT, monsterPosition, false);
        game.placeItem(itemPosition, potion);
        game.addMonster(monster);
        var hub = game.floor();
        assertTrue(game.scheduler().contains(monster));
        assertSame(potion, game.itemsAt(itemPosition).get(0));
        assertSame(monster, game.monsterAt(monsterPosition));

        // Act
        game.changeFloor(1);

        // Assert
        assertEquals(1, game.depth());
        assertFalse(game.scheduler().contains(monster));
        assertNull(game.monsterAt(monsterPosition));
        assertTrue(game.itemsAt(itemPosition).isEmpty());

        // Act: return to the original floor.
        game.changeFloor(0);

        // Assert
        assertEquals(0, game.depth());
        assertSame(hub, game.floor());
        assertSame(potion, game.itemsAt(itemPosition).get(0));
        assertSame(monster, game.monsterAt(monsterPosition));
        assertTrue(game.scheduler().contains(monster));
    }

    @Test
    void monsterPlacementRejectsPlayerAndMonsterOccupiedTiles() {
        // Arrange
        Monster existing = new Monster(MonsterType.GIANT_RAT, new Position(4, 1), false);
        Monster onPlayer = new Monster(MonsterType.GIANT_RAT, game.player().position(), false);
        Monster overlapping = new Monster(MonsterType.GIANT_RAT, existing.position(), false);
        game.addMonster(existing);

        // Act / Assert
        assertThrows(IllegalArgumentException.class, () -> game.addMonster(onPlayer));
        assertThrows(IllegalArgumentException.class, () -> game.addMonster(overlapping));
        assertEquals(List.of(existing), game.monsters());
        assertFalse(game.scheduler().contains(onPlayer));
        assertFalse(game.scheduler().contains(overlapping));
    }

    @Test
    void monsterPlacementRejectsImpassableTiles() {
        // Arrange
        Position wall = new Position(0, 0);
        Monster monster = new Monster(MonsterType.GIANT_RAT, wall, false);
        assertEquals(Terrain.WALL, game.floor().terrainAt(wall));
        assertFalse(game.floor().isPassable(wall));

        // Act
        assertThrows(IllegalArgumentException.class, () -> game.addMonster(monster));

        // Assert
        assertTrue(game.monsters().isEmpty());
        assertFalse(game.scheduler().contains(monster));
    }

    @Test
    void lethalPoisonEndsTheRunWithTheCorrectCause() {
        // Arrange
        game.player().takeDamage(game.player().hp() - 1);
        game.player().applyEffect(EffectType.POISONED, 2, 1);
        assertEquals(1, game.player().hp());
        assertTrue(game.player().effects().has(EffectType.POISONED));

        // Act
        CommandResult result = game.submit(new WaitCommand());

        // Assert
        assertTrue(result.performed());
        assertEquals(1, game.turn());
        assertEquals(0, game.player().hp());
        assertEquals(GamePhase.DEAD, game.phase());
        assertEquals("overcome by poison", game.stats().causeOfDeath());
    }
}
