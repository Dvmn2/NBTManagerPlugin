package net.dvmn2.nbtmanagerplugin.editor;

import net.dvmn2.nbtmanagerplugin.model.EditProblem;
import net.dvmn2.nbtmanagerplugin.model.EffectEntry;
import net.dvmn2.nbtmanagerplugin.model.Problem;
import net.dvmn2.nbtmanagerplugin.util.KeyParser;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Converts potion effects between Bukkit and the wire model. Main thread only. */
final class EffectConverter {

    private static final int MAX_DURATION_TICKS = 1_000_000_000;
    private static final int MAX_AMPLIFIER = 255;

    private EffectConverter() {
    }

    /** Reads a Bukkit effect. */
    static EffectEntry fromBukkit(PotionEffect effect) {
        return new EffectEntry(effect.getType().getKey().asString(), effect.getDuration(), effect.getAmplifier(),
                effect.isAmbient(), effect.hasParticles(), effect.hasIcon());
    }

    /**
     * Checks the effects and appends their Bukkit form to {@code into}.
     *
     * @param allowInfinite whether the duration {@link EffectEntry#INFINITE} is allowed
     * @return the first problem found, or null
     */
    static @Nullable Problem toBukkit(List<EffectEntry> entries, boolean allowInfinite, List<PotionEffect> into) {
        for (EffectEntry entry : entries) {
            PotionEffectType type = effectType(entry.type());
            if (type == null) {
                return Problem.of(EditProblem.EFFECT_UNKNOWN, entry.type());
            }
            boolean infinite = allowInfinite && entry.duration() == EffectEntry.INFINITE;
            if (!infinite && (entry.duration() < 1 || entry.duration() > MAX_DURATION_TICKS)) {
                return Problem.of(EditProblem.EFFECT_DURATION_RANGE, MAX_DURATION_TICKS);
            }
            if (entry.amplifier() < 0 || entry.amplifier() > MAX_AMPLIFIER) {
                return Problem.of(EditProblem.EFFECT_AMPLIFIER_RANGE, MAX_AMPLIFIER);
            }
            into.add(new PotionEffect(type, entry.duration(), entry.amplifier(), entry.ambient(),
                    entry.particles(), entry.icon()));
        }
        return null;
    }

    /** Looks an effect type up by its key; null when the key is invalid or unknown. */
    static @Nullable PotionEffectType effectType(String raw) {
        NamespacedKey key = KeyParser.parse(raw);
        return key == null ? null : Registry.EFFECT.get(key);
    }
}
