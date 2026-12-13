package edu.towson.cosc442.halls7800.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.towson.cosc442.halls7800.effect.EffectType;
import edu.towson.cosc442.halls7800.entity.Player;
import edu.towson.cosc442.halls7800.gen.FixedFloorSource;
import edu.towson.cosc442.halls7800.item.Armor;
import edu.towson.cosc442.halls7800.item.Food;
import edu.towson.cosc442.halls7800.item.Inventory;
import edu.towson.cosc442.halls7800.item.Potion;
import edu.towson.cosc442.halls7800.item.Scroll;
import edu.towson.cosc442.halls7800.item.Weapon;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UseItemCommandTest {

    private GameSession game;

    @BeforeEach
    void setUp() {
        game = new GameSession(7L, new FixedFloorSource().add("Room", "#####", "#@..#", "#####"), "Tester");
    }

    @Test
    void drinkingAnUnknownPotionIdentifiesIt() {
        Potion potion = new Potion(Potion.Kind.HASTE, 1);
        game.player().inventory().add(potion);
        int slot = game.player().inventory().indexOf(potion);
        assertFalse(game.identification().isKnown(Potion.Kind.HASTE));

        CommandResult result = game.submit(new UseItemCommand(slot));

        assertTrue(result.performed());
        assertTrue(game.identification().isKnown(Potion.Kind.HASTE));
    }

    @Test
    void usingAnEmptyInventorySlotIsRejectedWithoutSpendingATurn() {
        Inventory inventory = game.player().inventory();
        int emptySlot = inventory.size();

        // Arrange: the next slot is still within capacity and contains no item.
        assertTrue(emptySlot >= 0 && emptySlot < inventory.capacity());
        assertNull(inventory.get(emptySlot));

        // Act
        CommandResult result = game.submit(new UseItemCommand(emptySlot));

        // Assert
        assertFalse(result.performed());
        assertEquals(0, result.timeCost());
        assertEquals(0, game.turn());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, Inventory.DEFAULT_CAPACITY})
    void usingAnOutOfRangeInventorySlotIsRejectedWithoutSpendingATurn(int slot) {
        CommandResult result = game.submit(new UseItemCommand(slot));

        assertFalse(result.performed());
        assertEquals(0, result.timeCost());
        assertEquals(0, game.turn());
    }

    @Test
    void equippingAndUnequippingAWeaponRevealsItsUpgradeLevel() {
        // Arrange
        Weapon weapon = new Weapon(Weapon.Kind.SHORT_SWORD, 2, false);
        assertTrue(game.player().inventory().add(weapon));
        int slot = game.player().inventory().indexOf(weapon);
        assertFalse(weapon.isKnown());

        // Act: equip the weapon.
        CommandResult equipResult = game.submit(new UseItemCommand(slot));

        // Assert: equipping reveals the previously unknown upgrade.
        assertTrue(equipResult.performed());
        assertSame(weapon, game.player().weapon());
        assertTrue(weapon.isKnown());
        assertEquals("+2 short sword", weapon.name(game.identification()));

        // Act: using the same slot removes the equipped weapon.
        CommandResult unequipResult = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(unequipResult.performed());
        assertNull(game.player().weapon());
    }

    @Test
    void attemptingToRemoveCursedWeaponIsRejected() {
        // Arrange
        Weapon cursedWeapon = new Weapon(Weapon.Kind.MACE, -1, false);
        assertTrue(game.player().inventory().add(cursedWeapon));
        int slot = game.player().inventory().indexOf(cursedWeapon);

        // Act
        CommandResult equipResult = game.submit(new UseItemCommand(slot));
        int turnAfterEquipping = game.turn();
        CommandResult removeResult = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(equipResult.performed());
        assertFalse(removeResult.performed());
        assertEquals(0, removeResult.timeCost());
        assertSame(cursedWeapon, game.player().weapon());
        assertEquals(turnAfterEquipping, game.turn());
    }

    @Test
    void attemptingToRemoveCursedArmorIsRejected() {
        // Arrange
        Armor cursedArmor = new Armor(Armor.Kind.LEATHER, -1, false);
        assertTrue(game.player().inventory().add(cursedArmor));
        int slot = game.player().inventory().indexOf(cursedArmor);

        // Act
        CommandResult equipResult = game.submit(new UseItemCommand(slot));
        int turnAfterEquipping = game.turn();
        CommandResult removeResult = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(equipResult.performed());
        assertFalse(removeResult.performed());
        assertEquals(0, removeResult.timeCost());
        assertSame(cursedArmor, game.player().wornArmor());
        assertEquals(turnAfterEquipping, game.turn());
    }

    @Test
    void equippingAndRemovingArmorEachCostsTwiceTheNormalActionTime() {
        // Arrange
        Armor armor = new Armor(Armor.Kind.LEATHER, 0, false);
        assertTrue(game.player().inventory().add(armor));
        int slot = game.player().inventory().indexOf(armor);
        int normalActionCost = game.player().actionCost();

        // Act and assert: equipping succeeds and takes twice normal action time.
        CommandResult equipResult = game.submit(new UseItemCommand(slot));
        assertTrue(equipResult.performed());
        assertSame(armor, game.player().wornArmor());
        assertEquals(2 * normalActionCost, equipResult.timeCost());

        // Act and assert: the now-equipped armor is successfully removed.
        CommandResult removeResult = game.submit(new UseItemCommand(slot));
        assertTrue(removeResult.performed());
        assertEquals(2 * normalActionCost, removeResult.timeCost());
        assertNull(game.player().wornArmor());
    }

    @Test
    void drinkingHealingPotionAtLowHealthRestoresExpectedHitPoints() {
        // Arrange: the standard run starts at 30 HP; set health to 10.
        Player player = game.player();
        assertEquals(Player.STARTING_HP, player.maxHp());
        player.takeDamage(player.maxHp() - 10);
        assertEquals(10, player.hp());
        Potion potion = player.inventory().ofType(Potion.class).stream()
                .filter(item -> item.kind() == Potion.Kind.HEALING)
                .findFirst()
                .orElseThrow();
        int slot = player.inventory().indexOf(potion);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert: this potion restores 15 HP at this maximum health. The first
        // turn is too early for the game's six-turn natural-regeneration tick.
        assertTrue(result.performed());
        assertEquals(25, player.hp());
        assertFalse(player.inventory().contains(potion));
    }

    @Test
    void drinkingHealingPotionAtMaximumHealthDoesNotExceedMaximum() {
        // Arrange
        Player player = game.player();
        assertEquals(player.maxHp(), player.hp());
        Potion potion = player.inventory().ofType(Potion.class).stream()
                .filter(item -> item.kind() == Potion.Kind.HEALING)
                .findFirst()
                .orElseThrow();
        int slot = player.inventory().indexOf(potion);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertEquals(player.maxHp(), player.hp());
        assertFalse(player.inventory().contains(potion));
    }

    @Test
    void readingWhileBlindedIsRejectedWithoutConsumingTheScroll() {
        // Arrange
        Scroll scroll = new Scroll(Scroll.Kind.DOCUMENTATION, 1);
        assertTrue(game.player().inventory().add(scroll));
        int slot = game.player().inventory().indexOf(scroll);
        game.player().applyEffect(EffectType.BLINDED, 10, 0);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertFalse(result.performed());
        assertEquals(0, result.timeCost());
        assertTrue(game.player().inventory().contains(scroll));
        assertEquals(10, game.player().effects().remaining(EffectType.BLINDED));
        assertEquals(0, game.turn());
    }

    @Test
    void eatingFoodRestoresSatietyAndReturnsPlayerToFedState() {
        // Arrange: reach the hungry boundary (300) before eating the energy bar.
        Player player = game.player();
        for (int i = 0; i < Player.STARTING_SATIETY - Player.HUNGRY_AT; i++) {
            player.tickHunger();
        }
        assertEquals(Player.HUNGRY_AT, player.satiety());
        assertEquals(Player.Hunger.HUNGRY, player.hunger());
        Food food = player.inventory().ofType(Food.class).stream()
                .filter(item -> item.kind() == Food.Kind.ENERGY_BAR)
                .findFirst()
                .orElseThrow();
        int slot = player.inventory().indexOf(food);
        int satietyBeforeEating = player.satiety();
        int turnsBeforeEating = game.turn();
        // A successful action ends one turn, which ticks hunger once after food restores satiety.
        int expectedSatiety = satietyBeforeEating + food.kind().satiety() - 1;

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert: satiety loses one point to the turn tick, and exactly one turn passed.
        assertTrue(result.performed());
        assertEquals(expectedSatiety, player.satiety());
        assertEquals(turnsBeforeEating + 1, game.turn());
        assertEquals(Player.Hunger.FED, player.hunger());
        assertFalse(player.inventory().contains(food));
    }
}
