package net.dvmn2.nbtmanagerplugin.editor;

import net.dvmn2.nbtmanagerplugin.model.EditProblem;
import net.dvmn2.nbtmanagerplugin.model.Problem;
import net.dvmn2.nbtmanagerplugin.model.SpecialData;
import net.dvmn2.nbtmanagerplugin.util.KeyParser;
import net.dvmn2.nbtmanagerplugin.util.WireNames;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.MusicInstrument;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.entity.Axolotl;
import org.bukkit.entity.TropicalFish;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.AxolotlBucketMeta;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.FireworkEffectMeta;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.MusicInstrumentMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.SuspiciousStewMeta;
import org.bukkit.inventory.meta.TropicalFishBucketMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionType;
import org.bukkit.profile.PlayerProfile;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Validates the Special section of a patch and applies it to an item's meta. Main thread only.
 *
 * <p>A part of the patch is applied only when the item's meta has the matching type; a part for a property the item
 * does not have is ignored, because the section lists what the client believes the item supports.
 */
final class SpecialWriter {

    private static final int MAX_BOOK_TITLE = 32;
    private static final int MAX_BOOK_AUTHOR = 64;
    private static final int MAX_FIREWORK_POWER = 127;
    private static final int MAX_COORDINATE = 30_000_000;
    private static final int MAX_RGB = 0xFFFFFF;
    private static final int UUID_TEXT_LENGTH = 36;
    private static final java.util.regex.Pattern PLAYER_NAME = java.util.regex.Pattern.compile("[A-Za-z0-9_]{1,16}");

    private SpecialWriter() {
    }

    /**
     * Applies the section to {@code meta}.
     *
     * @return the first problem found, or null; on a problem {@code meta} may be half changed and must be dropped
     */
    static @Nullable Problem apply(ItemStack item, ItemMeta meta, SpecialData data) {
        Problem error = null;
        if (data.potion() != null && meta instanceof PotionMeta potion) {
            error = potion(potion, data.potion());
        }
        if (error == null && data.stew() != null && meta instanceof SuspiciousStewMeta stew) {
            error = stew(stew, data.stew());
        }
        if (error == null && data.book() != null && meta instanceof BookMeta book) {
            error = book(book, data.book());
        }
        if (error == null && data.skull() != null && meta instanceof SkullMeta skull) {
            error = skull(skull, data.skull());
        }
        if (error == null && data.compass() != null && meta instanceof CompassMeta compass) {
            error = compass(compass, data.compass());
        }
        if (error == null && data.horn() != null && meta instanceof MusicInstrumentMeta horn) {
            error = horn(horn, data.horn());
        }
        if (error == null && data.axolotl() != null && meta instanceof AxolotlBucketMeta axolotl) {
            error = axolotl(axolotl, data.axolotl());
        }
        if (error == null && data.fish() != null && meta instanceof TropicalFishBucketMeta fish) {
            error = fish(fish, data.fish());
        }
        if (error == null && data.rocket() != null && meta instanceof FireworkMeta rocket) {
            error = rocket(rocket, data.rocket());
        }
        if (error == null && data.star() != null && meta instanceof FireworkEffectMeta star) {
            error = star(star, data.star());
        }
        if (error == null && data.banner() != null) {
            error = banner(item, meta, data.banner());
        }
        return error;
    }

    // ---------- Potions and stew ----------

    private static @Nullable Problem potion(PotionMeta meta, SpecialData.Potion potion) {
        PotionType base = null;
        if (!potion.baseType().isEmpty()) {
            NamespacedKey key = KeyParser.parse(potion.baseType());
            base = key == null ? null : Registry.POTION.get(key);
            if (base == null) {
                return Problem.of(EditProblem.POTION_TYPE_UNKNOWN, potion.baseType());
            }
        }
        List<PotionEffect> effects = new ArrayList<>();
        Problem error = EffectConverter.toBukkit(potion.effects(), true, effects);
        if (error != null) {
            return error;
        }
        meta.setBasePotionType(base);
        meta.clearCustomEffects();
        for (PotionEffect effect : effects) {
            meta.addCustomEffect(effect, true);
        }
        return null;
    }

    private static @Nullable Problem stew(SuspiciousStewMeta meta, SpecialData.Stew stew) {
        List<PotionEffect> effects = new ArrayList<>();
        Problem error = EffectConverter.toBukkit(stew.effects(), false, effects);
        if (error != null) {
            return error;
        }
        meta.clearCustomEffects();
        for (PotionEffect effect : effects) {
            meta.addCustomEffect(effect, true);
        }
        return null;
    }

    // ---------- Book and head ----------

    private static @Nullable Problem book(BookMeta meta, SpecialData.Book book) {
        String title = book.title();
        String author = book.author();
        if (title != null && title.length() > MAX_BOOK_TITLE) {
            return Problem.of(EditProblem.BOOK_TITLE_TOO_LONG, MAX_BOOK_TITLE);
        }
        if (author != null && author.length() > MAX_BOOK_AUTHOR) {
            return Problem.of(EditProblem.BOOK_AUTHOR_TOO_LONG, MAX_BOOK_AUTHOR);
        }
        BookMeta.Generation generation = null;
        if (!book.generation().isEmpty()) {
            generation = WireNames.fromWire(BookMeta.Generation.class, book.generation());
            if (generation == null) {
                return Problem.of(EditProblem.BOOK_GENERATION_UNKNOWN, book.generation());
            }
        }
        meta.setTitle(title);
        meta.setAuthor(author);
        meta.setGeneration(generation);
        return null;
    }

    /**
     * Sets the owner of a head. An owner that the player did not change is left alone, because the stored profile may
     * hold textures that the name or UUID shown in the editor cannot restore.
     */
    private static @Nullable Problem skull(SkullMeta meta, SpecialData.Skull skull) {
        String owner = skull.owner().trim();
        if (owner.equals(SpecialReader.skullOwner(meta))) {
            return null;
        }
        if (owner.isEmpty()) {
            meta.setOwnerProfile(null);
            return null;
        }
        PlayerProfile profile = profile(owner);
        if (profile == null) {
            return Problem.of(EditProblem.SKULL_OWNER_INVALID, owner);
        }
        meta.setOwnerProfile(profile);
        return null;
    }

    private static @Nullable PlayerProfile profile(String owner) {
        if (owner.length() == UUID_TEXT_LENGTH) {
            try {
                return Bukkit.createPlayerProfile(UUID.fromString(owner));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        return PLAYER_NAME.matcher(owner).matches() ? Bukkit.createPlayerProfile(owner) : null;
    }

    // ---------- Compass, horn and buckets ----------

    private static @Nullable Problem compass(CompassMeta meta, SpecialData.Compass compass) {
        SpecialData.Lodestone target = compass.lodestone();
        if (target == null) {
            meta.clearLodestone();
            return null;
        }
        NamespacedKey key = KeyParser.parse(target.world());
        World world = key == null ? null : Bukkit.getWorld(key);
        if (world == null) {
            return Problem.of(EditProblem.COMPASS_WORLD_UNKNOWN, target.world());
        }
        if (outOfRange(target.x()) || outOfRange(target.y()) || outOfRange(target.z())) {
            return Problem.of(EditProblem.COMPASS_POSITION_RANGE, MAX_COORDINATE);
        }
        meta.setLodestone(new Location(world, target.x(), target.y(), target.z()));
        meta.setLodestoneTracked(compass.tracked());
        return null;
    }

    private static boolean outOfRange(int coordinate) {
        return Math.abs((long) coordinate) > MAX_COORDINATE;
    }

    private static @Nullable Problem horn(MusicInstrumentMeta meta, SpecialData.Horn horn) {
        if (horn.instrument().isEmpty()) {
            meta.setInstrument(null);
            return null;
        }
        NamespacedKey key = KeyParser.parse(horn.instrument());
        MusicInstrument instrument = key == null ? null : Registry.INSTRUMENT.get(key);
        if (instrument == null) {
            return Problem.of(EditProblem.INSTRUMENT_UNKNOWN, horn.instrument());
        }
        meta.setInstrument(instrument);
        return null;
    }

    /** An empty variant leaves the bucket as it is, because a bucket variant cannot be taken away. */
    private static @Nullable Problem axolotl(AxolotlBucketMeta meta, SpecialData.Axolotl axolotl) {
        if (axolotl.variant().isEmpty()) {
            return null;
        }
        Axolotl.Variant variant = WireNames.fromWire(Axolotl.Variant.class, axolotl.variant());
        if (variant == null) {
            return Problem.of(EditProblem.AXOLOTL_VARIANT_UNKNOWN, axolotl.variant());
        }
        meta.setVariant(variant);
        return null;
    }

    /** Three empty names leave the bucket as it is; otherwise all three must be valid. */
    private static @Nullable Problem fish(TropicalFishBucketMeta meta, SpecialData.Fish fish) {
        if (fish.pattern().isEmpty() && fish.bodyColor().isEmpty() && fish.patternColor().isEmpty()) {
            return null;
        }
        TropicalFish.Pattern pattern = WireNames.fromWire(TropicalFish.Pattern.class, fish.pattern());
        if (pattern == null) {
            return Problem.of(EditProblem.FISH_PATTERN_UNKNOWN, fish.pattern());
        }
        DyeColor body = WireNames.fromWire(DyeColor.class, fish.bodyColor());
        if (body == null) {
            return Problem.of(EditProblem.DYE_COLOR_UNKNOWN, fish.bodyColor());
        }
        DyeColor patternColor = WireNames.fromWire(DyeColor.class, fish.patternColor());
        if (patternColor == null) {
            return Problem.of(EditProblem.DYE_COLOR_UNKNOWN, fish.patternColor());
        }
        meta.setPattern(pattern);
        meta.setBodyColor(body);
        meta.setPatternColor(patternColor);
        return null;
    }

    // ---------- Fireworks ----------

    private static @Nullable Problem rocket(FireworkMeta meta, SpecialData.Rocket rocket) {
        if (rocket.power() < 0 || rocket.power() > MAX_FIREWORK_POWER) {
            return Problem.of(EditProblem.FIREWORK_POWER_RANGE, MAX_FIREWORK_POWER);
        }
        List<FireworkEffect> effects = new ArrayList<>();
        for (SpecialData.Explosion explosion : rocket.explosions()) {
            Problem error = buildExplosion(explosion, effects);
            if (error != null) {
                return error;
            }
        }
        meta.clearEffects();
        meta.addEffects(effects);
        meta.setPower(rocket.power());
        return null;
    }

    private static @Nullable Problem star(FireworkEffectMeta meta, SpecialData.Star star) {
        if (star.explosion() == null) {
            meta.setEffect(null);
            return null;
        }
        List<FireworkEffect> effects = new ArrayList<>(1);
        Problem error = buildExplosion(star.explosion(), effects);
        if (error == null) {
            meta.setEffect(effects.get(0));
        }
        return error;
    }

    /** Appends the effect of an explosion to {@code into}, or returns the problem that prevents building it. */
    private static @Nullable Problem buildExplosion(SpecialData.Explosion explosion, List<FireworkEffect> into) {
        FireworkEffect.Type type = WireNames.fromWire(FireworkEffect.Type.class, explosion.type());
        if (type == null) {
            return Problem.of(EditProblem.FIREWORK_TYPE_UNKNOWN, explosion.type());
        }
        List<Color> colors = colors(explosion.colors());
        List<Color> fade = colors(explosion.fade());
        if (colors == null || fade == null) {
            return Problem.of(EditProblem.COLOR_RANGE);
        }
        into.add(FireworkEffect.builder().with(type).withColor(colors).withFade(fade)
                .flicker(explosion.flicker()).trail(explosion.trail()).build());
        return null;
    }

    private static @Nullable List<Color> colors(List<Integer> values) {
        List<Color> colors = new ArrayList<>(values.size());
        for (int value : values) {
            if (value < 0 || value > MAX_RGB) {
                return null;
            }
            colors.add(Color.fromRGB(value));
        }
        return colors;
    }

    // ---------- Banners and shields ----------

    private static @Nullable Problem banner(ItemStack item, ItemMeta meta, SpecialData.Banner banner) {
        boolean shield = item.getType() == Material.SHIELD && meta instanceof BlockStateMeta;
        if (!shield && !(meta instanceof BannerMeta)) {
            return null;
        }
        List<Pattern> patterns = new ArrayList<>();
        Problem error = patterns(banner.patterns(), patterns);
        if (error != null) {
            return error;
        }
        if (meta instanceof BannerMeta bannerMeta) {
            bannerMeta.setPatterns(patterns);
            return null;
        }
        return shield((BlockStateMeta) meta, banner.baseColor(), patterns);
    }

    private static @Nullable Problem patterns(List<SpecialData.PatternEntry> entries, List<Pattern> into) {
        for (SpecialData.PatternEntry entry : entries) {
            NamespacedKey key = KeyParser.parse(entry.pattern());
            PatternType type = key == null ? null : Registry.BANNER_PATTERN.get(key);
            if (type == null) {
                return Problem.of(EditProblem.BANNER_PATTERN_UNKNOWN, entry.pattern());
            }
            DyeColor color = WireNames.fromWire(DyeColor.class, entry.color());
            if (color == null) {
                return Problem.of(EditProblem.DYE_COLOR_UNKNOWN, entry.color());
            }
            into.add(new Pattern(color, type));
        }
        return null;
    }

    /** Sets the base color and patterns of a shield; a shield with neither loses its banner data. */
    private static @Nullable Problem shield(BlockStateMeta meta, @Nullable String baseColor, List<Pattern> patterns) {
        DyeColor base = null;
        if (baseColor != null) {
            base = WireNames.fromWire(DyeColor.class, baseColor);
            if (base == null) {
                return Problem.of(EditProblem.DYE_COLOR_UNKNOWN, baseColor);
            }
        }
        if (base == null && patterns.isEmpty()) {
            meta.clearBlockState();
            return null;
        }
        if (meta.getBlockState() instanceof org.bukkit.block.Banner state) {
            if (base != null) {
                state.setBaseColor(base);
            }
            state.setPatterns(patterns);
            meta.setBlockState(state);
        }
        return null;
    }
}
