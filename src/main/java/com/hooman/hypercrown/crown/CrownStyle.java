package com.hooman.hypercrown.crown;

import com.hooman.hypercrown.registry.ModRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * How a Hypercrown looks: its skin, its halo and aura, the blades on its wearer's back, whether its gem's aura shows, and
 * the colours and design of its abilities. Purely cosmetic:
 * nothing here changes what the crown does. It is saved on the crown, so it goes wherever the crown goes and everyone
 * sees it.
 *
 * @param skin      {@link Skin}
 * @param halo      {@link Halo}
 * @param aura      {@link Aura}
 * @param beam      {@link Beam}: the design of the crown's abilities
 * @param primary   0xRRGGBB, or {@link #GEM_COLORS} (the default) for each ability to take its gem's colour
 * @param secondary 0xRRGGBB
 * @param glints    whether the gems set in the crown shine on it
 * @param blades    {@link Blades}: the blades of light on the wearer's back, one for each gem
 * @param gemAura   whether the aura of the gem the crown is switched to wraps the wearer
 */
public record CrownStyle(int skin, int halo, int aura, int beam, int primary, int secondary, boolean glints, int blades, boolean gemAura) {
    /** {@link #primary} value meaning "each ability in its own gem's colour". */
    public static final int GEM_COLORS = -1;
    public static final CrownStyle DEFAULT = new CrownStyle(Skin.GOLD_3D.ordinal(), Halo.RING.ordinal(), Aura.MOTES.ordinal(),
            Beam.LANCE.ordinal(), GEM_COLORS, 0xFFC83A, true, Blades.RING.ordinal(), true);

    public enum Skin { GOLD_FLAT, GOLD_3D, NETHERITE_3D, NETHERITE_HELMET }
    public enum Halo { OFF, RING, SUNBURST, CONSTELLATION }
    public enum Aura { OFF, MOTES, WISPS }
    public enum Beam { LANCE, HELIX, STORM }
    /**
     * The blades on the wearer's back: none, a ring of them, or (with two or more) a pair of wings. Unless they are off,
     * they take wing whenever the wearer glides on an elytra, and stand in for it (it is not drawn while they show).
     */
    public enum Blades { OFF, RING, WINGS }

    /** Colours offered by the atelier. The first is the "gem colours" choice. */
    public static final int[] SWATCHES = {GEM_COLORS, 0xFFC83A, 0xFFF1C9, 0xFF5A36, 0xFF3D7A, 0xA24CFF, 0x5B7CFF, 0x4FD8FF, 0x49E08A, 0xB8F25A,
            0xFFFFFF, 0x8E97A8};

    public static final Codec<CrownStyle> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("skin", DEFAULT.skin).forGetter(CrownStyle::skin),
            Codec.INT.optionalFieldOf("halo", DEFAULT.halo).forGetter(CrownStyle::halo),
            Codec.INT.optionalFieldOf("aura", DEFAULT.aura).forGetter(CrownStyle::aura),
            Codec.INT.optionalFieldOf("beam", DEFAULT.beam).forGetter(CrownStyle::beam),
            Codec.INT.optionalFieldOf("primary", DEFAULT.primary).forGetter(CrownStyle::primary),
            Codec.INT.optionalFieldOf("secondary", DEFAULT.secondary).forGetter(CrownStyle::secondary),
            Codec.BOOL.optionalFieldOf("glints", true).forGetter(CrownStyle::glints),
            Codec.INT.optionalFieldOf("blades", DEFAULT.blades).forGetter(CrownStyle::blades),
            Codec.BOOL.optionalFieldOf("gem_aura", true).forGetter(CrownStyle::gemAura)
    ).apply(instance, CrownStyle::new));

    public static final StreamCodec<ByteBuf, CrownStyle> STREAM_CODEC = StreamCodec.of(
            (buf, style) -> {
                buf.writeByte(style.skin);
                buf.writeByte(style.halo);
                buf.writeByte(style.aura);
                buf.writeByte(style.beam);
                buf.writeInt(style.primary);
                buf.writeInt(style.secondary);
                buf.writeBoolean(style.glints);
                buf.writeByte(style.blades);
                buf.writeBoolean(style.gemAura);
            },
            buf -> new CrownStyle(buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readInt(), buf.readInt(), buf.readBoolean(),
                    buf.readByte(), buf.readBoolean()).sanitized());

    /** The same style with every field forced into range, so a crafted packet or edited save can't break rendering. */
    public CrownStyle sanitized() {
        return new CrownStyle(clamp(skin, Skin.values().length), clamp(halo, Halo.values().length), clamp(aura, Aura.values().length),
                clamp(beam, Beam.values().length), primary == GEM_COLORS ? GEM_COLORS : primary & 0xFFFFFF, secondary & 0xFFFFFF, glints,
                blades < 0 || blades >= Blades.values().length ? DEFAULT.blades : blades, gemAura);
    }

    private static int clamp(int value, int count) { return value < 0 || value >= count ? 0 : value; }

    public static CrownStyle of(ItemStack crown) {
        CrownStyle style = crown.get(ModRegistries.CROWN_STYLE.get());
        return style == null ? DEFAULT : style.sanitized();
    }

    public Skin skinKind() { return Skin.values()[clamp(skin, Skin.values().length)]; }
    public Halo haloKind() { return Halo.values()[clamp(halo, Halo.values().length)]; }
    public Aura auraKind() { return Aura.values()[clamp(aura, Aura.values().length)]; }
    public Beam beamKind() { return Beam.values()[clamp(beam, Beam.values().length)]; }
    public Blades bladesKind() { return blades < 0 || blades >= Blades.values().length ? Blades.RING : Blades.values()[blades]; }

    public CrownStyle withSkin(int value) { return new CrownStyle(value, halo, aura, beam, primary, secondary, glints, blades, gemAura); }
    public CrownStyle withHalo(int value) { return new CrownStyle(skin, value, aura, beam, primary, secondary, glints, blades, gemAura); }
    public CrownStyle withAura(int value) { return new CrownStyle(skin, halo, value, beam, primary, secondary, glints, blades, gemAura); }
    public CrownStyle withBeam(int value) { return new CrownStyle(skin, halo, aura, value, primary, secondary, glints, blades, gemAura); }
    public CrownStyle withPrimary(int value) { return new CrownStyle(skin, halo, aura, beam, value, secondary, glints, blades, gemAura); }
    public CrownStyle withSecondary(int value) { return new CrownStyle(skin, halo, aura, beam, primary, value, glints, blades, gemAura); }
    public CrownStyle withGlints(boolean value) { return new CrownStyle(skin, halo, aura, beam, primary, secondary, value, blades, gemAura); }
    public CrownStyle withBlades(int value) { return new CrownStyle(skin, halo, aura, beam, primary, secondary, glints, value, gemAura); }
    public CrownStyle withGemAura(boolean value) { return new CrownStyle(skin, halo, aura, beam, primary, secondary, glints, blades, value); }
}
