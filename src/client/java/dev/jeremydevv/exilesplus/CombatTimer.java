package dev.jeremydevv.exilesplus;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

/** A local HUD countdown. A new combat hit refreshes the whole window. */
final class CombatTimer {
    private static final long DURATION_MS = 15_000;
    private long expiresAt;

    void damage(Player player, Entity victim, DamageSource damage, long now) {
        Entity cause = damage.getEntity();
        if (cause == null || cause instanceof Projectile) {
            Entity source = cause != null ? cause : damage.getDirectEntity();
            cause = source instanceof Projectile projectile ? projectile.getOwner() : source;
        }
        boolean missingAttacker = cause == null && (damage.is(DamageTypes.MOB_ATTACK)
                || damage.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || damage.is(DamageTypes.MOB_PROJECTILE)
                || damage.is(DamageTypes.PLAYER_ATTACK));
        if (involvesPlayer(player.getId(), fighterId(victim), fighterId(cause), missingAttacker)) hit(now);
    }

    private static int fighterId(Entity entity) {
        return entity instanceof Mob || entity instanceof Player ? entity.getId() : -1;
    }

    static boolean involvesPlayer(int player, int victim, int attacker, boolean missingCombatAttacker) {
        if (attacker == victim) return false;
        if (victim == player) return attacker != -1 || missingCombatAttacker;
        return attacker == player && victim != -1;
    }

    void hit(long now) { expiresAt = now + DURATION_MS; }
    void clear() { expiresAt = 0; }

    int seconds(long now) {
        return (int) ((Math.max(0L, expiresAt - now) + 999) / 1000);
    }
}
