package com.hooman.hypercrown.client;

import com.hooman.hypercrown.block.AltarStructure;
import com.hooman.hypercrown.block.ForgingAltarBlockEntity;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.quest.WeaponQuest;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.hooman.hypercrown.block.ForgingAltarBlockEntity.LIGHT;
import static com.hooman.hypercrown.block.ForgingAltarBlockEntity.MERGE;
import static com.hooman.hypercrown.block.ForgingAltarBlockEntity.RISE;
import static com.hooman.hypercrown.block.ForgingAltarBlockEntity.RITUAL_TICKS;

/**
 * The ritual as the client sees it (the beams, runes and lightning come from the server). Each lit pillar shows its
 * gem's ghost turning over its cap. The offerings rise
 * from the altar and circle over it; once every brazier burns they spin faster and closer under a violet beam until they
 * are one; after the strike the weapon hangs there, turning and growing, and in the last moments comes down to the forger.
 */
public class ForgingAltarRenderer implements BlockEntityRenderer<ForgingAltarBlockEntity> {
    private static final ResourceLocation BEAM = ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
    private static final int BEAM_COLOR = 0xFFB070FF;
    private static final int BEAM_HEIGHT = 256;
    private static final double TOP = 2.5;
    /** When the weapon starts down to the forger. */
    private static final int DESCEND = RITUAL_TICKS - 30;

    public ForgingAltarRenderer(BlockEntityRendererProvider.Context context) {}

    private static final ItemStack[] GHOSTS = new ItemStack[CatastropheGem.values().length];

    /** The gem whose pillar is the i-th. */
    private static ItemStack ghost(int i) {
        if (GHOSTS[i] == null) {
            var kind = WeaponQuest.weaponOf(CatastropheGem.values()[i]);
            GHOSTS[i] = kind == null ? ItemStack.EMPTY : kind.gemStack();
        }
        return GHOSTS[i];
    }

    private static double ease(double x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    @Override
    public void render(ForgingAltarBlockEntity altar, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!altar.busy() || altar.getLevel() == null || altar.kind() == null) return;
        long time = altar.getLevel().getGameTime();
        float t = Math.max(0, time - altar.start() + partialTick);
        var renderer = Minecraft.getInstance().getItemRenderer();
        // Each lit pillar's gem, a ghost turning over its cap.
        int lit = ForgingAltarBlockEntity.litBraziers((int) t);
        for (int i = 0; i < lit && t < RITUAL_TICKS; i++) {
            ItemStack gem = ghost(i);
            if (gem.isEmpty()) continue;
            var cap = AltarStructure.brazier(altar.getBlockPos(), i).subtract(altar.getBlockPos());
            float since = t - (RISE + i * (LIGHT - RISE) / 10f);
            float grow = (float) ease(since / 15.0);
            pose.pushPose();
            pose.translate(cap.getX() + 0.5, cap.getY() + 1.25 + Math.sin(t / 12.0 + i) * 0.08, cap.getZ() + 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(t * 2.5f + i * 36));
            pose.scale(0.7f * grow, 0.7f * grow, 0.7f * grow);
            renderer.renderStatic(gem, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, overlay, pose, buffers, altar.getLevel(), i);
            pose.popPose();
        }
        if (t < MERGE) {
            List<ItemStack> items = altar.offered();
            double height = 1.0 + (TOP - 1.0) * ease(t / RISE);
            double merge = ease((t - LIGHT) / (double) (MERGE - LIGHT));
            double radius = 1.2 * (1 - merge) + 0.1;
            double spin = t / 25.0 + Math.max(0, t - LIGHT) * Math.max(0, t - LIGHT) / 6000.0;
            float scale = (float) (0.6 - 0.25 * merge);
            for (int i = 0; i < items.size(); i++) {
                double angle = spin + i * Math.PI * 2 / items.size();
                pose.pushPose();
                pose.translate(0.5 + Math.cos(angle) * radius, height + Math.sin(t / 10.0 + i) * 0.08 * (1 - merge), 0.5 + Math.sin(angle) * radius);
                pose.mulPose(Axis.YP.rotationDegrees(-t * 3));
                pose.scale(scale, scale, scale);
                renderer.renderStatic(items.get(i), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, overlay,
                        pose, buffers, altar.getLevel(), (int) altar.getBlockPos().asLong() + i);
                pose.popPose();
            }
            if (t >= LIGHT) {
                float width = (float) (0.05 + 0.25 * merge);
                BeaconRenderer.renderBeaconBeam(pose, buffers, BEAM, partialTick, 1f, time, 1, BEAM_HEIGHT, BEAM_COLOR, width, width * 1.6f);
            }
            return;
        }
        // The weapon, after the strike.
        ItemStack weapon = altar.kind().outputStack();
        Vec3 at = new Vec3(0.5, TOP, 0.5);
        float scale = (float) (0.3 + 0.9 * ease((t - MERGE) / 30.0));
        if (t > DESCEND) {
            Player forger = altar.forger() == null ? null : altar.getLevel().getPlayerByUUID(altar.forger());
            if (forger != null) {
                Vec3 to = forger.getEyePosition(partialTick).subtract(Vec3.atLowerCornerOf(altar.getBlockPos())).add(0, -0.4, 0);
                at = at.lerp(to, ease((t - DESCEND) / (RITUAL_TICKS - DESCEND)));
            }
        }
        pose.pushPose();
        pose.translate(at.x, at.y + Math.sin(t / 8.0) * 0.06, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(t * 4));
        pose.scale(scale, scale, scale);
        renderer.renderStatic(weapon, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, overlay, pose, buffers, altar.getLevel(), (int) altar.getBlockPos().asLong());
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(ForgingAltarBlockEntity altar) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 192;
    }

    @Override
    public AABB getRenderBoundingBox(ForgingAltarBlockEntity altar) {
        var pos = altar.getBlockPos();
        return new AABB(pos.getX() - 8, pos.getY() - 2, pos.getZ() - 8, pos.getX() + 9, pos.getY() + BEAM_HEIGHT, pos.getZ() + 9);
    }
}
