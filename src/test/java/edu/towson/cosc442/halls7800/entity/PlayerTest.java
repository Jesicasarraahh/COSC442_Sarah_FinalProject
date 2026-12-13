package edu.towson.cosc442.halls7800.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.towson.cosc442.halls7800.effect.EffectType;
import edu.towson.cosc442.halls7800.engine.GamePhase;
import edu.towson.cosc442.halls7800.engine.GameSession;
import edu.towson.cosc442.halls7800.engine.WaitCommand;
import edu.towson.cosc442.halls7800.gen.FixedFloorSource;
import edu.towson.cosc442.halls7800.item.Armor;
import edu.towson.cosc442.halls7800.item.Weapon;
import edu.towson.cosc442.halls7800.progression.Experience;
import edu.towson.cosc442.halls7800.progression.Perk;
import edu.towson.cosc442.halls7800.util.ScriptedRng;
import edu.towson.cosc442.halls7800.world.Position;
import edu.towson.cosc442.halls7800.world.Terrain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PlayerTest {

    @ParameterizedTest
    @CsvSource({
        "0, STARVING",
        "1, WEAK",
        "100, WEAK",
        "101, HUNGRY",
        "300, HUNGRY",
        "301, FED"
    })
    void hungerStateChangesAtDocumentedSatietyBoundaries(int satiety, Player.Hunger expected) {
        // Arrange
        Player player = playerAtSatiety(satiety);

        // Act
        Player.Hunger hunger = player.hunger();

        // Assert
        assertEquals(expected, hunger);
        assertEquals(satiety, player.satiety());
    }

    @Test
    void starvationDealsDamageOnEveryFifthStarvingTurn() {
        // Arrange
        Player player = playerAtSatiety(1);
        int startingHp = player.hp();
        assertEquals(Player.Hunger.WEAK, player.hunger());

        // Act
        player.tickHunger();
        for (int i = 0; i < Player.STARVE_INTERVAL - 2; i++) {
            player.tickHunger();
        }

        // Assert
        assertEquals(Player.Hunger.STARVING, player.hunger());
        assertEquals(startingHp, player.hp());

        // Act
        player.tickHunger();

        // Assert
        assertEquals(startingHp - 1, player.hp());
    }

    @Test
    void naturalRegenerationRestoresOneHpEverySixTurns() {
        // Arrange
        Player player = new Player("Tester", new Position(1, 1));
        player.takeDamage(5);
        assertEquals(Player.STARTING_HP - 5, player.hp());

        // Act / Assert
        for (int i = 0; i < Player.REGEN_INTERVAL - 1; i++) {
            assertEquals(0, player.naturalRegeneration());
        }
        assertEquals(1, player.naturalRegeneration());
        assertEquals(Player.STARTING_HP - 4, player.hp());
    }

    @Test
    void starvationPausesNaturalRegenerationTimerWithoutResettingIt() {
        // Arrange
        Player player = playerAtSatiety(1);
        player.takeDamage(5);
        int startingHp = player.hp();
        for (int i = 0; i < Player.REGEN_INTERVAL - 2; i++) {
            assertEquals(0, player.naturalRegeneration());
        }
        assertEquals(Player.Hunger.WEAK, player.hunger());

        // Act
        player.tickHunger();

        // Assert
        assertEquals(0, player.satiety());
        assertEquals(Player.Hunger.STARVING, player.hunger());
        assertEquals(0, player.naturalRegeneration());
        assertEquals(startingHp, player.hp());

        // Act: feeding resumes the four-turn timer that was paused before starvation.
        player.eat(1);
        assertEquals(0, player.naturalRegeneration());

        // Assert
        assertEquals(1, player.naturalRegeneration());
        assertEquals(startingHp + 1, player.hp());
    }

    @Test
    void healingAndDamageRespectMinimumAndMaximumHealth() {
        // Arrange
        Player player = new Player("Tester", new Position(1, 1));

        // Act / Assert
        assertEquals(0, player.heal(1));
        assertEquals(Player.STARTING_HP, player.hp());
        assertEquals(Player.STARTING_HP, player.takeDamage(Player.STARTING_HP + 5));
        assertEquals(0, player.hp());
        assertFalse(player.isAlive());

        Player injuredPlayer = new Player("Tester", new Position(1, 1));
        assertEquals(5, injuredPlayer.takeDamage(5));
        assertEquals(5, injuredPlayer.heal(Player.STARTING_HP + 5));
        assertEquals(Player.STARTING_HP, injuredPlayer.hp());
    }

    @Test
    void entityHealingAfterDeathDoesNotResumeTheTerminalGame() {
        // Arrange
        GameSession game = new GameSession(5L, new FixedFloorSource().add(
                "Death test",
                "#####",
                "#@..#",
                "#####"), "Tester");
        Player player = game.player();
        player.applyEffect(EffectType.POISONED, 1, player.hp());

        // Act: the poison kills the player during the submitted turn.
        game.submit(new WaitCommand());

        // Assert: the entity helper can restore HP, but the game session stays terminal.
        assertFalse(player.isAlive());
        assertEquals(GamePhase.DEAD, game.phase());
        assertEquals(Player.STARTING_HP, player.heal(player.maxHp()));
        assertTrue(player.isAlive());
        assertEquals(GamePhase.DEAD, game.phase());
        assertFalse(game.submit(new WaitCommand()).performed());
    }

    @ParameterizedTest
    @CsvSource({
        "7, 1",
        "8, 2",
        "19, 2",
        "20, 3",
        "976, 15",
        "2000, 15"
    })
    void experienceThresholdsGrantTheExpectedLevel(int experience, int expectedLevel) {
        // Arrange
        Player player = new Player("Tester", new Position(1, 1));
        ScriptedRng rng = new ScriptedRng(0, 0, 0, 0, 0, 0, 0);

        // Act
        player.gainExperience(experience, rng);

        // Assert
        assertEquals(expectedLevel, player.level());
        assertEquals(experience, player.experience());
        if (expectedLevel >= 3) {
            assertEquals(Experience.PERK_CHOICES, player.perkChoices().size());
        }
    }

    @Test
    void perkChoicesRejectUnavailablePerksAndQuickRecoveryChangesHealingInterval() {
        // Arrange
        Player player = new Player("Tester", new Position(1, 1));
        ScriptedRng rng = new ScriptedRng(0, 0, 0, 0, 0, 0, 0);
        assertFalse(player.choosePerk(Perk.QUICK_RECOVERY, rng));
        player.gainExperience(Experience.thresholdFor(3), rng);
        assertTrue(player.perkChoices().contains(Perk.QUICK_RECOVERY));
        assertFalse(player.perkChoices().contains(Perk.SCAVENGER));

        // Act
        assertFalse(player.choosePerk(Perk.SCAVENGER, rng));
        assertTrue(player.choosePerk(Perk.QUICK_RECOVERY, rng));

        // Assert
        assertTrue(player.hasPerk(Perk.QUICK_RECOVERY));
        assertTrue(player.perkChoices().isEmpty());
        player.takeDamage(5);
        assertEquals(0, player.naturalRegeneration());
        assertEquals(0, player.naturalRegeneration());
        assertEquals(1, player.naturalRegeneration());
        assertEquals(0, rng.remaining());
    }

    @Test
    void equipmentUsesInventoryIdentityAndChangesAttackTiming() {
        // Arrange
        Player player = new Player("Tester", new Position(1, 1));
        Weapon dagger = new Weapon(Weapon.Kind.DAGGER, 0, true);
        Weapon hammer = new Weapon(Weapon.Kind.GREAT_HAMMER, 0, true);
        Armor armor = new Armor(Armor.Kind.LEATHER, 0, true);
        Weapon lookalike = new Weapon(Weapon.Kind.DAGGER, 0, true);
        player.inventory().add(dagger);
        player.inventory().add(hammer);
        player.inventory().add(armor);

        // Act / Assert
        assertThrows(IllegalArgumentException.class, () -> player.setWeapon(lookalike));
        player.setWeapon(dagger);
        assertSame(dagger, player.weapon());
        assertTrue(player.isEquipped(dagger));
        assertFalse(player.isEquipped(lookalike));
        assertEquals(Weapon.Kind.DAGGER.attackCost(), player.attackCost());

        player.setWeapon(hammer);
        assertSame(hammer, player.weapon());
        assertFalse(player.isEquipped(dagger));
        assertEquals(Weapon.Kind.GREAT_HAMMER.attackCost(), player.attackCost());

        player.setWornArmor(armor);
        assertSame(armor, player.wornArmor());
        assertTrue(player.isEquipped(armor));
        player.setWeapon(null);
        player.setWornArmor(null);
        assertFalse(player.isEquipped(hammer));
        assertFalse(player.isEquipped(armor));
    }

    @Test
    void stunnedPlayerIsHelplessUntilTheEffectExpires() {
        // Arrange
        Player player = new Player("Tester", new Position(1, 1));
        player.applyEffect(EffectType.STUNNED, 1, 0);
        assertTrue(player.isHelpless());
        assertEquals(0, player.evasion());

        // Act
        player.effects().tick(player, Terrain.FLOOR);

        // Assert
        assertFalse(player.isHelpless());
        assertEquals(Player.BASE_EVASION, player.evasion());
    }

    private static Player playerAtSatiety(int satiety) {
        Player player = new Player("Tester", new Position(1, 1));
        while (player.satiety() > satiety) {
            player.tickHunger();
        }
        return player;
    }
}
