package com.hooman.wintersmp.mixin.client;

import com.hooman.wintersmp.client.DivineScene;
import com.hooman.wintersmp.honored.Manifestation;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.armortrim.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only substitute the model's stack. Never replace the player's equipment or attributes. */
@Mixin(HumanoidArmorLayer.class)
abstract class DivineTrimMixin {
    @ModifyExpressionValue(method="renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack wintersmp$trim(ItemStack real, com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffers, LivingEntity wearer, EquipmentSlot slot) {
        if (!(wearer instanceof Player p) || !DivineScene.shown(p) || real.is(Items.ELYTRA)) return real;
        int stage=Manifestation.form(DivineScene.tick());
        if (stage==3 && (!(real.getItem() instanceof ArmorItem armor) || !armor.getMaterial().equals(ArmorMaterials.NETHERITE))) return real;
        var item=switch(slot) {
            case HEAD -> Items.NETHERITE_HELMET;
            case CHEST -> Items.NETHERITE_CHESTPLATE;
            case LEGS -> Items.NETHERITE_LEGGINGS;
            case FEET -> Items.NETHERITE_BOOTS;
            default -> Items.AIR;
        };
        if(item==Items.AIR) return real;
        var stack=real.is(item)?real.copy():new ItemStack(item);
        var material=switch(stage) {
            case 0 -> TrimMaterials.NETHERITE;
            case 1 -> TrimMaterials.QUARTZ;
            case 2 -> TrimMaterials.REDSTONE;
            default -> TrimMaterials.GOLD;
        };
        var pattern=slot==EquipmentSlot.CHEST || slot==EquipmentSlot.FEET ? TrimPatterns.SILENCE : TrimPatterns.FLOW;
        var registry=p.registryAccess();
        stack.set(DataComponents.TRIM,new ArmorTrim(registry.holderOrThrow(material),registry.holderOrThrow(pattern)));
        return stack;
    }
}
