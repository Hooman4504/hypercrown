package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterRegistries;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/** The physical key carries no supplies. All withdrawals use the seal's one inventory. */
public final class CrimsonKey extends Item {
    public CrimsonKey(Properties properties) { super(properties); }

    static ItemStack make(UUID id) {
        var key=new ItemStack(WinterRegistries.CRIMSON_RELIQUARY.get());
        CustomData.update(DataComponents.CUSTOM_DATA,key,t->t.putUUID("winterAratix",id));
        key.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
        return DivineKit.name(key,"Crimson Reliquary",DyeColor.RED);
    }

    @Override public boolean canFitInsideContainerItems() { return false; }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var key=player.getItemInHand(hand);
        if(player instanceof ServerPlayer p) {
            var a=Aratix.get(p.server);
            if(!a.key(key) || a.vault==null || !a.vault.stillValid(p) || p.containerMenu!=p.inventoryMenu) {
                p.displayClientMessage(Component.literal("Carry the matching Aratix to open this Reliquary."),true);
                return InteractionResultHolder.fail(key);
            }
            a.vault.open(p);
            level.playSound(null,p.blockPosition(),SoundEvents.SHULKER_BOX_OPEN,SoundSource.PLAYERS,.75f,.76f);
            p.serverLevel().sendParticles(ParticleTypes.CRIMSON_SPORE,p.getX(),p.getY()+1,p.getZ(),32,.45,.42,.45,.02);
        }
        return InteractionResultHolder.sidedSuccess(key,level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.literal("Right-click while carrying Aratix.").withColor(0xff5266));
    }
}
