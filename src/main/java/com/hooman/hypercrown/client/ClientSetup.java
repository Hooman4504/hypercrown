package com.hooman.hypercrown.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.ability.Ability;
import com.hooman.hypercrown.gem.GemQuality;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

import java.util.List;

@EventBusSubscriber(modid = HypercrownMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private static final String CATEGORY = "key.categories.hypercrown";
    /**
     * The four move keys, shared by everything with moves (see ClientEvents.handleKeys): a worn Hypercrown's four (the
     * moves of the gem it is switched to, see CrownMoves), the Crown of Tactics' four ({@link #TACTICAL}, in order), and
     * an offhand gem's ability (move 1) and ultimate (move 4), which take those two from the Crown of Tactics while a gem
     * is held there. A worn Hypercrown seals offhand gems, so it never shares.
     */
    public static final KeyMapping MOVE_1 = key("move_1", GLFW.GLFW_KEY_Z);
    public static final KeyMapping MOVE_2 = key("move_2", GLFW.GLFW_KEY_X);
    public static final KeyMapping MOVE_3 = key("move_3", GLFW.GLFW_KEY_C);
    public static final KeyMapping MOVE_4 = key("move_4", GLFW.GLFW_KEY_V);
    /** Held, the scroll wheel switches the Hypercrown's gem (with the reorder key held too, it moves the gem in the crown's order). */
    public static final KeyMapping GEM_SWITCH = key("gem_switch", GLFW.GLFW_KEY_LEFT_ALT);
    /**
     * Held with the gem switch key, scrolling moves the active gem along the crown's order instead of switching. It is a
     * modifier, read straight off the keyboard (see {@link #held}), so it can share its key with sprint without either
     * taking the press from the other, and the controls screen doesn't mark the pair as a conflict.
     */
    public static final KeyMapping GEM_REORDER = new KeyMapping("key.hypercrown.gem_reorder", Modifier.CONTEXT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_CONTROL, CATEGORY);
    /** Turns the blades on the wearer's back between a ring and a pair of wings. */
    public static final KeyMapping BLADES = key("blades", GLFW.GLFW_KEY_UNKNOWN);
    public static final KeyMapping FORGE = key("forge", GLFW.GLFW_KEY_K);
    public static final KeyMapping DEVELOPER = key("developer", GLFW.GLFW_KEY_F8);
    /** Opens the manual at the page of the hovered item (in a screen) or the held item (in the world), like a "what is this" key. */
    public static final KeyMapping MANUAL_PAGE = new KeyMapping("key.hypercrown.manual_page", KeyConflictContext.UNIVERSAL,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, CATEGORY);
    /** Cycles what an enhanced gem in the offhand calls up: its aura, its stand, both, neither. U is free in vanilla and here. */
    public static final KeyMapping GEM_LOOK = key("gem_look", GLFW.GLFW_KEY_U);
    /** Opens the Crown Atelier: how the worn Hypercrown and its abilities look. */
    public static final KeyMapping ATELIER = key("atelier", GLFW.GLFW_KEY_O);
    /** Opens Crown Powers: the worn Hypercrown's passives (which are on) and its gems' moves (unlocking them). Unbound by
     *  default, since the free keys are few: the Crown Atelier has a button for it, and so does using a Crown Upgrader. */
    public static final KeyMapping CROWN_POWERS = key("crown_powers", GLFW.GLFW_KEY_UNKNOWN);
    /** Opens the ban board: what is banned, the votes open, and calling a vote. Unbound by default; /bans opens it too. */
    public static final KeyMapping BAN_BOARD = key("ban_board", GLFW.GLFW_KEY_UNKNOWN);
    public static final List<KeyMapping> MOVE_KEYS = List.of(MOVE_1, MOVE_2, MOVE_3, MOVE_4);
    /** The Crown of Tactics' moves, on move keys 1 to 4 in this order. */
    public static final List<Ability> TACTICAL = List.of(Ability.HYPERSTEP, Ability.HYPERBREAK, Ability.CROWN_GUARD, Ability.TACTICAL_AWARENESS);
    /** Which move keys an offhand gem's ability and ultimate are on. */
    public static final int GEM_ABILITY_SLOT = 0, GEM_ULTIMATE_SLOT = 3;

    /** In game only, and never in conflict with another key: it is only ever held alongside the gem switch key. */
    private static final class Modifier implements net.neoforged.neoforge.client.settings.IKeyConflictContext {
        static final Modifier CONTEXT = new Modifier();

        @Override
        public boolean isActive() {
            return KeyConflictContext.IN_GAME.isActive();
        }

        @Override
        public boolean conflicts(net.neoforged.neoforge.client.settings.IKeyConflictContext other) {
            return false;
        }
    }

    /** Whether a key is physically held down right now, whatever other key mappings share it. */
    public static boolean held(KeyMapping mapping) {
        if (mapping.isUnbound()) return false;
        InputConstants.Key key = mapping.getKey();
        long window = net.minecraft.client.Minecraft.getInstance().getWindow().getWindow();
        return key.getType() == InputConstants.Type.MOUSE ? GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS
                : InputConstants.isKeyDown(window, key.getValue());
    }

    private static KeyMapping key(String name, int glfw) {
        return new KeyMapping("key.hypercrown." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, glfw, CATEGORY);
    }

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent event) {
        List.of(MOVE_1, MOVE_2, MOVE_3, MOVE_4, GEM_SWITCH, GEM_REORDER, BLADES).forEach(event::register);
        event.register(FORGE);
        event.register(ATELIER);
        event.register(CROWN_POWERS);
        event.register(DEVELOPER);
        event.register(MANUAL_PAGE);
        event.register(GEM_LOOK);
        event.register(BAN_BOARD);
    }

    @SubscribeEvent
    public static void onMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModRegistries.CROWN_FORGE_MENU.get(), CrownForgeScreen::new);
        event.register(ModRegistries.CELESTIAL_FOCUSING_MENU.get(), CelestialFocusingScreen::new);
        event.register(ModRegistries.GEM_RELIQUARY_MENU.get(), GemReliquaryScreen::new);
        event.register(ModRegistries.ENDER_BUNDLE_MENU.get(), EnderBundleScreen::new);
    }

    @SubscribeEvent
    public static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model model,
                                             float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                                             float netHeadYaw, float headPitch) {
                if (slot == EquipmentSlot.HEAD && model instanceof HumanoidModel<?> humanoid) {
                    raisePartAlongHead(humanoid.head);
                    raisePartAlongHead(humanoid.hat);
                }
            }
        }, ModRegistries.TACTICAL_CROWN.get());
        // The Hypercrown's armor layer depends on its skin: the flat crown sits raised on the head, the netherite helmet
        // is an ordinary helmet (with its trim, if it has one), and the 3D skins draw nothing here (CrownRender draws the
        // crown's model instead). A trim shows only on the netherite helmet: dressed as a crown, it keeps it but hides it.
        event.registerItem(new IClientItemExtensions() {
            @Override
            public Model getGenericArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                if (slot == EquipmentSlot.HEAD && stack.has(net.minecraft.core.component.DataComponents.TRIM)
                        && com.hooman.hypercrown.crown.CrownStyle.of(stack).skinKind() != com.hooman.hypercrown.crown.CrownStyle.Skin.NETHERITE_HELMET) {
                    UNTRIMMED.inner = original;
                    return UNTRIMMED;
                }
                return original;
            }

            @Override
            public void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model model,
                                             float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                                             float netHeadYaw, float headPitch) {
                if (model instanceof Untrimmed untrimmed) model = untrimmed.inner;
                if (slot != EquipmentSlot.HEAD || !(model instanceof HumanoidModel<?> humanoid)) return;
                switch (com.hooman.hypercrown.crown.CrownStyle.of(stack).skinKind()) {
                    case GOLD_FLAT -> {
                        raisePartAlongHead(humanoid.head);
                        raisePartAlongHead(humanoid.hat);
                    }
                    case GOLD_3D, NETHERITE_3D -> {
                        // Only a player has the layer that draws the 3D crown; anything else keeps the flat one.
                        if (entity instanceof net.minecraft.world.entity.player.Player) {
                            humanoid.head.visible = false;
                            humanoid.hat.visible = false;
                        } else {
                            raisePartAlongHead(humanoid.head);
                            raisePartAlongHead(humanoid.hat);
                        }
                    }
                    case NETHERITE_HELMET -> { }
                }
            }
        }, ModRegistries.HYPERCROWN.get());
        // Guns are held in both hands: aimed while in use, at the ready otherwise (see GunPose).
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, net.minecraft.world.InteractionHand hand, ItemStack stack) {
                return com.hooman.hypercrown.client.gun.GunPose.POSE.getValue();
            }
        }, ModRegistries.CROWN_FORGED_WEAPONS.get(com.hooman.hypercrown.forge.CrownWeaponKind.DIAMONDBACK).get(),
                ModRegistries.CROWN_FORGED_WEAPONS.get(com.hooman.hypercrown.forge.CrownWeaponKind.EVENT_HORIZON).get());
        // The Helioscope is a spyglass: held in one hand, and put to the eye while in use or while its flare is out.
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, net.minecraft.world.InteractionHand hand, ItemStack stack) {
                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND && com.hooman.hypercrown.client.fx.FlareState.flaring(entity))
                    return HumanoidModel.ArmPose.SPYGLASS;
                return entity.isUsingItem() && entity.getUsedItemHand() == hand ? HumanoidModel.ArmPose.SPYGLASS : null;
            }
        }, ModRegistries.CROWN_FORGED_WEAPONS.get(com.hooman.hypercrown.forge.CrownWeaponKind.HELIOSCOPE).get());
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, net.minecraft.world.InteractionHand hand, ItemStack stack) {
                return hand == net.minecraft.world.InteractionHand.MAIN_HAND ? com.hooman.hypercrown.client.weapon.ReaperAnimation.REAP_POSE.getValue() : null;
            }

            @Override
            public boolean applyForgeHandTransform(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.player.LocalPlayer player, net.minecraft.world.entity.HumanoidArm arm,
                                                   ItemStack stack, float partial, float equip, float swing) {
                return com.hooman.hypercrown.client.weapon.ReaperAnimation.transformHand(pose, player, arm, partial, equip);
            }
        }, ModRegistries.CROWN_FORGED_WEAPONS.get(com.hooman.hypercrown.forge.CrownWeaponKind.VOID_REAPER).get());
        // Glaciate's ice spear, held out like a lance while right-click is held, and all three of its weapons drawn as ice.
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, net.minecraft.world.InteractionHand hand, ItemStack stack) {
                return com.hooman.hypercrown.client.weapon.IceSpearPose.braced(entity, stack)
                        ? com.hooman.hypercrown.client.weapon.IceSpearPose.BRACE.getValue() : null;
            }

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.hooman.hypercrown.client.weapon.IceWeaponRenderer.get();
            }
        }, ModRegistries.ICE_SPEAR.get());
        event.registerItem(new IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.hooman.hypercrown.client.weapon.IceWeaponRenderer.get();
            }
        }, ModRegistries.ICE_HAMMER.get(), ModRegistries.ICE_SHIELD.get(), ModRegistries.PERMAFROST_BOW.get());
    }

    /** The Void Reaper's model switches to its void form while it is sharpened, and the Hypercrown's follows its skin. */
    /** Glaciate's flat icons, which its weapons' code-drawn models fall back to (see IceWeaponRenderer). */
    @SubscribeEvent
    public static void onAdditionalModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
        for (com.hooman.hypercrown.ability.Glaciate.Form form : com.hooman.hypercrown.ability.Glaciate.Form.values())
            event.register(com.hooman.hypercrown.client.weapon.IceWeaponRenderer.icon(form));
        event.register(com.hooman.hypercrown.client.weapon.IceWeaponRenderer.BOW_ICON);
    }

    /** The pocket dimension's black sky (its dimension type names these effects). */
    @SubscribeEvent
    public static void onDimensionEffects(net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
        event.register(HypercrownMod.id("pocket"), new PocketSky());
    }

    @SubscribeEvent
    public static void onClientSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // All stages share the original generated sprite. Only the fracture layer changes.
            for (var gem : ModRegistries.CATASTROPHE_GEMS.values()) {
                net.minecraft.client.renderer.item.ItemProperties.register(gem.get(), HypercrownMod.id("fracture"),
                        (stack, level, entity, seed) -> GemQuality.broken(stack) ? 1f
                                : (GemQuality.PRISTINE.tier() - GemQuality.of(stack).tier()) * .25f);
            }
            net.minecraft.client.renderer.item.ItemProperties.register(
                    ModRegistries.CROWN_FORGED_WEAPONS.get(com.hooman.hypercrown.forge.CrownWeaponKind.VOID_REAPER).get(), HypercrownMod.id("sharpened"),
                    (stack, level, entity, seed) -> com.hooman.hypercrown.item.weapon.VoidReaperItem.sharpened(stack) ? 1 : 0);
            net.minecraft.client.renderer.item.ItemProperties.register(ModRegistries.ICE_SPEAR.get(), HypercrownMod.id("braced"),
                    (stack, level, entity, seed) -> com.hooman.hypercrown.client.weapon.IceSpearPose.braced(entity, stack) ? 1 : 0);
            // 0 is the model's own look (the 3D gold crown); see the overrides in models/item/hypercrown.json.
            net.minecraft.client.renderer.item.ItemProperties.register(ModRegistries.HYPERCROWN.get(), HypercrownMod.id("skin"),
                    (stack, level, entity, seed) -> switch (com.hooman.hypercrown.crown.CrownStyle.of(stack).skinKind()) {
                        case GOLD_3D -> 0;
                        case GOLD_FLAT -> 1;
                        case NETHERITE_3D -> 2;
                        case NETHERITE_HELMET -> 3;
                    });
        });
    }

    /** Every player model gets the layer that draws a worn Hypercrown's own parts (see CrownRender). */
    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onAddLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer)
                renderer.addLayer(new CrownRender.Layer(renderer));
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer)
                renderer.addLayer(new com.hooman.hypercrown.client.stand.GemStands.Layer(renderer));
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer)
                renderer.addLayer(new com.hooman.hypercrown.client.fx.HeldGems.Layer(renderer));
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer)
                renderer.addLayer(new com.hooman.hypercrown.client.stand.GemAuras.Layer(renderer));
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer) {
                renderer.addLayer(new CrownBlades.Layer(renderer));
                CrownBlades.replaceElytra(renderer, event.getEntityModels());
            }
        }
    }

    /**
     * An armor model drawn without its trim: the armor layer draws a trim by drawing the model again through the trim's
     * sprite, so that pass (and only that) is left out.
     */
    private static final class Untrimmed extends Model {
        HumanoidModel<?> inner;

        Untrimmed() {
            super(net.minecraft.client.renderer.RenderType::armorCutoutNoCull);
        }

        @Override
        public void renderToBuffer(com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, int light, int overlay, int color) {
            if (inner == null || buffer instanceof net.minecraft.client.renderer.SpriteCoordinateExpander) return;
            inner.renderToBuffer(pose, buffer, light, overlay, color);
        }
    }

    private static final Untrimmed UNTRIMMED = new Untrimmed();

    private static void raisePartAlongHead(ModelPart part) {
        float offset = -2.0F;
        float cosX = (float) Math.cos(part.xRot);
        float sinX = (float) Math.sin(part.xRot);
        float cosY = (float) Math.cos(part.yRot);
        float sinY = (float) Math.sin(part.yRot);
        float cosZ = (float) Math.cos(part.zRot);
        float sinZ = (float) Math.sin(part.zRot);

        float rotatedX = sinY * sinX * offset;
        float rotatedY = sinZ * rotatedX + cosZ * cosX * offset;
        float rotatedZ = cosY * sinX * offset;
        float adjustedX = cosZ * rotatedX - sinZ * cosX * offset;

        part.x += adjustedX;
        part.y += rotatedY;
        part.z += rotatedZ;
    }

    @SubscribeEvent
    public static void onGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(HypercrownMod.id("ability_hud"), CrownHud::render);
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.OVERLAY_MESSAGE, HypercrownMod.id("dialogue"), Dialogue::render);
        event.registerAboveAll(HypercrownMod.id("crown_intro"), CrownIntro::render);
        event.registerAboveAll(HypercrownMod.id("hyperwarp"), HyperwarpClient::render);
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR, HypercrownMod.id("gem_hud"), GemHud::render);
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CAMERA_OVERLAYS, HypercrownMod.id("shadowstalk"), ShadowstalkClient::render);
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR, HypercrownMod.id("weapon_hud"),
                com.hooman.hypercrown.client.weapon.WeaponHud::render);
        event.registerAbove(HypercrownMod.id("weapon_hud"), HypercrownMod.id("gun_crosshair"), com.hooman.hypercrown.client.gun.GunView::renderHud);
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR, HypercrownMod.id("hook_hold"), HookHoldHud::render);
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR, HypercrownMod.id("ruby_gauge"), RubyGaugeHud::render);
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR, HypercrownMod.id("thunder_hud"), ThunderHud::render);
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR, HypercrownMod.id("star_marker"), StarMarkerHud::render);
    }

    @SubscribeEvent
    public static void onEntityRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModRegistries.CROWN_PEDESTAL_ENTITY.get(), CrownPedestalRenderer::new);
        event.registerBlockEntityRenderer(ModRegistries.FORGING_ALTAR_ENTITY.get(), ForgingAltarRenderer::new);
        event.registerEntityRenderer(ModRegistries.THROWN_FROSTMAW.get(), context -> new com.hooman.hypercrown.client.weapon.HeldItemEntityRenderer<>(context,
                com.hooman.hypercrown.forge.CrownWeaponKind.FROSTMAW::outputStack));
        event.registerEntityRenderer(ModRegistries.MISSILE.get(), context -> new com.hooman.hypercrown.client.weapon.HeldItemEntityRenderer<>(context,
                () -> new ItemStack(ModRegistries.SINGULARITY_MISSILE.get()), 24f));
        event.registerEntityRenderer(ModRegistries.HORIZON_PEARL.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(ModRegistries.FROST_ARROW.get(), com.hooman.hypercrown.client.weapon.FrostArrowRenderer::new);
        // Star Wheel's star is drawn with the gem effects (client.fx.StarWheelFx), which shader packs don't paint over.
        event.registerEntityRenderer(ModRegistries.STAR_WHEEL.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
    }
}
