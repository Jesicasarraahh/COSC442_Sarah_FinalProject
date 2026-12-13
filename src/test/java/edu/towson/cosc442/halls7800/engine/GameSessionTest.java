package edu.towson.cosc442.halls7800.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.towson.cosc442.halls7800.effect.EffectType;
import edu.towson.cosc442.halls7800.entity.Companion;
import edu.towson.cosc442.halls7800.entity.Monster;
import edu.towson.cosc442.halls7800.entity.MonsterType;
import edu.towson.cosc442.halls7800.entity.Player;
import edu.towson.cosc442.halls7800.gen.FixedFloorSource;
import edu.towson.cosc442.halls7800.item.Potion;
import edu.towson.cosc442.halls7800.item.QuestItem;
import edu.towson.cosc442.halls7800.progression.Experience;
import edu.towson.cosc442.halls7800.progression.Perk;
import edu.towson.cosc442.halls7800.quest.Shop;
import edu.towson.cosc442.halls7800.util.RandomStream;
import edu.towson.cosc442.halls7800.util.ScriptedRng;
import edu.towson.cosc442.halls7800.world.Direction;
import edu.towson.cosc442.halls7800.world.Position;
import edu.towson.cosc442.halls7800.world.Terrain;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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

    @Test
    void recruitedCompanionCanRestAfterKnockoutAndReturnAtTheAtrium() {
        // Arrange
        assertTrue(game.recruitCompanion());
        Companion firstCompanion = game.companion();
        assertNotNull(firstCompanion);
        assertTrue(game.scheduler().contains(firstCompanion));
        assertFalse(game.recruitCompanion());

        // Act: Doc is knocked out, then the player leaves and returns to the Atrium.
        game.companionKnockedOut();

        // Assert: Doc is resting and cannot be recruited again on another floor.
        assertNull(game.companion());
        assertTrue(game.isCompanionResting());
        assertFalse(game.scheduler().contains(firstCompanion));
        assertFalse(game.recruitCompanion());

        game.changeFloor(1);
        assertNull(game.companion());
        assertTrue(game.isCompanionResting());
        game.changeFloor(0);

        assertFalse(game.isCompanionResting());
        assertNotNull(game.companion());
        assertNotSame(firstCompanion, game.companion());
        assertTrue(game.scheduler().contains(game.companion()));
    }

    @Test
    void companionPlacementWithNoFreeAdjacentTileSendsDocToRest() {
        // Arrange: the only passable neighbor of the player is occupied by a monster.
        Monster blocker = new Monster(MonsterType.GIANT_RAT, new Position(2, 1), false);
        game.addMonster(blocker);

        // Act
        boolean joined = game.recruitCompanion();

        // Assert: no companion is placed, and the session records Doc as resting.
        assertNull(game.companion());
        assertTrue(game.isCompanionResting());
        assertTrue(game.scheduler().contains(blocker));
        assertFalse(joined, "recruitCompanion should report false when Doc cannot join");
    }

    @Test
    void defeatingTheLivingFinalBossRecordsItsDefeatAndDropsTheDiploma() {
        // Arrange
        Monster boss = new Monster(MonsterType.HOLLOW_REGISTRAR, new Position(4, 1), false);
        List<GameEvent> events = new ArrayList<>();
        game.events().subscribe(events::add);
        assertNull(game.livingBoss());
        game.addMonster(boss);
        assertSame(boss, game.livingBoss());
        assertTrue(game.scheduler().contains(boss));
        boss.takeDamage(boss.hp() - 1);

        // Act
        game.killMonster(boss, game.player());

        // Assert
        assertNull(game.livingBoss());
        assertNull(game.monsterAt(boss.position()));
        assertFalse(game.scheduler().contains(boss));
        assertEquals(1, game.stats().bossesDefeated());
        assertTrue(game.itemsAt(boss.position()).stream()
                .anyMatch(item -> item instanceof QuestItem questItem
                        && questItem.kind() == QuestItem.Kind.DIPLOMA));
        assertTrue(events.stream().anyMatch(event -> event.type() == GameEvent.Type.BOSS_DEFEATED));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 2})
    void floorTransitionsRejectDepthsOutsideTheDungeon(int invalidDepth) {
        // Arrange
        Position start = game.player().position();
        assertEquals(0, game.depth());
        assertEquals(1, game.deepestDepth());

        // Act / Assert
        assertThrows(IllegalArgumentException.class, () -> game.changeFloor(invalidDepth));
        assertEquals(0, game.depth());
        assertEquals(start, game.player().position());
        assertEquals(List.of(0), List.copyOf(game.visitedDepths()));
    }

    @Test
    void shopTransactionsDoNotAdvanceTurnsAndRespectFundsAndInventory() {
        // Arrange
        int startingTurn = game.turn();
        assertTrue(game.buy(0).contains("closed"));
        assertTrue(game.sell(0).contains("closed"));
        game.openShop();
        int stockBeforePurchase = game.shop().stock().size();
        int price = Shop.buyPrice(game.shop().stock().get(0));
        int healingPotionsBeforePurchase = game.player().inventory().ofType(Potion.class).stream()
                .filter(potion -> potion.kind() == Potion.Kind.HEALING)
                .mapToInt(Potion::quantity)
                .sum();
        game.player().addGold(price - 1);

        // Act: one gold short is rejected; reaching the exact price permits the purchase.
        game.buy(0);
        assertEquals(price - 1, game.player().gold());
        assertEquals(stockBeforePurchase, game.shop().stock().size());
        game.player().addGold(1);
        game.buy(0);

        // Assert
        assertEquals(0, game.player().gold());
        assertEquals(stockBeforePurchase - 1, game.shop().stock().size());
        int healingPotionsAfterPurchase = game.player().inventory().ofType(Potion.class).stream()
                .filter(potion -> potion.kind() == Potion.Kind.HEALING)
                .mapToInt(Potion::quantity)
                .sum();
        assertEquals(healingPotionsBeforePurchase + 1, healingPotionsAfterPurchase);

        Potion potion = new Potion(Potion.Kind.CONFUSION, 1);
        assertTrue(game.player().inventory().add(potion));
        int potionSlot = game.player().inventory().indexOf(potion);
        int goldBeforeSale = game.player().gold();
        int salePrice = Shop.sellPrice(potion);
        game.sell(potionSlot);
        assertFalse(game.player().inventory().contains(potion));
        assertEquals(goldBeforeSale + salePrice, game.player().gold());

        game.closeShop();
        int recordingSize = game.recording().size();
        game.closeShop();
        assertFalse(game.isShopOpen());
        assertEquals(recordingSize, game.recording().size());
        assertEquals(startingTurn, game.turn());
    }

    @Test
    void perkChoiceRequiresAnOfferAndRecordsOnlyTheSuccessfulChoice() {
        // Arrange: level three is the first level that offers a perk.
        ScriptedRng effectsRng = new ScriptedRng(0, 0, 0, 0, 0, 0, 0);
        game.setRng(RandomStream.EFFECTS, effectsRng);
        assertFalse(game.choosePerk(Perk.TOUGHNESS));
        assertTrue(game.recording().isEmpty());

        // Act
        game.player().gainExperience(Experience.thresholdFor(3), effectsRng);
        Perk offeredPerk = game.player().perkChoices().get(0);
        boolean chosen = game.choosePerk(offeredPerk);

        // Assert
        assertTrue(chosen);
        assertTrue(game.player().hasPerk(offeredPerk));
        assertTrue(game.player().perkChoices().isEmpty());
        assertFalse(game.choosePerk(offeredPerk));
        assertEquals(List.of("PERK:" + offeredPerk.name()), game.recording());
        assertEquals(0, effectsRng.remaining());
        assertEquals(0, game.turn());
    }

    @Test
    void naturalRegenerationOccursOnTheSixthUnhinderedPlayerTurn() {
        // Arrange
        int startingHp = game.player().hp();
        game.player().takeDamage(2);
        assertEquals(startingHp - 2, game.player().hp());

        // Act: five turns are too early for the documented six-turn regeneration interval.
        for (int i = 0; i < Player.REGEN_INTERVAL - 1; i++) {
            assertTrue(game.submit(new WaitCommand()).performed());
        }

        // Assert
        assertEquals(startingHp - 2, game.player().hp());
        assertTrue(game.submit(new WaitCommand()).performed());
        assertEquals(startingHp - 1, game.player().hp());
        assertEquals(Player.REGEN_INTERVAL, game.turn());
    }

    @Test
    void endOfTurnTicksPoisonAndKeepsItFromHealingThePlayer() {
        // Arrange
        game.player().takeDamage(2);
        int hpBeforeTurn = game.player().hp();
        game.player().applyEffect(EffectType.POISONED, 2, 1);

        // Act
        CommandResult result = game.submit(new WaitCommand());

        // Assert
        assertTrue(result.performed());
        assertEquals(hpBeforeTurn - 1, game.player().hp());
        assertEquals(1, game.player().effects().remaining(EffectType.POISONED));
        assertEquals(1, game.turn());
    }
}
