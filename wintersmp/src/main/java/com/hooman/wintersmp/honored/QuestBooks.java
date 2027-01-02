package com.hooman.wintersmp.honored;

import com.hooman.hypercrown.quest.WeaponQuestData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import java.util.List;

/** Ordinary signed books. Nothing printed in one grants progress or authorizes an offering. */
final class QuestBooks {
    private static final String CALL="winterCall", RED="winterCrimsonBook";
    private static final int GOLD=0x875100, CRIMSON=0x98082e;

    private static Component page(String title,int ink,String body) {
        return Component.empty().append(Component.literal(title).withColor(ink).withStyle(ChatFormatting.BOLD))
                .append("\n\n"+body);
    }

    private static boolean own(ServerPlayer p,ItemStack s,String key) {
        if(!s.is(Items.WRITTEN_BOOK)) return false;
        var data=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return data.hasUUID(key) && p.getUUID().equals(data.getUUID(key));
    }

    private static boolean write(ServerPlayer p,String key,String title,String author,List<Component> pages,boolean give) {
        var content=new WrittenBookContent(Filterable.passThrough(title),author,2,
                pages.stream().map(Filterable::passThrough).toList(),true);
        var inv=p.getInventory();
        boolean found=false;
        for(int i=0;i<inv.getContainerSize();i++) {
            var s=inv.getItem(i);
            if(!own(p,s,key)) continue;
            found=true;
            if(!content.equals(s.get(DataComponents.WRITTEN_BOOK_CONTENT)))
                s.set(DataComponents.WRITTEN_BOOK_CONTENT,content);
        }
        if(found || own(p,p.containerMenu.getCarried(),key)) return true;
        if(!give || inv.getFreeSlot()<0 || p.containerMenu!=p.inventoryMenu) return false;
        var book=new ItemStack(Items.WRITTEN_BOOK);
        CustomData.update(DataComponents.CUSTOM_DATA,book,t->t.putUUID(key,p.getUUID()));
        book.set(DataComponents.WRITTEN_BOOK_CONTENT,content);
        return inv.add(book);
    }

    static boolean invite(ServerPlayer p) {
        return write(p,CALL,"A Star Calls",TrialBook.AUTHOR,List.of(
            page("A Star Calls",GOLD,"A mace has drawn our eyes.\n\nFollow the star to the shrine. Carry your mace and the gem bound to you."),
            page("The Oath",GOLD,"Drop your gem by the shrine. When asked, hold Sneak for three seconds.\n\nWalk away before you swear to take it back."),
            page("The Price",GOLD,"Your gem will break. Five trials await. The first to finish leaves their team to face the Crown.\n\nThe others regain their gems.")),true);
    }

    static void retireInvitation(ServerPlayer p) {
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++)
            if(own(p,inv.getItem(i),CALL)) inv.setItem(i,ItemStack.EMPTY);
        if(own(p,p.containerMenu.getCarried(),CALL)) p.containerMenu.setCarried(ItemStack.EMPTY);
    }

    static boolean crimson(ServerPlayer p,CrimsonQuest.Work w,boolean give) {
        var altar=WeaponQuestData.get(p.server).altar();
        var task=switch(w.stage) {
            case SHARD -> page("I. Cut the stone",CRIMSON,"Main hand\n1 Amethyst Shard\n\nOffhand\n8 Redstone Dust\n\nTurn the page for the altar.");
            case BLOOD -> page("II. Blood price",CRIMSON,"Defeat "+CrimsonQuest.REQUIRED+" different enemy players in Survival. Land the killing blow yourself.\n\nRivals defeated\n"+w.kills.size()+" / "+CrimsonQuest.REQUIRED);
            case BIND -> page("III. Bind the core",CRIMSON,"Main hand\n2 Netherite Scrap\n\nOffhand\n1 Ghast Tear\n\nReturn to the altar.");
            case STAR -> page("IV. Ignite",CRIMSON,"Bring a Nether Star in your main hand.\n\nLeave two slots free for Aratix and the Crimson Reliquary.");
        };
        return write(p,RED,"The Crimson Oath","The Hypercrown",List.of(task,
                page("Forging Altar",CRIMSON,"Overworld\n"+(altar==null?"Await its return.":altar.toShortString())
                        +"\n\nSneak and right-click the altar to forge each part. Offerings are spent."),
                page("The Crimson Oath",CRIMSON,"Three rivals. One star. One bearer.\n\nOnly the first smith to finish claims Aratix.\n\nLost this book?\n/aratix quest")),give);
    }

    static void complete(ServerPlayer p) {
        write(p,RED,"The Crimson Oath","The Hypercrown",List.of(
                page("Aratix",CRIMSON,"The stone answers you.\n\nCarry it and use the Crimson Reliquary to claim your gear."),
                page("Bloodsaws",CRIMSON,"Right-click to fire. Fire both saws in quick succession to raise Spore."),
                page("Bloodlinking",CRIMSON,"Sneak and attack to launch. Steer with your crosshair. Each hit throws you back up, up to three times.")),false);
    }
}
