package edu.towson.cosc442.halls7800.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.towson.cosc442.halls7800.effect.EffectType;
import edu.towson.cosc442.halls7800.engine.GameSession;
import edu.towson.cosc442.halls7800.gen.FixedFloorSource;
import edu.towson.cosc442.halls7800.util.RandomStream;
import edu.towson.cosc442.halls7800.util.ScriptedRng;
import edu.towson.cosc442.halls7800.world.Direction;
import edu.towson.cosc442.halls7800.world.Position;
import edu.towson.cosc442.halls7800.world.Terrain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MonsterAiTest {

    private static final String[] OPEN_CORRIDOR = {
        "#############",
        "#@..........#",
        "#############"
    };

    private GameSession game;

    @BeforeEach
    void setUp() {
        game = gameOn(OPEN_CORRIDOR);
    }

    @Test
    void stunnedMonsterCannotAttackOrMove() {
        // Arrange
        Monster monster = addMonster(MonsterType.GIANT_RAT, new Position(2, 1), false);
        monster.setState(Monster.State.HUNTING);
        monster.setLastKnownPlayerPosition(game.player().position());
        monster.applyEffect(EffectType.STUNNED, 5, 0);
        Position startingPosition = monster.position();
        int startingPlayerHp = game.player().hp();
        ScriptedRng aiRng = setAiRng();
        ScriptedRng combatRng = setCombatRng(0, 50, 0, 0);

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(startingPosition, monster.position());
        assertEquals(Monster.State.HUNTING, monster.state());
        assertEquals(startingPlayerHp, game.player().hp());
        assertEquals(4, monster.effects().remaining(EffectType.STUNNED));
        assertEquals(0, aiRng.remaining());
        assertEquals(4, combatRng.remaining());
    }

    @Test
    void stationaryMonsterDoesNotMoveOrAcquireThePlayerAsATarget() {
        // Arrange: the player is visible, but the training dummy is stationary.
        Monster monster = addMonster(MonsterType.TRAINING_DUMMY, new Position(4, 1), false);
        Position startingPosition = monster.position();
        int startingPlayerHp = game.player().hp();
        setAiRng();
        assertTrue(MonsterAi.canSee(monster, game.player(), game.floor()));
        assertNull(monster.lastKnownPlayerPosition());

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(startingPosition, monster.position());
        assertEquals(Monster.State.WANDERING, monster.state());
        assertEquals(startingPlayerHp, game.player().hp());
        assertNull(monster.lastKnownPlayerPosition());
    }

    @Test
    void sleepingMonsterDetectsPlayerAtPerceptionRangeBoundary() {
        // Arrange: distance 8 is the inclusive perception boundary.
        Monster monster = addMonster(MonsterType.GIANT_RAT, new Position(9, 1), true);
        ScriptedRng aiRng = setAiRng(0);
        assertEquals(MonsterAi.PERCEPTION_RANGE, monster.position().distanceTo(game.player().position()));
        assertTrue(MonsterAi.canSee(monster, game.player(), game.floor()));

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(Monster.State.HUNTING, monster.state());
        assertEquals(game.player().position(), monster.lastKnownPlayerPosition());
        assertEquals(new Position(9, 1), monster.position());
        assertEquals(0, aiRng.remaining());
    }

    @Test
    void visibleSleepingMonsterDoesNotWakeWhenTheWakeRollFailsAtThreshold() {
        // Arrange: at distance 8 a non-boss, non-ambush monster uses WAKE_PERCENT (25).
        // percent() compares the roll with '< 25', so 25 is the first failing value.
        Monster monster = addMonster(MonsterType.GIANT_RAT, new Position(9, 1), true);
        ScriptedRng aiRng = setAiRng(MonsterAi.WAKE_PERCENT);
        Position startingPosition = monster.position();
        assertTrue(MonsterAi.canSee(monster, game.player(), game.floor()));
        assertNull(monster.lastKnownPlayerPosition());

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(Monster.State.SLEEPING, monster.state());
        assertEquals(startingPosition, monster.position());
        assertNull(monster.lastKnownPlayerPosition());
        assertEquals(0, aiRng.remaining());
    }

    @Test
    void sleepingMonsterDoesNotDetectPlayerBeyondPerceptionRange() {
        // Arrange
        Monster monster = addMonster(MonsterType.GIANT_RAT, new Position(10, 1), true);
        ScriptedRng aiRng = setAiRng();
        assertEquals(MonsterAi.PERCEPTION_RANGE + 1, monster.position().distanceTo(game.player().position()));
        assertFalse(MonsterAi.canSee(monster, game.player(), game.floor()));

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(Monster.State.SLEEPING, monster.state());
        assertEquals(0, aiRng.remaining());
    }

    @Test
    void blockingTerrainPreventsDetectionAndWakeup() {
        // Arrange
        Position obstruction = new Position(5, 1);
        game.floor().setTerrain(obstruction, Terrain.TALL_GRASS);
        Monster monster = addMonster(MonsterType.GIANT_RAT, new Position(9, 1), true);
        ScriptedRng aiRng = setAiRng();
        assertTrue(game.floor().terrainAt(obstruction).blocksSight());
        assertFalse(MonsterAi.canSee(monster, game.player(), game.floor()));

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(Monster.State.SLEEPING, monster.state());
        assertEquals(0, aiRng.remaining());
    }

    @Test
    void huntingMonsterAttacksWhenAdjacentToPlayer() {
        // Arrange
        Monster monster = addMonster(MonsterType.GIANT_RAT, new Position(2, 1), false);
        monster.setState(Monster.State.HUNTING);
        monster.setLastKnownPlayerPosition(game.player().position());
        int startingPlayerHp = game.player().hp();
        setAiRng();
        ScriptedRng combatRng = setCombatRng(0, 50, 0, 0);

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert: scripted combat rolls guarantee a one-point hit.
        assertEquals(startingPlayerHp - 1, game.player().hp());
        assertEquals(new Position(2, 1), monster.position());
        assertEquals(Monster.State.HUNTING, monster.state());
        assertEquals(0, combatRng.remaining());
    }

    @Test
    void huntingMonsterDoesNotMoveWhenThePlayerIsUnreachable() {
        // Arrange: a wall partition spans the whole map between the monster and player.
        game = gameOn(
                "#########",
                "#@..#...#",
                "#...#...#",
                "#...#...#",
                "#########");
        Monster monster = addMonster(MonsterType.GIANT_RAT, new Position(6, 2), false);
        monster.setState(Monster.State.HUNTING);
        monster.setLastKnownPlayerPosition(game.player().position());
        Position startingPosition = monster.position();
        ScriptedRng aiRng = setAiRng();
        assertFalse(MonsterAi.canSee(monster, game.player(), game.floor()));

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(startingPosition, monster.position());
        assertEquals(Monster.State.HUNTING, monster.state());
        assertEquals(game.player().position(), monster.lastKnownPlayerPosition());
        assertEquals(0, aiRng.remaining());
    }

    @Test
    void fleeingBeginsBelowThirtyPercentHealth() {
        // Arrange: 5 of 18 HP is below the flee threshold.
        Monster monster = phantomAtHp(5, Monster.State.HUNTING);
        setAiRng();

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(Monster.State.FLEEING, monster.state());
        assertEquals(new Position(8, 1), monster.position());
    }

    @Test
    void monsterJustAboveFleeThresholdContinuesHunting() {
        // Arrange: 6 of 18 HP is above the flee threshold.
        Monster monster = phantomAtHp(6, Monster.State.HUNTING);
        setAiRng();

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(Monster.State.HUNTING, monster.state());
        assertEquals(new Position(6, 1), monster.position());
    }

    @Test
    void fleeingMonsterBelowRecoveryThresholdContinuesFleeing() {
        // Arrange: 10 of 18 HP is below the recovery threshold.
        Monster monster = phantomAtHp(10, Monster.State.FLEEING);
        setAiRng();

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(Monster.State.FLEEING, monster.state());
        assertEquals(new Position(8, 1), monster.position());
        assertEquals(1, monster.turnsFleeing());
    }

    @Test
    void fleeingMonsterAtElevenHpFirstIntegerAboveSixtyPercentRecoveryThresholdReturnsToHunting() {
        // Arrange: 11 of 18 HP is the first integer value above 60%.
        Monster monster = phantomAtHp(11, Monster.State.FLEEING);
        setAiRng();

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(Monster.State.HUNTING, monster.state());
        assertEquals(new Position(6, 1), monster.position());
        assertEquals(0, monster.turnsFleeing());
    }

    @Test
    void confusedMonsterDoesNotMoveWhenEveryAdjacentTileIsBlocked() {
        // Arrange
        Position startingPosition = new Position(6, 1);
        game.floor().setTerrain(startingPosition.offset(-1, 0), Terrain.WALL);
        game.floor().setTerrain(startingPosition.offset(1, 0), Terrain.WALL);
        Monster monster = addMonster(MonsterType.GIANT_RAT, startingPosition, false);
        monster.setState(Monster.State.HUNTING);
        monster.setLastKnownPlayerPosition(game.player().position());
        monster.applyEffect(EffectType.CONFUSED, 5, 0);
        for (Direction direction : Direction.values()) {
            assertFalse(game.floor().canStep(startingPosition, direction, false));
        }
        ScriptedRng aiRng = setAiRng(0);

        // Act
        MonsterAi.takeTurn(monster, game);

        // Assert
        assertEquals(startingPosition, monster.position());
        assertEquals(Monster.State.HUNTING, monster.state());
        assertEquals(0, aiRng.remaining());
    }

    private Monster phantomAtHp(int hp, Monster.State state) {
        Monster monster = addMonster(MonsterType.PHISHING_PHANTOM, new Position(7, 1), false);
        assertEquals(18, monster.maxHp());
        monster.takeDamage(monster.maxHp() - hp);
        assertEquals(hp, monster.hp());
        monster.setState(state);
        monster.setLastKnownPlayerPosition(game.player().position());
        return monster;
    }

    private Monster addMonster(MonsterType type, Position position, boolean asleep) {
        Monster monster = new Monster(type, position, asleep);
        game.addMonster(monster);
        return monster;
    }

    private ScriptedRng setAiRng(int... values) {
        // addMonster draws its initial scheduler delay, so install the scripted stream afterward.
        ScriptedRng rng = new ScriptedRng(values);
        game.setRng(RandomStream.AI, rng);
        return rng;
    }

    private ScriptedRng setCombatRng(int... values) {
        ScriptedRng rng = new ScriptedRng(values);
        game.setRng(RandomStream.COMBAT, rng);
        return rng;
    }

    private static GameSession gameOn(String... layout) {
        return new GameSession(42L, new FixedFloorSource().add("Test floor", layout), "Tester");
    }
}
