package edu.towson.cosc442.halls7800.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.towson.cosc442.halls7800.effect.EffectType;
import edu.towson.cosc442.halls7800.entity.Monster;
import edu.towson.cosc442.halls7800.entity.MonsterType;
import edu.towson.cosc442.halls7800.entity.Npc;
import edu.towson.cosc442.halls7800.gen.FixedFloorSource;
import edu.towson.cosc442.halls7800.item.Armor;
import edu.towson.cosc442.halls7800.item.Potion;
import edu.towson.cosc442.halls7800.item.Weapon;
import edu.towson.cosc442.halls7800.world.Position;
import edu.towson.cosc442.halls7800.world.Trap;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ExaminerTest {

    private GameSession game;

    @BeforeEach
    void setUp() {
        game = new GameSession(12L, new FixedFloorSource().add(
                "Examination floor",
                "###############",
                "#@............#",
                "#.............#",
                "###############"), "Tester");
    }

    @ParameterizedTest
    @CsvSource({
        "-1, 1",
        "15, 1",
        "1, -1",
        "1, 4",
        "13, 2"
    })
    void unexploredAndOutOfBoundsTilesDoNotRevealFloorInformation(int x, int y) {
        // Arrange
        Position position = new Position(x, y);
        assertFalse(game.currentFloor().isExplored(position));

        // Act
        String description = Examiner.describe(game, position);

        // Assert
        assertTrue(description.contains("haven't seen that spot"));
    }

    @Test
    void previouslyExploredButHiddenTileShowsOnlyRememberedTerrain() {
        // Arrange
        Position position = new Position(3, 1);
        Weapon weapon = new Weapon(Weapon.Kind.DAGGER, 0, true);
        game.placeItem(position, weapon);
        game.floor().updateVisibility(List.of(position));
        assertTrue(game.currentFloor().isVisible(position));
        assertTrue(game.currentFloor().isExplored(position));
        String visibleDescription = Examiner.describe(game, position);
        assertTrue(visibleDescription.contains("On the floor"));
        assertTrue(visibleDescription.contains("dagger"));
        game.floor().updateVisibility(List.of());
        assertFalse(game.currentFloor().isVisible(position));

        // Act
        String description = Examiner.describe(game, position);

        // Assert
        assertTrue(description.contains("remember"));
        assertTrue(description.contains("floor"));
        assertFalse(description.contains("On the floor"));
        assertFalse(description.contains("dagger"));
    }

    @Test
    void visibleEmptyTileDescribesTerrainWithoutInventingContents() {
        // Arrange
        Position position = new Position(2, 1);
        assertTrue(game.currentFloor().isVisible(position));

        // Act
        String description = Examiner.describe(game, position);

        // Assert
        assertTrue(description.contains("Terrain: floor."));
        assertFalse(description.contains("On the floor"));
        assertFalse(description.contains("guardian"));
    }

    @Test
    void examiningPlayerIncludesCurrentHealthAndStatusEffects() {
        // Arrange
        game.player().takeDamage(4);
        game.player().applyEffect(EffectType.BLINDED, 3, 0);

        // Act
        String description = Examiner.describe(game, game.player().position());

        // Assert
        assertTrue(description.contains("Tester"));
        assertTrue(description.contains("26 of 30 HP"));
        assertTrue(description.contains("blinded"));
    }

    @Test
    void visibleItemPileDescribesItemsUsingCurrentIdentification() {
        // Arrange
        Position position = new Position(4, 1);
        Weapon weapon = new Weapon(Weapon.Kind.DAGGER, 0, true);
        Armor armor = new Armor(Armor.Kind.LEATHER, 0, true);
        Potion potion = new Potion(Potion.Kind.CONFUSION, 1);
        assertFalse(game.identification().isKnown(Potion.Kind.CONFUSION));
        assertTrue(game.describe(potion).endsWith("potion"));
        game.identification().learn(Potion.Kind.CONFUSION);
        game.placeItem(position, weapon);
        game.placeItem(position, armor);
        game.placeItem(position, potion);

        // Act
        String description = Examiner.describe(game, position);

        // Assert
        assertTrue(description.contains("On the floor:"));
        assertTrue(description.contains("dagger"));
        assertTrue(description.contains("leather armor"));
        assertTrue(description.contains("potion of confusion"));
    }

    @Test
    void discoveredTrapAndFireAreReportedAtAVisibleTile() {
        // Arrange
        Position position = new Position(4, 1);
        Trap trap = new Trap(Trap.Type.SPIKE, true);
        game.contents().addTrap(position, trap);
        game.contents().addFire(position, 2);
        String hiddenTrapDescription = Examiner.describe(game, position);
        assertFalse(hiddenTrapDescription.contains("spike trap"));
        trap.reveal();

        // Act
        String description = Examiner.describe(game, position);

        // Assert
        assertTrue(description.contains("spike trap"));
        assertTrue(description.contains("Flames are burning here!"));
    }

    @ParameterizedTest
    @EnumSource(Monster.State.class)
    void monsterDescriptionReportsItsCurrentBehaviorState(Monster.State state) {
        // Arrange
        Position position = new Position(2, 1);
        Monster monster = new Monster(MonsterType.GIANT_RAT, position, false);
        monster.setState(state);
        game.addMonster(monster);

        // Act
        String description = Examiner.describe(game, position);

        // Assert
        String expectedState = switch (state) {
            case SLEEPING -> "asleep";
            case WANDERING -> "wandering";
            case HUNTING -> "hunting you";
            case FLEEING -> "fleeing";
        };
        assertTrue(description.contains("giant rat"));
        assertTrue(description.contains(expectedState));
        assertFalse(description.contains(" It is "));
    }

    @ParameterizedTest
    @CsvSource({
        "RACE_CONDITION_WISP, fast",
        "DEADLOCK_COLOSSUS, a guardian of the Halls",
        "MEMORY_LEAK_OOZE, splits when wounded",
        "SESSION_HIJACKER, steals gold",
        "FIREWALL_ELEMENTAL, immune to fire",
        "RECURSIVE_BOLTER, attacks from range"
    })
    void monsterDescriptionIncludesNotableTraits(MonsterType type, String traitDescription) {
        // Arrange
        Position position = new Position(2, 1);
        Monster monster = new Monster(type, position, false);
        monster.applyEffect(EffectType.WEAKENED, 2, 0);
        game.addMonster(monster);

        // Act
        String description = Examiner.describe(game, position);

        // Assert
        assertTrue(description.contains(type.displayName()));
        assertTrue(description.contains(traitDescription));
        assertTrue(description.contains("weakened"));
    }

    @ParameterizedTest
    @EnumSource(Npc.Role.class)
    void visibleNpcHasRoleSpecificDescription(Npc.Role role) {
        // Arrange
        Position position = new Position(2, 1);
        Npc npc = role == Npc.Role.SIGN
                ? new Npc(role, position, "Mind the open stair.")
                : new Npc(role, position);
        game.contents().addNpc(npc);

        // Act
        String description = Examiner.describe(game, position);

        // Assert
        assertTrue(description.contains("Terrain: floor."));
        switch (role) {
            case TIGER_STATUE -> assertTrue(description.contains("statue of a tiger"));
            case SIGN -> assertTrue(description.contains("signpost"));
            case ZOMBIE_KID -> assertTrue(description.contains("friendly"));
            default -> assertTrue(description.toLowerCase().contains(role.displayName().toLowerCase()));
        }
    }

    @Test
    void vowelStartingMonsterNameUsesAnArticleAndMonsterEffectsAreVisible() {
        // Arrange
        Position position = new Position(2, 1);
        Monster monster = new Monster(MonsterType.OFF_BY_ONE_GOBLIN, position, false);
        monster.applyEffect(EffectType.WEAKENED, 2, 0);
        game.addMonster(monster);

        // Act
        String description = Examiner.describe(game, position);

        // Assert
        assertTrue(description.toLowerCase().contains("an off-by-one goblin"));
        assertTrue(description.contains("weakened"));
    }
}
