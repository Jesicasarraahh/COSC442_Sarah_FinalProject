package edu.towson.cosc442.halls7800.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.towson.cosc442.halls7800.effect.EffectType;
import edu.towson.cosc442.halls7800.engine.GameSession;
import edu.towson.cosc442.halls7800.engine.WaitCommand;
import edu.towson.cosc442.halls7800.entity.Monster;
import edu.towson.cosc442.halls7800.entity.MonsterType;
import edu.towson.cosc442.halls7800.entity.Npc;
import edu.towson.cosc442.halls7800.gen.FixedFloorSource;
import edu.towson.cosc442.halls7800.item.Food;
import edu.towson.cosc442.halls7800.item.Item;
import edu.towson.cosc442.halls7800.item.KeyItem;
import edu.towson.cosc442.halls7800.item.Potion;
import edu.towson.cosc442.halls7800.item.QuestItem;
import edu.towson.cosc442.halls7800.item.Scroll;
import edu.towson.cosc442.halls7800.item.Weapon;
import edu.towson.cosc442.halls7800.util.RandomStream;
import edu.towson.cosc442.halls7800.util.ScriptedRng;
import edu.towson.cosc442.halls7800.world.Position;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class ConversationsTest {

    private GameSession game;

    @BeforeEach
    void setUp() {
        game = new GameSession(19L, new FixedFloorSource()
                .add("Atrium", "#######", "#@.+.>#", "#######")
                .add("Undercroft", "#####", "#<..#", "#####"), "Tester");
    }

    @Test
    void archivistQuestTransitionsFromInactiveThroughRewardedCompletion() {
        // Arrange
        Quest pages = game.quests().get(Quest.Id.LOST_REQUIREMENTS);
        Npc archivist = npc(Npc.Role.ARCHIVIST);
        int startingGold = game.player().gold();
        assertEquals(Quest.State.NOT_STARTED, pages.state());

        // Act
        Conversations.talk(game, archivist);

        // Assert
        assertEquals(Quest.State.ACTIVE, pages.state());
        assertTrue(Conversations.talk(game, archivist).contains("0 of 3 pages"));

        // Arrange: collecting all required pages moves the quest to READY.
        QuestItem requirements = new QuestItem(QuestItem.Kind.REQUIREMENTS_PAGE, 3);
        assertTrue(game.player().inventory().add(requirements));
        assertEquals(3, requirements.quantity());
        game.quests().update(game);
        assertEquals(Quest.Id.LOST_REQUIREMENTS.goal(), pages.progress());
        assertEquals(Quest.State.READY, pages.state());

        // Act: turn in the pages, then interact again after completion.
        Conversations.talk(game, archivist);

        // Assert
        assertEquals(Quest.State.COMPLETED, pages.state());
        assertFalse(game.player().inventory().contains(requirements));
        assertEquals(startingGold + Conversations.REQUIREMENTS_GOLD, game.player().gold());
        assertTrue(game.identification().isKnown(Scroll.Kind.REFACTORING));
        assertTrue(game.player().inventory().ofType(Scroll.class).stream()
                .anyMatch(scroll -> scroll.kind() == Scroll.Kind.REFACTORING));
        int goldAfterReward = game.player().gold();
        int rewardQuantity = game.player().inventory().ofType(Scroll.class).stream()
                .filter(scroll -> scroll.kind() == Scroll.Kind.REFACTORING)
                .mapToInt(Scroll::quantity)
                .sum();
        Conversations.talk(game, archivist);
        assertEquals(goldAfterReward, game.player().gold());
        assertEquals(rewardQuantity, game.player().inventory().ofType(Scroll.class).stream()
                .filter(scroll -> scroll.kind() == Scroll.Kind.REFACTORING)
                .mapToInt(Scroll::quantity)
                .sum());
    }

    @Test
    void questLogCountsThreeStackedRequirementsPagesAsCompleted() {
        // Arrange
        Quest pages = game.quests().get(Quest.Id.LOST_REQUIREMENTS);
        pages.start();
        QuestItem requirements = new QuestItem(QuestItem.Kind.REQUIREMENTS_PAGE, 3);
        assertTrue(game.player().inventory().add(requirements));
        assertEquals(3, requirements.quantity());

        // Act
        game.quests().update(game);

        // Assert: three pages in one stack should satisfy the documented three-page objective.
        assertEquals(Quest.State.READY, pages.state());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void requirementsQuestRemainsActiveBelowThreePages(int pageCount) {
        // Arrange
        Quest pages = game.quests().get(Quest.Id.LOST_REQUIREMENTS);
        pages.start();
        QuestItem requirements = new QuestItem(QuestItem.Kind.REQUIREMENTS_PAGE, pageCount);
        assertTrue(game.player().inventory().add(requirements));

        // Act
        game.quests().update(game);

        // Assert
        assertEquals(pageCount, pages.progress());
        assertEquals(Quest.State.ACTIVE, pages.state());
    }

    @Test
    void requirementsQuestCountsOnlyMatchingQuestItemKinds() {
        // Arrange
        Quest pages = game.quests().get(Quest.Id.LOST_REQUIREMENTS);
        Quest diploma = game.quests().get(Quest.Id.DIPLOMA);
        pages.start();
        QuestItem requirements = new QuestItem(QuestItem.Kind.REQUIREMENTS_PAGE, 2);
        QuestItem diplomaItem = new QuestItem(QuestItem.Kind.DIPLOMA, 1);
        assertTrue(game.player().inventory().add(requirements));
        assertTrue(game.player().inventory().add(diplomaItem));

        // Act
        game.quests().update(game);

        // Assert
        assertEquals(2, pages.progress());
        assertEquals(Quest.State.ACTIVE, pages.state());
        assertEquals(1, diploma.progress());
        assertEquals(Quest.State.READY, diploma.state());
    }

    @Test
    void archivistConsumesThreePagesAndLeavesAnyExtraPageInThePack() {
        // Arrange
        Quest pages = game.quests().get(Quest.Id.LOST_REQUIREMENTS);
        pages.start();
        QuestItem requirements = new QuestItem(QuestItem.Kind.REQUIREMENTS_PAGE, 4);
        assertTrue(game.player().inventory().add(requirements));
        game.quests().update(game);
        assertEquals(Quest.State.READY, pages.state());
        assertEquals(Quest.Id.LOST_REQUIREMENTS.goal(), pages.progress());
        int startingGold = game.player().gold();
        int startingRewardScrolls = refactoringScrollCount();
        Npc archivist = npc(Npc.Role.ARCHIVIST);

        // Act
        Conversations.talk(game, archivist);

        // Assert
        assertEquals(Quest.State.COMPLETED, pages.state());
        assertTrue(game.player().inventory().contains(requirements));
        assertEquals(1, requirements.quantity());
        assertEquals(startingGold + Conversations.REQUIREMENTS_GOLD, game.player().gold());
        assertEquals(startingRewardScrolls + 1, refactoringScrollCount());

        // Act: completed quests do not consume the remaining page or award a second reward.
        Conversations.talk(game, archivist);

        // Assert
        assertEquals(1, requirements.quantity());
        assertEquals(startingGold + Conversations.REQUIREMENTS_GOLD, game.player().gold());
        assertEquals(startingRewardScrolls + 1, refactoringScrollCount());
    }

    @Test
    void archivistRecognizesWhenTheDiplomaQuestIsReady() {
        // Arrange
        Quest diploma = game.quests().get(Quest.Id.DIPLOMA);
        diploma.setProgress(Quest.Id.DIPLOMA.goal());
        assertEquals(Quest.State.READY, diploma.state());

        // Act
        String dialogue = Conversations.talk(game, npc(Npc.Role.ARCHIVIST));

        // Assert
        assertTrue(dialogue.contains("You found it"));
        assertEquals(Quest.State.READY, diploma.state());
    }

    @Test
    void loremasterAwardsSurveyRewardWhenPackHasSpace() {
        // Arrange
        Quest survey = game.quests().get(Quest.Id.CARTOGRAPHY);
        Npc loremaster = npc(Npc.Role.LOREMASTER);
        assertEquals(Quest.State.NOT_STARTED, survey.state());
        int startingGold = game.player().gold();

        // Act
        Conversations.talk(game, loremaster);

        // Assert
        assertEquals(Quest.State.ACTIVE, survey.state());
        assertTrue(Conversations.talk(game, loremaster).contains("0 of 3 floors"));
        survey.setProgress(Quest.Id.CARTOGRAPHY.goal());
        assertEquals(Quest.State.READY, survey.state());

        // Act: complete the survey while an inventory slot is available.
        String dialogue = Conversations.talk(game, loremaster);

        // Assert
        assertTrue(dialogue.contains("potion of vitality"));
        assertEquals(Quest.State.COMPLETED, survey.state());
        assertEquals(startingGold + Conversations.SURVEY_GOLD, game.player().gold());
        assertTrue(game.player().inventory().ofType(Potion.class).stream()
                .anyMatch(potion -> potion.kind() == Potion.Kind.VITALITY));
        assertTrue(game.identification().isKnown(Potion.Kind.VITALITY));
    }

    @Test
    void loremasterDropsSurveyRewardWhenInventoryIsFull() {
        // Arrange
        Quest survey = readyQuest(Quest.Id.CARTOGRAPHY);
        fillPackWithoutVitalityPotion();
        assertTrue(game.player().inventory().isFull());
        int startingGold = game.player().gold();
        Position playerPosition = game.player().position();

        // Act
        String dialogue = Conversations.talk(game, npc(Npc.Role.LOREMASTER));

        // Assert
        assertTrue(dialogue.contains("set at your feet"));
        assertEquals(Quest.State.COMPLETED, survey.state());
        assertEquals(startingGold + Conversations.SURVEY_GOLD, game.player().gold());
        assertTrue(game.player().inventory().isFull());
        assertTrue(game.itemsAt(playerPosition).stream()
                .anyMatch(item -> item instanceof Potion potion && potion.kind() == Potion.Kind.VITALITY));
    }

    @Test
    void scribeRequiresAnUnknownItemAndExactlyThirtyGoldToDecipherIt() {
        // Arrange
        Npc scribe = npc(Npc.Role.SCRIBE);
        Quest translation = game.quests().get(Quest.Id.TRANSLATION);
        Conversations.talk(game, scribe);
        for (Item item : game.player().inventory().items()) {
            game.identification().identify(item);
        }
        assertEquals(Quest.State.ACTIVE, translation.state());
        assertTrue(game.player().inventory().items().stream().allMatch(game.identification()::isIdentified));

        // Act / Assert: with nothing unidentified, the service has nothing to do.
        Conversations.talk(game, scribe);
        Potion unknown = new Potion(Potion.Kind.BLINDNESS, 1);
        assertTrue(game.player().inventory().add(unknown));
        assertFalse(game.identification().isIdentified(unknown));
        game.player().addGold(Conversations.DECIPHER_PRICE - 1);
        Conversations.talk(game, scribe);
        assertFalse(game.identification().isIdentified(unknown));
        assertEquals(Conversations.DECIPHER_PRICE - 1, game.player().gold());

        // Act: the exact fee is sufficient.
        game.player().addGold(1);
        Conversations.talk(game, scribe);

        // Assert
        assertTrue(game.identification().isIdentified(unknown));
        assertEquals(0, game.player().gold());
        assertTrue(game.player().inventory().contains(unknown));
    }

    @Test
    void completedTranslationAwardsScrollsAndMakesLaterDecipheringFree() {
        // Arrange
        Npc scribe = npc(Npc.Role.SCRIBE);
        Quest translation = game.quests().get(Quest.Id.TRANSLATION);
        Conversations.talk(game, scribe);
        for (Scroll.Kind kind : Scroll.Kind.values()) {
            game.identification().learn(kind);
        }
        game.quests().update(game);
        assertEquals(Quest.State.READY, translation.state());
        int startingGold = game.player().gold();

        // Act: turn in the translation quest, then use the free deciphering service.
        Conversations.talk(game, scribe);
        Potion unknown = new Potion(Potion.Kind.POISON, 1);
        assertTrue(game.player().inventory().add(unknown));
        Conversations.talk(game, scribe);

        // Assert
        assertEquals(Quest.State.COMPLETED, translation.state());
        assertEquals(startingGold + Conversations.TRANSLATION_GOLD, game.player().gold());
        assertTrue(game.identification().isIdentified(unknown));
        assertTrue(game.identification().isKnown(Scroll.Kind.INTROSPECTION));
        assertTrue(game.player().inventory().ofType(Scroll.class).stream()
                .anyMatch(scroll -> scroll.kind() == Scroll.Kind.INTROSPECTION && scroll.quantity() >= 2));
    }

    @Test
    void locksmithTracksVaultProgressAndAwardsMasterKeyOnce() {
        // Arrange
        Npc locksmith = npc(Npc.Role.LOCKSMITH);
        Quest vaults = game.quests().get(Quest.Id.SECURE_VAULTS);
        int startingGold = game.player().gold();

        // Act
        Conversations.talk(game, locksmith);

        // Assert
        assertEquals(Quest.State.ACTIVE, vaults.state());
        assertTrue(Conversations.talk(game, locksmith).contains("0 of 3 vaults"));

        // Arrange
        vaults.setProgress(Quest.Id.SECURE_VAULTS.goal());
        assertEquals(Quest.State.READY, vaults.state());

        // Act
        Conversations.talk(game, locksmith);

        // Assert
        assertEquals(Quest.State.COMPLETED, vaults.state());
        assertEquals(startingGold + Conversations.VAULT_GOLD, game.player().gold());
        assertTrue(game.player().inventory().ofType(KeyItem.class).stream().anyMatch(KeyItem::isMaster));
        int goldAfterReward = game.player().gold();
        Conversations.talk(game, locksmith);
        assertEquals(goldAfterReward, game.player().gold());
    }

    @Test
    void wardenReleasesScriptedMutantsAndRewardsTheirDefeat() {
        // Arrange
        game = openRoomGame();
        ScriptedRng aiRng = new ScriptedRng(0, 0, 0, 0, 0, 0);
        game.setRng(RandomStream.AI, aiRng);
        Npc warden = new Npc(Npc.Role.WARDEN, new Position(6, 6));
        Quest trial = game.quests().get(Quest.Id.MUTATION_TRIAL);

        // Act: the Warden starts the trial and releases three mutants.
        Conversations.talk(game, warden);

        // Assert
        assertEquals(Quest.State.ACTIVE, trial.state());
        assertTrue(game.quests().mutantsReleased());
        assertEquals(3, game.monsters().size());
        assertTrue(game.monsters().stream().allMatch(monster ->
                monster.type() == MonsterType.MUTANT
                        && monster.lastKnownPlayerPosition().equals(game.player().position())));
        assertEquals(0, aiRng.remaining());
        assertTrue(Conversations.talk(game, warden).contains("mutants still survive"));

        // Act: player kills the mutants and the quest log observes the completed objective.
        for (Monster mutant : new ArrayList<>(game.monsters())) {
            game.killMonster(mutant, game.player());
        }
        game.quests().update(game);

        // Assert
        assertEquals(Quest.State.READY, trial.state());
        Weapon weapon = game.player().weapon();
        assertNotNull(weapon);
        int startingUpgrade = weapon.upgrade();
        Conversations.talk(game, warden);
        assertEquals(Quest.State.COMPLETED, trial.state());
        assertEquals(startingUpgrade + 1, weapon.upgrade());
        assertFalse(weapon.isCursed());
        int experienceAfterReward = game.player().experience();
        Conversations.talk(game, warden);
        assertEquals(experienceAfterReward, game.player().experience());
    }

    @Test
    void tigerStatueHealsShieldsAndRecruitsOnlyOnce() {
        // Arrange
        Npc statue = npc(Npc.Role.TIGER_STATUE);
        game.player().takeDamage(5);
        assertFalse(game.quests().tigerBlessingUsed());

        // Act
        String dialogue = Conversations.talk(game, statue);

        // Assert
        assertTrue(game.quests().tigerBlessingUsed());
        assertEquals(game.player().maxHp(), game.player().hp());
        assertTrue(game.player().effects().has(EffectType.SHIELDED));
        assertNotNull(game.companion());
        assertTrue(game.scheduler().contains(game.companion()));
        assertTrue(dialogue.contains("Doc has joined you!"));
        var companion = game.companion();

        // Act: a repeated visit does not recruit a second companion or reapply the blessing.
        Conversations.talk(game, statue);

        // Assert
        assertSame(companion, game.companion());
        assertTrue(game.player().effects().has(EffectType.SHIELDED));
    }

    @Test
    void tigerStatueDoesNotClaimDocJoinedWhenThereIsNoAdjacentSpace() {
        // Arrange: the player's only passable neighbor is occupied.
        Monster blocker = new Monster(MonsterType.GIANT_RAT, new Position(2, 1), false);
        game.addMonster(blocker);

        // Act
        String dialogue = Conversations.talk(game, npc(Npc.Role.TIGER_STATUE));

        // Assert
        assertNull(game.companion());
        assertTrue(game.isCompanionResting());
        assertTrue(game.scheduler().contains(blocker));
        assertFalse(dialogue.contains("Doc has joined you!"));
        assertTrue(game.quests().tigerBlessingUsed());
        assertTrue(game.player().effects().has(EffectType.SHIELDED));
    }

    @Test
    void tinkererOpensTheShopWhenApproached() {
        // Arrange
        assertFalse(game.isShopOpen());

        // Act
        Conversations.talk(game, npc(Npc.Role.TINKERER));

        // Assert
        assertTrue(game.isShopOpen());
    }

    @Test
    void noticeBoardCyclesItsHintsByTurnAndWrapsAround() {
        // Arrange
        Npc board = npc(Npc.Role.NOTICE_BOARD);
        String firstNotice = Conversations.talk(game, board);
        assertTrue(firstNotice.contains("NOTICE BOARD"));

        // Act
        for (int i = 0; i < 7; i++) {
            assertTrue(game.submit(new WaitCommand()).performed());
        }

        // Assert
        assertEquals(7, game.turn());
        assertEquals(firstNotice, Conversations.talk(game, board));
    }

    @ParameterizedTest
    @MethodSource("fixedDialogueCases")
    void signAndZombieKidReturnTheirFixedDialogue(Npc.Role role, String signText, String expectedText) {
        // Arrange
        Npc character = new Npc(role, game.player().position(), signText);

        // Act
        String dialogue = Conversations.talk(game, character);

        // Assert
        assertTrue(dialogue.contains(expectedText));
    }

    static Stream<Arguments> fixedDialogueCases() {
        return Stream.of(
                Arguments.of(Npc.Role.SIGN, "Orientation starts here.", "Orientation starts here."),
                Arguments.of(Npc.Role.ZOMBIE_KID, null, "turtles"));
    }

    private Quest readyQuest(Quest.Id id) {
        Quest quest = game.quests().get(id);
        quest.start();
        quest.setProgress(id.goal());
        assertEquals(Quest.State.READY, quest.state());
        return quest;
    }

    private Npc npc(Npc.Role role) {
        return new Npc(role, game.player().position());
    }

    private int refactoringScrollCount() {
        return game.player().inventory().ofType(Scroll.class).stream()
                .filter(scroll -> scroll.kind() == Scroll.Kind.REFACTORING)
                .mapToInt(Scroll::quantity)
                .sum();
    }

    private void fillPackWithoutVitalityPotion() {
        var inventory = game.player().inventory();
        for (Item item : new ArrayList<>(inventory.items())) {
            inventory.remove(item, item.quantity());
        }
        for (Potion.Kind kind : Potion.Kind.values()) {
            if (kind != Potion.Kind.VITALITY) {
                assertTrue(inventory.add(new Potion(kind, 1)));
            }
        }
        for (Scroll.Kind kind : Scroll.Kind.values()) {
            assertTrue(inventory.add(new Scroll(kind, 1)));
        }
        assertTrue(inventory.add(new KeyItem(0)));
        assertTrue(inventory.add(new KeyItem(1)));
        assertTrue(inventory.add(new Food(Food.Kind.TRAIL_RATION, 1)));
    }

    private static GameSession openRoomGame() {
        char[][] layout = new char[13][13];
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
        layout[11][11] = '>';
        String[] rows = Arrays.stream(layout).map(String::new).toArray(String[]::new);
        return new GameSession(29L, new FixedFloorSource().add("Clockwork Atrium", rows), "Tester");
    }
}
