package net.dvmn2.nbtmanagerplugin.network;

import net.dvmn2.nbtmanagerplugin.model.EffectEntry;
import net.dvmn2.nbtmanagerplugin.model.SpecialData;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Wire format of the Special section ({@link SpecialData}). Every part starts with a Boolean that tells whether the
 * part is present; an absent part has no further bytes.
 *
 * <pre>
 * Special =
 *   Boolean potion,   [String baseType, Effect effects]            Effect list: VarInt n, Effect[n]
 *   Boolean stew,     [VarInt n, { String type, VarInt duration }[n]]
 *   Boolean book,     [Boolean hasTitle, [String]; Boolean hasAuthor, [String]; String generation]
 *   Boolean skull,    [String owner]
 *   Boolean compass,  [Boolean hasLodestone, [String world, VarInt x, VarInt y, VarInt z]; Boolean tracked]
 *   Boolean horn,     [String instrument]
 *   Boolean axolotl,  [String variant]
 *   Boolean fish,     [String pattern, String bodyColor, String patternColor]
 *   Boolean rocket,   [VarInt power, VarInt n, Explosion[n]]
 *   Boolean star,     [Boolean hasExplosion, [Explosion]]
 *   Boolean banner,   [Boolean baseSupported, [Boolean hasBase, [String color]];
 *                      VarInt n, { String pattern, String color }[n]]
 * Explosion = String type; VarInt n, VarInt[n] colors; VarInt n, VarInt[n] fade; Boolean flicker; Boolean trail
 * </pre>
 *
 * <p>Effect is described at {@link WireIo}. A stew effect carries only its type and duration; the other values are
 * the fixed ones of {@link EffectEntry#stew}. Colors are RGB integers.
 */
final class SpecialCodec {

    private static final int MAX_TEXT_BYTES = Channels.MAX_ID_BYTES;

    private SpecialCodec() {
    }

    // ---------- Writing ----------

    static void write(DataOutputStream out, SpecialData data) throws IOException {
        SpecialData.Potion potion = data.potion();
        out.writeBoolean(potion != null);
        if (potion != null) {
            WireIo.writeId(out, potion.baseType());
            WireIo.writeEffects(out, potion.effects());
        }
        SpecialData.Stew stew = data.stew();
        out.writeBoolean(stew != null);
        if (stew != null) {
            writeStew(out, stew);
        }
        SpecialData.Book book = data.book();
        out.writeBoolean(book != null);
        if (book != null) {
            WireIo.writeOptionalString(out, book.title(), MAX_TEXT_BYTES);
            WireIo.writeOptionalString(out, book.author(), MAX_TEXT_BYTES);
            WireIo.writeId(out, book.generation());
        }
        SpecialData.Skull skull = data.skull();
        out.writeBoolean(skull != null);
        if (skull != null) {
            WireIo.writeId(out, skull.owner());
        }
        SpecialData.Compass compass = data.compass();
        out.writeBoolean(compass != null);
        if (compass != null) {
            writeCompass(out, compass);
        }
        SpecialData.Horn horn = data.horn();
        out.writeBoolean(horn != null);
        if (horn != null) {
            WireIo.writeId(out, horn.instrument());
        }
        SpecialData.Axolotl axolotl = data.axolotl();
        out.writeBoolean(axolotl != null);
        if (axolotl != null) {
            WireIo.writeId(out, axolotl.variant());
        }
        SpecialData.Fish fish = data.fish();
        out.writeBoolean(fish != null);
        if (fish != null) {
            WireIo.writeId(out, fish.pattern());
            WireIo.writeId(out, fish.bodyColor());
            WireIo.writeId(out, fish.patternColor());
        }
        SpecialData.Rocket rocket = data.rocket();
        out.writeBoolean(rocket != null);
        if (rocket != null) {
            Wire.writeVarInt(out, rocket.power());
            WireIo.writeCount(out, rocket.explosions().size(), Channels.MAX_EXPLOSIONS);
            for (SpecialData.Explosion explosion : rocket.explosions()) {
                writeExplosion(out, explosion);
            }
        }
        SpecialData.Star star = data.star();
        out.writeBoolean(star != null);
        if (star != null) {
            out.writeBoolean(star.explosion() != null);
            if (star.explosion() != null) {
                writeExplosion(out, star.explosion());
            }
        }
        SpecialData.Banner banner = data.banner();
        out.writeBoolean(banner != null);
        if (banner != null) {
            writeBanner(out, banner);
        }
    }

    private static void writeStew(DataOutputStream out, SpecialData.Stew stew) throws IOException {
        WireIo.writeCount(out, stew.effects().size(), Channels.MAX_EFFECTS);
        for (EffectEntry effect : stew.effects()) {
            WireIo.writeId(out, effect.type());
            Wire.writeVarInt(out, effect.duration());
        }
    }

    private static void writeCompass(DataOutputStream out, SpecialData.Compass compass) throws IOException {
        SpecialData.Lodestone lodestone = compass.lodestone();
        out.writeBoolean(lodestone != null);
        if (lodestone != null) {
            WireIo.writeId(out, lodestone.world());
            Wire.writeVarInt(out, lodestone.x());
            Wire.writeVarInt(out, lodestone.y());
            Wire.writeVarInt(out, lodestone.z());
        }
        out.writeBoolean(compass.tracked());
    }

    private static void writeExplosion(DataOutputStream out, SpecialData.Explosion explosion) throws IOException {
        WireIo.writeId(out, explosion.type());
        writeColors(out, explosion.colors());
        writeColors(out, explosion.fade());
        out.writeBoolean(explosion.flicker());
        out.writeBoolean(explosion.trail());
    }

    private static void writeColors(DataOutputStream out, List<Integer> colors) throws IOException {
        WireIo.writeCount(out, colors.size(), Channels.MAX_FIREWORK_COLORS);
        for (int color : colors) {
            Wire.writeVarInt(out, color);
        }
    }

    private static void writeBanner(DataOutputStream out, SpecialData.Banner banner) throws IOException {
        out.writeBoolean(banner.baseSupported());
        if (banner.baseSupported()) {
            WireIo.writeOptionalString(out, banner.baseColor(), Channels.MAX_ID_BYTES);
        }
        WireIo.writeCount(out, banner.patterns().size(), Channels.MAX_PATTERNS);
        for (SpecialData.PatternEntry entry : banner.patterns()) {
            WireIo.writeId(out, entry.pattern());
            WireIo.writeId(out, entry.color());
        }
    }

    // ---------- Reading ----------

    static SpecialData read(DataInputStream in) throws IOException {
        SpecialData.Potion potion = null;
        if (in.readBoolean()) {
            String baseType = WireIo.readId(in);
            potion = new SpecialData.Potion(baseType, WireIo.readEffects(in));
        }
        SpecialData.Stew stew = in.readBoolean() ? readStew(in) : null;
        SpecialData.Book book = null;
        if (in.readBoolean()) {
            String title = WireIo.readOptionalString(in, MAX_TEXT_BYTES);
            String author = WireIo.readOptionalString(in, MAX_TEXT_BYTES);
            book = new SpecialData.Book(title, author, WireIo.readId(in));
        }
        SpecialData.Skull skull = in.readBoolean() ? new SpecialData.Skull(WireIo.readId(in)) : null;
        SpecialData.Compass compass = in.readBoolean() ? readCompass(in) : null;
        SpecialData.Horn horn = in.readBoolean() ? new SpecialData.Horn(WireIo.readId(in)) : null;
        SpecialData.Axolotl axolotl = in.readBoolean() ? new SpecialData.Axolotl(WireIo.readId(in)) : null;
        SpecialData.Fish fish = null;
        if (in.readBoolean()) {
            String pattern = WireIo.readId(in);
            String bodyColor = WireIo.readId(in);
            fish = new SpecialData.Fish(pattern, bodyColor, WireIo.readId(in));
        }
        SpecialData.Rocket rocket = in.readBoolean() ? readRocket(in) : null;
        SpecialData.Star star = null;
        if (in.readBoolean()) {
            star = new SpecialData.Star(in.readBoolean() ? readExplosion(in) : null);
        }
        SpecialData.Banner banner = in.readBoolean() ? readBanner(in) : null;
        return new SpecialData(potion, stew, book, skull, compass, horn, axolotl, fish, rocket, star, banner);
    }

    private static SpecialData.Stew readStew(DataInputStream in) throws IOException {
        int count = WireIo.readCount(in, Channels.MAX_EFFECTS);
        List<EffectEntry> effects = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String type = WireIo.readId(in);
            effects.add(EffectEntry.stew(type, Wire.readVarInt(in)));
        }
        return new SpecialData.Stew(List.copyOf(effects));
    }

    private static SpecialData.Compass readCompass(DataInputStream in) throws IOException {
        SpecialData.Lodestone lodestone = null;
        if (in.readBoolean()) {
            String world = WireIo.readId(in);
            int x = Wire.readVarInt(in);
            int y = Wire.readVarInt(in);
            lodestone = new SpecialData.Lodestone(world, x, y, Wire.readVarInt(in));
        }
        return new SpecialData.Compass(lodestone, in.readBoolean());
    }

    private static SpecialData.Rocket readRocket(DataInputStream in) throws IOException {
        int power = Wire.readVarInt(in);
        int count = WireIo.readCount(in, Channels.MAX_EXPLOSIONS);
        List<SpecialData.Explosion> explosions = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            explosions.add(readExplosion(in));
        }
        return new SpecialData.Rocket(power, List.copyOf(explosions));
    }

    private static SpecialData.Explosion readExplosion(DataInputStream in) throws IOException {
        String type = WireIo.readId(in);
        List<Integer> colors = readColors(in);
        List<Integer> fade = readColors(in);
        boolean flicker = in.readBoolean();
        return new SpecialData.Explosion(type, colors, fade, flicker, in.readBoolean());
    }

    private static List<Integer> readColors(DataInputStream in) throws IOException {
        int count = WireIo.readCount(in, Channels.MAX_FIREWORK_COLORS);
        List<Integer> colors = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            colors.add(Wire.readVarInt(in));
        }
        return List.copyOf(colors);
    }

    private static SpecialData.Banner readBanner(DataInputStream in) throws IOException {
        boolean baseSupported = in.readBoolean();
        String baseColor = baseSupported ? WireIo.readOptionalString(in, Channels.MAX_ID_BYTES) : null;
        int count = WireIo.readCount(in, Channels.MAX_PATTERNS);
        List<SpecialData.PatternEntry> patterns = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String pattern = WireIo.readId(in);
            patterns.add(new SpecialData.PatternEntry(pattern, WireIo.readId(in)));
        }
        return new SpecialData.Banner(baseSupported, baseColor, List.copyOf(patterns));
    }
}
