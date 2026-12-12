package net.dvmn2.nbtmanagerplugin.editor;

import net.dvmn2.nbtmanagerplugin.model.EffectEntry;
import net.dvmn2.nbtmanagerplugin.model.SpecialData;
import net.dvmn2.nbtmanagerplugin.util.WireNames;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.banner.Pattern;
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
import org.bukkit.potion.PotionType;
import org.bukkit.profile.PlayerProfile;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Reads the properties of special item types into {@link SpecialData}. Main thread only.
 *
 * <p>A part is read when the item's meta has the matching type, so an item that does not have the property gets
 * null for it.
 */
final class SpecialReader {

    private SpecialReader() {
    }

    /** Reads every part the item supports. */
    static SpecialData read(ItemStack item, ItemMeta meta) {
        return new SpecialData(
                meta instanceof PotionMeta potionMeta ? potion(potionMeta) : null,
                meta instanceof SuspiciousStewMeta stewMeta ? stew(stewMeta) : null,
                meta instanceof BookMeta bookMeta ? book(bookMeta) : null,
                meta instanceof SkullMeta skullMeta ? new SpecialData.Skull(skullOwner(skullMeta)) : null,
                meta instanceof CompassMeta compassMeta ? compass(compassMeta) : null,
                meta instanceof MusicInstrumentMeta hornMeta ? horn(hornMeta) : null,
                meta instanceof AxolotlBucketMeta axolotlMeta ? axolotl(axolotlMeta) : null,
                meta instanceof TropicalFishBucketMeta fishMeta ? fish(fishMeta) : null,
                meta instanceof FireworkMeta rocketMeta ? rocket(rocketMeta) : null,
                meta instanceof FireworkEffectMeta starMeta ? star(starMeta) : null,
                banner(item, meta));
    }

    private static SpecialData.Potion potion(PotionMeta meta) {
        PotionType base = meta.getBasePotionType();
        List<EffectEntry> effects = meta.getCustomEffects().stream().map(EffectConverter::fromBukkit).toList();
        return new SpecialData.Potion(base == null ? "" : base.getKey().asString(), effects);
    }

    private static SpecialData.Stew stew(SuspiciousStewMeta meta) {
        List<EffectEntry> effects = meta.getCustomEffects().stream()
                .map(effect -> EffectEntry.stew(effect.getType().getKey().asString(), effect.getDuration()))
                .toList();
        return new SpecialData.Stew(effects);
    }

    private static SpecialData.Book book(BookMeta meta) {
        return new SpecialData.Book(
                meta.hasTitle() ? meta.getTitle() : null,
                meta.hasAuthor() ? meta.getAuthor() : null,
                meta.hasGeneration() ? WireNames.toWire(meta.getGeneration()) : "");
    }

    /** Returns the owner of a head as the editor shows it: the name when known, otherwise the UUID. */
    static String skullOwner(SkullMeta meta) {
        PlayerProfile profile = meta.getOwnerProfile();
        if (profile == null) {
            return "";
        }
        String name = profile.getName();
        if (name != null && !name.isEmpty()) {
            return name;
        }
        UUID id = profile.getUniqueId();
        return id == null ? "" : id.toString();
    }

    private static SpecialData.Compass compass(CompassMeta meta) {
        SpecialData.Lodestone lodestone = null;
        if (meta.hasLodestone()) {
            Location location = meta.getLodestone();
            World world = location == null ? null : location.getWorld();
            if (world != null) {
                lodestone = new SpecialData.Lodestone(world.getKey().asString(), location.getBlockX(),
                        location.getBlockY(), location.getBlockZ());
            }
        }
        return new SpecialData.Compass(lodestone, meta.isLodestoneTracked());
    }

    private static SpecialData.Horn horn(MusicInstrumentMeta meta) {
        return new SpecialData.Horn(meta.getInstrument() == null ? "" : meta.getInstrument().getKey().asString());
    }

    private static SpecialData.Axolotl axolotl(AxolotlBucketMeta meta) {
        return new SpecialData.Axolotl(meta.hasVariant() ? WireNames.toWire(meta.getVariant()) : "");
    }

    private static SpecialData.Fish fish(TropicalFishBucketMeta meta) {
        if (!meta.hasVariant()) {
            return new SpecialData.Fish("", "", "");
        }
        return new SpecialData.Fish(WireNames.toWire(meta.getPattern()), WireNames.toWire(meta.getBodyColor()),
                WireNames.toWire(meta.getPatternColor()));
    }

    private static SpecialData.Rocket rocket(FireworkMeta meta) {
        return new SpecialData.Rocket(meta.getPower(),
                meta.getEffects().stream().map(SpecialReader::explosion).toList());
    }

    private static SpecialData.Star star(FireworkEffectMeta meta) {
        return new SpecialData.Star(meta.hasEffect() ? explosion(meta.getEffect()) : null);
    }

    private static SpecialData.Explosion explosion(FireworkEffect effect) {
        return new SpecialData.Explosion(WireNames.toWire(effect.getType()),
                effect.getColors().stream().map(Color::asRGB).toList(),
                effect.getFadeColors().stream().map(Color::asRGB).toList(),
                effect.hasFlicker(), effect.hasTrail());
    }

    private static SpecialData.@Nullable Banner banner(ItemStack item, ItemMeta meta) {
        if (meta instanceof BannerMeta bannerMeta) {
            return new SpecialData.Banner(false, null, patterns(bannerMeta.getPatterns()));
        }
        if (item.getType() == Material.SHIELD && meta instanceof BlockStateMeta stateMeta) {
            if (stateMeta.hasBlockState()
                    && stateMeta.getBlockState() instanceof org.bukkit.block.Banner shield) {
                return new SpecialData.Banner(true, WireNames.toWire(shield.getBaseColor()),
                        patterns(shield.getPatterns()));
            }
            return new SpecialData.Banner(true, null, List.of());
        }
        return null;
    }

    private static List<SpecialData.PatternEntry> patterns(List<Pattern> patterns) {
        return patterns.stream()
                .map(pattern -> new SpecialData.PatternEntry(pattern.getPattern().getKey().asString(),
                        WireNames.toWire(pattern.getColor())))
                .toList();
    }
}
