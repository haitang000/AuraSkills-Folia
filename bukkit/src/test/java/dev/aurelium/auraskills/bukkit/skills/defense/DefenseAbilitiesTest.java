package dev.aurelium.auraskills.bukkit.skills.defense;

import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.bukkit.SyncOnlyScheduler;
import dev.aurelium.auraskills.common.user.User;
import dev.aurelium.auraskills.common.util.TestSession;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.damage.DamageSourceMock;
import org.mockbukkit.mockbukkit.entity.ArrowMock;
import org.mockbukkit.mockbukkit.entity.CowMock;
import org.mockbukkit.mockbukkit.entity.SkeletonMock;
import org.mockbukkit.mockbukkit.entity.ZombieMock;

import java.util.UUID;

import static dev.aurelium.auraskills.api.ability.Abilities.DEFENDER;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DefenseAbilitiesTest {

    private ServerMock server;
    private Player player;
    private User user;
    private ZombieMock zombie;
    private TestDefenseAbilities listener;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        var plugin = MockBukkit.load(AuraSkills.class, TestSession.create());
        server.getScheduler().performOneTick();
        plugin.setScheduler(new SyncOnlyScheduler(plugin));
        player = server.addPlayer();
        server.getScheduler().performOneTick();
        player.addAttachment(plugin, "auraskills.skill.defense", true);
        user = plugin.getUser(player);
        zombie = new ZombieMock(server, UUID.randomUUID());
        zombie.setLocation(player.getLocation().add(2, 0, 0));
        listener = new TestDefenseAbilities(plugin);
        EntityDamageByEntityEvent.getHandlerList().unregister(plugin.getAbilityManager().getAbilityImpl(DefenseAbilities.class));
        server.getPluginManager().registerEvents(listener, plugin);
    }

    @AfterEach
    void unload() {
        MockBukkit.unmock();
    }

    @Test
    void scalesWithDefenderLevelAndDropsOneOrbAtPlayer() {
        attack(zombie, DamageCause.ENTITY_ATTACK, 2, false);
        user.setSkillLevel(DEFENDER.getSkill(), DEFENDER.getUnlock());
        attack(zombie, DamageCause.ENTITY_ATTACK, 2, false);
        assertEquals(0, player.getWorld().getEntitiesByClass(ExperienceOrb.class).size());

        user.setSkillLevel(DEFENDER.getSkill(), DEFENDER.getUnlock() + 9 * DEFENDER.getLevelUp());
        attack(zombie, DamageCause.ENTITY_ATTACK, 2, false);
        var orbs = player.getWorld().getEntitiesByClass(ExperienceOrb.class);
        assertEquals(1, orbs.size());
        var orb = orbs.iterator().next();
        assertEquals(1, orb.getExperience());
        assertEquals(player.getLocation().add(0, 0.5, 0), orb.getLocation());
    }

    @Test
    void onlyMonsterProjectilesQualify() {
        user.setSkillLevel(DEFENDER.getSkill(), DEFENDER.getUnlock() + 9 * DEFENDER.getLevelUp());
        var arrow = new ArrowMock(server, UUID.randomUUID());
        attack(arrow, DamageCause.PROJECTILE, 2, false);
        arrow.setShooter(server.addPlayer());
        attack(arrow, DamageCause.PROJECTILE, 2, false);
        assertEquals(0, player.getWorld().getEntitiesByClass(ExperienceOrb.class).size());
        arrow.setShooter(new SkeletonMock(server, UUID.randomUUID()));
        attack(arrow, DamageCause.PROJECTILE, 2, false);
        assertEquals(1, player.getWorld().getEntitiesByClass(ExperienceOrb.class).size());
    }

    @Test
    void ignoresCancelledBlockedAndNonMonsterAttacks() {
        user.setSkillLevel(DEFENDER.getSkill(), DEFENDER.getUnlock() + 9 * DEFENDER.getLevelUp());
        attack(zombie, DamageCause.ENTITY_ATTACK, 2, true);
        attack(zombie, DamageCause.ENTITY_ATTACK, 0, false);
        attack(zombie, DamageCause.THORNS, 2, false);
        attack(new CowMock(server, UUID.randomUUID()), DamageCause.ENTITY_ATTACK, 2, false);
        attack(server.addPlayer(), DamageCause.ENTITY_ATTACK, 2, false);
        assertEquals(0, player.getWorld().getEntitiesByClass(ExperienceOrb.class).size());
    }

    @SuppressWarnings("removal")
    private void attack(Entity damager, DamageCause cause, double damage, boolean cancelled) {
        Entity attacker = damager instanceof Projectile projectile ? (Entity) projectile.getShooter() : damager;
        var source = new DamageSourceMock(DamageType.GENERIC, attacker, damager, player.getLocation());
        var event = new EntityDamageByEntityEvent(damager, player, cause, source, damage);
        event.setCancelled(cancelled);
        listener.seedRolls();
        server.getPluginManager().callEvent(event);
    }

    private static class TestDefenseAbilities extends DefenseAbilities {
        TestDefenseAbilities(AuraSkills plugin) {
            super(plugin);
        }

        void seedRolls() {
            // Both rolls (9.77%, 12.58%) miss at level 1 and succeed at level 10, even if Immunity rolls first.
            rand.setSeed(4102);
        }
    }
}
