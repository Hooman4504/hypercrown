package com.hooman.hypercrown.client.weapon;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Glaciate;
import com.hooman.hypercrown.client.fx.IceWeapons;
import com.hooman.hypercrown.item.GlaciateItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws Glaciate's hammer, spear and shield: as real ice where it can ({@link IceWeapons}: in the hand, and held by anyone
 * in the world), and as the flat icon everywhere else (screens, item frames, a shader pack, the visuals off). Their item
 * models are the game's "drawn by code" kind, so they come here; the icons are their own models
 * ({@code models/item/ice_*_flat.json}), loaded on their own ({@code ClientSetup}).
 */
public final class IceWeaponRenderer extends BlockEntityWithoutLevelRenderer {
    private static IceWeaponRenderer instance;

    private IceWeaponRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static IceWeaponRenderer get() {
        if (instance == null) instance = new IceWeaponRenderer();
        return instance;
    }

    /** The flat icon's model for a form. */
    public static ModelResourceLocation icon(Glaciate.Form form) {
        return ModelResourceLocation.standalone(HypercrownMod.id("item/ice_" + form.name().toLowerCase(java.util.Locale.ROOT) + "_flat"));
    }

    /** The player holding this very stack (the game draws the stack they hold, so it is the same object), or null. */
    private static net.minecraft.world.entity.player.Player holder(ItemStack stack) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        for (var player : level.players())
            if (player.getMainHandItem() == stack || player.getOffhandItem() == stack) return player;
        return null;
    }

    /** The Permafrost Bow's flat icon. */
    public static final ModelResourceLocation BOW_ICON = ModelResourceLocation.standalone(HypercrownMod.id("item/permafrost_bow_flat"));

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (stack.getItem() instanceof com.hooman.hypercrown.item.PermafrostBowItem) {
            net.minecraft.world.entity.player.Player holder = holder(stack);
            int held = holder != null && holder.isUsingItem() && holder.getUseItem() == stack ? holder.getTicksUsingItem() : -1;
            if (IceWeapons.renderBow(context, pose, buffers, light, held, com.hooman.hypercrown.item.PermafrostBowItem.arrows(stack))) return;
            flat(Minecraft.getInstance().getModelManager().getModel(BOW_ICON), stack, pose, buffers, light, overlay);
            return;
        }
        if (!(stack.getItem() instanceof GlaciateItem item)) return;
        net.minecraft.world.entity.player.Player holder = holder(stack);
        boolean braced = item.form == Glaciate.Form.SPEAR && holder != null && IceSpearPose.braced(holder, stack);
        boolean wide = holder instanceof net.minecraft.client.player.AbstractClientPlayer p
                && p.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.WIDE;
        if (IceWeapons.render(item.form, context, pose, buffers, light, braced, wide)) return;
        flat(Minecraft.getInstance().getModelManager().getModel(icon(item.form)), stack, pose, buffers, light, overlay);
    }

    private static void flat(BakedModel icon, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        for (RenderType type : icon.getRenderTypes(stack, true))
            Minecraft.getInstance().getItemRenderer().renderModelLists(icon, stack, light, overlay, pose, buffers.getBuffer(type));
    }
}
