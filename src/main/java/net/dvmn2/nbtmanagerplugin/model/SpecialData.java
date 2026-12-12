package net.dvmn2.nbtmanagerplugin.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Content of the Special tab: properties that only some item types have. Every part is null when the item does not
 * have it. A snapshot fills the parts the item supports; a patch carries the parts the client edited, and the server
 * ignores a part the item does not support.
 *
 * @param potion   potion, splash potion, lingering potion and tipped arrow
 * @param stew     suspicious stew
 * @param book     written book
 * @param skull    player head
 * @param compass  compass
 * @param horn     goat horn
 * @param axolotl  axolotl bucket
 * @param fish     tropical fish bucket
 * @param rocket   firework rocket
 * @param star     firework star
 * @param banner   banner and shield
 */
public record SpecialData(
        @Nullable Potion potion,
        @Nullable Stew stew,
        @Nullable Book book,
        @Nullable Skull skull,
        @Nullable Compass compass,
        @Nullable Horn horn,
        @Nullable Axolotl axolotl,
        @Nullable Fish fish,
        @Nullable Rocket rocket,
        @Nullable Star star,
        @Nullable Banner banner) {

    /**
     * Potion contents.
     *
     * @param baseType base potion type key, empty for none
     * @param effects  custom effects
     */
    public record Potion(String baseType, List<EffectEntry> effects) {
    }

    /** Suspicious stew effects; only the type and the duration are stored by the game. */
    public record Stew(List<EffectEntry> effects) {
    }

    /**
     * Written book properties.
     *
     * @param title      title, or null when absent
     * @param author     author, or null when absent
     * @param generation lowercase generation name, empty for none
     */
    public record Book(@Nullable String title, @Nullable String author, String generation) {
    }

    /**
     * Head owner.
     *
     * @param owner player name or UUID, empty for none
     */
    public record Skull(String owner) {
    }

    /**
     * Compass target.
     *
     * @param lodestone the target, or null for none
     * @param tracked   whether the compass follows a lodestone block
     */
    public record Compass(@Nullable Lodestone lodestone, boolean tracked) {
    }

    /** Lodestone position. */
    public record Lodestone(String world, int x, int y, int z) {
    }

    /**
     * Goat horn.
     *
     * @param instrument instrument key, empty for none
     */
    public record Horn(String instrument) {
    }

    /**
     * Axolotl bucket.
     *
     * @param variant lowercase variant name, empty for none
     */
    public record Axolotl(String variant) {
    }

    /**
     * Tropical fish bucket; the three names are all empty or all set.
     *
     * @param pattern      lowercase pattern name
     * @param bodyColor    lowercase dye color name
     * @param patternColor lowercase dye color name
     */
    public record Fish(String pattern, String bodyColor, String patternColor) {
    }

    /**
     * Firework rocket.
     *
     * @param power      flight duration
     * @param explosions explosions
     */
    public record Rocket(int power, List<Explosion> explosions) {
    }

    /**
     * Firework star.
     *
     * @param explosion the explosion, or null for none
     */
    public record Star(@Nullable Explosion explosion) {
    }

    /**
     * One firework explosion.
     *
     * @param type    lowercase {@code FireworkEffect.Type} name
     * @param colors  RGB colors
     * @param fade    RGB fade colors
     * @param flicker whether it twinkles
     * @param trail   whether it leaves a trail
     */
    public record Explosion(String type, List<Integer> colors, List<Integer> fade, boolean flicker, boolean trail) {
    }

    /**
     * Banner or shield.
     *
     * @param baseSupported whether the base color is editable (shield; a banner's base is its item type)
     * @param baseColor     lowercase dye color name of the shield base, null for none
     * @param patterns      patterns from bottom to top
     */
    public record Banner(boolean baseSupported, @Nullable String baseColor, List<PatternEntry> patterns) {
    }

    /** One banner pattern: pattern key and lowercase dye color name. */
    public record PatternEntry(String pattern, String color) {
    }
}
