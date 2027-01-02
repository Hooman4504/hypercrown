package com.hooman.wintersmp.honored;

import com.hooman.wintersmp.WinterSmp;
import com.hooman.wintersmp.WinterRegistries;
import com.hooman.wintersmp.network.DivineFx;
import com.hooman.wintersmp.network.DivineStatus;
import net.neoforged.neoforge.network.PacketDistributor;
import com.hooman.wintersmp.team.Teams;
import java.util.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static net.minecraft.commands.Commands.*;
import static com.hooman.wintersmp.network.DivineFx.*;

/** One relic per world. Cooldowns follow the relic across drops, transfers and restarts. */
@EventBusSubscriber(modid=WinterSmp.MODID)
public final class Aratix extends SavedData {
    UUID seal;
    private boolean keyIssued;
    final CrimsonQuest quest=new CrimsonQuest();
    CrimsonVault vault;
    long first,second,link;
    private long lastShot=-100, nextInput;
    private UUID shooter;
    private final List<Saw> saws=new ArrayList<>();
    private Bloom bloom;
    private Flight flight;
    private Bond bond;

    void linkTargets(ServerPlayer owner,Set<UUID> targets,long now) {
        if(targets.size()>=2) bond=new Bond(owner,owner.serverLevel(),Set.copyOf(targets),now+160);
    }

    void clearTransient() {
        shooter=null;
        flight=null;
        bloom=null;
        bond=null;
        saws.clear();
        bleeding.clear();
        strength.clear();
        charged.clear();
    }
    private final Map<UUID,Long> bleeding=new HashMap<>();
    private final Set<UUID> strength=new HashSet<>();
    private record Bloom(ServerPlayer owner,ServerLevel world,Vec3 point,long until) {}
    private record Bond(ServerPlayer owner,ServerLevel world,Set<UUID> targets,long until) {}
    static Aratix get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Aratix::new,Aratix::load,null),"winter_aratix");
    }

    static Aratix load(CompoundTag tag,HolderLookup.Provider provider) {
        var a=new Aratix();
        if(tag.hasUUID("seal")) a.seal=tag.getUUID("seal");
        if(a.seal!=null && tag.contains("vault")) {
            a.vault=new CrimsonVault(a);
            a.vault.load(tag.getCompound("vault"),provider);
        }
        a.keyIssued=tag.getBoolean("keyIssued");
        a.quest.load(tag);
        a.first=tag.getLong("first");
        a.second=tag.getLong("second");
        a.link=tag.getLong("link");
        return a;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        if(seal!=null) tag.putUUID("seal",seal);
        if(vault!=null) tag.put("vault",vault.save(provider));
        tag.putBoolean("keyIssued",keyIssued);
        quest.save(tag);
        tag.putLong("first",first);
        tag.putLong("second",second);
        tag.putLong("link",link);
        return tag;
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(literal("aratix")
            .then(literal("vision").executes(c->{
                var p=c.getSource().getPlayerOrException();
                PacketDistributor.sendToPlayer(p,new DivineFx(0,MOCK,Vec3.ZERO,Vec3.ZERO,0));
                return 1;
            }))
            .then(literal("quest").executes(c->{
                var p=c.getSource().getPlayerOrException();
                get(p.server).quest.show(p);
                return 1;
            }))
            .then(literal("kit").executes(c->{
                var p=c.getSource().getPlayerOrException();
                var a=get(p.server);
                if(a.vault==null || !a.held(p) || p.containerMenu!=p.inventoryMenu) {
                    c.getSource().sendFailure(Component.literal("Hold the active Aratix to open the Crimson Reliquary."));
                    return 0;
                }
                a.vault.open(p);
                return 1;
            }))
            .then(literal("give").requires(s->s.hasPermission(2)).then(argument("player",EntityArgument.player()).executes(c->{
                var p=EntityArgument.getPlayer(c,"player");
                if(!get(p.server).issue(p)) {
                    c.getSource().sendFailure(Component.literal("Needs two free slots, an eligible player and no active Aratix. /aratix reset retires the current gem."));
                    return 0;
                }
                c.getSource().sendSuccess(()->Component.literal("Granted Aratix to "+p.getScoreboardName()),true);
                return 1;
            })))
            .then(literal("reset").requires(s->s.hasPermission(2)).executes(c->{
                var server=c.getSource().getServer();
                var a=get(server);
                for(var p:server.getPlayerList().getPlayers()) {
                    var inv=p.getInventory();
                    for(int i=0;i<inv.getContainerSize();i++) if(a.matches(inv.getItem(i)) || a.key(inv.getItem(i))) inv.setItem(i,ItemStack.EMPTY);
                }
                a.vault=null;
                a.seal=null;
                a.keyIssued=false;
                a.quest.reset();
                a.first=a.second=a.link=a.nextInput=0;
                a.clearTransient();
                a.setDirty();
                c.getSource().sendSuccess(()->Component.literal("Retired Aratix and reset its quest. Old copies are inert."),true);
                return 1;
            })));
    }

    boolean issue(ServerPlayer p) {
        var inv=p.getInventory();
        if(seal!=null || !eligible(p) || inv.items.stream().filter(ItemStack::isEmpty).count()<2) return false;
        UUID id=UUID.randomUUID();
        var item=new ItemStack(WinterRegistries.ARATIX.get());
        CustomData.update(DataComponents.CUSTOM_DATA,item,t->t.putUUID("winterAratix",id));
        var stock=new CrimsonVault(this);
        stock.fill(p);
        inv.setItem(inv.getFreeSlot(),item);
        inv.setItem(inv.getFreeSlot(),CrimsonKey.make(id));
        inv.setChanged();
        seal=id;
        keyIssued=true;
        quest.finish();
        vault=stock;
        setDirty();
        return true;
    }

    boolean matches(ItemStack s) {
        return s.is(WinterRegistries.ARATIX.get()) && sealed(s);
    }

    boolean key(ItemStack s) {
        return s.is(WinterRegistries.CRIMSON_RELIQUARY.get()) && sealed(s);
    }

    boolean carrying(ServerPlayer p) {
        return eligible(p) && p.getInventory().contains(this::matches);
    }

    private boolean sealed(ItemStack s) {
        if(seal==null) return false;
        var tag=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return tag.hasUUID("winterAratix") && tag.getUUID("winterAratix").equals(seal);
    }

    static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !Honored.hasCrown(p)
                && !DivineData.get(p.server).host(p.getUUID())
                && p.getInventory().countItem(WinterRegistries.DIVINITAS.get())==0;
    }

    boolean held(ServerPlayer p) {
        return (matches(p.getMainHandItem()) || matches(p.getOffhandItem())) && eligible(p);
    }

    private boolean active(ServerPlayer p,ServerLevel world) {
        return !p.hasDisconnected() && p.level()==world && eligible(p) && !DivineRules.sanctuary(p)
                && p.getInventory().contains(this::matches);
    }

    static boolean enemy(ServerPlayer p,LivingEntity target) {
        if(target==p || !target.isAlive() || target.isSpectator() || p.isAlliedTo(target)
                || target.level()!=p.level() || DivineRules.sanctuary(p)) return false;
        if(target instanceof ServerPlayer other) return !other.isCreative() && p.server.isPvpAllowed()
                && p.canHarmPlayer(other) && !Teams.sameTeam(p,other) && !DivineRules.sanctuary(other);
        return target instanceof Enemy;
    }

    private static void sound(ServerPlayer p,Vec3 at,SoundEvent sound,float volume,float pitch) {
        // Keep attacks positional for bystanders. A diving caster can outrun the impact sound.
        p.serverLevel().playSound(p,at.x,at.y,at.z,sound,SoundSource.PLAYERS,volume,pitch);
        float gain=(float)Math.clamp((32-p.position().distanceTo(at))/28,0,1);
        if(gain>0) p.playNotifySound(sound,SoundSource.PLAYERS,volume*gain,pitch);
    }

    private void status(ServerPlayer p,long now) {
        PacketDistributor.sendToPlayer(p,new DivineStatus((int)Math.max(0,Math.min(first,second)-now),
                (int)Math.max(0,Math.max(first,second)-now),(int)Math.max(0,link-now),true));
    }

    public static void cast(ServerPlayer p,boolean dash) {
        var a=get(p.server);
        long now=p.server.overworld().getGameTime();
        if(!a.held(p) || DivineRules.sanctuary(p) || now<a.nextInput || a.flight!=null
                || p.isPassenger() || p.isSleeping() || p.isUsingItem()) return;
        if(dash) {
            if(now<a.link) return;
            a.link=now+900;
            a.flight=new Flight(p);
            p.stopFallFlying();
            a.flight.launch();
        } else {
            if(!a.charge(p.getUUID(),now)) return;
            var from=p.getEyePosition().add(0,-.18,0);
            a.saws.add(new Saw(p,from,p.getLookAngle()));
            sound(p,from,SoundEvents.PLAYER_ATTACK_SWEEP,.9f,.72f);
            sound(p,from,SoundEvents.WARDEN_ATTACK_IMPACT,.65f,1.42f);
            if(a.combo) {
                var block=p.pick(20,0,false);
                Vec3 pos=block.getType()==HitResult.Type.BLOCK?block.getLocation():p.position();
                a.bloom=new Bloom(p,p.serverLevel(),pos,now+160);
                DivineFx.send(p,SPORE,pos,pos);
                sound(p,pos,SoundEvents.WARDEN_SONIC_BOOM,.58f,1.28f);
            }
        }
        a.nextInput=now+3;
        a.setDirty();
        a.status(p,now);
    }

    boolean combo;
    boolean charge(UUID owner,long now) {
        if(first<=now) first=now+300;
        else if(second<=now) second=now+300;
        else return false;
        combo=owner.equals(shooter) && now-lastShot<=9;
        shooter=owner;
        lastShot=now;
        return true;
    }

    static Vec3 reflect(Vec3 v,Vec3 normal) {
        return v.subtract(normal.scale(2*v.dot(normal)));
    }

    static final class Saw {
        final ServerPlayer owner;
        final ServerLevel world;
        final Set<UUID> pierced=new HashSet<>();
        Vec3 at,dir;
        int age,bounces;
        Saw(ServerPlayer p,Vec3 start,Vec3 aim) {
            owner=p;world=p.serverLevel();at=start;dir=aim.normalize();
        }
        boolean advance() {
            if(++age>36 || !world.hasChunkAt(net.minecraft.core.BlockPos.containing(at))) return false;
            Vec3 end=at.add(dir.scale(1.65));
            var wall=world.clip(new ClipContext(at,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,owner));
            end=wall.getLocation();
            DivineFx.send(owner,SAW,at,end,age);
            for(var t:world.getEntitiesOfClass(LivingEntity.class,new AABB(at,end).inflate(1.15,.34,1.15),
                    e->enemy(owner,e))) {
                var box=t.getBoundingBox().inflate(1.05,.28,1.05);
                if(!box.contains(at) && box.clip(at,end).isEmpty()) continue;
                if(owner.level().clip(new ClipContext(at,t.getBoundingBox().getCenter(),ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,owner)).getType()!=HitResult.Type.MISS) continue;
                if(pierced.add(t.getUUID()) && strike(owner,t,false))
                    sound(owner,t.getBoundingBox().getCenter(),SoundEvents.PLAYER_ATTACK_CRIT,.8f,.8f);
            }
            at=end;
            if(wall.getType()==HitResult.Type.BLOCK) {
                sound(owner,at,SoundEvents.TRIDENT_HIT,.38f,1.5f-.12f*bounces);
                if(bounces>=3) return false;
                bounces++;
                Vec3 normal=Vec3.atLowerCornerOf(wall.getDirection().getNormal());
                dir=reflect(dir,normal);
                at=at.add(normal.scale(.04));
            }
            return true;
        }
    }

    private static final class Impact extends DamageSource {
        final float cap;
        final boolean echo;
        Impact(ServerPlayer p,float cap,boolean echo) {
            super(p.registryAccess().holderOrThrow(DamageTypes.PLAYER_ATTACK),p);
            this.cap=cap;
            this.echo=echo;
        }
    }

    static boolean strike(ServerPlayer p,LivingEntity t,boolean dash) {
        // Approximately six HP after 20 armor, 12 toughness and Protection IV on four pieces.
        return t.hurt(new Impact(p,dash?10:12,false),dash?35:37);
    }

    private static void velocity(ServerPlayer p,Vec3 v) {
        p.setDeltaMovement(v);
        p.hurtMarked=true;
        p.fallDistance=0;
    }

    static final class Flight {
        final ServerPlayer owner;
        final ServerLevel world;
        final Set<UUID> hits=new LinkedHashSet<>();
        int ticks,impacts,windup=14;
        Vec3 last;
        Flight(ServerPlayer p) { owner=p;world=p.serverLevel();last=p.position(); }
        void launch() {
            velocity(owner,new Vec3(0,1.65,0));
            DivineFx.send(owner,SPLASH,last,last);
            sound(owner,last,SoundEvents.BREEZE_JUMP,.9f,.75f);
            sound(owner,last,SoundEvents.TRIDENT_RIPTIDE_3.value(),.78f,1.2f);
        }

        boolean advance(Aratix state,long now) {
            var pos=owner.position();
            if(++ticks>115 || owner.isPassenger() || owner.isFallFlying() || pos.distanceToSqr(last)>36)
                return false;
            if(ticks%2==0) DivineFx.send(owner,RUSH,last,pos);
            Vec3 from=last.add(0,.85,0),to=pos.add(0,.85,0);
            last=pos;
            owner.fallDistance=0;
            if(windup>0) {
                // A low ceiling shortens the rise instead of cancelling the entire cast.
                if(owner.verticalCollision && !owner.onGround() && ticks>1) windup=1;
                if(impacts>0 && windup==7)
                    sound(owner,pos,SoundEvents.BREEZE_JUMP,.65f,1.45f);
                if(--windup>0) return true;
                sound(owner,pos,SoundEvents.PLAYER_ATTACK_SWEEP,.95f,.65f);
            } else {
                LivingEntity target=null;
                double nearest=Double.POSITIVE_INFINITY;
                // Sweep the actual travelled segment. Aiming through someone is not a hit.
                for(var t:world.getEntitiesOfClass(LivingEntity.class,new AABB(from,to).inflate(.8,1,.8),
                        e->enemy(owner,e))) {
                    var box=t.getBoundingBox().inflate(.55,.78,.55);
                    Vec3 hit=box.contains(from)?from:box.clip(from,to).orElse(null);
                    if(hit==null || !owner.hasLineOfSight(t)) continue;
                    double distance=hit.distanceToSqr(from);
                    if(distance<nearest) {nearest=distance;target=t;}
                }
                // Damage immunity or a blocked hit cannot spend a rebound.
                if(target!=null && strike(owner,target,true)) {
                    if(!owner.isAlive()) return false;
                    if(hits.add(target.getUUID()) && hits.size()>1)
                        sound(owner,pos,SoundEvents.WARDEN_HEARTBEAT,.85f,1.4f);
                    state.linkTargets(owner,hits,now);
                    DivineFx.send(owner,SPLASH,pos,pos);
                    sound(owner,pos,impacts==2 ? SoundEvents.MACE_SMASH_GROUND_HEAVY
                            : SoundEvents.MACE_SMASH_GROUND,1f,1.18f-.1f*impacts);
                    sound(owner,pos,SoundEvents.WARDEN_ATTACK_IMPACT,.84f,1.1f-.1f*impacts);
                    if(!rebound(to.subtract(from))) return false;
                    windup=10;
                    return true;
                }
                if(!owner.isAlive() || owner.horizontalCollision) {
                    sound(owner,pos,SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),.6f,.8f);
                    return false;
                }
            }
            var aim=owner.getLookAngle();
            // Skim the floor in the aimed direction. Only an enemy hit launches the caster.
            if(aim.y<0 && (owner.onGround() || !world.noCollision(owner,owner.getBoundingBox().move(0,-.08,0))))
                aim=Vec3.directionFromRotation(0,owner.getYRot());
            velocity(owner,aim.scale(1.65));
            return true;
        }

        boolean rebound(Vec3 incoming) {
            Vec3 back=incoming.multiply(1,0,1).normalize().scale(-.86);
            velocity(owner,back.add(0,1.2,0));
            // End steering only after applying the same upward impulse on the last strike.
            return ++impacts<3;
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post e) {
        var a=get(e.getServer());
        a.quest.afterVision(e.getServer());
        if(a.seal!=null) a.advance(e.getServer());
    }

    void advance(MinecraftServer server) {
        long now=server.overworld().getGameTime();
        saws.removeIf(s->!active(s.owner,s.world) || !s.advance());
        if(flight!=null && (!active(flight.owner,flight.world) || !flight.advance(this,now))) flight=null;
        bleeding.values().removeIf(end->now>=end);
        if(bloom!=null) {
            var b=bloom;
            if(now>=b.until || !active(b.owner,b.world)) {
                bloom=null;
                bleeding.clear();
            }
            else {
                long elapsed=160-(b.until-now);
                if(elapsed%21==6) {
                    sound(b.owner,b.point,SoundEvents.EVOKER_CAST_SPELL,.7f,1.55f);
                    sound(b.owner,b.point,SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),.42f,1.6f);
                }
                if(now%4==0) for(var t:b.world.getEntitiesOfClass(LivingEntity.class,AABB.ofSize(b.point,24,20,24),
                        x->enemy(b.owner,x))) {
                    var delta=t.position().subtract(b.point);
                    if(delta.horizontalDistanceSqr()<=144) bleeding.put(t.getUUID(),now+20);
                }
            }
        }
        if(bond!=null) {
            var v=bond;
            if(now>=v.until || !active(v.owner,v.world)) bond=null;
            else if(now%4==0) {
                Vec3 last=null;
                for(UUID id:v.targets) if(v.world.getEntity(id) instanceof LivingEntity t && enemy(v.owner,t)) {
                    var at=t.getBoundingBox().getCenter();
                    if(last!=null && last.distanceToSqr(at)<4096) DivineFx.send(v.owner,VEIN,last,at);
                    last=at;
                }
            }
        }
        for(UUID id:strength) {
            var p=server.getPlayerList().getPlayer(id);
            if(p==null || !held(p)) continue;
            var buff=p.getEffect(MobEffects.DAMAGE_BOOST);
            if(buff==null || buff.isInfiniteDuration() || buff.getAmplifier()>1) continue;
            int duration=buff.getAmplifier()==1?9600:19200;
            if(buff.getDuration()<duration)
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,duration,buff.getAmplifier(),
                        buff.isAmbient(),buff.isVisible(),buff.showIcon()));
        }
        strength.clear();
        if(now%10==0) for(var p:server.getPlayerList().getPlayers()) {
            // Upgrade an Oath 60 vault once, without refilling it or issuing a second seal.
            if(!keyIssued && vault!=null && carrying(p) && p.getInventory().getFreeSlot()>=0) {
                if(!p.getInventory().contains(this::key)) p.getInventory().add(CrimsonKey.make(seal));
                keyIssued=true;
                setDirty();
            }
            if(!held(p)) continue;
            status(p,now);
            if(now%100==0) for(var armor:p.getArmorSlots())
                if(armor.isDamaged()) armor.setDamageValue(armor.getDamageValue()-1);
        }
    }

    @SubscribeEvent public static void potion(MobEffectEvent.Added e) {
        if(e.getEntity() instanceof ServerPlayer p && e.getEffectInstance().is(MobEffects.DAMAGE_BOOST)
                && get(p.server).held(p)) get(p.server).strength.add(p.getUUID());
    }

    // Vanilla consumes the attack-strength timer before it asks for the crit multiplier.
    private final Set<UUID> charged=new HashSet<>();
    @SubscribeEvent public static void attack(net.neoforged.neoforge.event.entity.player.AttackEntityEvent e) {
        if(!(e.getEntity() instanceof ServerPlayer p)) return;
        var a=get(p.server);
        a.charged.remove(p.getUUID());
        if(a.matches(p.getOffhandItem()) && eligible(p) && p.getAttackStrengthScale(.5f)>.9f
                && e.getTarget() instanceof LivingEntity foe && enemy(p,foe)) a.charged.add(p.getUUID());
    }

    @SubscribeEvent public static void crit(CriticalHitEvent e) {
        if(e.getEntity() instanceof ServerPlayer p && get(p.server).charged.remove(p.getUUID())
                && get(p.server).matches(p.getOffhandItem()) && !e.isCriticalHit()
                && !(p.getMainHandItem().getItem() instanceof MaceItem)) {
            e.setCriticalHit(true);
            e.setDamageMultiplier(1.5f);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void damage(LivingDamageEvent.Pre e) {
        var t=e.getEntity();
        if(!(t.level() instanceof ServerLevel world) || e.getNewDamage()<=0) return;
        var a=get(world.getServer());
        if(a.seal==null || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        float amount=e.getNewDamage();
        if(e.getSource() instanceof Impact i) amount=i.echo?i.cap:Math.min(i.cap,amount);
        if(!(e.getSource() instanceof Impact i && i.echo) && a.bleeding.containsKey(t.getUUID())
                && a.bloom!=null && enemy(a.bloom.owner,t)) amount*=1.6f;
        if(t instanceof ServerPlayer p && a.held(p)) amount=Math.min(amount,13f);
        e.setNewDamage(amount);
    }

    @SubscribeEvent public static void share(LivingDamageEvent.Post e) {
        var t=e.getEntity();
        if(!(t.level() instanceof ServerLevel world) || e.getNewDamage()<=0
                || e.getSource() instanceof Impact i && i.echo || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var a=get(world.getServer());
        var v=a.bond;
        if(v==null || v.world!=world || !v.targets.contains(t.getUUID()) || !enemy(v.owner,t)
                || !a.active(v.owner,world)) return;
        float echo=e.getNewDamage()*.5f;
        for(UUID id:v.targets) if(world.getEntity(id) instanceof LivingEntity other && other!=t
                && enemy(v.owner,other) && t.distanceToSqr(other)<4096)
            other.hurt(new Impact(v.owner,echo,true),echo);
    }
}
