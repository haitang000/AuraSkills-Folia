package dev.aurelium.auraskills.bukkit.skills.fishing;

import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.bukkit.SyncOnlyScheduler;
import dev.aurelium.auraskills.common.user.User;
import dev.aurelium.auraskills.common.util.TestSession;
import org.bukkit.Material;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerFishEvent.State;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.FishHookMock;

import java.util.UUID;

import static dev.aurelium.auraskills.api.ability.Abilities.FISHER;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FishingAbilitiesTest {

    private ServerMock server;
    private Player player;
    private User user;
    private FishHookMock hook;
    private Item catchItem;
    private TestFishingAbilities listener;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        var plugin = MockBukkit.load(AuraSkills.class, TestSession.create());
        server.getScheduler().performOneTick();
        plugin.setScheduler(new SyncOnlyScheduler(plugin));
        player = server.addPlayer();
        server.getScheduler().performOneTick();
        player.addAttachment(plugin, "auraskills.skill.fishing", true);
        user = plugin.getUser(player);
        hook = new FishHookMock(server, UUID.randomUUID());
        catchItem = player.getWorld().dropItem(player.getLocation(), new ItemStack(Material.COD, 2));
        listener = new TestFishingAbilities(plugin);
        PlayerFishEvent.getHandlerList().unregister(plugin.getAbilityManager().getAbilityImpl(FishingAbilities.class));
        server.getPluginManager().registerEvents(listener, plugin);
    }

    @AfterEach
    void unload() {
        MockBukkit.unmock();
    }

    @Test
    void successfulCatchRollsOnceAndPreservesVanillaExperience() {
        // The same 10.19% roll misses at level 1 (5%) and succeeds at level 10 (14%).
        user.setSkillLevel(FISHER.getSkill(), FISHER.getUnlock());
        fire(State.CAUGHT_FISH, catchItem, false);
        assertEquals(0, player.getWorld().getEntitiesByClass(ExperienceOrb.class).size());

        user.setSkillLevel(FISHER.getSkill(), FISHER.getUnlock() + 9 * FISHER.getLevelUp());
        fire(State.CAUGHT_FISH, catchItem, false);
        var orbs = player.getWorld().getEntitiesByClass(ExperienceOrb.class);
        assertEquals(1, orbs.size());
        assertEquals(1, orbs.iterator().next().getExperience());
    }

    @Test
    void ignoresLockedCancelledAndUnsuccessfulCatches() {
        fire(State.CAUGHT_FISH, catchItem, false);
        user.setSkillLevel(FISHER.getSkill(), FISHER.getUnlock() + 9 * FISHER.getLevelUp());
        fire(State.CAUGHT_FISH, catchItem, true);
        fire(State.BITE, null, false);
        fire(State.FAILED_ATTEMPT, null, false);
        fire(State.REEL_IN, null, false);
        fire(State.CAUGHT_ENTITY, catchItem, false);
        fire(State.CAUGHT_FISH, null, false);
        assertEquals(0, player.getWorld().getEntitiesByClass(ExperienceOrb.class).size());
    }

    private void fire(State state, Item caught, boolean cancelled) {
        var event = new PlayerFishEvent(player, caught, hook, EquipmentSlot.HAND, state);
        event.setExpToDrop(4);
        event.setCancelled(cancelled);
        listener.seedRolls();
        server.getPluginManager().callEvent(event);
        assertEquals(4, event.getExpToDrop());
    }

    private static class TestFishingAbilities extends FishingAbilities {
        TestFishingAbilities(AuraSkills plugin) {
            super(plugin);
        }

        void seedRolls() {
            rand.setSeed(4343);
        }
    }
}
