package edu.towson.cosc442.halls7800.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.towson.cosc442.halls7800.effect.EffectType;
import edu.towson.cosc442.halls7800.entity.Monster;
import edu.towson.cosc442.halls7800.entity.MonsterType;
import edu.towson.cosc442.halls7800.entity.Player;
import edu.towson.cosc442.halls7800.gen.FixedFloorSource;
import edu.towson.cosc442.halls7800.item.Armor;
import edu.towson.cosc442.halls7800.item.Food;
import edu.towson.cosc442.halls7800.item.Inventory;
import edu.towson.cosc442.halls7800.item.KeyItem;
import edu.towson.cosc442.halls7800.item.Potion;
import edu.towson.cosc442.halls7800.item.QuestItem;
import edu.towson.cosc442.halls7800.item.Scroll;
import edu.towson.cosc442.halls7800.item.Weapon;
import edu.towson.cosc442.halls7800.item.Wand;
import edu.towson.cosc442.halls7800.util.RandomStream;
import edu.towson.cosc442.halls7800.util.ScriptedRng;
import edu.towson.cosc442.halls7800.world.Position;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class UseItemCommandTest {

    private GameSession game;

    @BeforeEach
    void setUp() {
        game = new GameSession(7L, new FixedFloorSource()
                .add("Room", "#####", "#@..#", "#####")
                .add("Below", "#####", "#<..#", "#####"), "Tester");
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
        assertTrue(game.player().effects().has(EffectType.HASTED));
        assertFalse(game.player().inventory().contains(potion));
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

    @ParameterizedTest
    @MethodSource("statusPotionCases")
    void drinkingStatusPotionsAppliesTheExpectedEffectAndConsumesThePotion(
            Potion.Kind kind, EffectType effect) {
        // Arrange
        Potion potion = new Potion(kind, 1);
        assertTrue(game.player().inventory().add(potion));
        int slot = game.player().inventory().indexOf(potion);
        assertFalse(game.player().effects().has(effect));

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertTrue(game.player().effects().has(effect));
        assertTrue(game.identification().isKnown(kind));
        assertFalse(game.player().inventory().contains(potion));
        assertEquals(1, game.stats().potionsDrunk());
        assertEquals(1, game.turn());
    }

    static Stream<Arguments> statusPotionCases() {
        return Stream.of(
                Arguments.of(Potion.Kind.SHIELDING, EffectType.SHIELDED),
                Arguments.of(Potion.Kind.REGENERATION, EffectType.REGENERATING),
                Arguments.of(Potion.Kind.POISON, EffectType.POISONED),
                Arguments.of(Potion.Kind.CONFUSION, EffectType.CONFUSED),
                Arguments.of(Potion.Kind.BLINDNESS, EffectType.BLINDED));
    }

    @Test
    void drinkingVitalityPotionRaisesMaximumHealthAndRestoresHealth() {
        // Arrange
        Player player = game.player();
        int startingMaxHp = player.maxHp();
        player.takeDamage(startingMaxHp - 1);
        Potion potion = new Potion(Potion.Kind.VITALITY, 1);
        assertTrue(player.inventory().add(potion));
        int slot = player.inventory().indexOf(potion);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertEquals(startingMaxHp + 5, player.maxHp());
        assertEquals(player.maxHp(), player.hp());
        assertFalse(player.inventory().contains(potion));
        assertTrue(game.identification().isKnown(Potion.Kind.VITALITY));
    }

    @Test
    void cleansingPotionRemovesHarmfulEffectsAndAlsoWorksWhenThereIsNothingToCure() {
        // Arrange
        Player player = game.player();
        Potion potions = new Potion(Potion.Kind.CLEANSING, 2);
        assertTrue(player.inventory().add(potions));
        int slot = player.inventory().indexOf(potions);
        player.applyEffect(EffectType.POISONED, 5, 1);
        player.applyEffect(EffectType.BLINDED, 5, 0);

        // Act
        CommandResult firstUse = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(firstUse.performed());
        assertFalse(player.effects().has(EffectType.POISONED));
        assertFalse(player.effects().has(EffectType.BLINDED));
        assertEquals(1, potions.quantity());

        // Act: the second potion reaches the no-harmful-effects outcome.
        CommandResult secondUse = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(secondUse.performed());
        assertFalse(player.inventory().contains(potions));
        assertEquals(2, game.stats().potionsDrunk());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void liquidFireBurnsWhenDryButIsResistedWhileWet(boolean wet) {
        // Arrange
        Player player = game.player();
        int startingHp = player.hp();
        if (wet) {
            player.applyEffect(EffectType.WET, 5, 0);
        }
        Potion potion = new Potion(Potion.Kind.LIQUID_FIRE, 1);
        assertTrue(player.inventory().add(potion));
        int slot = player.inventory().indexOf(potion);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertEquals(!wet, player.effects().has(EffectType.BURNING));
        assertEquals(wet ? startingHp : startingHp - 2, player.hp());
        assertFalse(player.inventory().contains(potion));
        assertTrue(game.identification().isKnown(Potion.Kind.LIQUID_FIRE));
    }

    @Test
    void introspectionIdentifiesAnUnidentifiedItemAndConsumesOnlyTheScroll() {
        // Arrange
        Potion unknownPotion = new Potion(Potion.Kind.VITALITY, 1);
        Scroll scroll = new Scroll(Scroll.Kind.INTROSPECTION, 1);
        assertTrue(game.player().inventory().add(unknownPotion));
        assertTrue(game.player().inventory().add(scroll));
        int slot = game.player().inventory().indexOf(scroll);
        assertFalse(game.identification().isIdentified(unknownPotion));

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertTrue(game.identification().isIdentified(unknownPotion));
        assertFalse(game.player().inventory().contains(scroll));
        assertTrue(game.player().inventory().contains(unknownPotion));
        assertTrue(game.identification().isKnown(Scroll.Kind.INTROSPECTION));
        assertEquals(1, game.stats().scrollsRead());
    }

    @Test
    void introspectionScrollWithNoUnknownItemsLeavesThePackUnchanged() {
        // Arrange: the starting kit is identified, and the scroll is removed before introspection.
        Scroll scroll = new Scroll(Scroll.Kind.INTROSPECTION, 1);
        assertTrue(game.player().inventory().items().stream().allMatch(game.identification()::isIdentified));
        assertTrue(game.player().inventory().add(scroll));
        int slot = game.player().inventory().indexOf(scroll);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertFalse(game.player().inventory().contains(scroll));
        assertTrue(game.player().inventory().items().stream().allMatch(game.identification()::isIdentified));
    }

    @Test
    void refactoringScrollImprovesEquippedCursedWeaponAndLiftsItsCurse() {
        // Arrange
        Player player = game.player();
        Weapon cursedWeapon = new Weapon(Weapon.Kind.SHORT_SWORD, -1, false);
        Scroll scroll = new Scroll(Scroll.Kind.REFACTORING, 1);
        assertTrue(player.inventory().add(cursedWeapon));
        assertTrue(player.inventory().add(scroll));
        player.setWeapon(cursedWeapon);
        int slot = player.inventory().indexOf(scroll);
        assertTrue(cursedWeapon.isCursed());
        assertFalse(cursedWeapon.isKnown());

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertSame(cursedWeapon, player.weapon());
        assertEquals(0, cursedWeapon.upgrade());
        assertFalse(cursedWeapon.isCursed());
        assertTrue(cursedWeapon.isKnown());
        assertFalse(player.inventory().contains(scroll));
    }

    @Test
    void debuggingScrollLiftsCarriedCursesAndHandlesAnAlreadyCleanPack() {
        // Arrange
        Player player = game.player();
        Armor cursedArmor = new Armor(Armor.Kind.LEATHER, -1, false);
        Scroll scrolls = new Scroll(Scroll.Kind.DEBUGGING, 2);
        assertTrue(player.inventory().add(cursedArmor));
        assertTrue(player.inventory().add(scrolls));
        int slot = player.inventory().indexOf(scrolls);

        // Act
        CommandResult firstUse = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(firstUse.performed());
        assertFalse(cursedArmor.isCursed());
        assertTrue(cursedArmor.isKnown());
        assertEquals(1, scrolls.quantity());

        // Act: no curse remains for the second use to remove.
        CommandResult secondUse = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(secondUse.performed());
        assertFalse(player.inventory().contains(scrolls));
        assertEquals(2, game.stats().scrollsRead());
    }

    @Test
    void documentationScrollRevealsUnexploredFloorTiles() {
        // Arrange
        game = largeRoomGame();
        game.setSightRadius(2);
        Position distantTile = new Position(10, 10);
        assertFalse(game.floor().isExplored(distantTile));
        Scroll scroll = new Scroll(Scroll.Kind.DOCUMENTATION, 1);
        assertTrue(game.player().inventory().add(scroll));
        int slot = game.player().inventory().indexOf(scroll);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertTrue(game.floor().isExplored(distantTile));
        assertFalse(game.player().inventory().contains(scroll));
    }

    @Test
    void contextSwitchingScrollTeleportsToAValidDistantTileUsingScriptedRandomness() {
        // Arrange
        game = largeRoomGame();
        game.setRng(RandomStream.EFFECTS, new ScriptedRng(0));
        Position startingPosition = game.player().position();
        Scroll scroll = new Scroll(Scroll.Kind.CONTEXT_SWITCHING, 1);
        assertTrue(game.player().inventory().add(scroll));
        int slot = game.player().inventory().indexOf(scroll);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertNotEquals(startingPosition, game.player().position());
        assertTrue(game.player().position().distanceTo(startingPosition) > 5);
        assertFalse(game.player().inventory().contains(scroll));
    }

    @Test
    void contextSwitchingScrollSucceedsWithoutMovingWhenNoDistantTileExists() {
        // Arrange
        Position startingPosition = game.player().position();
        Scroll scroll = new Scroll(Scroll.Kind.CONTEXT_SWITCHING, 1);
        assertTrue(game.player().inventory().add(scroll));
        int slot = game.player().inventory().indexOf(scroll);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertEquals(startingPosition, game.player().position());
        assertFalse(game.player().inventory().contains(scroll));
    }

    @Test
    void codeReviewScrollFrightensVisibleMonstersButNotUnscheduledMonsters() {
        // Arrange
        Monster visibleMonster = new Monster(MonsterType.GIANT_RAT, new Position(3, 1), false);
        game.addMonster(visibleMonster);
        game.scheduler().remove(visibleMonster);
        Scroll scroll = new Scroll(Scroll.Kind.CODE_REVIEW, 1);
        assertTrue(game.player().inventory().add(scroll));
        int slot = game.player().inventory().indexOf(scroll);
        assertTrue(game.currentFloor().isVisible(visibleMonster.position()));

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertEquals(Monster.State.FLEEING, visibleMonster.state());
        assertEquals(UseItemCommand.FEAR_TURNS, visibleMonster.fearTurns());
        assertFalse(game.player().inventory().contains(scroll));
    }

    @Test
    void codeReviewScrollIsConsumedWhenNoMonsterCanBeFrightened() {
        // Arrange
        Scroll scroll = new Scroll(Scroll.Kind.CODE_REVIEW, 1);
        assertTrue(game.player().inventory().add(scroll));
        int slot = game.player().inventory().indexOf(scroll);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertFalse(game.player().inventory().contains(scroll));
        assertEquals(1, game.stats().scrollsRead());
    }

    @Test
    void keyAndNonDiplomaQuestItemsCannotBeUsedFromThePack() {
        // Arrange
        KeyItem key = new KeyItem(0);
        QuestItem page = new QuestItem(QuestItem.Kind.REQUIREMENTS_PAGE, 1);
        assertTrue(game.player().inventory().add(key));
        assertTrue(game.player().inventory().add(page));
        int keySlot = game.player().inventory().indexOf(key);
        int pageSlot = game.player().inventory().indexOf(page);

        // Act
        CommandResult keyResult = game.submit(new UseItemCommand(keySlot));
        CommandResult pageResult = game.submit(new UseItemCommand(pageSlot));

        // Assert
        assertFalse(keyResult.performed());
        assertFalse(pageResult.performed());
        assertTrue(game.player().inventory().contains(key));
        assertTrue(game.player().inventory().contains(page));
        assertEquals(0, game.turn());
    }

    @Test
    void diplomaCannotBeUsedInTheAtriumButReturnsThePlayerThereFromBelow() {
        // Arrange
        QuestItem diploma = new QuestItem(QuestItem.Kind.DIPLOMA, 1);
        assertTrue(game.player().inventory().add(diploma));
        int slot = game.player().inventory().indexOf(diploma);

        // Act / Assert: the Hub rejects a Diploma use without consuming it.
        CommandResult hubResult = game.submit(new UseItemCommand(slot));
        assertFalse(hubResult.performed());
        assertSame(diploma, game.player().inventory().get(slot));
        assertEquals(0, game.turn());

        // Act: using the Diploma below returns the player to the Hub.
        game.changeFloor(1);
        CommandResult returnResult = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(returnResult.performed());
        assertEquals(0, game.depth());
        assertSame(diploma, game.player().inventory().get(slot));
        assertEquals(1, game.turn());
    }

    @Test
    void wandWithNoVisibleTargetIsRejectedWithoutSpendingACharge() {
        // Arrange
        Wand wand = new Wand(Wand.Kind.THROTTLING, 1);
        assertTrue(game.player().inventory().add(wand));
        int slot = game.player().inventory().indexOf(wand);

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertFalse(result.performed());
        assertEquals(0, result.timeCost());
        assertEquals(1, wand.charges());
        assertTrue(game.player().inventory().contains(wand));
        assertEquals(0, game.turn());
    }

    @Test
    void wandWithAVisibleTargetSpendsAChargeAndAppliesItsEffect() {
        // Arrange
        Position playerPosition = game.player().position();
        Monster target = new Monster(MonsterType.GIANT_RAT, new Position(3, 1), false);
        game.addMonster(target);
        game.scheduler().remove(target);
        Wand wand = new Wand(Wand.Kind.THROTTLING, 1);
        assertTrue(game.player().inventory().add(wand));
        int slot = game.player().inventory().indexOf(wand);
        assertTrue(game.currentFloor().isVisible(target.position()));

        // Act
        CommandResult result = game.submit(new UseItemCommand(slot));

        // Assert
        assertTrue(result.performed());
        assertEquals(0, wand.charges());
        assertTrue(game.player().inventory().contains(wand));
        assertTrue(target.effects().has(EffectType.SLOWED));
        assertEquals(playerPosition, target.lastKnownPlayerPosition());
        assertEquals(1, game.turn());
    }

    private static GameSession largeRoomGame() {
        char[][] layout = new char[15][15];
        for (char[] row : layout) {
            Arrays.fill(row, '.');
        }
        for (int x = 0; x < layout.length; x++) {
            layout[0][x] = '#';
            layout[layout.length - 1][x] = '#';
        }
        for (int y = 0; y < layout.length; y++) {
            layout[y][0] = '#';
            layout[y][layout[y].length - 1] = '#';
        }
        layout[1][1] = '@';
        layout[13][13] = '>';
        String[] rows = Arrays.stream(layout).map(String::new).toArray(String[]::new);
        return new GameSession(11L, new FixedFloorSource().add("Room", rows), "Tester");
    }
}
