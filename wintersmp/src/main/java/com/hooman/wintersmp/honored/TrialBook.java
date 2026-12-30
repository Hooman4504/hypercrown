package com.hooman.wintersmp.honored;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.phys.Vec3;

import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.WinterSmp;

import java.util.List;
import java.util.Map;

import static com.hooman.wintersmp.honored.DivineData.*;

/**
 * The trials as a vanilla Written Book, as a forged weapon's questline is: which are done, what the current one asks for,
 * and where to bring it. The server rewrites it as things change; what has been done is kept by the server, not the book.
 */
final class TrialBook {
    private TrialBook() {}

    private static final String TAG="divineTrials", KEY="book.wintersmp.trials.";
    static final String TITLE="The Five Trials", AUTHOR="The Divine Powers";
    /** The book's way down, in ticks. */
    private static final int INK=0x8a5a00, FLIGHT=20;

    static boolean is(ItemStack stack,Entry q) {
        if(!stack.is(Items.WRITTEN_BOOK) || q==null) return false;
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return tag.hasUUID(TAG) && tag.getUUID(TAG).equals(q.run);
    }

    static ItemStack make(ServerPlayer p,DivineData d,Entry q) {
        var stack=new ItemStack(Items.WRITTEN_BOOK);
        var tag=new CompoundTag();
        tag.putUUID(TAG,q.run);
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT,content(p,d,q));
        return stack;
    }

    static boolean carries(ServerPlayer p,Entry q) {
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) if(is(inv.getItem(i),q)) return true;
        return is(p.containerMenu.getCarried(),q);
    }

    /** Hands over a book they are owed, once there is room. */
    static void deliver(ServerPlayer p,DivineData d,Entry q) {
        if(!q.book || !p.isAlive() || Vow.by(p,d)) return; // Not before the gem has broken.
        if(!carries(p,q) && (p.getInventory().getFreeSlot()<0 || !p.getInventory().add(make(p,d,q)))) return;
        q.book=false;
        d.setDirty();
    }

    /** Drops a book they are owed from the Divine Powers to their feet, for no one else to pick up. */
    static void drop(ServerPlayer p,DivineData d,Entry q,Vec3 from) {
        if(!q.book) return;
        // A little short of them, so they see it land.
        Vec3 way=p.position().subtract(from), flat=way.multiply(1,0,1);
        double far=flat.length();
        way=(far<.01?Vec3.ZERO:flat.scale(Math.max(0,far-1)/far)).add(0,way.y+.1,0);
        // Items lose a fiftieth of their speed each tick after moving.
        double reach=0, fall=0, speed=0, keep=1;
        for(int i=0;i<FLIGHT;i++) {
            reach+=keep;
            keep*=.98;
            speed-=.04;
            fall+=speed;
            speed*=.98;
        }
        var item=new ItemEntity(p.serverLevel(),from.x,from.y,from.z,make(p,d,q),way.x/reach,(way.y-fall)/reach,way.z/reach);
        item.setPickUpDelay(32);
        item.setTarget(p.getUUID());
        if(!p.serverLevel().addFreshEntity(item)) return;
        q.book=false;
        d.setDirty();
        p.serverLevel().sendParticles(ParticleTypes.END_ROD,from.x,from.y,from.z,14,.15,.15,.15,.04);
        p.serverLevel().playSound(null,from.x,from.y,from.z,SoundEvent.createVariableRangeEvent(WinterSmp.id("divine.return")),SoundSource.PLAYERS,.6f,1.2f);
    }

    /** Every copy they carry says where they stand. Only written when it would change, or a held one would keep bobbing. */
    static void sync(ServerPlayer p,DivineData d,Entry q) {
        var inv=p.getInventory();
        WrittenBookContent now=null;
        for(int i=0;i<inv.getContainerSize();i++) {
            var stack=inv.getItem(i);
            if(!is(stack,q)) continue;
            if(now==null) now=content(p,d,q);
            if(!now.equals(stack.get(DataComponents.WRITTEN_BOOK_CONTENT))) stack.set(DataComponents.WRITTEN_BOOK_CONTENT,now);
        }
    }

    /** Takes the book back: they have lost their place. */
    static void strip(ServerPlayer p,Entry q) {
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) if(is(inv.getItem(i),q)) inv.setItem(i,ItemStack.EMPTY);
        if(is(p.containerMenu.getCarried(),q)) p.containerMenu.setCarried(ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------ the pages

    private static WrittenBookContent content(ServerPlayer p,DivineData d,Entry q) {
        List<Component> pages=d.phase==Phase.HUNT?List.of(steps(q),hunt(),stance()):
                q.trials>=5?List.of(steps(q),awakening(d)):List.of(steps(q),task(p.getInventory(),q),shrine(d,q));
        return new WrittenBookContent(Filterable.passThrough(TITLE),AUTHOR,0,pages.stream().map(Filterable::passThrough).toList(),true);
    }

    private static MutableComponent text(String key,Object... args) { return Component.translatable(KEY+key,args); }

    private static MutableComponent heading(MutableComponent title) {
        return Component.empty().append(title.withColor(INK).withStyle(ChatFormatting.BOLD)).append("\n\n");
    }

    private static void line(MutableComponent page,MutableComponent text,boolean done) {
        page.append(Component.literal(done?"\u2714 ":"\u2610 ").withStyle(done?ChatFormatting.DARK_GREEN:ChatFormatting.DARK_GRAY))
                .append(text.withStyle(done?ChatFormatting.DARK_GREEN:ChatFormatting.BLACK)).append("\n");
    }

    /** The trials done and the one they are on. What comes after isn't told. */
    private static Component steps(Entry q) {
        var page=heading(text("heading"));
        for(int i=0;i<5;i++) {
            if(i<=q.trials) line(page,text("name."+i),i<q.trials);
            else page.append(Component.literal("\u2610 ...").withStyle(ChatFormatting.GRAY)).append("\n");
        }
        return page.append("\n").append(text("promise").withStyle(ChatFormatting.DARK_GRAY,ChatFormatting.ITALIC));
    }

    private static Component task(Inventory inv,Entry q) {
        int t=q.trials;
        var page=heading(text("name."+t)).append(text("task."+t)).append("\n\n");
        if(t==1) line(page,text("structure"),q.explored);
        if(t==4) {
            int have=inv.items.stream().filter(s->s.is(WinterRegistries.FRAGMENT.get()) && Trials.belongs(s,q)).mapToInt(ItemStack::getCount).sum();
            line(page,count(WinterRegistries.FRAGMENT.get(),have,4),have>=4);
            line(page,text("mace"),inv.getSelected().getItem() instanceof MaceItem);
        }
        price(t).forEach((item,need)->{
            int have=inv.items.stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();
            line(page,count(item,have,need),have>=need);
        });
        return page;
    }

    private static MutableComponent count(Item item,int have,int need) {
        return text("count",Math.min(have,need),need,item.getDescription());
    }

    private static Map<Item,Integer> price(int trial) {
        return switch(trial) {
            case 0 -> Trials.CALL;
            case 1 -> Trials.WORLD;
            case 3 -> Trials.SACRIFICE;
            default -> Map.of();
        };
    }

    private static Component shrine(DivineData d,Entry q) {
        var page=heading(text("shrine"));
        if(d.shrine!=null) page.append(text("shrine.at",d.shrine.getX(),d.shrine.getZ())).append("\n\n");
        page.append(text("shrine.use"));
        if(!Trials.rested(q)) page.append("\n\n").append(text("tomorrow").withColor(INK));
        else if(com.hooman.wintersmp.WinterConfig.ONE_TRIAL_A_DAY.get()) page.append("\n\n").append(text("daily").withStyle(ChatFormatting.DARK_GRAY));
        return page;
    }

    private static Component awakening(DivineData d) {
        long minutes=Math.max(0,(d.packingUntil-System.currentTimeMillis()+59999)/60000);
        return heading(text("awakening")).append(text("awakening.when",minutes)).append("\n\n").append(text("awakening.seen"));
    }

    private static Component hunt() {
        return heading(text("hunt")).append(text("hunt.moves",Component.keybind("key.hypercrown.move_1"),Component.keybind("key.hypercrown.move_4")));
    }

    private static Component stance() { return heading(text("hunt")).append(text("hunt.sneak")); }
}
