package dev.aurelium.auraskills.bukkit.skills.mining;

import dev.aurelium.auraskills.api.ability.Abilities;
import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.bukkit.SyncOnlyScheduler;
import dev.aurelium.auraskills.common.user.User;
import dev.aurelium.auraskills.common.util.TestSession;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MiningAbilitiesTest {

    private Player player;
    private User user;
    private World world;
    private Block block;
    private TestMiningAbilities listener;

    @BeforeEach
    void setUp() {
        var server = MockBukkit.mock();
        var plugin = MockBukkit.load(AuraSkills.class, TestSession.create());
        server.getScheduler().performOneTick();
        plugin.setScheduler(new SyncOnlyScheduler(plugin));
        player = server.addPlayer();
        server.getScheduler().performOneTick();
        player.addAttachment(plugin, "auraskills.skill.mining", true);
        player.addAttachment(plugin, "auraskills.skill.excavation", true);
        player.addAttachment(plugin, "auraskills.skill.foraging", true);
        player.addAttachment(plugin, "auraskills.skill.farming", true);
        user = plugin.getUser(player);
        world = player.getWorld();
        block = world.getBlockAt(0, 64, 0);
        listener = new TestMiningAbilities(plugin);
    }

    @AfterEach
    void unload() {
        MockBukkit.unmock();
    }

    private void setCrop(Material type, int age) {
        block.setType(type);
        var crop = (Ageable) block.getBlockData();
        crop.setAge(age);
        block.setBlockData(crop);
    }

    @ParameterizedTest
    @EnumSource(value = Abilities.class, names = {"MINER", "EXCAVATOR", "FORAGER", "FARMER"})
    void bonusExperienceScalesWithLevelAndUsesHighestChanceOnce(Abilities ability) {
        user.setSkillLevel(ability.getSkill(), ability.getUnlock());
        if (ability == Abilities.FARMER) setCrop(Material.WHEAT, 7);
        else block.setType(Material.OAK_LOG);

        // The same 10.19% roll misses at level 1 (5%) and succeeds at level 10 (14%).
        listener.seedRolls();
        listener.bonusExperience(new BlockBreakEvent(block, player));
        assertEquals(0, world.getEntitiesByClass(ExperienceOrb.class).size());
        user.setSkillLevel(ability.getSkill(), ability.getUnlock() + 9 * ability.getLevelUp());
        listener.seedRolls();
        listener.bonusExperience(new BlockBreakEvent(block, player));
        assertEquals(1, world.getEntitiesByClass(ExperienceOrb.class).size());
        assertEquals(1, world.getEntitiesByClass(ExperienceOrb.class).iterator().next().getExperience());

        // With three more level 1 abilities, 15.72% still misses. Adding the chances would give 29%.
        for (var other : new Abilities[]{Abilities.MINER, Abilities.EXCAVATOR, Abilities.FORAGER, Abilities.FARMER}) {
            if (other != ability) user.setSkillLevel(other.getSkill(), other.getUnlock());
        }
        setCrop(Material.WHEAT, 7);
        listener.bonusExperience(new BlockBreakEvent(block, player));
        assertEquals(1, world.getEntitiesByClass(ExperienceOrb.class).size());

        // The third roll (3.58%) succeeds just once and leaves the block's own XP intact.
        var event = new BlockBreakEvent(block, player);
        event.setExpToDrop(2);
        listener.bonusExperience(event);
        assertEquals(2, world.getEntitiesByClass(ExperienceOrb.class).size());
        assertEquals(2, event.getExpToDrop());
    }

    @Test
    void farmerRequiresHarvestableCrops() {
        var farmer = Abilities.FARMER;
        user.setSkillLevel(farmer.getSkill(), farmer.getUnlock() + 9 * farmer.getLevelUp());
        block.setType(Material.GLASS);
        listener.seedRolls();
        listener.bonusExperience(new BlockBreakEvent(block, player));
        setCrop(Material.WHEAT, 6);
        listener.seedRolls();
        listener.bonusExperience(new BlockBreakEvent(block, player));
        assertEquals(0, world.getEntitiesByClass(ExperienceOrb.class).size());

        block.setType(Material.MELON);
        listener.seedRolls();
        listener.bonusExperience(new BlockBreakEvent(block, player));
        assertEquals(1, world.getEntitiesByClass(ExperienceOrb.class).size());
    }

    @Test
    void pickingBerriesUsesOnlyFarmerAndRequiresDrops() {
        var miner = Abilities.MINER;
        user.setSkillLevel(miner.getSkill(), miner.getUnlock() + 9 * miner.getLevelUp());
        setCrop(Material.SWEET_BERRY_BUSH, 2);
        var event = new PlayerHarvestBlockEvent(player, block, EquipmentSlot.HAND, List.of(new ItemStack(Material.SWEET_BERRIES)));
        listener.seedRolls();
        listener.harvestExperience(event);
        var farmer = Abilities.FARMER;
        user.setSkillLevel(farmer.getSkill(), farmer.getUnlock() + 9 * farmer.getLevelUp());
        listener.seedRolls();
        listener.harvestExperience(new PlayerHarvestBlockEvent(player, block, EquipmentSlot.HAND, List.of()));
        assertEquals(0, world.getEntitiesByClass(ExperienceOrb.class).size());
        listener.harvestExperience(event);
        assertEquals(1, world.getEntitiesByClass(ExperienceOrb.class).size());
    }

    private static class TestMiningAbilities extends MiningAbilities {
        TestMiningAbilities(AuraSkills plugin) {
            super(plugin);
        }

        void seedRolls() {
            rand.setSeed(4343);
        }
    }
}
