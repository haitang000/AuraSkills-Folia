package dev.aurelium.auraskills.bukkit.skills.fighting;

import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.bukkit.SyncOnlyScheduler;
import dev.aurelium.auraskills.common.user.User;
import dev.aurelium.auraskills.common.util.TestSession;
import org.bukkit.NamespacedKey;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.damage.DamageSourceMock;
import org.mockbukkit.mockbukkit.entity.CowMock;
import org.mockbukkit.mockbukkit.entity.PhantomMock;
import org.mockbukkit.mockbukkit.entity.ZombieMock;

import java.util.ArrayList;
import java.util.UUID;

import static dev.aurelium.auraskills.api.ability.Abilities.FIGHTER;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FightingAbilitiesTest {

    private ServerMock server;
    private AuraSkills plugin;
    private Player player;
    private User user;
    private ZombieMock zombie;
    private TestFightingAbilities listener;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(AuraSkills.class, TestSession.create());
        server.getScheduler().performOneTick();
        plugin.setScheduler(new SyncOnlyScheduler(plugin));
        player = server.addPlayer();
        server.getScheduler().performOneTick();
        player.addAttachment(plugin, "auraskills.skill.fighting", true);
        user = plugin.getUser(player);
        zombie = new ZombieMock(server, UUID.randomUUID());
        zombie.setLocation(player.getLocation().add(12, 0, 0));
        listener = new TestFightingAbilities(plugin);
        EntityDeathEvent.getHandlerList().unregister(plugin.getAbilityManager().getAbilityImpl(FightingAbilities.class));
        server.getPluginManager().registerEvents(listener, plugin);
    }

    @AfterEach
    void unload() {
        MockBukkit.unmock();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void fighterScalesWithLevelAndPreservesVanillaExperience(boolean folia) {
        plugin.setScheduler(new SyncOnlyScheduler(plugin) {
            @Override
            public boolean isFolia() {
                return folia;
            }
        });
        zombie.setKiller(player);
        // The same 10.19% roll misses at level 1 (5%) and succeeds at level 10 (14%).
        user.setSkillLevel(FIGHTER.getSkill(), FIGHTER.getUnlock());
        fireDeath(zombie, false);
        assertEquals(0, player.getWorld().getEntitiesByClass(ExperienceOrb.class).size());
        user.setSkillLevel(FIGHTER.getSkill(), FIGHTER.getUnlock() + 9 * FIGHTER.getLevelUp());
        fireDeath(zombie, false);
        var orbs = player.getWorld().getEntitiesByClass(ExperienceOrb.class);
        assertEquals(1, orbs.size());
        var orb = orbs.iterator().next();
        assertEquals(1, orb.getExperience());
        assertEquals(zombie.getLocation(), orb.getLocation());
    }

    @Test
    void ignoresLockedCancelledAndNonMonsterKills() {
        zombie.setKiller(player);
        fireDeath(zombie, false);
        user.setSkillLevel(FIGHTER.getSkill(), FIGHTER.getUnlock() + 9 * FIGHTER.getLevelUp());
        fireDeath(zombie, true);
        zombie.setKiller(null);
        fireDeath(zombie, false);
        var cow = new CowMock(server, UUID.randomUUID());
        cow.setKiller(player);
        fireDeath(cow, false);
        var victim = server.addPlayer();
        victim.setKiller(player);
        fireDeath(victim, false);
        assertEquals(0, player.getWorld().getEntitiesByClass(ExperienceOrb.class).size());
    }

    @Test
    void creditsBleedKillsOnFlyingMonsters() {
        user.setSkillLevel(FIGHTER.getSkill(), FIGHTER.getUnlock() + 9 * FIGHTER.getLevelUp());
        var phantom = new PhantomMock(server, UUID.randomUUID());
        phantom.setLocation(player.getLocation());
        phantom.getPersistentDataContainer().set(new NamespacedKey(plugin, FightingAbilities.BLEED_DAMAGER_KEY),
                PersistentDataType.STRING, player.getUniqueId().toString());
        fireDeath(phantom, false);
        assertEquals(1, player.getWorld().getEntitiesByClass(ExperienceOrb.class).size());
    }

    private void fireDeath(LivingEntity entity, boolean cancelled) {
        var source = new DamageSourceMock(DamageType.GENERIC, null, null, entity.getLocation());
        var event = new EntityDeathEvent(entity, source, new ArrayList<>(), 5);
        event.setCancelled(cancelled);
        listener.seedRolls();
        server.getPluginManager().callEvent(event);
        server.getScheduler().performTicks(3);
        assertEquals(5, event.getDroppedExp());
    }

    private static class TestFightingAbilities extends FightingAbilities {
        TestFightingAbilities(AuraSkills plugin) {
            super(plugin);
        }

        void seedRolls() {
            rand.setSeed(4343);
        }
    }
}
