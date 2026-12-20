package dev.aurelium.auraskills.bukkit.skills.mining;

import dev.aurelium.auraskills.api.ability.Abilities;
import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.bukkit.SyncOnlyScheduler;
import dev.aurelium.auraskills.common.util.TestSession;
import org.bukkit.Material;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.event.block.BlockBreakEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MiningAbilitiesTest {

    @AfterEach
    void unload() {
        MockBukkit.unmock();
    }

    @ParameterizedTest
    @EnumSource(value = Abilities.class, names = {"MINER", "EXCAVATOR", "FORAGER"})
    void bonusExperienceScalesWithLevelAndUsesHighestChanceOnce(Abilities ability) {
        var server = MockBukkit.mock();
        var plugin = MockBukkit.load(AuraSkills.class, TestSession.create());
        server.getScheduler().performOneTick();
        plugin.setScheduler(new SyncOnlyScheduler(plugin));
        var player = server.addPlayer();
        server.getScheduler().performOneTick();
        player.addAttachment(plugin, "auraskills.skill.mining", true);
        player.addAttachment(plugin, "auraskills.skill.excavation", true);
        player.addAttachment(plugin, "auraskills.skill.foraging", true);
        var user = plugin.getUser(player);
        user.setSkillLevel(ability.getSkill(), ability.getUnlock());

        var listener = new MiningAbilities(plugin) {
            void seedRolls() {
                rand.setSeed(4343);
            }
        };
        var world = player.getWorld();
        var block = world.getBlockAt(0, 64, 0);
        block.setType(Material.OAK_LOG);

        // The same 10.19% roll misses at level 1 (5%) and succeeds at level 10 (14%).
        listener.seedRolls();
        listener.bonusExperience(new BlockBreakEvent(block, player));
        assertEquals(0, world.getEntitiesByClass(ExperienceOrb.class).size());
        user.setSkillLevel(ability.getSkill(), ability.getUnlock() + 9 * ability.getLevelUp());
        listener.seedRolls();
        listener.bonusExperience(new BlockBreakEvent(block, player));
        assertEquals(1, world.getEntitiesByClass(ExperienceOrb.class).size());
        assertEquals(1, world.getEntitiesByClass(ExperienceOrb.class).iterator().next().getExperience());

        // With two more level 1 abilities, 15.72% still misses. Adding the chances would give 24%.
        for (var other : new Abilities[]{Abilities.MINER, Abilities.EXCAVATOR, Abilities.FORAGER}) {
            if (other != ability) user.setSkillLevel(other.getSkill(), other.getUnlock());
        }
        block.setType(Material.GLASS);
        listener.bonusExperience(new BlockBreakEvent(block, player));
        assertEquals(1, world.getEntitiesByClass(ExperienceOrb.class).size());

        // The third roll (3.58%) succeeds just once and leaves the block's own XP intact.
        block.setType(Material.COAL_ORE);
        var event = new BlockBreakEvent(block, player);
        event.setExpToDrop(2);
        listener.bonusExperience(event);
        assertEquals(2, world.getEntitiesByClass(ExperienceOrb.class).size());
        assertEquals(2, event.getExpToDrop());
    }
}
