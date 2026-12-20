package dev.aurelium.auraskills.bukkit.skills.defense;

import dev.aurelium.auraskills.api.ability.Abilities;
import dev.aurelium.auraskills.api.damage.DamageMeta;
import dev.aurelium.auraskills.api.damage.DamageModifier;
import dev.aurelium.auraskills.api.event.damage.DamageEvent;
import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.bukkit.ability.BukkitAbilityImpl;
import dev.aurelium.auraskills.bukkit.util.CompatUtil;
import dev.aurelium.auraskills.bukkit.util.VersionUtils;
import dev.aurelium.auraskills.common.user.User;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;

import java.util.Set;
import java.util.concurrent.TimeUnit;

public class DefenseAbilities extends BukkitAbilityImpl {

    public DefenseAbilities(AuraSkills plugin) {
        super(plugin, Abilities.SHIELDING, Abilities.DEFENDER, Abilities.MOB_MASTER, Abilities.IMMUNITY, Abilities.NO_DEBUFF);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void defender(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.hasMetadata("NPC")) return;
        if (event.getFinalDamage() <= 0 || event.getCause() == DamageCause.THORNS) return;
        if (!isMonsterAttack(event)) return;

        double chance = orbChance(player, Abilities.DEFENDER);
        if (chance > 0 && rand.nextDouble() < chance / 100) {
            player.getWorld().spawn(player.getLocation().add(0, 0.5, 0), ExperienceOrb.class).setExperience(1);
        }
    }

    private boolean isMonsterAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Enemy) return true;
        if (event.getDamager() instanceof Projectile projectile) return projectile.getShooter() instanceof Enemy;
        return VersionUtils.isAtLeastVersion(20, 5) && event.getDamageSource().getCausingEntity() instanceof Enemy;
    }

    public DamageModifier shielding(User user, Player player) {
        var ability = Abilities.SHIELDING;

        if (isDisabled(ability)) return DamageModifier.none();

        if (failsChecks(player, ability)) return DamageModifier.none();

        if (!player.isSneaking()) return DamageModifier.none();

        if (user.getAbilityLevel(ability) <= 0) return DamageModifier.none();

        double damageReduction = 1 - (getValue(ability, user) / 100);

        return new DamageModifier(damageReduction - 1, DamageModifier.Operation.MULTIPLY);
    }

    public DamageModifier mobMaster(DamageMeta meta, User user, Player player) {
        var ability = Abilities.MOB_MASTER;

        if (isDisabled(ability)) return DamageModifier.none();

        if (failsChecks(player, ability)) return DamageModifier.none();

        // TODO: Shouldn't this affect projectile damage from skeletons/ghasts etc?
        if (meta.getAttacker() instanceof LivingEntity && !(meta.getAttacker() instanceof Player)) {
            if (user.getAbilityLevel(ability) <= 0) return DamageModifier.none();

            double damageReduction = 1 - (getValue(ability, user) / 100);

            return new DamageModifier(damageReduction - 1, DamageModifier.Operation.MULTIPLY);
        }

        return DamageModifier.none();
    }

    public void immunity(EntityDamageByEntityEvent event, User user, Player player) {
        var ability = Abilities.IMMUNITY;

        if (isDisabled(ability)) return;

        if (failsChecks(player, ability)) return;

        double chance = getValue(ability, user) / 100;
        if (rand.nextDouble() < chance) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void noDebuff(PotionSplashEvent event) {
        var ability = Abilities.NO_DEBUFF;

        if (isDisabled(ability)) return;

        for (LivingEntity entity : event.getAffectedEntities()) {
            if (!(entity instanceof Player player)) continue;

            if (failsChecks(player, ability)) return;

            for (PotionEffect effect : event.getPotion().getEffects()) {
                PotionEffectType type = effect.getType();
                if (isNegativeEffect(type)) {
                    User user = plugin.getUser(player);

                    double chance = getValue(ability, user) / 100;
                    if (rand.nextDouble() < chance) {
                        if (player.hasPotionEffect(type)) continue;

                        event.setIntensity(entity, 0);
                    }
                }
            }
        }
    }

    private boolean isNegativeEffect(PotionEffectType type) {
        if (VersionUtils.isAtLeastVersion(20, 6)) {
            return type.getCategory() == PotionEffectTypeCategory.HARMFUL;
        }

        return type.equals(PotionEffectType.POISON) || type.equals(PotionEffectType.UNLUCK) || type.equals(PotionEffectType.WITHER) ||
                type.equals(PotionEffectType.WEAKNESS) || type.equals(PotionEffectType.HUNGER) || type.equals(PotionEffectType.BLINDNESS) ||
                CompatUtil.isEffect(type, Set.of("slowness", "slow")) ||
                CompatUtil.isEffect(type, Set.of("mining_fatigue", "slow_digging")) ||
                CompatUtil.isEffect(type, Set.of("instant_damage", "harm")) ||
                CompatUtil.isEffect(type, Set.of("nausea", "confusion"));
    }

    public void noDebuffFire(User user, Player player, LivingEntity entity) {
        var ability = Abilities.NO_DEBUFF;

        if (isDisabled(ability)) return;

        if (failsChecks(player, ability)) return;

        if (entity.getEquipment() == null) return;

        ItemStack item = entity.getEquipment().getItemInMainHand();
        if (!item.getType().isAir() && item.getEnchantmentLevel(Enchantment.FIRE_ASPECT) > 0) {
            double chance = getValue(ability, user) / 100;
            if (rand.nextDouble() < chance) {
                plugin.getScheduler().scheduleAtEntity(player, () -> player.setFireTicks(0), 50, TimeUnit.MILLISECONDS);
            }
        }
    }

    @EventHandler
    public void defenseListener(EntityDamageByEntityEvent event) {
        if (event.isCancelled()) return;

        if (!(event.getEntity() instanceof Player player)) return;
        if (player.hasMetadata("NPC")) return;
        User user = plugin.getUser(player);

        if (event.getDamager() instanceof LivingEntity entity) {
            noDebuffFire(user, player, entity);
        }

        immunity(event, user, player);
    }

    @EventHandler(ignoreCancelled = true)
    public void damageListener(DamageEvent event) {
        var meta = event.getDamageMeta();
        var target = meta.getTargetAsPlayer();

        if (target != null) {
            var user = plugin.getUser(target);
            meta.addDefenseModifier(mobMaster(meta, user, target));
            meta.addDefenseModifier(shielding(user, target));
        }
    }

}
