package dev.aurelium.auraskills.bukkit.mana;

import dev.aurelium.auraskills.api.event.mana.ManaAbilityRefreshEvent;
import dev.aurelium.auraskills.api.mana.ManaAbility;
import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.bukkit.user.BukkitUser;
import dev.aurelium.auraskills.common.config.Option;
import dev.aurelium.auraskills.common.mana.ManaAbilityData;
import dev.aurelium.auraskills.common.scheduler.TaskRunnable;
import dev.aurelium.auraskills.common.user.User;
import org.bukkit.entity.Player;

import java.util.concurrent.TimeUnit;

public class TimerCountdown {

    private final AuraSkills plugin;
    private final int period;

    public TimerCountdown(AuraSkills plugin) {
        this.plugin = plugin;
        this.period = Math.max(plugin.configInt(Option.MANA_COOLDOWN_TIMER_PERIOD), 1);
        startCountdown();
    }

    public void startCountdown() {
        // Count cooldown by period every period ticks
        plugin.getScheduler().timerSync(new TaskRunnable() {
            @Override
            public void run() {
                countCooldown();
            }
        }, 0, period * 50L, TimeUnit.MILLISECONDS);
        // Count error timer by 1 every second
        plugin.getScheduler().timerSync(new TaskRunnable() {
            @Override
            public void run() {
                countErrorTimer();
            }
        }, 0, 1, TimeUnit.SECONDS);
    }

    private void countCooldown() {
        for (User user : plugin.getUserManager().getOnlineUsers()) {
            Player player = BukkitUser.getPlayer(user);
            if (player != null) {
                plugin.getScheduler().executeAtEntity(player, () -> countCooldown(user, player));
            }
        }
    }

    private void countErrorTimer() {
        for (User user : plugin.getUserManager().getOnlineUsers()) {
            Player player = BukkitUser.getPlayer(user);
            if (player != null) {
                plugin.getScheduler().executeAtEntity(player, () -> {
                    for (ManaAbilityData data : user.getManaAbilityDataMap().values()) {
                        int errorTimer = data.getErrorTimer();
                        if (errorTimer > 0) {
                            data.setErrorTimer(errorTimer - 1);
                        }
                    }
                });
            }
        }
    }

    private void countCooldown(User user, Player player) {
        for (ManaAbilityData data : user.getManaAbilityDataMap().values()) {
            int cooldown = data.getCooldown();
            if (cooldown > period) {
                data.setCooldown(cooldown - period);
            } else if (cooldown > 0) {
                data.setCooldown(0);
                ManaAbilityRefreshEvent event = new ManaAbilityRefreshEvent(player, user.toApi(), data.getManaAbility());
                plugin.getServer().getPluginManager().callEvent(event);
            }
        }
    }

}
