package net.dvmn2.nbtmanagerplugin.model;

/**
 * One potion effect, as used by potions, suspicious stew and food effects.
 *
 * @param type      effect key
 * @param duration  duration in ticks, {@link #INFINITE} for no end
 * @param amplifier level minus one
 * @param ambient   whether the effect comes from a beacon-like source (fainter particles)
 * @param particles whether particles are shown
 * @param icon      whether the icon is shown
 */
public record EffectEntry(String type, int duration, int amplifier, boolean ambient, boolean particles,
        boolean icon) {

    /** Duration value of an effect that never ends. */
    public static final int INFINITE = -1;

    /** Returns a suspicious stew effect: the game stores only the type and the duration, so the rest is fixed. */
    public static EffectEntry stew(String type, int duration) {
        return new EffectEntry(type, duration, 0, false, true, true);
    }
}
