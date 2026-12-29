package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.combat.Combat;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import java.util.UUID;
import java.util.WeakHashMap;
import static net.minecraft.commands.Commands.*;

final class Gifts {
    private record Offer(UUID id, UUID recipient, ItemStack snapshot, int expires) {}
    private static final WeakHashMap<ServerPlayer,Offer> offers=new WeakHashMap<>();

    static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(literal("giftreply").then(argument("id",net.minecraft.commands.arguments.UuidArgument.uuid())
                .then(argument("accept",com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(ctx ->
                        reply(ctx.getSource().getPlayerOrException(),net.minecraft.commands.arguments.UuidArgument.getUuid(ctx,"id"),
                                com.mojang.brigadier.arguments.BoolArgumentType.getBool(ctx,"accept"))))));
        for(String name:new String[]{"gift","acceptgift","viewgift"})
            e.getDispatcher().register(literal(name).then(argument("player",EntityArgument.player()).executes(ctx -> {
                var p=ctx.getSource().getPlayerOrException();
                var other=EntityArgument.getPlayer(ctx,"player");
                return name.equals("gift") ? offer(p,other) : name.equals("viewgift") ? preview(other,p) : accept(other,p);
            })));
        e.getDispatcher().register(literal("cancelgift").executes(ctx -> {
            offers.remove(ctx.getSource().getPlayerOrException());
            ctx.getSource().sendSuccess(()->Component.literal("Gift offer cleared."),false);
            return 1;
        }));
    }

    private static boolean ready(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !Combat.inCombat(p) && p.containerMenu==p.inventoryMenu;
    }

    private static boolean allowed(ItemStack s) {
        return !s.isEmpty() && s.getCount()<=s.getMaxStackSize()
                && BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace().equals("minecraft")
                && !s.has(DataComponents.CUSTOM_DATA) && !s.has(DataComponents.CONTAINER)
                && !s.has(DataComponents.BUNDLE_CONTENTS) && !s.has(DataComponents.BLOCK_ENTITY_DATA)
                && !s.has(com.hooman.hypercrown.registry.ModRegistries.OWNER.get());
    }

    private static int fail(ServerPlayer p,String msg) {
        p.sendSystemMessage(Component.literal(msg));
        return 0;
    }

    static int offer(ServerPlayer from,ServerPlayer to) {
        ItemStack s=from.getMainHandItem();
        if(from==to || !ready(from) || !ready(to)) return fail(from,"Choose another player. Both must be out of combat with menus closed.");
        if(!allowed(s)) return fail(from,"Hold an ordinary vanilla item. Use /honored return for Divinitas or the Reliquary.");
        offers.put(from,new Offer(UUID.randomUUID(),to.getUUID(),s.copy(),from.server.getTickCount()+600));
        String name=from.getGameProfile().getName();
        to.sendSystemMessage(Component.literal(name+" offers "+s.getCount()+" × ").append(s.getHoverName().copy())
                .append("  ").append(Component.literal("[View gift]").withStyle(style->style
                        .withColor(net.minecraft.ChatFormatting.GOLD).withUnderlined(true)
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND,"/viewgift "+name)))));
        from.sendSystemMessage(Component.literal("Keep the stack in hand. /cancelgift withdraws the offer."));
        return 1;
    }

    private static int preview(ServerPlayer from,ServerPlayer to) {
        Offer o=offers.get(from);
        if(o==null || !o.recipient.equals(to.getUUID()) || o.expires<=from.server.getTickCount() || !ready(to))
            return fail(to,"No available gift. Check your combat timer.");
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(to,new com.hooman.wintersmp.network.GiftView(
                from.getGameProfile().getName(),o.id,o.snapshot,o.expires-from.server.getTickCount()));
        return 1;
    }

    static int reply(ServerPlayer to,UUID id,boolean yes) {
        for(var from:to.server.getPlayerList().getPlayers()) {
            Offer o=offers.get(from);
            if(o==null || !o.id.equals(id) || !o.recipient.equals(to.getUUID())) continue;
            if(yes) return accept(from,to);
            offers.remove(from);
            from.sendSystemMessage(Component.literal("Gift declined."));
            return 1;
        }
        return fail(to,"That offer changed or was withdrawn.");
    }

    static int accept(ServerPlayer from,ServerPlayer to) {
        Offer o=offers.get(from);
        if(o==null || !o.recipient.equals(to.getUUID()) || o.expires<=from.server.getTickCount())
            return fail(to,"No active offer from that player.");
        var s=from.getMainHandItem();
        if(!ready(from) || !ready(to) || !allowed(s) || !ItemStack.matches(s,o.snapshot))
            return fail(to,"Check the offered stack, combat timers and open menus.");
        int slot=to.getInventory().getFreeSlot();
        if(slot<0) return fail(to,"Free one inventory slot and accept again.");
        offers.remove(from);
        from.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        to.getInventory().setItem(slot,s);
        from.inventoryMenu.broadcastChanges();
        to.inventoryMenu.broadcastChanges();
        from.sendSystemMessage(Component.literal("Gift delivered to "+to.getGameProfile().getName()+"."));
        to.sendSystemMessage(Component.literal("Gift received."));
        return 1;
    }
}
