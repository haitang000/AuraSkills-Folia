package dev.aurelium.auraskills.bukkit.skills.mining;

import dev.aurelium.auraskills.api.ability.Abilities;
import dev.aurelium.auraskills.api.ability.Ability;
import dev.aurelium.auraskills.api.damage.DamageModifier;
import dev.aurelium.auraskills.api.damage.DamageType;
import dev.aurelium.auraskills.api.event.damage.DamageEvent;
import dev.aurelium.auraskills.api.event.item.ItemDisableEvent;
import dev.aurelium.auraskills.api.event.item.ItemEnableEvent;
import dev.aurelium.auraskills.api.event.item.ItemToggleEvent;
import dev.aurelium.auraskills.api.item.ModifierType;
import dev.aurelium.auraskills.api.skill.Skills;
import dev.aurelium.auraskills.api.source.type.BlockXpSource.BlockTriggers;
import dev.aurelium.auraskills.api.stat.StatModifier;
import dev.aurelium.auraskills.api.stat.Stats;
import dev.aurelium.auraskills.api.util.AuraSkillsModifier.Operation;
import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.bukkit.ability.BukkitAbilityImpl;
import dev.aurelium.auraskills.bukkit.source.BlockLeveler;
import dev.aurelium.auraskills.bukkit.user.BukkitUser;
import dev.aurelium.auraskills.bukkit.util.ItemUtils;
import dev.aurelium.auraskills.bukkit.util.VersionUtils;
import dev.aurelium.auraskills.common.config.Option;
import dev.aurelium.auraskills.common.user.User;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;

public class MiningAbilities extends BukkitAbilityImpl {

    private static final Ability[] BLOCK_BREAK_ABILITIES = {Abilities.MINER, Abilities.EXCAVATOR, Abilities.FORAGER};

    public MiningAbilities(AuraSkills plugin) {
        super(plugin, Abilities.LUCKY_MINER, Abilities.MINER, Abilities.PICK_MASTER, Abilities.HARDENED_ARMOR, Abilities.STAMINA);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void bonusExperience(BlockBreakEvent event) {
        Player player = event.getPlayer();
        double chance = 0;
        for (Ability ability : BLOCK_BREAK_ABILITIES) {
            chance = Math.max(chance, orbChance(player, ability));
        }
        dropBonusExperience(player, event.getBlock(), BlockTriggers.BREAK, chance);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void harvestExperience(PlayerHarvestBlockEvent event) {
        if (event.getItemsHarvested().isEmpty()) return;
        dropBonusExperience(event.getPlayer(), event.getHarvestedBlock(), BlockTriggers.INTERACT, 0);
    }

    private double orbChance(Player player, Ability ability) {
        if (isDisabled(ability) || failsChecks(player, ability)) return 0;
        return getSecondaryValue(ability, plugin.getUser(player));
    }

    private void dropBonusExperience(Player player, Block block, BlockTriggers trigger, double chance) {
        double farmerChance = orbChance(player, Abilities.FARMER);
        if (farmerChance > chance) {
            // Use the configured crop states, including harvestable berries and crops without an age.
            var source = plugin.getLevelManager().getLeveler(BlockLeveler.class).getSource(block, trigger);
            if (source != null && source.skill() == Skills.FARMING) chance = farmerChance;
        }
        if (chance <= 0 || rand.nextDouble() >= chance / 100) return;
        if (plugin.configBoolean(Option.CHECK_BLOCK_REPLACE_ENABLED) && plugin.getRegionManager().isPlacedBlock(block)) return;

        block.getWorld().spawn(block.getLocation().add(0.5, 0.5, 0.5), ExperienceOrb.class).setExperience(1);
    }

    public boolean dropsMineralDirectly(Block block) {
        Material mat = block.getType();
        switch (mat) {
            case DIAMOND_ORE, REDSTONE_ORE, EMERALD_ORE, COAL_ORE, LAPIS_ORE, NETHER_QUARTZ_ORE, NETHER_GOLD_ORE:
                return true;
        }
        if (VersionUtils.isAtLeastVersion(17)) {
            switch (mat) {
                case IRON_ORE, DEEPSLATE_IRON_ORE, GOLD_ORE, DEEPSLATE_GOLD_ORE, COPPER_ORE, DEEPSLATE_COPPER_ORE, DEEPSLATE_DIAMOND_ORE, DEEPSLATE_REDSTONE_ORE, DEEPSLATE_EMERALD_ORE, DEEPSLATE_COAL_ORE, DEEPSLATE_LAPIS_ORE:
                    return true;
            }
        }
        return false;
    }

    private DamageModifier pickMaster(Player player, User user) {
        var ability = Abilities.PICK_MASTER;

        if (isDisabled(ability) || failsChecks(player, ability)) return DamageModifier.none();

        if (user.getAbilityLevel(ability) <= 0) return DamageModifier.none();

        return new DamageModifier(getValue(ability, user) / 100, DamageModifier.Operation.ADD_COMBINED);
    }

    @EventHandler(ignoreCancelled = true)
    public void damageListener(DamageEvent event) {
        var meta = event.getDamageMeta();
        var attacker = meta.getAttackerAsPlayer();

        if (attacker != null) {
            if (meta.getDamageType() == DamageType.PICKAXE) {
                var user = plugin.getUser(attacker);
                meta.addAttackModifier(pickMaster(attacker, user));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void hardenedArmor(PlayerItemDamageEvent event) {
        var ability = Abilities.HARDENED_ARMOR;

        if (isDisabled(ability)) return;

        Player player = event.getPlayer();

        // Checks if item damaged is armor
        if (!ItemUtils.isArmor(event.getItem().getType())) return;

        User user = plugin.getUser(player);

        if (failsChecks(player, ability)) return;

        // Applies ability
        if (rand.nextDouble() < (getValue(ability, user) / 100)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void applyStamina(ItemEnableEvent event) {
        if (isNotStamina(event)) return;

        Player player = event.getPlayer();
        User user = BukkitUser.getUser(event.getUser());

        var ability = Abilities.STAMINA;

        if (isDisabled(ability)) return;

        if (failsChecks(player, ability)) return;

        if (user.getAbilityLevel(ability) == 0) return;

        user.addStatModifier(new StatModifier("mining-stamina", Stats.TOUGHNESS, (int) getValue(ability, user), Operation.ADD));
    }

    @EventHandler
    public void removeStamina(ItemDisableEvent event) {
        if (isNotStamina(event)) return;

        User user = BukkitUser.getUser(event.getUser());
        user.removeStatModifier("mining-stamina");
    }

    private boolean isNotStamina(ItemToggleEvent event) {
        if (!ItemUtils.isPickaxe(event.getItem().getType())) {
            return true;
        }
        return event.getType() != ModifierType.ITEM;
    }

}
