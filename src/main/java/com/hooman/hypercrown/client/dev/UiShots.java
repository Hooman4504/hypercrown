package com.hooman.hypercrown.client.dev;

import com.hooman.hypercrown.HypercrownMod;
import com.hooman.hypercrown.client.CrownManualScreen;
import com.hooman.hypercrown.client.DeveloperToolClient;
import com.hooman.hypercrown.client.StarterGemScreen;
import com.hooman.hypercrown.forge.CrownWeaponKind;
import com.hooman.hypercrown.gem.CatastropheGem;
import com.hooman.hypercrown.gem.StarterGems;
import com.hooman.hypercrown.item.CrownOwner;
import com.hooman.hypercrown.registry.ModRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A development tool: started with {@code -Dhypercrown.uiShots=2,3,4} (the {@code uiShots} run), it makes a flat test
 * world, then opens each of the mod's screens and HUDs at each listed GUI scale and saves a screenshot of it to
 * {@code screenshots/uishot_*.png}, then quits. It exists so that layouts can be checked at every GUI scale without
 * playing. Does nothing in a normal game.
 */
@EventBusSubscriber(modid = HypercrownMod.MODID, value = Dist.CLIENT)
public final class UiShots {
    private UiShots() {}

    private static final String SCALES = System.getProperty("hypercrown.uiShots");
    private static final List<Step> STEPS = new ArrayList<>();
    private static int stage, wait;
    private static boolean worldMade;

    private record Step(String name, Consumer<Minecraft> setup, int ticks, boolean shoot) {}

    /** A screenshot named {@code uishot_<name>.png}, taken {@code ticks} after {@code setup} runs. */
    public static void step(String name, Consumer<Minecraft> setup, int ticks) { STEPS.add(new Step(name, setup, ticks, true)); }
    /** Something done between screenshots, then {@code ticks} waited. */
    public static void act(Consumer<Minecraft> setup, int ticks) { STEPS.add(new Step(null, setup, ticks, false)); }

    /** Sections other mods add (Winter SMP's "winter"), run when {@code hypercrown.uiShotsOnly} names them. */
    private static final java.util.Map<String, Runnable> SECTIONS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void addSection(String only, Runnable plan) {
        SECTIONS.put(only, plan);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (SCALES == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (!worldMade) {
            if (mc.screen instanceof TitleScreen) {
                worldMade = true;
                mc.options.pauseOnLostFocus = false; // the window may not have focus while this runs
                createWorld(mc);
            }
            return;
        }
        if (mc.level == null || mc.player == null) return;
        if (STEPS.isEmpty() && stage == 0) plan();
        if (wait > 0) { wait--; return; }
        if (stage > 0) {
            Step done = STEPS.get(stage - 1);
            if (done.shoot()) Screenshot.grab(mc.gameDirectory, "uishot_" + done.name() + ".png", mc.getMainRenderTarget(), message -> {});
        }
        if (stage >= STEPS.size()) {
            HypercrownMod.LOGGER.info("Hypercrown UI shots done: {} screenshots", STEPS.stream().filter(Step::shoot).count());
            mc.stop();
            return;
        }
        Step next = STEPS.get(stage++);
        next.setup().accept(mc);
        wait = next.ticks();
    }

    private static void createWorld(Minecraft mc) {
        LevelSettings settings = new LevelSettings("uishots_" + System.currentTimeMillis(), GameType.SURVIVAL, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        String seed = System.getProperty("hypercrown.uiShotsSeed"); // Real land, for what is built on it.
        mc.createWorldOpenFlows().createFreshLevel(settings.levelName(), settings, new WorldOptions(seed == null ? 1983L : Long.parseLong(seed), seed != null, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(seed == null ? WorldPresets.FLAT : WorldPresets.NORMAL).value().createWorldDimensions(), mc.screen);
    }

    /** Runs on the integrated server, with the shooting player. */
    public static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) action.accept(player);
        });
    }

    private static void scale(Minecraft mc, int scale) {
        mc.options.guiScale().set(scale);
        mc.resizeDisplay();
    }

    /**
     * The player's inventory with the tooltip of one item shown as if the mouse were over its slot (the window may not
     * have the mouse, so a real hover can't be relied on). Same tooltip code as the game uses.
     */
    private static final class TooltipPreview extends InventoryScreen {
        private final ItemStack stack;
        private final int slotX, slotY;

        TooltipPreview(ItemStack stack, int slotX, int slotY) {
            super(Minecraft.getInstance().player);
            this.stack = stack;
            this.slotX = slotX;
            this.slotY = slotY;
        }

        @Override
        public void render(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.render(g, -100, -100, partial);
            g.renderTooltip(font, stack, getGuiLeft() + slotX, getGuiTop() + slotY);
        }
    }

    /** Gives the worn crown a look, as the atelier would. */
    private static void style(Minecraft mc, com.hooman.hypercrown.crown.CrownStyle style) {
        server(mc, player -> com.hooman.hypercrown.network.CrownStylePayload.apply(player, style));
    }

    private static void ability(Minecraft mc, com.hooman.hypercrown.ability.Ability ability) {
        server(mc, player -> {
            var data = com.hooman.hypercrown.ability.CrownHelper.data(player);
            for (com.hooman.hypercrown.ability.Ability each : com.hooman.hypercrown.ability.Ability.values()) data.startCooldown(each, 0, 0);
            var gem = com.hooman.hypercrown.crown.CrownGems.source(ability);
            if (gem != null) com.hooman.hypercrown.crown.CrownGems.select(com.hooman.hypercrown.ability.CrownHelper.wornCrown(player), gem);
            if (ability == com.hooman.hypercrown.ability.Ability.ENERGY_BEAM) {
                data.beamChargeStart = player.getServer().overworld().getGameTime() - 40;
                com.hooman.hypercrown.ability.ActiveAbilities.handle(player, ability, false, true);
            } else if (ability == com.hooman.hypercrown.ability.Ability.BACKBLAST) { // charged: a full charge, let go
                com.hooman.hypercrown.ability.ActiveAbilities.handle(player, ability, false, false);
                com.hooman.hypercrown.ability.RubyMoves.startCharge(player, com.hooman.hypercrown.ability.CrownHelper.serverTime(player)
                    - com.hooman.hypercrown.ability.RubyMoves.BACKBLAST_CHARGE_TICKS);
                com.hooman.hypercrown.ability.ActiveAbilities.handle(player, ability, false, true);
            } else com.hooman.hypercrown.ability.ActiveAbilities.handle(player, ability, false, false);
        });
    }

    /**
     * The crown as others see it, and its abilities, in the world: each skin with a halo and aura, then every ability
     * that has something to hit, caught a few ticks after it fires. At GUI scale 2 with the HUD on.
     */
    /**
     * Each stand behind its holder: from the front and behind while idle (and from behind at night), while sprinting, then acting out its ability
     * (twice, early and late) and its ultimate (as it gathers, and as it lets go).
     */
    private static void stands(List<String> only) {
        // Stands only (they are off by default; auras are on).
        act(mc -> com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(false, true), 2);
        for (CatastropheGem gem : CatastropheGem.values()) {
            if (only != null && !only.contains(gem.id())) continue;
            String n = "stand_" + gem.id() + "_";
            act(mc -> {
                mc.setScreen(null);
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                server(mc, player -> {
                    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(gem).get()));
                    // Away from the pigs, so nothing stands between the camera and the stand.
                    player.connection.teleport(player.getX() + 40, player.getY(), player.getZ() - 40, 200, 10);
                });
            }, 40);
            step(n + "front", mc -> {}, 5);
            act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 5);
            step(n + "back", mc -> {}, 5);
            // At night: lit by the world as the player is, not glowing on its own (but for its glowing parts).
            act(mc -> server(mc, player -> player.serverLevel().setDayTime(18000)), 15);
            step(n + "night", mc -> {}, 5);
            act(mc -> server(mc, player -> player.serverLevel().setDayTime(6000)), 15);
            // Sprinting away from the camera: the stand trails behind and leans after its holder.
            step(n + "moving", mc -> {
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }, 14);
            act(mc -> {
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            }, 30);
            step(n + "ability", mc -> com.hooman.hypercrown.client.stand.GemStands.preview(mc.player.getId(),
                    com.hooman.hypercrown.network.StandActionPayload.ABILITY, 18), 8);
            step(n + "ability_late", mc -> {}, 4);
            act(mc -> {}, 16);
            // As long as the server would send, caught as it gathers and as it lets go.
            int[] at = ultimateShots(gem);
            step(n + "ultimate_gather", mc -> com.hooman.hypercrown.client.stand.GemStands.preview(mc.player.getId(),
                    com.hooman.hypercrown.network.StandActionPayload.ULTIMATE,
                    com.hooman.hypercrown.network.StandActionPayload.ultimateTicks(gem)), at[0]);
            step(n + "ultimate", mc -> {}, at[1] - at[0]);
            act(mc -> com.hooman.hypercrown.client.stand.GemStands.preview(mc.player.getId(), 0, 1), 20);
        }
        // A gem in each hand (the second hotbar slot holds one): each glows in its own hand.
        act(mc -> mc.player.getInventory().selected = 1, 10);
        step("held_gems_both", mc -> {}, 5);
        act(mc -> mc.player.getInventory().selected = 0, 5);
        act(mc -> server(mc, player -> player.setItemInHand(InteractionHand.OFF_HAND, CatastropheGem.FROST_TOPAZ.stack())), 5);
        act(mc -> com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false), 2);
    }

    /**
     * Each gem's aura about its holder: from the front and behind while idle, while sprinting, a moment later (so the
     * Thunder Diamond's afterimages have more chances to show), then as its ability and its ultimate play.
     */
    private static void auras(List<String> only) {
        act(mc -> com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false), 2);
        for (CatastropheGem gem : CatastropheGem.values()) {
            if (only != null && !only.contains(gem.id())) continue;
            String n = "aura_" + gem.id() + "_";
            act(mc -> {
                mc.setScreen(null);
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                server(mc, player -> {
                    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(gem).get()));
                    player.connection.teleport(player.getX() + 40, player.getY(), player.getZ() - 40, 200, 10);
                });
            }, 40);
            step(n + "front", mc -> {}, 5);
            step(n + "front_later", mc -> {}, 17);
            // The Thunder Diamond's afterimages come now and then: a few more chances to catch some.
            if (gem == CatastropheGem.THUNDER_DIAMOND)
                for (int k = 1; k <= 3; k++) step(n + "idle" + k, mc -> {}, 12);
            act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 5);
            step(n + "back", mc -> {}, 5);
            // In armor and a cape's place: nothing of the aura should be hidden inside them.
            step(n + "back_armor", mc -> server(mc, player -> {
                player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE));
            }), 8);
            act(mc -> server(mc, player -> {
                player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            }), 3);
            // Crouching, then flying a little and well above the ground: what lies on the ground stays on it, never in it,
            // and fades away as they leave it.
            act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 3);
            step(n + "crouch", mc -> mc.options.keyShift.setDown(true), 10);
            act(mc -> {
                mc.options.keyShift.setDown(false);
                server(mc, player -> {
                    player.getAbilities().mayfly = true;
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.connection.teleport(player.getX(), player.getY() + 1.2, player.getZ(), player.getYRot(), -30); // looking up: the camera in front looks down
                });
            }, 12);
            step(n + "air", mc -> {}, 3);
            step(n + "high", mc -> server(mc, player ->
                    player.connection.teleport(player.getX(), player.getY() + 3.5, player.getZ(), player.getYRot(), -30)), 12);
            act(mc -> server(mc, player -> {
                player.getAbilities().flying = false;
                player.getAbilities().mayfly = false;
                player.onUpdateAbilities();
                player.connection.teleport(player.getX(), player.getY() - 4.7, player.getZ(), player.getYRot(), 10);
            }), 15);
            // Moving sideways and jumping: the Celestial Sapphire's comet tail is left along the way they came.
            if (gem == CatastropheGem.CELESTIAL_SAPPHIRE) {
                act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 3);
                step(n + "strafe", mc -> mc.options.keyLeft.setDown(true), 12);
                step(n + "strafe_jump", mc -> mc.options.keyJump.setDown(true), 6);
                act(mc -> {
                    mc.options.keyLeft.setDown(false);
                    mc.options.keyJump.setDown(false);
                }, 15);
                step(n + "turn_run", mc -> {
                    mc.options.keyUp.setDown(true);
                    mc.options.keySprint.setDown(true);
                }, 14);
                step(n + "turn", mc -> mc.player.setYRot(mc.player.getYRot() + 70), 3);
                act(mc -> {
                    mc.options.keyUp.setDown(false);
                    mc.options.keySprint.setDown(false);
                }, 15);
            }
            // At night, where its light counts most (and must not swallow its holder).
            act(mc -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                server(mc, player -> player.serverLevel().setDayTime(18000));
            }, 15);
            step(n + "night", mc -> {}, 5);
            act(mc -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                server(mc, player -> player.serverLevel().setDayTime(6000));
            }, 15);
            step(n + "moving", mc -> {
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }, 14);
            act(mc -> {
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            }, 30);
            step(n + "ability", mc -> com.hooman.hypercrown.client.stand.GemStands.preview(mc.player.getId(),
                    com.hooman.hypercrown.network.StandActionPayload.ABILITY, 18), 8);
            act(mc -> {}, 20);
            int[] at = ultimateShots(gem);
            step(n + "ultimate", mc -> com.hooman.hypercrown.client.stand.GemStands.preview(mc.player.getId(),
                    com.hooman.hypercrown.network.StandActionPayload.ULTIMATE,
                    com.hooman.hypercrown.network.StandActionPayload.ultimateTicks(gem)), at[1]);
            act(mc -> com.hooman.hypercrown.client.stand.GemStands.preview(mc.player.getId(), 0, 1), 20);
        }
        act(mc -> server(mc, player -> player.setItemInHand(InteractionHand.OFF_HAND, CatastropheGem.FROST_TOPAZ.stack())), 5);
    }

    /** When to catch each stand's ultimate, in ticks after it starts: as it gathers, and as it lets go. */
    private static int[] ultimateShots(CatastropheGem gem) {
        return switch (gem) {
            case CELESTIAL_SAPPHIRE -> new int[]{40, 61};
            case APOCALYPTIC_RUBY -> new int[]{30, 143};
            case VOID_EMERALD -> new int[]{16, 26};
            case THUNDER_DIAMOND -> new int[]{18, 21};
            case FROST_TOPAZ -> new int[]{28, 45};
            case SOLAR_OPAL -> new int[]{31, 42};
            case SHADOW_AMETHYST -> new int[]{50, 65};
            case TECTONIC_JADE -> new int[]{15, 22};
            case WIND_SAPPHIRE -> new int[]{21, 46};
            case TIME_QUARTZ -> new int[]{12, 28};
        };
    }

    /** An omen's title and bar, a fallen star in the world with its bar, and the new manual pages and tooltips. At GUI scale 2. */
    private static void omensAndRelics() {
        act(mc -> {
            mc.setScreen(null);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 5);
                com.hooman.hypercrown.omen.Omens.place(player.serverLevel(), player.position().add(1.5, 1.4, 9),
                        com.hooman.hypercrown.relic.Artifacts.stack(com.hooman.hypercrown.relic.Artifact.POCKET_THUNDERSTORM));
                com.hooman.hypercrown.omen.Omens.start(player.getServer(), com.hooman.hypercrown.omen.Omen.GOLDEN_HOUR);
            });
        }, 12);
        step("world_omen_title", mc -> {}, 10);
        step("world_fallen_star", mc -> {}, 90);
        step("manual_soul_shard", mc -> CrownManualScreen.openFor(com.hooman.hypercrown.soul.SoulShardItem.of(
                new CrownOwner(java.util.UUID.randomUUID(), "Notch"), 3), null), 10);
        step("manual_omens", mc -> {
            CrownManualScreen.openFor(new ItemStack(ModRegistries.SOUL_SHARD.get()), null);
            if (mc.screen != null) mc.screen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
        }, 10);
        step("manual_artifacts", mc -> CrownManualScreen.openFor(com.hooman.hypercrown.relic.Artifacts.stack(com.hooman.hypercrown.relic.Artifact.CHAOS_DICE), null), 10);
        step("manual_regalia", mc -> CrownManualScreen.openFor(new ItemStack(ModRegistries.REGALIA.get(com.hooman.hypercrown.relic.RegaliaItem.Piece.SABATONS).get()), null), 10);
        step("tooltip_soul_shard", mc -> mc.setScreen(new TooltipPreview(com.hooman.hypercrown.soul.SoulShardItem.of(
                new CrownOwner(java.util.UUID.randomUUID(), "Notch"), 3), 77 + 8, 62 + 8)), 10);
        step("tooltip_artifact", mc -> mc.setScreen(new TooltipPreview(com.hooman.hypercrown.relic.Artifacts.stack(
                com.hooman.hypercrown.relic.Artifact.RUBBER_CHICKEN_OF_DESTINY), 77 + 8, 62 + 8)), 10);
        step("tooltip_regalia", mc -> mc.setScreen(new TooltipPreview(com.hooman.hypercrown.relic.RegaliaItem.create(
                com.hooman.hypercrown.relic.RegaliaItem.Piece.SABATONS, mc.level.registryAccess(), true), 77 + 8, 62 + 8)), 10);
        act(mc -> { mc.setScreen(null); server(mc, player -> com.hooman.hypercrown.omen.Omens.end(player.getServer())); }, 10);
    }

    /** A Regalia piece with a trim, as a smithing table makes it. */
    private static ItemStack trimmed(net.minecraft.core.RegistryAccess access, com.hooman.hypercrown.relic.RegaliaItem.Piece piece, boolean broken,
                                     net.minecraft.resources.ResourceKey<net.minecraft.world.item.armortrim.TrimPattern> pattern,
                                     net.minecraft.resources.ResourceKey<net.minecraft.world.item.armortrim.TrimMaterial> material) {
        ItemStack stack = com.hooman.hypercrown.relic.RegaliaItem.create(piece, access, broken);
        stack.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.armortrim.ArmorTrim(
                access.registryOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL).getHolderOrThrow(material),
                access.registryOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN).getHolderOrThrow(pattern)));
        return stack;
    }

    /** A piece of armor with a trim and, if {@code glow} isn't null, a neon glow. */
    private static ItemStack neon(net.minecraft.core.RegistryAccess access, net.minecraft.world.item.Item item,
                                  net.minecraft.resources.ResourceKey<net.minecraft.world.item.armortrim.TrimPattern> pattern,
                                  net.minecraft.resources.ResourceKey<net.minecraft.world.item.armortrim.TrimMaterial> material,
                                  com.hooman.hypercrown.trim.TrimGlow glow) {
        ItemStack stack = new ItemStack(item);
        stack.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.armortrim.ArmorTrim(
                access.registryOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL).getHolderOrThrow(material),
                access.registryOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN).getHolderOrThrow(pattern)));
        if (glow != null) stack.set(ModRegistries.TRIM_GLOW.get(), glow);
        return stack;
    }

    /** Dresses the player in iron armor with this trim and glow. */
    private static void wearNeon(Minecraft mc, net.minecraft.resources.ResourceKey<net.minecraft.world.item.armortrim.TrimMaterial> material,
                                 com.hooman.hypercrown.trim.TrimGlow glow) {
        server(mc, player -> {
            var access = player.registryAccess();
            var pattern = net.minecraft.world.item.armortrim.TrimPatterns.SILENCE;
            player.setItemSlot(EquipmentSlot.HEAD, neon(access, net.minecraft.world.item.Items.IRON_HELMET, net.minecraft.world.item.armortrim.TrimPatterns.EYE, material, glow));
            player.setItemSlot(EquipmentSlot.CHEST, neon(access, net.minecraft.world.item.Items.IRON_CHESTPLATE, pattern, material, glow));
            player.setItemSlot(EquipmentSlot.LEGS, neon(access, net.minecraft.world.item.Items.IRON_LEGGINGS, pattern, material, glow));
            player.setItemSlot(EquipmentSlot.FEET, neon(access, net.minecraft.world.item.Items.IRON_BOOTS, pattern, material, glow));
        });
    }

    /** See the neon_trims mode. At GUI scale 2. */
    private static void neonTrimShots() {
        var diamond = net.minecraft.world.item.armortrim.TrimMaterials.DIAMOND;
        var prismatic = com.hooman.hypercrown.trim.TrimGlow.PRISMATIC;
        act(mc -> {
            mc.setScreen(null);
            scale(mc, 2);
            server(mc, player -> {
                player.serverLevel().setDayTime(18000);
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 10);
            });
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        }, 20);
        act(mc -> wearNeon(mc, diamond, null), 20);
        step("neon_plain", mc -> {}, 5);
        act(mc -> wearNeon(mc, diamond, com.hooman.hypercrown.trim.TrimGlow.STEADY), 20);
        step("neon_steady", mc -> {}, 5);
        act(mc -> wearNeon(mc, net.minecraft.world.item.armortrim.TrimMaterials.REDSTONE, com.hooman.hypercrown.trim.TrimGlow.PULSE), 20);
        step("neon_pulse_a", mc -> {}, 20);
        step("neon_pulse_b", mc -> {}, 5);
        act(mc -> wearNeon(mc, net.minecraft.world.item.armortrim.TrimMaterials.EMERALD, com.hooman.hypercrown.trim.TrimGlow.WAVE), 20);
        step("neon_wave_a", mc -> {}, 10);
        step("neon_wave_b", mc -> {}, 10);
        step("neon_wave_c", mc -> {}, 5);
        act(mc -> wearNeon(mc, prismatic, com.hooman.hypercrown.trim.TrimGlow.STEADY), 20);
        step("neon_prismatic_a", mc -> {}, 30);
        step("neon_prismatic_b", mc -> {}, 5);
        act(mc -> wearNeon(mc, prismatic, com.hooman.hypercrown.trim.TrimGlow.WAVE), 20);
        step("neon_prismatic_wave", mc -> {}, 5);
        act(mc -> server(mc, player -> player.serverLevel().setDayTime(6000)), 20);
        act(mc -> wearNeon(mc, prismatic, null), 20);
        step("neon_prismatic_day", mc -> {}, 5);
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                var access = player.registryAccess();
                player.getInventory().setItem(0, neon(access, net.minecraft.world.item.Items.DIAMOND_CHESTPLATE, net.minecraft.world.item.armortrim.TrimPatterns.SILENCE, prismatic, null));
                player.getInventory().setItem(1, neon(access, net.minecraft.world.item.Items.NETHERITE_HELMET, net.minecraft.world.item.armortrim.TrimPatterns.EYE, prismatic, null));
                player.getInventory().setItem(2, new ItemStack(ModRegistries.PRISMATIC_SHARD.get()));
                player.getInventory().setItem(4, neon(access, net.minecraft.world.item.Items.IRON_CHESTPLATE, net.minecraft.world.item.armortrim.TrimPatterns.SILENCE,
                        net.minecraft.world.item.armortrim.TrimMaterials.AMETHYST, null)); // amethyst must keep its own icon
                player.getInventory().setItem(3, neon(access, net.minecraft.world.item.Items.IRON_LEGGINGS, net.minecraft.world.item.armortrim.TrimPatterns.RIB,
                        net.minecraft.world.item.armortrim.TrimMaterials.GOLD, com.hooman.hypercrown.trim.TrimGlow.FLICKER));
            });
        }, 20);
        step("neon_inventory", mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)), 10);
        step("neon_tooltip", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(3), 8 + 3 * 18 + 8, 142 + 8)), 10);
        step("neon_tooltip_prismatic", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(0), 8 + 8, 142 + 8)), 10);
        act(mc -> mc.setScreen(null), 5);
    }

    private static ItemStack neonNamed(net.minecraft.world.item.Item item, @org.jetbrains.annotations.Nullable String name, com.hooman.hypercrown.name.NameStyle style) {
        ItemStack stack = new ItemStack(item);
        if (name != null) stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(name));
        stack.set(ModRegistries.NAME_STYLE.get(), style);
        return stack;
    }

    /** See the rainbow_names mode: neon names above the hotbar, in tooltips, at the anvil, over a dropped item and a framed one. */
    private static void rainbowNameShots() {
        var rainbow = com.hooman.hypercrown.name.NameStyle.RAINBOW;
        var blue = new com.hooman.hypercrown.name.NameStyle(com.hooman.hypercrown.name.NameStyle.neon(net.minecraft.world.item.DyeColor.LIGHT_BLUE));
        var lime = new com.hooman.hypercrown.name.NameStyle(com.hooman.hypercrown.name.NameStyle.neon(net.minecraft.world.item.DyeColor.LIME));
        act(mc -> {
            mc.setScreen(null);
            scale(mc, 2);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                player.serverLevel().setDayTime(18000);
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 0);
                var inv = player.getInventory();
                inv.setItem(2, neonNamed(net.minecraft.world.item.Items.NETHERITE_SWORD, "Starfall", rainbow));
                inv.setItem(3, neonNamed(net.minecraft.world.item.Items.DIAMOND_AXE, "Frostbite", blue));
                inv.setItem(4, neonNamed(net.minecraft.world.item.Items.BOW, null, rainbow));
                inv.setItem(5, neonNamed(net.minecraft.world.item.Items.MACE, "Hypercrown", rainbow));
            });
        }, 20);
        act(mc -> mc.player.getInventory().selected = 2, 4);
        step("rainbow_hotbar_a", mc -> {}, 6);
        step("rainbow_hotbar_b", mc -> {}, 4);
        act(mc -> mc.player.getInventory().selected = 3, 4);
        step("rainbow_hotbar_dye", mc -> {}, 6);
        act(mc -> mc.player.getInventory().selected = 5, 4);
        step("rainbow_hotbar_long", mc -> {}, 6);
        act(mc -> mc.player.getInventory().selected = 0, 40);
        step("rainbow_tooltip", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(2), 8 + 2 * 18 + 8, 142 + 8)), 10);
        step("rainbow_tooltip_dye", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(3), 8 + 3 * 18 + 8, 142 + 8)), 10);
        step("rainbow_tooltip_unnamed", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(4), 8 + 4 * 18 + 8, 142 + 8)), 10);
        // The anvil: a sword, a shard, a new name.
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                var level = player.serverLevel();
                net.minecraft.core.BlockPos at = player.blockPosition().south(3);
                level.setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.ANVIL.defaultBlockState());
                player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, user) -> new net.minecraft.world.inventory.AnvilMenu(id, inventory,
                        net.minecraft.world.inventory.ContainerLevelAccess.create(level, at)), net.minecraft.network.chat.Component.translatable("container.repair")));
                if (player.containerMenu instanceof net.minecraft.world.inventory.AnvilMenu menu) {
                    menu.getSlot(0).set(new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                    menu.getSlot(1).set(new ItemStack(ModRegistries.PRISMATIC_SHARD.get()));
                    menu.setItemName("Comet");
                }
            });
        }, 20);
        step("rainbow_anvil", mc -> {}, 5);
        // In the world: a dropped sword ahead, and a framed axe on a wall beyond, looked at.
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                var level = player.serverLevel();
                net.minecraft.core.BlockPos feet = player.blockPosition();
                level.setBlockAndUpdate(feet.north(3), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(feet.south(3), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                net.minecraft.core.BlockPos wall = feet.above().north(3);
                level.setBlockAndUpdate(wall, net.minecraft.world.level.block.Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                var frame = new net.minecraft.world.entity.decoration.ItemFrame(level, wall.south(), net.minecraft.core.Direction.SOUTH);
                frame.setItem(neonNamed(net.minecraft.world.item.Items.DIAMOND_AXE, "Frostbite", blue), false);
                level.addFreshEntity(frame);
                var dropped = new net.minecraft.world.entity.item.ItemEntity(level, player.getX() + 1.2, player.getY(), player.getZ() - 2.3,
                        neonNamed(net.minecraft.world.item.Items.NETHERITE_SWORD, "Starfall", rainbow));
                dropped.setNeverPickUp();
                dropped.setUnlimitedLifetime();
                dropped.setDeltaMovement(0, 0, 0);
                level.addFreshEntity(dropped);
                var dropped2 = new net.minecraft.world.entity.item.ItemEntity(level, player.getX() - 1.2, player.getY(), player.getZ() - 2.5,
                        neonNamed(net.minecraft.world.item.Items.EMERALD, "Lucky", lime));
                dropped2.setNeverPickUp();
                dropped2.setUnlimitedLifetime();
                dropped2.setDeltaMovement(0, 0, 0);
                level.addFreshEntity(dropped2);
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 2);
            });
        }, 30);
        step("rainbow_world_a", mc -> {}, 6);
        step("rainbow_world_b", mc -> {}, 5);
    }

    /** See the neon_moving mode: glowing trims while walking, a frame every few ticks, to catch the glow flickering. */
    private static void neonMovingShots() {
        act(mc -> {
            mc.setScreen(null);
            scale(mc, 2);
            server(mc, player -> {
                player.serverLevel().setDayTime(18000);
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 10);
            });
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        }, 20);
        act(mc -> wearNeon(mc, net.minecraft.world.item.armortrim.TrimMaterials.DIAMOND, com.hooman.hypercrown.trim.TrimGlow.STEADY), 20);
        act(mc -> mc.options.keyUp.setDown(true), 10);
        for (int i = 0; i < 6; i++) step("neon_moving_" + i, mc -> {}, 3);
        act(mc -> mc.options.keyUp.setDown(false), 5);
    }

    /** See the regalia_trim mode. At GUI scale 2. */
    private static void regaliaTrimShots() {
        act(mc -> {
            mc.setScreen(null);
            scale(mc, 2);
            server(mc, player -> {
                var access = player.registryAccess();
                var gold = net.minecraft.world.item.armortrim.TrimMaterials.GOLD;
                var silence = net.minecraft.world.item.armortrim.TrimPatterns.SILENCE;
                player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                for (com.hooman.hypercrown.relic.RegaliaItem.Piece piece : com.hooman.hypercrown.relic.RegaliaItem.Piece.values())
                    player.setItemSlot(piece.type.getSlot(), trimmed(access, piece, false, silence, gold));
                player.getInventory().setItem(0, trimmed(access, com.hooman.hypercrown.relic.RegaliaItem.Piece.VISOR, true,
                        net.minecraft.world.item.armortrim.TrimPatterns.EYE, net.minecraft.world.item.armortrim.TrimMaterials.AMETHYST));
                player.getInventory().setItem(1, trimmed(access, com.hooman.hypercrown.relic.RegaliaItem.Piece.BREASTPLATE, true,
                        net.minecraft.world.item.armortrim.TrimPatterns.WARD, net.minecraft.world.item.armortrim.TrimMaterials.DIAMOND));
                player.getInventory().setItem(2, trimmed(access, com.hooman.hypercrown.relic.RegaliaItem.Piece.GREAVES, true,
                        net.minecraft.world.item.armortrim.TrimPatterns.RIB, net.minecraft.world.item.armortrim.TrimMaterials.REDSTONE));
                player.getInventory().setItem(3, trimmed(access, com.hooman.hypercrown.relic.RegaliaItem.Piece.SABATONS, true,
                        net.minecraft.world.item.armortrim.TrimPatterns.SNOUT, net.minecraft.world.item.armortrim.TrimMaterials.NETHERITE));
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 10);
            });
        }, 30);
        step("regalia_trim_worn", mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 20);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 5);
        step("regalia_trim_inventory", mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)), 10);
        step("regalia_trim_tooltip", mc -> mc.setScreen(new TooltipPreview(mc.player.getItemBySlot(EquipmentSlot.CHEST), 8 + 8, 8 + 8)), 10);
        act(mc -> mc.setScreen(null), 5);
    }

    /** See the commands mode. At GUI scale 2. */
    private static void commandShots() {
        act(mc -> { mc.setScreen(null); scale(mc, 2); }, 10);
        step("commands_player", mc -> CrownManualScreen.openAt("server", 7), 10);
        step("commands_op_about", mc -> CrownManualScreen.openAt("operator", 0), 10);
        step("commands_op_crown", mc -> CrownManualScreen.openAt("operator", 1), 10);
        step("commands_op_bans", mc -> CrownManualScreen.openAt("operator", 6), 10);
        step("commands_op_dev", mc -> CrownManualScreen.openAt("operator", 7), 10);
        // Not an operator: the chapter is gone (the last chapter is Forged Weapons).
        act(mc -> { mc.setScreen(null); mc.player.setPermissionLevel(0); }, 5);
        step("commands_not_op", mc -> CrownManualScreen.openAt("operator", 0), 10);
        act(mc -> { mc.setScreen(null); mc.player.setPermissionLevel(4); }, 5);
    }

    /** See the style_manual mode: the Style & Cosmetics chapter's three pages. At GUI scale 2. */
    private static void styleManualShots() {
        act(mc -> { mc.setScreen(null); scale(mc, 2); }, 10);
        step("style_neon_trims", mc -> CrownManualScreen.openAt("style", 0), 10);
        step("style_prismatic", mc -> CrownManualScreen.openAt("style", 1), 10);
        step("style_neon_names", mc -> CrownManualScreen.openAt("style", 2), 10);
        act(mc -> mc.setScreen(null), 5);
    }

    /** See the guns mode: the Diamondback, Event Horizon and Helioscope in first person: held, aimed, fired, and in third person. */
    private static void gunShots() {
        act(mc -> {
            mc.setScreen(null);
            scale(mc, 2);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                player.serverLevel().setDayTime(6000);
                player.server.setDifficulty(net.minecraft.world.Difficulty.EASY, true);
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 0);
                var inv = player.getInventory();
                inv.setItem(0, com.hooman.hypercrown.forge.CrownWeaponKind.DIAMONDBACK.outputStack());
                inv.setItem(1, com.hooman.hypercrown.forge.CrownWeaponKind.EVENT_HORIZON.outputStack());
                inv.setItem(2, com.hooman.hypercrown.forge.CrownWeaponKind.HELIOSCOPE.outputStack());
                inv.setItem(9, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 64));
                inv.setItem(10, new ItemStack(net.minecraft.world.item.Items.ENDER_PEARL, 16));
                inv.setItem(11, new ItemStack(com.hooman.hypercrown.registry.ModRegistries.SINGULARITY_MISSILE.get(), 16));
                // A target to shoot at.
                var zombie = net.minecraft.world.entity.EntityType.HUSK.create(player.serverLevel());
                if (zombie != null) {
                    zombie.moveTo(player.getX(), player.getY(), player.getZ() - 5, 0, 0);
                    zombie.setNoAi(true);
                    zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
                    zombie.setHealth(1000);
                    zombie.setPersistenceRequired();
                    player.serverLevel().addFreshEntity(zombie);
                }
            });
        }, 30);
        int[] slots = {0, 1, 2};
        String[] names = {"diamondback", "horizon", "helio"};
        for (int i = 0; i < 3; i++) {
            int slot = slots[i];
            String name = names[i];
            if (slot == 2) act(mc -> {}, 150); // until the Event Horizon's hole has closed
            act(mc -> mc.player.getInventory().selected = slot, slot == 2 ? 1 : 3);
            if (slot == 2) { // the Helioscope twirls up into the hand
                step("gun_helio_twirl_a", mc -> {}, 3);
                step("gun_helio_twirl_b", mc -> {}, 3);
                step("gun_helio_twirl_c", mc -> {}, 3);
                step("gun_helio_twirl_d", mc -> {}, 3);
                step("gun_helio_twirl_e", mc -> {}, 3);
                step("gun_helio_twirl_f", mc -> {}, 3);
                step("gun_helio_twirl_g", mc -> {}, 3);
                step("gun_helio_twirl_h", mc -> {}, 3);
            }
            step("gun_" + name + "_equip", mc -> {}, 2);
            if (slot == 2) act(mc -> server(mc, player -> player.getMainHandItem().set(com.hooman.hypercrown.registry.ModRegistries.SOLAR_CHARGE.get(),
                    com.hooman.hypercrown.weapon.WeaponTuning.SUN_MAX * 6 / 10)), 1);
            step("gun_" + name + "_hip", mc -> {}, 20);
            act(mc -> mc.options.keyUse.setDown(true), 3);
            step("gun_" + name + "_raising", mc -> {}, 2);
            step("gun_" + name + "_aim", mc -> {}, 20);
            if (slot == 2) { // the held ray burning a spot, then a flare through the glass
                act(mc -> mc.player.setXRot(18), 50);
                step("gun_helio_burn", mc -> {}, 1);
                act(mc -> server(mc, player -> player.getMainHandItem().set(com.hooman.hypercrown.registry.ModRegistries.SOLAR_CHARGE.get(),
                        com.hooman.hypercrown.weapon.WeaponTuning.SUN_MAX)), 2);
                act(mc -> mc.options.keyAttack.setDown(true), 10);
                step("gun_helio_flare_charging", mc -> {}, 1);
                act(mc -> {}, 8);
                step("gun_helio_flare_star", mc -> {}, 1);
                act(mc -> {}, 4);
                step("gun_helio_flare_burst", mc -> {}, 1);
                act(mc -> {}, 8);
                step("gun_helio_flare_ray", mc -> {}, 1);
                act(mc -> mc.options.keyAttack.setDown(false), 50);
                act(mc -> { mc.options.keyUse.setDown(false); mc.player.setXRot(0); }, 100);
                // From the hip, seen from in front.
                act(mc -> server(mc, player -> {
                    player.getCooldowns().removeCooldown(player.getMainHandItem().getItem());
                    player.getMainHandItem().set(com.hooman.hypercrown.registry.ModRegistries.SOLAR_CHARGE.get(), com.hooman.hypercrown.weapon.WeaponTuning.SUN_MAX);
                }), 4);
                act(mc -> mc.options.keyAttack.setDown(true), 14);
                step("gun_helio_flare_hip_star", mc -> {}, 1);
                act(mc -> {}, 16);
                step("gun_helio_flare_hip", mc -> {}, 1);
                act(mc -> mc.options.keyAttack.setDown(false), 90);
                act(mc -> server(mc, player -> {
                    player.getCooldowns().removeCooldown(player.getMainHandItem().getItem());
                    player.getMainHandItem().set(com.hooman.hypercrown.registry.ModRegistries.SOLAR_CHARGE.get(), com.hooman.hypercrown.weapon.WeaponTuning.SUN_MAX);
                }), 4);
                // As someone standing off to the side sees it.
                int[] stand = new int[1];
                act(mc -> {
                    mc.player.setXRot(12);
                    Vec3 at = mc.player.position(), look = Vec3.directionFromRotation(0, mc.player.getYRot());
                    Vec3 right = new Vec3(-look.z, 0, look.x);
                    fixedCamera(mc, stand, at.add(right.scale(-8)).add(look.scale(1)).add(0, 1.2, 0), at.add(look.scale(4)).add(0, 1, 0));
                }, 6);
                act(mc -> { if (mc.level.getEntity(stand[0]) != null) mc.setCameraEntity(mc.level.getEntity(stand[0])); mc.options.hideGui = true; }, 4);
                act(mc -> mc.options.keyAttack.setDown(true), 14);
                step("gun_helio_flare_third_star", mc -> {}, 1);
                act(mc -> {}, 16);
                step("gun_helio_flare_third", mc -> {}, 1);
                act(mc -> mc.options.keyAttack.setDown(false), 2);
                act(mc -> {
                    mc.setCameraEntity(mc.player);
                    mc.options.hideGui = false;
                    mc.player.setXRot(0);
                    server(mc, player -> { var camera = player.serverLevel().getEntity(stand[0]); if (camera != null) camera.discard(); });
                }, 90);
                act(mc -> server(mc, player -> player.getMainHandItem().set(com.hooman.hypercrown.registry.ModRegistries.SOLAR_CHARGE.get(),
                        com.hooman.hypercrown.weapon.WeaponTuning.SUN_MAX)), 2);
                act(mc -> mc.options.keyUse.setDown(true), 1);
            }
            if (slot == 0) {
                act(mc -> mc.options.keyAttack.setDown(true), 25);
                step("gun_diamondback_charged", mc -> {}, 1);
                act(mc -> mc.options.keyAttack.setDown(false), 3);
                step("gun_diamondback_fired", mc -> com.hooman.hypercrown.client.gun.GunView.debugAge = 0.02f, 1);
                step("gun_diamondback_recoil", mc -> com.hooman.hypercrown.client.gun.GunView.debugAge = 0.09f, 1);
                act(mc -> com.hooman.hypercrown.client.gun.GunView.debugAge = -1, 1);
                step("gun_diamondback_reload", mc -> {}, 10);
            }
            act(mc -> mc.options.keyUse.setDown(false), 1);
            if (slot == 1) {
                act(mc -> {}, 3);
                step("gun_horizon_fired", mc -> com.hooman.hypercrown.client.gun.GunView.debugAge = 0.02f, 1);
                step("gun_horizon_recoil", mc -> com.hooman.hypercrown.client.gun.GunView.debugAge = 0.09f, 1);
                act(mc -> com.hooman.hypercrown.client.gun.GunView.debugAge = -1, 1);
                // The reload plays over the last 32 ticks of the cooldown: shorten it to 40 to get there.
                act(mc -> {
                    server(mc, player -> player.getCooldowns().addCooldown(player.getMainHandItem().getItem(), 40));
                    com.hooman.hypercrown.client.gun.GunView.receive(new com.hooman.hypercrown.network.GunShotPayload(mc.player.getId(), 1, 0, 40));
                }, 12);
                step("gun_horizon_reload_open", mc -> {}, 8);
                step("gun_horizon_reload_load", mc -> {}, 8);
                step("gun_horizon_reload_close", mc -> {}, 10);
            }
            act(mc -> {}, 20);
        }
        // Hip-fire, and walking and sprinting with it.
        act(mc -> mc.player.getInventory().selected = 0, 40);
        act(mc -> { mc.options.keyAttack.setDown(true); }, 3);
        act(mc -> mc.options.keyAttack.setDown(false), 3);
        step("gun_diamondback_hipfire", mc -> com.hooman.hypercrown.client.gun.GunView.debugAge = 0.02f, 1);
        act(mc -> com.hooman.hypercrown.client.gun.GunView.debugAge = -1, 1);
        step("gun_diamondback_hipreload", mc -> {}, 4);
        // Charging at the hip: the coils light around the barrel in your hands.
        act(mc -> {}, 20);
        act(mc -> mc.options.keyAttack.setDown(true), 12);
        step("gun_diamondback_hipcharge", mc -> {}, 1);
        act(mc -> {}, 20);
        step("gun_diamondback_hipcharge2", mc -> {}, 1);
        act(mc -> mc.options.keyAttack.setDown(false), 40);
        // The muzzle flash alone, without the shot's own effects: a shot as the client hears of it, held still.
        act(mc -> {}, 20);
        step("gun_flash_diamondback", mc -> {
            com.hooman.hypercrown.client.gun.GunView.receive(new com.hooman.hypercrown.network.GunShotPayload(mc.player.getId(), 0, 2, 1));
            com.hooman.hypercrown.client.gun.GunView.debugAge = 0.015f;
        }, 1);
        // The same through the scope, where the gun is out of sight: the lens lights up.
        act(mc -> { com.hooman.hypercrown.client.gun.GunView.debugAge = -1; mc.options.keyUse.setDown(true); }, 20);
        step("gun_flash_scoped", mc -> {
            com.hooman.hypercrown.client.gun.GunView.receive(new com.hooman.hypercrown.network.GunShotPayload(mc.player.getId(), 0, 1, 1));
            com.hooman.hypercrown.client.gun.GunView.debugAge = 0.03f;
        }, 1);
        act(mc -> { com.hooman.hypercrown.client.gun.GunView.debugAge = -1; mc.options.keyUse.setDown(false); mc.player.getInventory().selected = 1; }, 20);
        step("gun_flash_horizon", mc -> {
            com.hooman.hypercrown.client.gun.GunView.receive(new com.hooman.hypercrown.network.GunShotPayload(mc.player.getId(), 1, 0, 1));
            com.hooman.hypercrown.client.gun.GunView.debugAge = 0.015f;
        }, 1);
        act(mc -> { com.hooman.hypercrown.client.gun.GunView.debugAge = -1; mc.player.getInventory().selected = 0; }, 20);
        // The hit marker and the kill marker, drawn as they come in.
        step("gun_hit_marker", mc -> {
            com.hooman.hypercrown.client.gun.GunView.receive(new com.hooman.hypercrown.network.HitMarkerPayload(false));
            com.hooman.hypercrown.client.gun.GunView.debugAge = 0.03f;
        }, 1);
        step("gun_kill_marker", mc -> com.hooman.hypercrown.client.gun.GunView.receive(new com.hooman.hypercrown.network.HitMarkerPayload(true)), 1);
        act(mc -> com.hooman.hypercrown.client.gun.GunView.debugAge = -1, 1);
        // The Event Horizon's crosshair at the hip, opened up by walking.
        act(mc -> mc.player.getInventory().selected = 1, 25);
        step("gun_horizon_crosshair", mc -> {}, 2);
        act(mc -> mc.options.keyUp.setDown(true), 10);
        step("gun_diamondback_walk", mc -> {}, 3);
        act(mc -> mc.options.keySprint.setDown(true), 10);
        step("gun_diamondback_sprint", mc -> {}, 3);
        act(mc -> { mc.options.keySprint.setDown(false); mc.options.keyUp.setDown(false); }, 10);
        // Third person, from the front, aiming each. The target would stand between the camera and you: it goes.
        act(mc -> {
            server(mc, player -> player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, player.getBoundingBox().inflate(16)).forEach(net.minecraft.world.entity.Entity::discard));
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        }, 5);
        act(mc -> { mc.player.getInventory().selected = 0; mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); }, 10);
        step("gun_diamondback_third_hold", mc -> {}, 2);
        act(mc -> mc.options.keyAttack.setDown(true), 30);
        step("gun_diamondback_third_charge", mc -> {}, 1);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 2);
        step("gun_diamondback_third_charge_back", mc -> {}, 1);
        act(mc -> mc.options.keyAttack.setDown(false), 30);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 5);
        for (int i = 0; i < 3; i++) {
            int slot = slots[i];
            String name = names[i];
            if (slot == 2) act(mc -> {}, 150); // until the Event Horizon's hole has closed
            act(mc -> mc.player.getInventory().selected = slot, 10);
            act(mc -> mc.options.keyUse.setDown(true), 15);
            step("gun_" + name + "_third", mc -> {}, 2);
            act(mc -> mc.options.keyUse.setDown(false), 5);
        }
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 5);
        // The Event Horizon's pearl round: sneak and fire. A small burst, then a hole that pulls for a moment.
        Consumer<Minecraft> ready = mc -> server(mc, player -> player.getCooldowns().removeCooldown(com.hooman.hypercrown.registry.ModRegistries.CROWN_FORGED_WEAPONS
                .get(com.hooman.hypercrown.forge.CrownWeaponKind.EVENT_HORIZON).get()));
        act(mc -> { ready.accept(mc); mc.player.getInventory().selected = 1; mc.player.setXRot(12); }, 10);
        act(mc -> { mc.options.keyShift.setDown(true); mc.options.keyUse.setDown(true); }, 2);
        act(mc -> mc.options.keyUse.setDown(false), 5);
        step("gun_horizon_pearl_burst", mc -> {}, 1);
        act(mc -> {}, 6);
        step("gun_horizon_pearl_hole", mc -> {}, 1);
        act(mc -> mc.options.keyShift.setDown(false), 40);
        // A rocket jump: a pearl at your feet, seen from the front.
        act(mc -> { ready.accept(mc); mc.player.setXRot(89); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); }, 5);
        act(mc -> { mc.options.keyShift.setDown(true); mc.options.keyUse.setDown(true); }, 2);
        act(mc -> { mc.options.keyUse.setDown(false); mc.options.keyShift.setDown(false); }, 7);
        step("gun_horizon_rocket_jump", mc -> {}, 1);
        act(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); mc.player.setXRot(0); }, 40);
        // A black hole off to the side (its black disc should sit inside its rings), then falling into one.
        java.util.function.BiConsumer<Minecraft, Vec3> hole = (mc, offset) -> server(mc, player -> {
            Vec3 eye = player.getEyePosition(), look = player.getLookAngle(), side = look.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 at = eye.add(look.scale(offset.z)).add(side.scale(offset.x)).add(0, offset.y, 0);
            com.hooman.hypercrown.gem.GemVisuals.send(player.serverLevel(), com.hooman.hypercrown.gem.GemVisuals.Kind.WEAPON,
                    com.hooman.hypercrown.gem.CatastropheGem.SHADOW_AMETHYST, at, null, (float) com.hooman.hypercrown.weapon.WeaponTuning.HOLE_RADIUS,
                    com.hooman.hypercrown.weapon.WeaponTuning.MODE_HOLE, 60, 7L, 0, null);
        });
        act(mc -> { mc.player.setXRot(5); hole.accept(mc, new Vec3(13, 2, 22)); }, 24);
        step("gun_horizon_hole_aside", mc -> {}, 1);
        act(mc -> {}, 60);
        act(mc -> hole.accept(mc, new Vec3(0, 0, 4.2)), 24);
        step("gun_horizon_hole_falling", mc -> {}, 1);
        act(mc -> {}, 60);
        act(mc -> hole.accept(mc, new Vec3(0, 0, 1.2)), 24);
        step("gun_horizon_hole_inside", mc -> {}, 1);
        act(mc -> {}, 60);
    }

    /** See the workshop mode. At GUI scale 2. */
    private static void workshopShots() {
        act(mc -> {
            mc.setScreen(null);
            scale(mc, 2);
            server(mc, player -> {
                // Each config change saves a backup of the whole config in the workspace: three make it larger than the old limit.
                int hook = com.hooman.hypercrown.config.HypercrownConfig.cooldownTicks(com.hooman.hypercrown.ability.Ability.ZERO_HOOK) / 20;
                for (int i = 0; i < 3; i++)
                    com.hooman.hypercrown.dev.DeveloperToolService.handle(player, "config_set", "{\"path\":\"cooldowns.zero_hook\",\"value\":" + hook + "}");
            });
        }, 20);
        act(mc -> DeveloperToolClient.open(), 30);
        step("workshop_whiteout", mc -> {
            if (mc.screen instanceof com.hooman.hypercrown.client.DeveloperToolScreen screen) screen.showAbility("whiteout");
        }, 10);
        step("workshop_zero_hook", mc -> {
            if (mc.screen instanceof com.hooman.hypercrown.client.DeveloperToolScreen screen) screen.showAbility("zero_hook");
        }, 10);
        act(mc -> mc.setScreen(null), 5);
    }

    /** A creature for the bad omen shots, {@code ahead} blocks in front of the player (who faces south) and {@code side} across. */
    private static <T extends net.minecraft.world.entity.Mob> T creature(ServerPlayer player, net.minecraft.world.entity.EntityType<T> type, double side, double ahead, boolean still) {
        T mob = type.create(player.serverLevel());
        mob.moveTo(player.getX() + side, player.getY(), player.getZ() + ahead, 180, 0);
        mob.setYHeadRot(180);
        mob.setYBodyRot(180); // facing the player
        mob.setNoAi(still);
        player.serverLevel().addFreshEntity(mob);
        return mob;
    }

    /** See the bad_omens mode. At GUI scale 2, at noon. */
    private static void badOmenShots() {
        List<net.minecraft.world.entity.Entity> spawned = new ArrayList<>();
        act(mc -> {
            mc.setScreen(null);
            scale(mc, 2);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                player.serverLevel().setDayTime(6000);
                player.serverLevel().setWeatherParameters(6000, 0, false, false);
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 10);
            });
        }, 40);
        // Each bad omen's title as it comes, with its red bar.
        for (com.hooman.hypercrown.omen.Omen omen : com.hooman.hypercrown.omen.Omen.values()) {
            if (!omen.bad()) continue;
            step("bad_omen_title_" + omen.id(), mc -> server(mc, player -> com.hooman.hypercrown.omen.Omens.start(player.getServer(), omen)), 25);
        }
        // The Glaring Sun: looking up at it, and being burned (the hurt tint, the health going).
        act(mc -> server(mc, player -> {
            com.hooman.hypercrown.omen.Omens.start(player.getServer(), com.hooman.hypercrown.omen.Omen.GLARING_SUN);
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundClearTitlesPacket(true)); // the title would hide the shot
            player.setHealth(player.getMaxHealth());
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, -88);
        }), 75);
        step("bad_omen_glaring_sun_stare", mc -> {}, 12);
        act(mc -> server(mc, player -> {
            player.setHealth(player.getMaxHealth());
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 15);
        }), 10);
        // Powder Kegs: a cow lit, swelling and smoking, then the blast.
        act(mc -> server(mc, player -> {
            com.hooman.hypercrown.omen.Omens.start(player.getServer(), com.hooman.hypercrown.omen.Omen.POWDER_KEGS);
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundClearTitlesPacket(true)); // the title would hide the shot
            spawned.add(creature(player, net.minecraft.world.entity.EntityType.COW, 0, 5, true));
            spawned.add(creature(player, net.minecraft.world.entity.EntityType.SHEEP, -2.5, 7, true));
        }), 10);
        act(mc -> server(mc, player -> {
            for (var entity : spawned) if (entity instanceof net.minecraft.world.entity.animal.Cow cow) com.hooman.hypercrown.omen.BadOmens.light(cow);
        }), 14);
        step("bad_omen_powder_keg_swell", mc -> {}, 6);
        step("bad_omen_powder_keg_blast", mc -> {}, 12);
        act(mc -> server(mc, player -> {
            player.setHealth(player.getMaxHealth());
            spawned.forEach(net.minecraft.world.entity.Entity::discard);
            spawned.clear();
        }), 10);
        // The Beasts Turn: a herd around the player closing in, angry.
        act(mc -> server(mc, player -> {
            spawned.add(creature(player, net.minecraft.world.entity.EntityType.COW, -3, 9, false));
            spawned.add(creature(player, net.minecraft.world.entity.EntityType.PIG, 2, 8, false));
            spawned.add(creature(player, net.minecraft.world.entity.EntityType.SHEEP, 0, 11, false));
            spawned.add(creature(player, net.minecraft.world.entity.EntityType.CHICKEN, 4, 6, false));
            com.hooman.hypercrown.omen.Omens.start(player.getServer(), com.hooman.hypercrown.omen.Omen.BEASTS_TURN);
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundClearTitlesPacket(true)); // the title would hide the shot
        }), 30);
        step("bad_omen_beasts_turn_coming", mc -> {}, 25);
        step("bad_omen_beasts_turn_close", mc -> {}, 10);
        act(mc -> server(mc, player -> {
            com.hooman.hypercrown.omen.Omens.end(player.getServer());
            spawned.forEach(net.minecraft.world.entity.Entity::discard);
            spawned.clear();
            player.setHealth(player.getMaxHealth());
        }), 10);
        // The manual's omens page, at its end: the bad omens.
        step("bad_omen_manual_end", mc -> {
            CrownManualScreen.openFor(new ItemStack(ModRegistries.SOUL_SHARD.get()), null);
            if (mc.screen != null) {
                mc.screen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
                for (int i = 0; i < 30; i++) mc.screen.keyPressed(GLFW.GLFW_KEY_PAGE_DOWN, 0, 0);
            }
        }, 10);
        step("bad_omen_manual_heading", mc -> { if (mc.screen != null) mc.screen.keyPressed(GLFW.GLFW_KEY_PAGE_UP, 0, 0); }, 10);
        step("second_opinion_tooltip", mc -> mc.setScreen(new TooltipPreview(com.hooman.hypercrown.relic.Artifacts.stack(
                com.hooman.hypercrown.relic.Artifact.THE_SECOND_OPINION), 77 + 8, 62 + 8)), 10);
        // The Second Opinion for real: dropped into the void, saved, and put back on the ground (the totem's burst about them).
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                player.getInventory().add(com.hooman.hypercrown.relic.Artifacts.stack(com.hooman.hypercrown.relic.Artifact.THE_SECOND_OPINION));
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 30);
            });
        }, 30);
        act(mc -> server(mc, player -> {
            player.setHealth(3);
            player.connection.teleport(player.getX(), player.serverLevel().getMinBuildHeight() - 70, player.getZ(), 0, 30);
        }), 2);
        step("second_opinion_void_save", mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 4);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 5);
    }

    private static void crownInTheWorld() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        act(mc -> {
            mc.player.closeContainer(); // the server still has the last menu open, and syncs no armor slot while it does
            scale(mc, 2);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            server(mc, player -> {
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 8);
                // Something for the abilities to hit: pigs don't mind peaceful.
                for (int i = 0; i < 4; i++) {
                    var pig = net.minecraft.world.entity.EntityType.PIG.create(player.serverLevel());
                    if (pig == null) continue;
                    pig.moveTo(player.getX() + (i - 1.5) * 2.2, player.getY(), player.getZ() + 6 + (i % 2) * 2, 180, 0);
                    pig.setNoAi(true);
                    var health = pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                    if (health != null) health.setBaseValue(1000); // they are here to be hit, again and again
                    pig.setHealth(1000);
                    player.serverLevel().addFreshEntity(pig);
                }
            });
        }, 30);
        step("world_skin_gold3d_ring", mc -> style(mc, S), 25);
        step("world_skin_flat_sunburst", mc -> style(mc, S.withSkin(0).withHalo(2).withAura(2).withPrimary(0x4FD8FF).withSecondary(0xFFFFFF)), 25);
        step("world_skin_netherite_constellation", mc -> style(mc, S.withSkin(2).withHalo(3).withPrimary(com.hooman.hypercrown.crown.CrownStyle.GEM_COLORS)), 25);
        step("world_skin_helmet_plain", mc -> style(mc, S.withSkin(3).withHalo(0).withAura(0)), 25);
        act(mc -> { style(mc, S); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); }, 20);
        step("world_beam_lance", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.ENERGY_BEAM), 4);
        act(mc -> style(mc, S.withBeam(1).withPrimary(0x49E08A).withSecondary(0xFF3D7A)), 40);
        step("world_beam_helix", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.ENERGY_BEAM), 4);
        act(mc -> style(mc, S.withBeam(2).withPrimary(com.hooman.hypercrown.crown.CrownStyle.GEM_COLORS)), 40);
        step("world_beam_storm", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.ENERGY_BEAM), 4);
        act(mc -> style(mc, S), 40);
        step("world_nova", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.BACKBLAST), 6);
        act(mc -> {}, 40);
        step("world_permafrost", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.PERMAFROST), 14);
        act(mc -> {}, 50);
        step("world_lightning_rush", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.LIGHTNING_RUSH), 3);
        act(mc -> {}, 30);
        step("world_time_snare", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.TIME_SNARE), 12);
        act(mc -> {}, 40);
        step("world_corona", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.CORONA), 30);
        act(mc -> {}, 170);
        step("world_blink_leaving", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.BLINK), 5);
        step("world_blink_arrived", mc -> {}, 5);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 40);
        step("world_first_person", mc -> {}, 10);
        step("world_first_person_beam", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.ENERGY_BEAM), 4);
        act(mc -> {}, 40);
    }

    /** Puts a crown holding these gems on the player (in this order), keeping it the world's crown. */
    private static void crownWith(Minecraft mc, List<CatastropheGem> gems, com.hooman.hypercrown.crown.CrownStyle style) {
        server(mc, player -> {
            ItemStack crown = player.getItemBySlot(EquipmentSlot.HEAD).copy();
            crown.remove(ModRegistries.CROWN_GEMS.get());
            crown.remove(ModRegistries.CROWN_ACTIVE_GEM.get());
            for (CatastropheGem gem : gems) com.hooman.hypercrown.crown.CrownGems.add(crown, gem, gem == CatastropheGem.APOCALYPTIC_RUBY);
            com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown); // every move unlocked: what is tested here is the move itself
            crown.set(ModRegistries.CROWN_STYLE.get(), style);
            player.setItemSlot(EquipmentSlot.HEAD, crown);
        });
    }

    private static void trim(Minecraft mc, net.minecraft.resources.ResourceKey<net.minecraft.world.item.armortrim.TrimMaterial> material,
                             net.minecraft.resources.ResourceKey<net.minecraft.world.item.armortrim.TrimPattern> pattern) {
        server(mc, player -> {
            var access = player.registryAccess();
            var trim = new net.minecraft.world.item.armortrim.ArmorTrim(access.registryOrThrow(Registries.TRIM_MATERIAL).getHolderOrThrow(material),
                    access.registryOrThrow(Registries.TRIM_PATTERN).getHolderOrThrow(pattern));
            ItemStack crown = player.getItemBySlot(EquipmentSlot.HEAD).copy();
            crown.set(net.minecraft.core.component.DataComponents.TRIM, trim);
            player.setItemSlot(EquipmentSlot.HEAD, crown);
        });
    }

    /**
     * The reworked Hypercrown: its gem bar at three GUI scales (names out, then tucked away, with a move recovering), its
     * title sequence caught at moments, the blades on the back as a ring for one, two, seven and ten gems and as wings,
     * gliding with an elytra (spread, with trails, the elytra hidden), the netherite helmet with trims (and a trim kept
     * hidden on the gold crown), the switched-to gem's aura, and the atelier.
     */
    private static void crownRework() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        List<CatastropheGem> all = List.of(CatastropheGem.values());
        act(mc -> {
            mc.player.closeContainer();
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.connection.teleport(player.getX() + 60, player.getY(), player.getZ() + 60, 0, 0);
            });
            crownWith(mc, all, S.withGemAura(false));
        }, 30);
        for (int scale : new int[]{2, 3, 4}) {
            String n = "crown_bar_scale" + scale + "_";
            act(mc -> {
                scale(mc, scale);
                mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.literal("<Steve> the chat moves over to clear the gem bar"));
            }, 5);
            step(n + "names", mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.FROST_TOPAZ), 8);
            if (scale == 2) {
                step(n + "switched", mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.CELESTIAL_SAPPHIRE), 3);
                step(n + "switched_settled", mc -> {}, 8);
                act(mc -> server(mc, player -> {
                    com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(com.hooman.hypercrown.ability.Ability.ENERGY_BEAM,
                            com.hooman.hypercrown.ability.CrownHelper.serverTime(player), 400);
                    com.hooman.hypercrown.network.ModNetwork.syncTo(player);
                }), 100);
                step(n + "tucked_recovering", mc -> {}, 5);
            }
        }
        act(mc -> scale(mc, 2), 5);
        // The title sequence, held at moments.
        for (float at : new float[]{0.04f, 0.25f, 0.7f, 1.1f, 1.6f, 2.2f, 3.2f, 4.4f}) {
            step("crown_intro_" + Math.round(at * 100), mc -> com.hooman.hypercrown.client.CrownIntro.holdAt(at), 3);
        }
        act(mc -> com.hooman.hypercrown.client.CrownIntro.holdAt(9), 3);
        // The blades, from behind.
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 5);
        step("crown_blades_ring_10", mc -> {}, 15);
        step("crown_blades_ring_1", mc -> crownWith(mc, List.of(CatastropheGem.SOLAR_OPAL), S.withGemAura(false)), 15);
        step("crown_blades_ring_2", mc -> crownWith(mc, List.of(CatastropheGem.SOLAR_OPAL, CatastropheGem.VOID_EMERALD), S.withGemAura(false)), 15);
        step("crown_blades_wings_2", mc -> style(mc, S.withGemAura(false).withBlades(2)), 15);
        List<CatastropheGem> seven = List.of(CatastropheGem.CELESTIAL_SAPPHIRE, CatastropheGem.APOCALYPTIC_RUBY, CatastropheGem.VOID_EMERALD,
                CatastropheGem.FROST_TOPAZ, CatastropheGem.THUNDER_DIAMOND, CatastropheGem.SOLAR_OPAL, CatastropheGem.TIME_QUARTZ);
        step("crown_blades_ring_7", mc -> crownWith(mc, seven, S.withGemAura(false)), 15);
        step("crown_blades_ring_to_wings", mc -> style(mc, S.withGemAura(false).withBlades(2)), 4);
        step("crown_blades_wings_7", mc -> {}, 15);
        step("crown_blades_wings_10", mc -> crownWith(mc, all, S.withGemAura(false).withBlades(2)), 15);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 5);
        step("crown_blades_wings_10_front", mc -> {}, 5);
        step("crown_blades_ring_10_front", mc -> style(mc, S.withGemAura(false)), 15);
        step("crown_blades_ring_10_chestplate", mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server(mc, player -> player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE)));
        }, 15);
        step("crown_blades_crouch", mc -> mc.options.keyShift.setDown(true), 10);
        act(mc -> {
            mc.options.keyShift.setDown(false);
            server(mc, player -> player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.ELYTRA)));
        }, 10);
        // With an elytra on: the blades stand in for it. Then up and gliding: they spread into wings, with trails.
        step("crown_blades_elytra_standing", mc -> {}, 5);
        act(mc -> server(mc, player -> {
            player.connection.teleport(player.getX(), player.getY() + 30, player.getZ(), 0, 10);
            player.setDeltaMovement(0, 0, 0);
        }), 4);
        act(mc -> server(mc, player -> {
            player.startFallFlying();
            player.setDeltaMovement(0, -0.1, 1.4);
            player.hurtMarked = true;
        }), 3);
        step("crown_glide_1", mc -> {}, 6);
        step("crown_glide_2", mc -> {}, 6);
        step("crown_glide_turn", mc -> mc.player.setYRot(mc.player.getYRot() + 50), 6);
        step("crown_glide_3", mc -> {}, 6);
        act(mc -> server(mc, player -> {
            player.stopFallFlying();
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            int ground = player.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
            player.connection.teleport(player.getX(), ground, player.getZ(), 0, 0);
        }), 40);
        // The switched-to gem's aura, with a gem in the offhand that now calls up nothing of its own.
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            crownWith(mc, seven, S);
            server(mc, player -> player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(CatastropheGem.THUNDER_DIAMOND).get())));
        }, 10);
        step("crown_aura_celestial", mc -> {}, 20);
        step("crown_aura_ruby", mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.APOCALYPTIC_RUBY), 25);
        step("crown_aura_time", mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.TIME_QUARTZ), 25);
        step("crown_aura_off", mc -> style(mc, S.withGemAura(false)), 15);
        // Trims: shown on the netherite helmet, kept but hidden on the gold crown.
        act(mc -> server(mc, player -> {
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 25);
        }), 5);
        step("crown_trim_helmet_gold_silence", mc -> {
            style(mc, S.withSkin(3).withHalo(0).withAura(0).withGemAura(false).withBlades(0));
            trim(mc, net.minecraft.world.item.armortrim.TrimMaterials.GOLD, net.minecraft.world.item.armortrim.TrimPatterns.SILENCE);
        }, 15);
        step("crown_trim_helmet_netherite_wild", mc -> trim(mc, net.minecraft.world.item.armortrim.TrimMaterials.NETHERITE,
                net.minecraft.world.item.armortrim.TrimPatterns.WILD), 15);
        step("crown_trim_helmet_inventory", mc -> mc.setScreen(new InventoryScreen(mc.player)), 10);
        act(mc -> {
            mc.setScreen(null);
            trim(mc, net.minecraft.world.item.armortrim.TrimMaterials.GOLD, net.minecraft.world.item.armortrim.TrimPatterns.SILENCE);
        }, 10);
        step("crown_trim_helmet_inventory_gold", mc -> mc.setScreen(new InventoryScreen(mc.player)), 10);
        step("crown_trim_hidden_flat", mc -> {
            mc.setScreen(null);
            style(mc, S.withSkin(0).withHalo(0).withAura(0).withGemAura(false).withBlades(0));
        }, 15);
        step("crown_trim_hidden_gold3d", mc -> style(mc, S.withHalo(0).withAura(0).withGemAura(false).withBlades(0)), 15);
        // The atelier, its new choices and its gems' order.
        act(mc -> style(mc, S.withBlades(2)), 10);
        step("crown_atelier", mc -> com.hooman.hypercrown.client.CrownAtelierScreen.open(), 25);
        act(mc -> {
            mc.setScreen(null);
            style(mc, S);
        }, 10);
        step("crown_atelier_ring", mc -> com.hooman.hypercrown.client.CrownAtelierScreen.open(), 25);
        act(mc -> mc.setScreen(null), 5);
    }

    /**
     * Black Hole, cast for real and watched from behind the wearer: opening in front of a cobblestone wall and a pile of
     * planks with pigs and loose items about, it grows and pulls; the wearer walks toward the wall and it eats into it ahead
     * of them, then turns and it swings round with them; it holds, collapses, and gives back what it took. Then a second one
     * closed early. Where the hole is, against where it should be in front of the wearer, is logged.
     */
    private static void blackHoleShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        double[] center = new double[3];
        List<ServerPlayer> fallers = new java.util.ArrayList<>();
        java.util.function.Consumer<ServerPlayer> cast = player -> {
            com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(com.hooman.hypercrown.ability.Ability.BLACK_HOLE, 0, 0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.BLACK_HOLE, false, false);
            var hole = com.hooman.hypercrown.ability.CrownBlackHole.openFor(player.getUUID());
            if (hole == null) { HypercrownMod.LOGGER.warn("[black hole shots] no hole opened"); return; }
            center[0] = hole.center().x; center[1] = hole.center().y; center[2] = hole.center().z;
        };
        // The wearer walks: a step at a time, facing yaw, logging where the hole is against where it belongs.
        java.util.function.BiConsumer<Double, Float> walk = (step, yaw) -> act(mc -> server(mc, player -> {
            float pitch = 8;
            Vec3 dir = Vec3.directionFromRotation(0, yaw);
            player.connection.teleport(player.getX() + dir.x * step, player.getY(), player.getZ() + dir.z * step, yaw, pitch);
            var hole = com.hooman.hypercrown.ability.CrownBlackHole.openFor(player.getUUID());
            if (hole != null) {
                center[0] = hole.center().x; center[1] = hole.center().y; center[2] = hole.center().z;
                HypercrownMod.LOGGER.info("[black hole shots] hole at {} (in front: {}), growth {}, reach {}", hole.center(),
                        com.hooman.hypercrown.ability.CrownBlackHole.inFrontOf(player), hole.growth(), hole.pullRadius());
            }
        }), 8);
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), S.withGemAura(false).withBlades(0));
            server(mc, player -> {
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.serverLevel().setDayTime(6000);
                player.connection.teleport(player.getX() + 200, player.getY(), player.getZ() + 200, 0, 8);
            });
        }, 30);
        act(mc -> { com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.VOID_EMERALD); server(mc, player -> {
            // Facing south: a cobblestone wall and a pile of planks around where the hole will open, pigs and loose items about.
            var level = player.serverLevel();
            net.minecraft.core.BlockPos o = player.blockPosition();
            for (int x = -4; x <= 4; x++)
                for (int y = 0; y <= 2; y++) level.setBlockAndUpdate(o.offset(x, y, 9), net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState());
            for (int x = 2; x <= 4; x++)
                for (int z = 5; z <= 7; z++) level.setBlockAndUpdate(o.offset(x, 0, z), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(o.offset(-3, 0, 6), net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState());
            level.setBlockAndUpdate(o.offset(-3, 1, 6), net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState());
            for (int i = 0; i < 5; i++) {
                var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
                if (pig == null) continue;
                pig.moveTo(o.getX() + 0.5 + (i - 2) * 3.5, o.getY(), o.getZ() + 4 + (i % 2) * 6, 180, 0);
                level.addFreshEntity(pig);
            }
            for (int i = 0; i < 6; i++) {
                var item = new net.minecraft.world.entity.item.ItemEntity(level, o.getX() + 0.5 + (i - 3) * 2, o.getY() + 0.5, o.getZ() + 12,
                        new ItemStack(i % 2 == 0 ? net.minecraft.world.item.Items.GOLD_INGOT : net.minecraft.world.item.Items.APPLE));
                level.addFreshEntity(item);
            }
        }); }, 30);
        step("hole_open", mc -> server(mc, cast), 20);
        step("hole_pulling", mc -> {}, 60);
        // ~80 ticks in. Toward the wall, a step at a time: it eats nothing, so it sits nearer, short of the wall.
        for (int i = 0; i < 8; i++) walk.accept(0.5, 0f);
        step("hole_at_the_wall", mc -> {}, 2);
        // Turning to face east: the hole swings round with them.
        for (int i = 1; i <= 6; i++) walk.accept(0.0, -15f * i);
        step("hole_turned", mc -> {}, 2);
        for (int i = 0; i < 4; i++) walk.accept(0.5, -90f);
        step("hole_grown", mc -> {}, 2);
        act(mc -> {}, 10);
        step("hole_full", mc -> {}, 12);
        // A player falls into it: it collapses. (A stand-in player, server side only: the client never sees it.)
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "faller");
            ServerPlayer faller = new ServerPlayer(level.getServer(), level, profile, net.minecraft.server.level.ClientInformation.createDefault());
            var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(connection);
            new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, faller,
                    net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
            faller.moveTo(center[0], center[1] - faller.getBbHeight() / 2, center[2], 0, 0);
            faller.setNoGravity(true);
            faller.setGameMode(GameType.SURVIVAL);
            level.addNewPlayer(faller);
            fallers.add(faller);
        }), 2);
        step("hole_collapse", mc -> server(mc, player -> {
            HypercrownMod.LOGGER.info("[black hole shots] collapse: hole open {} faller health {}",
                    com.hooman.hypercrown.ability.CrownBlackHole.openFor(player.getUUID()) != null,
                    fallers.isEmpty() ? -1 : fallers.get(0).getHealth());
            for (ServerPlayer f : fallers) f.serverLevel().removePlayerImmediately(f, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            fallers.clear();
        }), 10);
        step("hole_after", mc -> server(mc, player -> HypercrownMod.LOGGER.info("[black hole shots] after: items near {} = {}",
                java.util.Arrays.toString(center), player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(center[0] - 8, center[1] - 8, center[2] - 8, center[0] + 8, center[1] + 8, center[2] + 8)).size())), 60);
        // A second one, closed early.
        act(mc -> server(mc, player -> player.connection.teleport(player.getX() + 30, player.getY(), player.getZ(), 0, 8)), 10);
        act(mc -> server(mc, cast), 80);
        step("hole_before_close", mc -> {}, 2);
        step("hole_closing", mc -> server(mc, player -> com.hooman.hypercrown.ability.ActiveAbilities.handle(player,
                com.hooman.hypercrown.ability.Ability.BLACK_HOLE, false, true)), 5); // let go of the key
        step("hole_closed", mc -> {}, 20);
    }

    /** REAP's chains on an armour stand: as a player is held (five chains), then as anything else is (one), each to the snap. */
    private static void reapShots() {
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false));
            server(mc, player -> {
                player.serverLevel().setDayTime(6000);
                player.connection.teleport(player.getX() - 150, player.getY(), player.getZ() + 150, 0, 12);
            });
        }, 30);
        int[] stand = new int[1];
        act(mc -> server(mc, player -> {
            // An armour stand (a mob wouldn't last: the harness world is on peaceful).
            var target = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(player.serverLevel());
            if (target == null) return;
            target.moveTo(player.getX(), player.getY(), player.getZ() + 6, 180, 0);
            target.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
            target.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
            target.setItemSlot(EquipmentSlot.LEGS, new ItemStack(net.minecraft.world.item.Items.IRON_LEGGINGS));
            player.serverLevel().addFreshEntity(target);
            stand[0] = target.getId();
            // Watched from a little to the side and above, so the chains' depth shows.
            player.connection.teleport(target.getX() - 4.5, target.getY() + 1, target.getZ() - 4, 0, 0);
            lookAt(player, target.position().add(0, 0.9, 0));
        }), 10);
        for (boolean limbs : new boolean[]{true, false}) {
            String name = limbs ? "reap_player_" : "reap_mob_";
            act(mc -> server(mc, player -> {
                if (player.serverLevel().getEntity(stand[0]) instanceof net.minecraft.world.entity.LivingEntity target)
                    com.hooman.hypercrown.ability.Reap.showChains(player, target, limbs);
            }), 1);
            // Each shot is taken the tick after its wait, so the chains' age when it is (a tick behind the server) is
            // about the sum of the waits so far, plus one a step, plus one.
            step(name + "legs", mc -> {}, 5);                     // ~7: the legs' chains shoot up and lock
            step(name + "arms", mc -> {}, 10);                    // ~18: the arms' and head's portals and chains
            step(name + "pouring", mc -> {}, 8);                  // ~27: chain pouring out of the portals
            step(name + "spooling", mc -> {}, 10);                // ~38: piled up, floating
            step(name + "settled", mc -> {}, 8);                  // ~47: slowed almost to a stop
            step(name + "reeling", mc -> {}, 4);                  // ~52: drawn in, slowly at first
            step(name + "reeled", mc -> {}, 4);                   // ~57: faster and faster, nearly taut
            act(mc -> server(mc, player -> {
                if (player.serverLevel().getEntity(stand[0]) instanceof net.minecraft.world.entity.LivingEntity target)
                    com.hooman.hypercrown.crown.CrownVisuals.send(player, com.hooman.hypercrown.ability.Ability.REAP,
                            com.hooman.hypercrown.crown.CrownVisuals.MODE_REAP_SNAP, target.position().add(0, target.getBbHeight() * 0.5, 0),
                            new Vec3(0, 0, 1), 1.2f, 14);
            }), 1);
            step(name + "snapped", mc -> {}, 3);                  // ~63: snapped, pieces flying
            step(name + "retracting", mc -> {}, 6);               // ~70: stubs going back in
            step(name + "after", mc -> {}, 16);
            act(mc -> {}, 10);
        }
        // A miss: aimed at open sky, a chain lashes out at nothing and back (and the shorter cooldown starts).
        act(mc -> {
            com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.SHADOW_AMETHYST);
            server(mc, player -> player.connection.teleport(player.getX(), player.getY(), player.getZ(), -60, -8));
        }, 8);
        step("reap_miss_out", mc -> server(mc, player -> {
            com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(com.hooman.hypercrown.ability.Ability.REAP, 0, 0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.REAP, false, false);
            HypercrownMod.LOGGER.info("[reap shots] miss: cooldown left {}", com.hooman.hypercrown.ability.CrownHelper.data(player)
                    .remaining(com.hooman.hypercrown.ability.Ability.REAP, com.hooman.hypercrown.ability.CrownHelper.serverTime(player)));
        }), 5);
        step("reap_miss_back", mc -> {}, 6);
    }

    /** Points the server's player (and so the client's) at a point. */
    private static void lookAt(ServerPlayer player, Vec3 at) {
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at);
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
    }

    /**
     * Shadow Summon, played for real: a small hut (planks, a door, a chest, a lantern) is marked corner to corner (the
     * box shown running to where the wearer looks), taken, and set down again further off; then a pig is taken and let out.
     */
    private static void shadowSummonShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        var SUMMON = com.hooman.hypercrown.ability.Ability.SHADOW_SUMMON;
        net.minecraft.core.BlockPos[] origin = new net.minecraft.core.BlockPos[1];
        java.util.function.BiConsumer<ServerPlayer, Boolean> press = (player, sneaking) -> {
            com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(SUMMON, 0, 0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, SUMMON, sneaking, false);
            var d = com.hooman.hypercrown.ability.CrownHelper.data(player);
            HypercrownMod.LOGGER.info("[summon shots] {} press: corner {}, item {}, creature {}, build {}, order {}", sneaking ? "sneaking" : "plain",
                    d.shadowCorner, d.shadowItem, d.shadowCreature != null, d.shadowBuild != null, d.shadowOrder);
        };
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), S.withGemAura(false).withBlades(0));
            server(mc, player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.serverLevel().setDayTime(6000);
                player.connection.teleport(player.getX() - 220, player.getY(), player.getZ() - 220, 0, 20);
            });
        }, 30);
        act(mc -> { com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.SHADOW_AMETHYST); server(mc, player -> {
            // Facing south: a 5 x 4 x 5 hut of planks with a door, a chest of things and a lantern, six blocks ahead, and a pig.
            var level = player.serverLevel();
            net.minecraft.core.BlockPos o = player.blockPosition().offset(-2, 0, 6);
            origin[0] = o;
            for (int x = 0; x < 5; x++)
                for (int y = 0; y < 4; y++)
                    for (int z = 0; z < 5; z++) {
                        boolean wall = x == 0 || x == 4 || z == 0 || z == 4 || y == 3;
                        level.setBlock(o.offset(x, y, z), wall ? (y == 3 ? net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS
                                : net.minecraft.world.level.block.Blocks.OAK_PLANKS).defaultBlockState()
                                : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    }
            var door = net.minecraft.world.level.block.Blocks.OAK_DOOR.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.DoorBlock.FACING, net.minecraft.core.Direction.NORTH);
            level.setBlock(o.offset(2, 0, 0), door, 2);
            level.setBlock(o.offset(2, 1, 0), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
            level.setBlock(o.offset(1, 2, 1), net.minecraft.world.level.block.Blocks.LANTERN.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true), 2);
            level.setBlock(o.offset(3, 0, 3), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 2);
            if (level.getBlockEntity(o.offset(3, 0, 3)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                chest.setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 7));
                chest.setItem(4, new ItemStack(net.minecraft.world.item.Items.BREAD, 12));
            }
            // The wearer looks on from a glass perch six blocks up, so the hut's roof can be seen (and its far corner marked).
            net.minecraft.core.BlockPos perch = player.blockPosition().above(6);
            level.setBlock(perch, net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(), 2);
            player.connection.teleport(player.getX(), perch.getY() + 1, player.getZ(), 0, 30);
            var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
            if (pig != null) {
                pig.moveTo(o.getX() + 7.5, o.getY(), o.getZ() + 1.5, 200, 0);
                pig.setNoAi(true);
                level.addFreshEntity(pig);
            }
        }); }, 30);
        // The first corner: the hut's front bottom left, looked at, marked with a sneaking press.
        act(mc -> server(mc, player -> lookAt(player, Vec3.atLowerCornerOf(origin[0]).add(0.5, 0.5, 0))), 3);
        step("summon_corner", mc -> server(mc, player -> press.accept(player, true)), 6);
        // Looking at the far top corner: the box runs from the mark to there.
        act(mc -> server(mc, player -> lookAt(player, Vec3.atLowerCornerOf(origin[0].offset(4, 3, 4)).add(0.5, 1, 0.5))), 3);
        step("summon_marking", mc -> {}, 3);
        // Taken.
        step("summon_build_taken", mc -> server(mc, player -> press.accept(player, true)), 4);
        step("summon_build_folding", mc -> {}, 8);
        step("summon_build_gone", mc -> {}, 20);
        // Set down further off, on the ground looked at.
        act(mc -> server(mc, player -> lookAt(player, Vec3.atLowerCornerOf(origin[0].offset(-6, -1, 10)).add(0.5, 1, 0.5))), 3);
        step("summon_build_placed", mc -> server(mc, player -> press.accept(player, false)), 3);
        step("summon_build_thinning", mc -> {}, 7);
        step("summon_build_after", mc -> {}, 20);
        // The pig: taken with a sneaking press, let out in front of the hut.
        act(mc -> server(mc, player -> {
            var pigs = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, player.getBoundingBox().inflate(20));
            if (!pigs.isEmpty()) lookAt(player, pigs.get(0).getBoundingBox().getCenter());
        }), 3);
        step("summon_pig_taken", mc -> server(mc, player -> press.accept(player, true)), 3);
        // The gem's card says what the shadows hold.
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.VOID_EMERALD), 2);
        step("summon_panel", mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.SHADOW_AMETHYST), 8);
        act(mc -> server(mc, player -> lookAt(player, Vec3.atLowerCornerOf(origin[0].offset(-4, -1, 6)).add(0.5, 1, 0.5))), 3);
        step("summon_pig_out", mc -> server(mc, player -> press.accept(player, false)), 3);
        step("summon_pig_after", mc -> {}, 20);
    }

    /**
     * The filming camera, through its own client commands as typed: three points set around the player and played
     * through; an orbit; a chase behind the player flying a shooting star; stopped. Cooldowns are turned off with
     * {@code /hypercrown cooldowns off} first, and checked by pressing Shooting Star's key twice.
     */
    private static void cameraShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        var STAR = com.hooman.hypercrown.ability.Ability.SHOOTING_STAR;
        Vec3[] center = new Vec3[1];
        java.util.function.Consumer<String> cmd = c -> {
            HypercrownMod.LOGGER.info("[camera shots] /{}", c);
            Minecraft.getInstance().player.connection.sendCommand(c);
        };
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), S.withGemAura(false).withBlades(0));
            server(mc, player -> {
                player.serverLevel().setDayTime(6000);
                player.connection.teleport(player.getX() + 400, player.getY(), player.getZ() - 300, 0, 0);
                var level = player.serverLevel();
                // A few pillars for the camera to move past.
                for (int i = 0; i < 6; i++) {
                    double a = Math.PI * 2 * i / 6;
                    net.minecraft.core.BlockPos base = player.blockPosition().offset((int) Math.round(Math.cos(a) * 9), 0, (int) Math.round(Math.sin(a) * 9));
                    for (int y = 0; y < 3 + i % 3; y++) level.setBlock(base.above(y), net.minecraft.world.level.block.Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 2);
                    level.setBlock(base.above(3 + i % 3), net.minecraft.world.level.block.Blocks.SOUL_LANTERN.defaultBlockState(), 2);
                }
            });
        }, 30);
        act(mc -> {
            center[0] = mc.player.position();
            com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.CELESTIAL_SAPPHIRE);
            cmd.accept("hypercrown cooldowns off");
        }, 10);
        // Shooting Star's key twice: with cooldowns off, the second starts no cooldown either.
        act(mc -> server(mc, player -> {
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, STAR, false, false);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, STAR, false, false);
            HypercrownMod.LOGGER.info("[camera shots] cooldown after two presses: {}", com.hooman.hypercrown.ability.CrownHelper.data(player)
                    .remaining(STAR, com.hooman.hypercrown.ability.CrownHelper.serverTime(player)));
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 0);
        }), 30);
        // Three points around where the player stands, looking at it.
        double[][] points = {{-10, 2, -10, -45, 8}, {12, 4, -6, 60, 15}, {6, 1.5, 10, 150, 4}};
        for (double[] p : points) {
            act(mc -> server(mc, player -> player.connection.teleport(center[0].x + p[0], center[0].y + p[1], center[0].z + p[2], (float) p[3], (float) p[4])), 6);
            act(mc -> cmd.accept("cam point"), 3);
        }
        act(mc -> server(mc, player -> player.connection.teleport(center[0].x, center[0].y, center[0].z, 30, 0)), 10);
        step("cam_path_start", mc -> cmd.accept("cam play 3"), 4);
        step("cam_path_middle", mc -> {}, 26);
        step("cam_path_end", mc -> {}, 26);
        step("cam_orbit", mc -> cmd.accept("cam orbit 6 4 2"), 20);
        step("cam_orbit_later", mc -> {}, 20);
        // A shooting star, filmed from behind.
        act(mc -> server(mc, player -> com.hooman.hypercrown.ability.ActiveAbilities.handle(player, STAR, false, false)), 1);
        act(mc -> cmd.accept("cam follow 7 2"), 20);
        act(mc -> mc.options.keySprint.setDown(true), 30);
        step("cam_follow", mc -> {}, 3);
        step("cam_follow_fast", mc -> HypercrownMod.LOGGER.info("[camera shots] follow: camera {} player {} speed {}", mc.getCameraEntity().position(),
                mc.player.position(), mc.player.getDeltaMovement().length()), 25);
        step("cam_fov", mc -> cmd.accept("cam fov 40"), 5);
        act(mc -> {
            mc.options.keySprint.setDown(false);
            cmd.accept("cam fov reset");
            cmd.accept("cam stop");
            cmd.accept("hypercrown cooldowns on");
        }, 10);
        step("cam_back", mc -> HypercrownMod.LOGGER.info("[camera shots] camera back on the player: {}", mc.getCameraEntity() == mc.player), 3);
    }

    /**
     * Shooting Star, flown for real by the harness's own player: launched from the ground, gliding, then with the sprint
     * key held up to the top speed and past the sound barrier (from behind, and from in front), then put a little way
     * short of a stone wall at that speed (keeping it) to crash into it; the crater; and ended with a second press.
     * Speeds are logged at each stop.
     */
    private static void glaciateShots() {
        var ICE = com.hooman.hypercrown.ability.Ability.GLACIATE;
        double[] o = new double[3];
        Runnable press = () -> server(Minecraft.getInstance(), player -> com.hooman.hypercrown.ability.ActiveAbilities.handle(player, ICE, false, false));
        java.util.function.Consumer<net.minecraft.client.CameraType> camera = type -> Minecraft.getInstance().options.setCameraType(type);
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            mc.options.hideGui = true;
            camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            crownWith(mc, List.of(CatastropheGem.values()), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(1));
            o[0] = mc.player.getBlockX() + 0.5 + 220;
            o[1] = mc.player.getY();
            o[2] = mc.player.getBlockZ() + 0.5 - 140;
            server(mc, player -> {
                player.getInventory().selected = 0;
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                var data = com.hooman.hypercrown.ability.CrownHelper.data(player);
                data.noCooldowns = true;
                data.glaciateForm = 0;
                var level = player.serverLevel();
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.setDayTime(3000);
                player.connection.teleport(o[0], o[1], o[2], 0, 0);
            });
        }, 30);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.FROST_TOPAZ), 10);
        // Each form, from the front and from their own eyes.
        for (String form : new String[]{"hammer", "spear", "shield"}) {
            act(mc -> press.run(), 1);
            step("glaciate_" + form + "_forming", mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 3);
            // The body turned aside from the camera, for a three-quarter view of what they hold.
            step("glaciate_" + form + "_front", mc -> { mc.player.yBodyRot = mc.player.getYRot() + 40; mc.player.yBodyRotO = mc.player.yBodyRot; }, 12);
            act(mc -> { camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); mc.options.hideGui = false; }, 4);
            step("glaciate_" + form + "_eyes", mc -> {}, 2);
            act(mc -> { camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); mc.options.hideGui = true; }, 2);
            if (form.equals("spear")) {
                // Held out (right-click held), from the front, from the side and from their own eyes.
                act(mc -> mc.options.keyUse.setDown(true), 6);
                step("glaciate_spear_braced_front", mc -> { mc.player.yBodyRot = mc.player.getYRot() + 40; mc.player.yBodyRotO = mc.player.yBodyRot; }, 2);
                act(mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 2);
                step("glaciate_spear_braced_back", mc -> { mc.player.yBodyRot = mc.player.getYRot(); mc.player.yBodyRotO = mc.player.yBodyRot; }, 2);
                act(mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 2);
                step("glaciate_spear_braced_straight", mc -> { mc.player.yBodyRot = mc.player.getYRot(); mc.player.yBodyRotO = mc.player.yBodyRot; }, 2);
                act(mc -> { camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); mc.options.hideGui = false; }, 3);
                step("glaciate_spear_braced_eyes", mc -> {}, 2);
                act(mc -> { mc.options.keyUse.setDown(false); camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); mc.options.hideGui = true; }, 4);
            }
            if (form.equals("shield")) {
                act(mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 2);
                step("glaciate_shield_back", mc -> { mc.player.yBodyRot = mc.player.getYRot() + 50; mc.player.yBodyRotO = mc.player.yBodyRot; }, 2);
                act(mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 2);
                // Straight from each side, the body turned square to the camera's line.
                step("glaciate_shield_side_a", mc -> { mc.player.yBodyRot = mc.player.getYRot() + 90; mc.player.yBodyRotO = mc.player.yBodyRot; }, 2);
                step("glaciate_shield_side_b", mc -> { mc.player.yBodyRot = mc.player.getYRot() - 90; mc.player.yBodyRotO = mc.player.yBodyRot; }, 2);
                // From behind and above with the blades as wings, as they spread past the arms.
                act(mc -> {
                    style(mc, com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(2));
                    camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                }, 20);
                step("glaciate_shield_back_wings", mc -> { mc.player.yBodyRot = mc.player.getYRot() + 15; mc.player.yBodyRotO = mc.player.yBodyRot; mc.player.setXRot(30); mc.player.xRotO = 30; }, 2);
                act(mc -> {
                    style(mc, com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(1));
                    mc.player.setXRot(0); mc.player.xRotO = 0;
                    camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                }, 10);
            }
        }
        // Back to the hammer, then slammed among pigs.
        act(mc -> press.run(), 4);
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            for (int i = 0; i < 6; i++) {
                double a = Math.PI * 2 * i / 6;
                var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
                pig.moveTo(o[0] + Math.cos(a) * (2 + i * 0.5), o[1], o[2] + 3 + Math.sin(a) * (2 + i * 0.5), 0, 0);
                pig.goalSelector.removeAllGoals(goal -> true);
                level.addFreshEntity(pig);
            }
            player.connection.teleport(o[0], o[1], o[2], 0, 25);
        }), 20);
        act(mc -> {
            camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server(mc, player -> player.getMainHandItem().use(player.level(), player, InteractionHand.MAIN_HAND));
        }, 1);
        int[] at = {0};
        for (int t : new int[]{1, 2, 2, 3, 4, 5, 8, 12}) {
            at[0] += t;
            step(String.format("glaciate_slam_%02d", at[0]), mc -> {}, t);
        }
        act(mc -> mc.options.hideGui = false, 2);
    }

    private static void hookShots() {
        var HOOK = com.hooman.hypercrown.ability.Ability.ZERO_HOOK;
        double[] o = new double[3];
        java.util.function.BiConsumer<Boolean, Boolean> press = (sneak, released) -> server(Minecraft.getInstance(), player ->
                com.hooman.hypercrown.ability.ActiveAbilities.handle(player, HOOK, sneak, released));
        // Stands {@code dz} blocks south of the start, looking south, {@code pitch} degrees down.
        java.util.function.BiConsumer<Double, Float> at = (dz, pitch) -> server(Minecraft.getInstance(), player ->
                player.connection.teleport(o[0], o[1], o[2] + dz, 0, pitch));
        java.util.function.Consumer<String> where = label -> {
            Minecraft mc = Minecraft.getInstance();
            HypercrownMod.LOGGER.info("[hook shots] {}: at {} moving {} hold {}", label, mc.player.position(), mc.player.getDeltaMovement(),
                    com.hooman.hypercrown.ability.ZeroHook.localMode);
        };
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            crownWith(mc, List.of(CatastropheGem.values()), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(0));
            o[0] = mc.player.getBlockX() + 0.5 - 200;
            o[1] = mc.player.getY();
            o[2] = mc.player.getBlockZ() + 0.5 + 150;
            server(mc, player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                com.hooman.hypercrown.ability.CrownHelper.data(player).noCooldowns = true;
                var level = player.serverLevel();
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.setDayTime(3000);
                player.connection.teleport(o[0], o[1], o[2], 0, 0);
            });
        }, 30);
        act(mc -> {
            com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.FROST_TOPAZ);
            server(mc, player -> {
                var level = player.serverLevel();
                net.minecraft.core.BlockPos base = net.minecraft.core.BlockPos.containing(o[0], o[1], o[2]);
                // A stone wall 16 blocks south, and an overhang reaching out from it, 9 blocks up.
                for (int x = -7; x <= 7; x++)
                    for (int y = 0; y < 12; y++)
                        level.setBlock(base.offset(x, y, 16), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                for (int x = -7; x <= 7; x++)
                    for (int z = 8; z < 16; z++)
                        level.setBlock(base.offset(x, 10, z), net.minecraft.world.level.block.Blocks.PACKED_ICE.defaultBlockState(), 2);
                // A pig standing 9 blocks out, doing nothing (the world is peaceful: no husks).
                var husk = net.minecraft.world.entity.EntityType.PIG.create(level);
                husk.moveTo(o[0], o[1], o[2] + 9, 180, 0);
                husk.setNoAi(false);
                husk.goalSelector.removeAllGoals(goal -> true);
                level.addFreshEntity(husk);
            });
        }, 20);
        // The husk: caught and hauled in.
        act(mc -> at.accept(0.0, 4f), 10);
        // Thrown south, then the view turned aside, so the camera behind the wearer sees the chain from the side.
        java.util.function.Consumer<Float> turn = yaw -> { Minecraft.getInstance().player.setYRot(yaw); Minecraft.getInstance().player.yRotO = yaw; };
        act(mc -> { press.accept(false, false); press.accept(false, true); }, 1);
        step("hook_throw", mc -> turn.accept(65f), 1);
        step("hook_caught", mc -> {}, 2);
        step("hook_haul", mc -> {}, 4);
        step("hook_hauled", mc -> {}, 8);
        // A miss, north into the open, seen from the side: the chain whips as it flies out and as it comes back.
        act(mc -> { turn.accept(180f); mc.player.setXRot(-8); mc.player.xRotO = -8; }, 3);
        act(mc -> { press.accept(false, false); press.accept(false, true); }, 1);
        step("hook_whip_01", mc -> turn.accept(250f), 1);
        int[] whipAt = {1};
        for (int t : new int[]{1, 2, 2, 3, 3, 4}) {
            whipAt[0] += t;
            step(String.format("hook_whip_%02d", whipAt[0]), mc -> {}, t);
        }
        act(mc -> turn.accept(0f), 4);
        // The wall: a tap pulls the wearer to it.
        act(mc -> server(mc, player -> player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class,
                player.getBoundingBox().inflate(30)).forEach(net.minecraft.world.entity.Entity::discard)), 2);
        act(mc -> at.accept(0.0, -4f), 10);
        act(mc -> { press.accept(false, false); press.accept(false, true); }, 1);
        step("hook_wall_1", mc -> { where.accept("wall 1"); turn.accept(70f); }, 4);
        step("hook_wall_2", mc -> where.accept("wall 2"), 4);
        step("hook_wall_3", mc -> where.accept("wall 3"), 4);
        step("hook_wall_4", mc -> where.accept("wall 4"), 8);
        // The overhang: held, it swings them; pushed off, they swing out under it and up.
        act(mc -> at.accept(0.0, -48f), 15);
        act(mc -> press.accept(false, false), 14);
        act(mc -> { where.accept("swing caught"); turn.accept(75f); mc.player.setDeltaMovement(0, 0.3, 0.9); }, 1);
        for (int i = 0; i < 16; i++) {
            int n = i;
            step(String.format("hook_swing_%02d", i), mc -> where.accept("swing " + n), 4);
        }
        act(mc -> press.accept(false, true), 1);
        step("hook_swing_let_go", mc -> where.accept("let go"), 6);
        // From their own eyes: the chain held on the wall.
        act(mc -> { at.accept(0.0, -4f); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); }, 15);
        act(mc -> press.accept(false, false), 1);
        step("hook_first_person", mc -> {}, 3);
        act(mc -> { press.accept(false, true); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); }, 30);
        // The wave, among husks.
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            player.connection.teleport(o[0], o[1], o[2] - 20, 0, 90);
            for (int i = 0; i < 5; i++) {
                double a = Math.PI * 2 * i / 5;
                var husk = net.minecraft.world.entity.EntityType.PIG.create(level);
                husk.moveTo(o[0] + Math.cos(a) * (2.5 + i), o[1], o[2] - 20 + Math.sin(a) * (2.5 + i), 0, 0);
                husk.goalSelector.removeAllGoals(goal -> true);
                husk.targetSelector.removeAllGoals(goal -> true);
                level.addFreshEntity(husk);
            }
        }), 20);
        // The slam: 14 blocks up, sneaking, the hook thrown straight down dives them to the ground, and the wave bursts out.
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server(mc, player -> player.connection.teleport(o[0], o[1] + 14, o[2] - 20, 0, 90));
            press.accept(true, false);
        }, 1);
        int[] waveAt = {0};
        for (int t : new int[]{1, 1, 1, 1, 1, 1, 2, 2, 3, 4, 5, 8}) {
            waveAt[0] += t;
            step(String.format("hook_wave_%02d", waveAt[0]), mc -> { where.accept("dive " + waveAt[0]); mc.player.setXRot(28f); mc.player.xRotO = 28f; }, t);
        }
        // From 26 blocks up (the biggest ice, at the edge), seen from further back, for the whole ring.
        act(mc -> server(mc, player -> player.connection.teleport(o[0], o[1], o[2] - 20, 0, 90)), 40);
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server(mc, player -> player.connection.teleport(o[0], o[1] + 26, o[2] - 26, 0, 70));
            press.accept(true, false);
        }, 1);
        int[] wideAt = {0};
        for (int t : new int[]{8, 5, 5, 5, 6, 8, 10}) {
            wideAt[0] += t;
            step(String.format("hook_wave_wide_%02d", wideAt[0]), mc -> {}, t);
        }
        act(mc -> mc.options.hideGui = false, 2);
    }

    private static void hookTweakShots(boolean whipOnly) {
        var HOOK = com.hooman.hypercrown.ability.Ability.ZERO_HOOK;
        double[] o = new double[3];
        java.util.function.BiConsumer<Boolean, Boolean> press = (sneak, released) -> server(Minecraft.getInstance(), player ->
                com.hooman.hypercrown.ability.ActiveAbilities.handle(player, HOOK, sneak, released));
        java.util.function.Consumer<String> where = label -> {
            Minecraft mc = Minecraft.getInstance();
            HypercrownMod.LOGGER.info("[hook tweaks] {}: at {} moving {} hold {} sliding {}", label, mc.player.position().subtract(o[0], o[1], o[2]),
                    mc.player.getDeltaMovement(), com.hooman.hypercrown.ability.ZeroHook.localMode, com.hooman.hypercrown.ability.ZeroHook.sliding());
        };
        java.util.function.BiConsumer<Float, Float> look = (yaw, pitch) -> {
            var pl = Minecraft.getInstance().player;
            pl.setYRot(yaw); pl.yRotO = yaw; pl.setXRot(pitch); pl.xRotO = pitch;
        };
        // Stands at (dx, dy, dz) from the start, looking south, pitch degrees down.
        java.util.function.Consumer<double[]> at = v -> server(Minecraft.getInstance(), player ->
                player.connection.teleport(o[0] + v[0], o[1] + v[1], o[2] + v[2], 0, (float) v[3]));
        java.util.function.Consumer<double[]> pig = v -> server(Minecraft.getInstance(), player -> {
            var level = player.serverLevel();
            var e = net.minecraft.world.entity.EntityType.PIG.create(level);
            e.moveTo(o[0] + v[0], o[1] + v[1], o[2] + v[2], 180, 0);
            e.goalSelector.removeAllGoals(goal -> true);
            e.setNoGravity(v[3] > 0);
            level.addFreshEntity(e);
        });
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(0));
            o[0] = mc.player.getBlockX() + 0.5 - 260;
            o[1] = mc.player.getY();
            o[2] = mc.player.getBlockZ() + 0.5 + 210;
            server(mc, player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                var data = com.hooman.hypercrown.ability.CrownHelper.data(player);
                data.noCooldowns = true;
                data.lastPvpTick = -10_000;
                var level = player.serverLevel();
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.setDayTime(3000);
                player.connection.teleport(o[0], o[1], o[2], 0, 0);
            });
        }, 30);
        act(mc -> {
            com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.FROST_TOPAZ);
            server(mc, player -> {
                var level = player.serverLevel();
                var base = net.minecraft.core.BlockPos.containing(o[0], o[1], o[2]);
                // A close wall 4 blocks south of a spot 40 blocks east, for the tap.
                for (int x = -4; x <= 4; x++)
                    for (int y = 0; y < 9; y++)
                        level.setBlock(base.offset(40 + x, y, 4), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                // Packed ice to slide toward, 80 blocks east: a strip of it far ahead, so the hook has something to see.
                for (int x = -1; x <= 1; x++)
                    for (int z = 14; z <= 16; z++)
                        level.setBlock(base.offset(80 + x, -1, z), net.minecraft.world.level.block.Blocks.PACKED_ICE.defaultBlockState(), 2);
            });
        }, 20);

        // The hold's mark, by the crosshair: filling, full (a flash), held on, and a tap (let go too soon: grey).
        if (!whipOnly) {
        act(mc -> look.accept(0f, 0f), 5);
        act(mc -> com.hooman.hypercrown.ability.ZeroHook.pressedLocally(mc.level.getGameTime()), 0);
        step("hook_hold_filling", mc -> {}, 3);
        step("hook_hold_full", mc -> {}, 4);
        step("hook_hold_held", mc -> {}, 8);
        act(mc -> com.hooman.hypercrown.ability.ZeroHook.letGoLocally(mc.level.getGameTime()), 12);
        act(mc -> com.hooman.hypercrown.ability.ZeroHook.pressedLocally(mc.level.getGameTime()), 2);
        act(mc -> com.hooman.hypercrown.ability.ZeroHook.letGoLocally(mc.level.getGameTime()), 0);
        step("hook_hold_tap", mc -> {}, 1);
        act(mc -> mc.options.hideGui = true, 10);
        }

        // A pig in the air, 9 blocks out and 6 up (held there): caught, the ring blinks; pressed again, the hook freezes and
        // reels it in, it is swung round (the chain bowing back, the ring going red as it is thrown out) and slammed down.
        java.util.function.Consumer<Boolean> reelKey = down -> {
            Minecraft mc = Minecraft.getInstance();
            long time = mc.level.getGameTime();
            if (down) com.hooman.hypercrown.ability.ZeroHook.reelPressedLocally(time);
            else com.hooman.hypercrown.ability.ZeroHook.letGoLocally(time);
            press.accept(false, !down);
        };
        java.util.function.Consumer<String> reelLog = label -> server(Minecraft.getInstance(), player -> HypercrownMod.LOGGER.info(
                "[hook tweaks] {}: catching {} reeling {} chain {} strain {} slam ready at {}", label,
                com.hooman.hypercrown.ability.ZeroHook.catching(player), com.hooman.hypercrown.ability.ZeroHook.reeling(player),
                com.hooman.hypercrown.ability.ZeroHook.reelLength(player), com.hooman.hypercrown.ability.ZeroHook.localReelStrain,
                com.hooman.hypercrown.ability.CrownHelper.data(player).hookWaveReady - player.serverLevel().getGameTime()));
        java.util.function.Consumer<Float> gravity = g -> server(Minecraft.getInstance(), player -> player.serverLevel()
                .getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, player.getBoundingBox().inflate(40)).forEach(e -> e.setNoGravity(g < 0.5f)));
        if (!whipOnly) {
        act(mc -> { mc.options.hideGui = false; mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); at.accept(new double[]{0, 0, 0, -29}); }, 5);
        act(mc -> pig.accept(new double[]{0, 6, 9, 1}), 15);
        act(mc -> { press.accept(false, false); press.accept(false, true); }, 3);
        step("hook_catch_blink", mc -> reelLog.accept("caught"), 2);
        act(mc -> { reelKey.accept(true); gravity.accept(1f); }, 2);
        step("hook_reel_freeze", mc -> reelLog.accept("freeze"), 5);
        float[] yaw = {0};
        for (int i = 0; i < 4; i++) {
            int n = i;
            step(String.format("hook_reel_swing_%02d", i), mc -> {
                for (int k = 0; k < 3; k++) yaw[0] += 9f;
                look.accept(yaw[0], -12f);
                reelLog.accept("swing " + n);
            }, 3);
        }
        act(mc -> look.accept(yaw[0], 80f), 1);
        int[] slamAt = {1};
        for (int t : new int[]{1, 2, 2, 3, 4, 6}) {
            slamAt[0] += t;
            int n = slamAt[0];
            step(String.format("hook_reel_slam_%02d", n), mc -> reelLog.accept("slam " + n), t);
        }
        act(mc -> reelKey.accept(false), 30);
        act(mc -> server(mc, player -> player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class,
                player.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard)), 2);
        // Spun round and round: thrown out until the chain snaps.
        act(mc -> { look.accept(0f, -29f); at.accept(new double[]{0, 0, 0, -29}); }, 5);
        act(mc -> pig.accept(new double[]{0, 6, 9, 1}), 15);
        act(mc -> { press.accept(false, false); press.accept(false, true); }, 4);
        act(mc -> { reelKey.accept(true); gravity.accept(1f); }, 7);
        float[] spin = {0};
        for (int i = 0; i < 10; i++) {
            int n = i;
            step(String.format("hook_reel_spin_%02d", i), mc -> {
                spin[0] += 60f;
                look.accept(spin[0], -8f);
                reelLog.accept("spin " + n);
            }, 2);
        }
        act(mc -> reelKey.accept(false), 20);
        act(mc -> { mc.options.hideGui = true; server(mc, player -> player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class,
                player.getBoundingBox().inflate(60)).forEach(net.minecraft.world.entity.Entity::discard)); }, 2);
        }

        // The whip: a pig 13 blocks out on the reel, and a sharp turn: the turn runs out along the chain, the pig following
        // after it (logged: where it is, a tick at a time). Then a turn back.
        act(mc -> { mc.options.hideGui = true; mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            look.accept(0f, -8f); at.accept(new double[]{0, 0, 0, -8}); }, 5);
        act(mc -> pig.accept(new double[]{0, 3, 13, 1}), 15);
        // The camera put straight above, looking down on them both (the wearer stood there a moment to set it).
        act(mc -> { mc.options.hideGui = true; server(mc, player -> player.connection.teleport(o[0] - 4, o[1] + 22, o[2] + 6, 0, 90)); }, 4);
        act(mc -> { mc.player.connection.sendCommand("cam clear"); mc.player.connection.sendCommand("cam point"); }, 2);
        act(mc -> at.accept(new double[]{0, 0, 0, -8}), 4);
        act(mc -> { look.accept(0f, -8f); mc.player.connection.sendCommand("cam play 60"); }, 4);
        act(mc -> { press.accept(false, false); press.accept(false, true); }, 5);
        act(mc -> reelKey.accept(true), com.hooman.hypercrown.crown.CrownTuning.REEL_FREEZE_TICKS + 3);
        java.util.function.Consumer<String> pigAt = label -> server(Minecraft.getInstance(), player -> player.serverLevel()
                .getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, player.getBoundingBox().inflate(40)).forEach(e -> {
                    var off = e.position().subtract(player.position());
                    HypercrownMod.LOGGER.info("[hook whip] {}: pig at yaw {} ({} out), wearer looks {}", label,
                            Math.round(Math.toDegrees(Math.atan2(-off.x, off.z))), Math.round(off.horizontalDistance() * 10) / 10.0,
                            Math.round(player.getYRot()));
                }));
        java.util.function.Consumer<String> camCmd = c -> Minecraft.getInstance().player.connection.sendCommand(c);
        step("hook_whip_before", mc -> { pigAt.accept("before"); reelLog.accept("whip"); }, 1);
        // Seen from straight above: a quick turn (55 degrees over 3 ticks), the turn running out along the chain.
        float[] turn = {0};
        // The camera holds the wearer's own look from reaching the server: set there too.
        java.util.function.BiConsumer<Float, Float> look2 = (yaw, pitch) -> {
            look.accept(yaw, pitch);
            server(Minecraft.getInstance(), player -> { player.setYRot(yaw); player.setYHeadRot(yaw); player.setXRot(pitch); });
        };
        for (int i = 1; i <= 12; i++) {
            int n = i;
            step(String.format("hook_whip_turn_%02d", i), mc -> {
                if (n <= 3) { turn[0] += 55f / 3; look2.accept(turn[0], -8f); }
                pigAt.accept("turn " + n);
            }, 1);
        }
        act(mc -> pigAt.accept("later"), 6);
        // And back the other way, past where it started.
        for (int i = 1; i <= 10; i++) {
            int n = i;
            step(String.format("hook_whip_back_%02d", i), mc -> {
                if (n <= 3) { turn[0] -= 70f / 3; look2.accept(turn[0], -8f); }
                pigAt.accept("back " + n);
            }, 1);
        }
        act(mc -> { reelKey.accept(false); camCmd.accept("cam stop"); }, 10);
        act(mc -> server(mc, player -> player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class,
                player.getBoundingBox().inflate(60)).forEach(net.minecraft.world.entity.Entity::discard)), 2);
        if (whipOnly) return;

        // A tap at the close wall above: pulled in, not swung (logged).
        act(mc -> at.accept(new double[]{40, 0, 0, -30}), 15);
        act(mc -> { press.accept(false, false); }, 2);
        act(mc -> press.accept(false, true), 0);
        step("hook_tap_close", mc -> { where.accept("tap at the close wall, 2 ticks"); look.accept(70f, 0f); }, 3);
        act(mc -> where.accept("tap at the close wall, after"), 20);

        // A long pull along flat ground: pulled flat, then sliding on as on ice (logged as it goes).
        act(mc -> at.accept(new double[]{80, 0, 0, 6.6}), 15);
        act(mc -> { where.accept("slide start"); press.accept(false, false); press.accept(false, true); }, 1);
        step("hook_slide_01", mc -> look.accept(75f, 12f), 1);
        int[] slideAt = {1};
        for (int t : new int[]{3, 3, 3, 3, 4, 4, 5, 6, 8}) {
            slideAt[0] += t;
            int n = slideAt[0];
            step(String.format("hook_slide_%02d", n), mc -> where.accept("slide " + n), t);
        }
        act(mc -> where.accept("slide end"), 20);

        // The slam from the side: 12 blocks up, 11 back, the hook into the ground ahead, sneaking; pigs ahead and one behind.
        act(mc -> {
            pig.accept(new double[]{120, 0, 3, 0});
            pig.accept(new double[]{122, 0, 6, 0});
            pig.accept(new double[]{118, 0, 8, 0});
            pig.accept(new double[]{120, 0, 11, 0});
            pig.accept(new double[]{120, 0, -5, 0});
        }, 20);
        act(mc -> at.accept(new double[]{120, 12, -11, 50}), 3);
        act(mc -> press.accept(true, false), 1);
        int[] coneAt = {0};
        for (int t : new int[]{1, 1, 1, 1, 1, 1, 2, 2, 2, 3, 4, 5, 8}) {
            coneAt[0] += t;
            int n = coneAt[0];
            step(String.format("hook_cone_%02d", n), mc -> { where.accept("cone " + n); look.accept(0f, 30f); }, t);
        }
        act(mc -> press.accept(true, true), 30);
        // From higher up and further back, for the whole cone.
        act(mc -> at.accept(new double[]{160, 22, -16, 52}), 5);
        act(mc -> press.accept(true, false), 1);
        int[] wideAt = {0};
        for (int t : new int[]{8, 4, 4, 4, 5, 6, 8}) {
            wideAt[0] += t;
            step(String.format("hook_cone_wide_%02d", wideAt[0]), mc -> look.accept(0f, 40f), t);
        }
        act(mc -> { press.accept(true, true); mc.options.hideGui = false; }, 2);
    }

    private static void whiteoutShots() {
        double[] o = new double[3];
        java.util.function.Consumer<net.minecraft.client.CameraType> camera = type -> Minecraft.getInstance().options.setCameraType(type);
        java.util.function.BiConsumer<Float, Float> look = (yaw, pitch) -> {
            var p = Minecraft.getInstance().player;
            p.setYRot(yaw); p.yRotO = yaw; p.setXRot(pitch); p.xRotO = pitch;
        };
        net.neoforged.neoforge.common.util.FakePlayer[] stormer = new net.neoforged.neoforge.common.util.FakePlayer[1];
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            mc.options.hideGui = true;
            camera.accept(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(0));
            o[0] = mc.player.getBlockX() + 0.5 - 300;
            o[1] = mc.player.getY();
            o[2] = mc.player.getBlockZ() + 0.5 + 200;
            server(mc, player -> {
                player.getInventory().selected = 0;
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                var data = com.hooman.hypercrown.ability.CrownHelper.data(player);
                data.noCooldowns = true;
                var level = player.serverLevel();
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.setDayTime(3000);
                player.connection.teleport(o[0], o[1], o[2], 0, 0);
                // Something to see: a stone hut, pillars, a tree, and pigs about.
                var base = net.minecraft.core.BlockPos.containing(o[0], o[1], o[2]);
                var stone = net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState();
                for (int x = -3; x <= 3; x++)
                    for (int y = 0; y < 4; y++)
                        for (int z = 10; z <= 15; z++)
                            if (x == -3 || x == 3 || z == 10 || z == 15 || y == 3)
                                if (!(z == 10 && x == 0 && y < 2)) level.setBlock(base.offset(x, y, z), stone, 2);
                for (int i = 0; i < 5; i++)
                    for (int y = 0; y < 3 + i % 3; y++)
                        level.setBlock(base.offset(-12 + i * 6, y, 22), net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState(), 2);
                for (int y = 0; y < 5; y++) level.setBlock(base.offset(8, y, 6), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState(), 2);
                for (int x = -2; x <= 2; x++)
                    for (int z = -2; z <= 2; z++)
                        for (int y = 3; y <= 5; y++)
                            if (Math.abs(x) + Math.abs(z) + (y - 3) < 5 && !(x == 0 && z == 0 && y < 5))
                                level.setBlock(base.offset(8 + x, y, 6 + z), net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState()
                                        .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
                for (int i = 0; i < 4; i++) {
                    var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
                    pig.moveTo(o[0] - 6 + i * 4, o[1], o[2] + 6 + (i % 2) * 3, 180, 0);
                    pig.goalSelector.removeAllGoals(goal -> true);
                    level.addFreshEntity(pig);
                }
            });
        }, 40);
        step("whiteout_before", mc -> look.accept(0f, 8f), 4);
        // A stand-in wearer, a few blocks off, calls the storm: we are caught in it.
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            var fake = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Stormcaller"));
            fake.moveTo(o[0] + 4, o[1], o[2] - 4, 0, 0);
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            com.hooman.hypercrown.crown.CrownGems.add(crown, CatastropheGem.FROST_TOPAZ, false);
            com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown);
            com.hooman.hypercrown.crown.CrownGems.select(crown, CatastropheGem.FROST_TOPAZ);
            fake.setItemSlot(EquipmentSlot.HEAD, crown);
            stormer[0] = fake;
            com.hooman.hypercrown.ability.Whiteout.use(fake);
        }), 1);
        step("whiteout_gathering_1s", mc -> {}, 20);
        step("whiteout_gathering_2s", mc -> {}, 20);
        step("whiteout_inside", mc -> {}, 30);
        // Sparring bots (players to the client) 3, 7 and 12 blocks off: kept in colour, not washed white by the storm's fog.
        act(mc -> server(mc, player -> {
            double[][] at = {{0, 3}, {-2.5, 7}, {2.5, 12}};
            for (double[] a : at) com.hooman.hypercrown.bot.SparringBots.spawn(player.serverLevel(), new Vec3(o[0] + a[0], o[1], o[2] + a[1]), 180,
                    com.hooman.hypercrown.bot.BotSkill.EASY, com.hooman.hypercrown.bot.BotKit.SWORD, List.of(), null, null);
        }), 10);
        step("whiteout_inside_bots", mc -> look.accept(0f, 6f), 2);
        act(mc -> server(mc, player -> { for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot); }), 4);
        step("whiteout_inside_hut", mc -> look.accept(0f, 12f), 10);
        step("whiteout_inside_down", mc -> look.accept(30f, 45f), 6);
        step("whiteout_inside_icefall", mc -> look.accept(0f, -10f), 14);
        act(mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 2);
        step("whiteout_inside_behind", mc -> look.accept(0f, 15f), 6);
        // From well outside: the storm a wall of driven snow.
        act(mc -> { camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); server(mc, player -> player.connection.teleport(o[0], o[1] + 6, o[2] - 90, 0, 4)); }, 30);
        step("whiteout_outside", mc -> look.accept(0f, 4f), 6);
        step("whiteout_outside_later", mc -> {}, 40);
        // As its own wearer sees it: we call one ourselves (our crown switched to the Frost Topaz), and see through it.
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.FROST_TOPAZ), 10);
        act(mc -> server(mc, player -> {
            player.connection.teleport(o[0] + 60, o[1], o[2] + 4, 0, 8);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.WHITEOUT, false, false);
        }), 80);
        step("whiteout_wearer", mc -> look.accept(-60f, 8f), 4);
        act(mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 2);
        step("whiteout_wearer_behind", mc -> {}, 4);
        // Back in the first storm for its end: the freeze and the frost ring.
        act(mc -> { camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); server(mc, player -> player.connection.teleport(o[0], o[1], o[2], 0, 8)); }, 4);
        act(mc -> {}, 600 - 462 - 10);
        step("whiteout_ending", mc -> {}, 4);
        step("whiteout_ended", mc -> {}, 30);
        step("whiteout_after", mc -> look.accept(0f, 20f), 30);
    }

    private static void bowShots() {
        double[] o = new double[3];
        Runnable press = () -> server(Minecraft.getInstance(), player -> com.hooman.hypercrown.ability.ActiveAbilities.handle(player,
                com.hooman.hypercrown.ability.Ability.PERMAFROST, false, false));
        java.util.function.Consumer<net.minecraft.client.CameraType> camera = type -> Minecraft.getInstance().options.setCameraType(type);
        java.util.function.Consumer<Boolean> draw = down -> Minecraft.getInstance().options.keyUse.setDown(down);
        Consumer<Minecraft> turned = mc -> { mc.player.yBodyRot = mc.player.getYRot() + 40; mc.player.yBodyRotO = mc.player.yBodyRot; };
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            mc.options.hideGui = true;
            camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            crownWith(mc, List.of(CatastropheGem.values()), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(0));
            o[0] = mc.player.getBlockX() + 0.5 + 260;
            o[1] = mc.player.getY();
            o[2] = mc.player.getBlockZ() + 0.5 - 160;
            server(mc, player -> {
                player.getInventory().selected = 0;
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                var data = com.hooman.hypercrown.ability.CrownHelper.data(player);
                data.noCooldowns = true;
                var level = player.serverLevel();
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.setDayTime(3000);
                player.connection.teleport(o[0], o[1], o[2], 0, 0);
                for (int i = 0; i < 5; i++) {
                    var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
                    pig.moveTo(o[0] - 3 + i * 1.5, o[1], o[2] + 16, 180, 0);
                    pig.goalSelector.removeAllGoals(goal -> true);
                    level.addFreshEntity(pig);
                }
            });
        }, 30);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.FROST_TOPAZ), 10);
        act(mc -> press.run(), 1);
        step("bow_forming", mc -> {}, 3);
        step("bow_front", turned, 12);
        act(mc -> { camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); mc.options.hideGui = false; }, 4);
        step("bow_eyes", mc -> {}, 2);
        // A shot: drawn to full and let go.
        act(mc -> draw.accept(true), 12);
        step("bow_drawn_eyes", mc -> {}, 1);
        act(mc -> { camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); mc.options.hideGui = true; }, 2);
        step("bow_drawn_front", turned, 1);
        act(mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 2);
        act(mc -> draw.accept(false), 1);
        step("bow_shot_flight", mc -> {}, 1);
        step("bow_shot_landed", mc -> {}, 4);
        // A heavy shot: held a second and a half, the small shards grown.
        act(mc -> { camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); mc.options.hideGui = false; draw.accept(true); }, 34);
        step("bow_heavy_eyes", mc -> {}, 1);
        act(mc -> { camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); mc.options.hideGui = true; }, 2);
        step("bow_heavy_front", turned, 1);
        act(mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 2);
        act(mc -> draw.accept(false), 1);
        step("bow_heavy_flight", mc -> {}, 1);
        // The last arrow, then a fresh bow for a great shot: held four seconds, the big crystals grown.
        act(mc -> draw.accept(true), 12);
        act(mc -> draw.accept(false), 10);
        act(mc -> press.run(), 6);
        act(mc -> { camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); mc.options.hideGui = false; draw.accept(true); }, 60);
        step("bow_great_charging_eyes", mc -> {}, 1);
        act(mc -> {}, 24);
        step("bow_great_eyes", mc -> {}, 1);
        act(mc -> { camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); mc.options.hideGui = true; }, 2);
        step("bow_great_front", turned, 1);
        act(mc -> camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 2);
        // Aimed a little down, at the pigs 16 blocks off (level, from the eyes, it would pass over them).
        step("bow_great_back", mc -> { mc.player.setXRot(5); mc.player.xRotO = 5; }, 2);
        act(mc -> draw.accept(false), 1);
        step("bow_great_launch_1", mc -> {}, 1);
        step("bow_great_launch_2", mc -> {}, 1);
        step("bow_great_impact_4", mc -> {}, 2);
        step("bow_great_impact_7", mc -> {}, 3);
        step("bow_great_impact_11", mc -> {}, 4);
        step("bow_great_impact_18", mc -> {}, 7);
        step("bow_great_impact_30", mc -> {}, 12);
        // Again, from their own eyes: the rings ahead along its way, and the blast among the pigs.
        act(mc -> press.run(), 4);
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            for (int i = 0; i < 5; i++) {
                var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
                pig.moveTo(o[0] - 3 + i * 1.5, o[1], o[2] + 16, 180, 0);
                pig.goalSelector.removeAllGoals(goal -> true);
                level.addFreshEntity(pig);
            }
        }), 2);
        act(mc -> { draw.accept(true); camera.accept(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); }, 84);
        act(mc -> { camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); mc.player.setYRot(0); mc.player.setXRot(5); mc.player.xRotO = 5; }, 2);
        act(mc -> draw.accept(false), 1);
        step("bow_great_eyes_launch", mc -> camera.accept(net.minecraft.client.CameraType.FIRST_PERSON), 1);
        step("bow_great_eyes_impact", mc -> {}, 2);
        step("bow_great_eyes_crown", mc -> {}, 5);
        step("bow_great_eyes_broken", mc -> {}, 14);
        act(mc -> { mc.options.hideGui = false; camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); }, 4);
        // In the hotbar, its flat icon with its arrows as its bar.
        act(mc -> press.run(), 6);
        step("bow_hotbar", mc -> {}, 2);
        // The three arrows held still in the air across the view, a shot, a heavy shot and a great shot, for a close look.
        act(mc -> { mc.options.hideGui = true; camera.accept(net.minecraft.client.CameraType.FIRST_PERSON); }, 2);
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            var shots = com.hooman.hypercrown.ability.PermafrostBow.Shot.values();
            for (int i = 0; i < shots.length; i++) {
                var arrow = new com.hooman.hypercrown.entity.FrostArrow(level, player, shots[i], 1);
                arrow.setNoGravity(true);
                arrow.moveTo(o[0] - 1.2, o[1] + 2.1 - i * 0.55, o[2] + 3.2, 0, 0);
                arrow.setDeltaMovement(0.004, 0, 0);
                level.addFreshEntity(arrow);
            }
        }), 4);
        step("bow_arrows_close", mc -> { mc.player.setXRot(10); mc.player.xRotO = 10; }, 3);
    }

    /** Shatter ages for the ice animation: a frame a tick, so a twentieth of a second apart. */
    private static final class IceFxAge {
        static float at(int frame) { return frame * 0.055f; }
    }

    private static void iceShots() {
        var demo = new com.hooman.hypercrown.client.fx.IceFx.Demo();
        double[] base = new double[3];
        // Stands {@code back} blocks south of the cluster, looking north at it, {@code pitch} degrees down.
        java.util.function.BiConsumer<Double, Float> view = (back, pitch) -> server(Minecraft.getInstance(), player ->
                player.connection.teleport(base[0], base[1], base[2] + back, 180, pitch));
        java.util.function.IntConsumer time = t -> server(Minecraft.getInstance(), player -> player.serverLevel().setDayTime(t));
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                var level = player.serverLevel();
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.setDayTime(3000);
                // A backdrop of coloured blocks behind the cluster, to see the world bend through the ice.
                net.minecraft.core.BlockPos o = player.blockPosition().offset(-5, 0, -10);
                var blocks = List.of(net.minecraft.world.level.block.Blocks.RED_WOOL, net.minecraft.world.level.block.Blocks.YELLOW_WOOL,
                        net.minecraft.world.level.block.Blocks.LIME_WOOL, net.minecraft.world.level.block.Blocks.BLUE_WOOL,
                        net.minecraft.world.level.block.Blocks.OAK_LOG, net.minecraft.world.level.block.Blocks.STONE_BRICKS,
                        net.minecraft.world.level.block.Blocks.PURPLE_WOOL, net.minecraft.world.level.block.Blocks.ORANGE_WOOL);
                for (int x = 0; x < 11; x++)
                    for (int y = 0; y < 3; y++)
                        if ((x + y) % 3 != 0) level.setBlock(o.offset(x, y, 0), blocks.get((x * 3 + y) % blocks.size()).defaultBlockState(), 2);
                level.setBlock(o.offset(2, 0, 3), net.minecraft.world.level.block.Blocks.GLOWSTONE.defaultBlockState(), 2);
            });
            base[0] = mc.player.getBlockX() + 0.5;
            base[1] = mc.player.getY();
            base[2] = mc.player.getBlockZ() - 5.5;
            demo.base = new net.minecraft.world.phys.Vec3(base[0], base[1], base[2]);
            com.hooman.hypercrown.client.fx.IceFx.demo = demo;
        }, 30);
        act(mc -> view.accept(5.5, 8f), 15);
        step("ice_day", mc -> {}, 5);
        step("ice_day_close", mc -> view.accept(3.2, 18f), 12);
        step("ice_day_far", mc -> view.accept(14.0, 3f), 12);
        step("ice_day_low", mc -> view.accept(3.6, -12f), 12);
        step("ice_sunset", mc -> { time.accept(12200); view.accept(5.5, 8f); }, 40);
        step("ice_night", mc -> time.accept(18000), 40);
        step("ice_night_close", mc -> view.accept(3.2, 18f), 12);
        act(mc -> { time.accept(3000); view.accept(5.5, 8f); }, 40);
        for (float g : new float[]{0.08f, 0.25f, 0.5f, 0.8f}) step("ice_grow_" + Math.round(g * 100), mc -> demo.grow = g, 4);
        for (float a : new float[]{0.06f, 0.25f, 0.6f, 1.1f}) step("ice_shatter_" + Math.round(a * 100), mc -> demo.shatterAge = a, 4);
        step("ice_row", mc -> { demo.shatterAge = -1; demo.grow = 1; demo.row = true; view.accept(6.5, 12f); }, 12);
        // An animation, a frame a tick: the cluster growing, the view going half round it (glints come and go), then breaking.
        act(mc -> { demo.row = false; demo.grow = 0; view.accept(4.5, 10f); }, 10);
        int frame = 0;
        for (int i = 0; i <= 16; i++) {
            float g = i / 16f;
            step(String.format("ice_anim_%03d", frame++), mc -> demo.grow = g, 1);
        }
        for (int i = 0; i < 40; i++) {
            double yaw = Math.toRadians(-60 + 120.0 * i / 39);
            step(String.format("ice_anim_%03d", frame++), mc -> server(mc, player -> player.connection.teleport(
                    base[0] + Math.sin(yaw) * 4.5, base[1], base[2] + Math.cos(yaw) * 4.5, (float) (180 - Math.toDegrees(yaw)), 10f)), 1);
        }
        for (int i = 0; i < 30; i++) {
            float age = IceFxAge.at(i);
            step(String.format("ice_anim_%03d", frame++), mc -> demo.shatterAge = age, 1);
        }
        act(mc -> {
            com.hooman.hypercrown.client.fx.IceFx.demo = null;
            mc.options.hideGui = false;
        }, 2);
    }

    private static void starShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        var STAR = com.hooman.hypercrown.ability.Ability.SHOOTING_STAR;
        int[] wallZ = new int[1];
        java.util.function.Consumer<String> where = label -> {
            Minecraft mc = Minecraft.getInstance();
            HypercrownMod.LOGGER.info("[star shots] {}: client {} speed {} flying {}", label, mc.player.position(),
                    String.format("%.2f", mc.player.getDeltaMovement().length()), mc.player.isFallFlying());
            server(mc, player -> HypercrownMod.LOGGER.info("[star shots] {}: server speed {} active {} boomed {} health {}", label,
                    String.format("%.2f", com.hooman.hypercrown.ability.CrownHelper.data(player).starSpeed),
                    com.hooman.hypercrown.ability.ShootingStar.active(player), com.hooman.hypercrown.ability.CrownHelper.data(player).starBoomed,
                    player.getHealth()));
        };
        Runnable press = () -> server(Minecraft.getInstance(), player -> {
            com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(STAR, 0, 0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, STAR, false, false);
        });
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            crownWith(mc, List.of(CatastropheGem.values()), S.withGemAura(false).withBlades(0));
            server(mc, player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.serverLevel().setDayTime(6000);
                player.connection.teleport(player.getX() - 300, player.getY(), player.getZ() + 200, 0, 0);
            });
        }, 30);
        act(mc -> {
            com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.CELESTIAL_SAPPHIRE);
            server(mc, player -> {
                // A thick stone wall far down the line of flight, for the crash.
                var level = player.serverLevel();
                net.minecraft.core.BlockPos o = player.blockPosition().offset(-12, -1, 700);
                wallZ[0] = o.getZ();
                for (int x = 0; x < 25; x++)
                    for (int y = 0; y < 40; y++)
                        for (int z = 0; z < 12; z++)
                            level.setBlock(o.offset(x, y, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
            });
        }, 15);
        // Launched, then gliding.
        step("star_launch", mc -> press.run(), 4);
        step("star_gliding", mc -> where.accept("gliding"), 16);
        // The throttle held.
        act(mc -> mc.options.keySprint.setDown(true), 20);
        step("star_speeding", mc -> where.accept("speeding"), 25);
        step("star_fast", mc -> where.accept("fast"), 15);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 3);
        step("star_fast_front", mc -> where.accept("from in front"), 3);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 3);
        step("star_fast_own", mc -> {}, 3);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 2);
        // Put a little way short of the wall, at the same speed, and into it.
        act(mc -> server(mc, player -> {
            // Absolute place, sent as a relative move so the client keeps its speed.
            player.connection.teleport(player.getX(), player.getY(), wallZ[0] - 36, player.getYRot(), player.getXRot(),
                    java.util.EnumSet.allOf(net.minecraft.world.entity.RelativeMovement.class));
        }), 3);
        step("star_closing_in", mc -> where.accept("closing in"), 3);
        act(mc -> {}, 3);
        step("star_crash", mc -> where.accept("crash"), 3);
        act(mc -> mc.options.keySprint.setDown(false), 1);
        step("star_crash_after", mc -> where.accept("after the crash"), 10);
        // Back from the wall a little, looking at what the crash left.
        act(mc -> server(mc, player -> {
            player.connection.teleport(player.getX() + 5, player.getY() + 2, player.getZ() - 9, 29, 10);
        }), 25);
        step("star_crater", mc -> where.accept("the crater"), 3);
        // A dive into the ground, throttle held: a crash there too.
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server(mc, player -> {
                player.connection.teleport(player.getX() - 40, player.getY() + 70, player.getZ() - 60, 0, 62);
                player.startFallFlying();
            });
        }, 3);
        act(mc -> mc.options.keySprint.setDown(true), 1);
        for (int i = 0; i < 30; i++) act(mc -> {}, 1);
        step("star_ground_crash", mc -> where.accept("ground crash"), 6);
        act(mc -> {
            mc.options.keySprint.setDown(false);
            server(mc, player -> player.connection.teleport(player.getX(), player.getY() + 3, player.getZ() - 8, 0, 25));
        }, 20);
        step("star_ground_crater", mc -> where.accept("ground crater"), 3);
        step("star_ended", mc -> press.run(), 10);
        step("star_floating", mc -> where.accept("ended"), 3);
    }

    /**
     * Pocket Dimension, played for real: the gateway breaking open in front of the wearer and seen from beside it; the
     * wearer walked into it; inside, looking out over the floor to its glowing edge, up at the tears in the sky, back at
     * the way out, and along an edge; a little stone hut set on the invisible floor; back out through the way out (to just
     * in front of the gateway, still open); and the gateway closed with a second press. Each stop is logged.
     */
    private static void pocketShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        var POCKET = com.hooman.hypercrown.ability.Ability.POCKET_DIMENSION;
        Vec3[] gate = new Vec3[1];
        java.util.function.Consumer<String> where = label -> server(Minecraft.getInstance(), player -> HypercrownMod.LOGGER.info(
                "[pocket shots] {}: {} {} gateway {}", label, player.level().dimension().location(), player.position(),
                com.hooman.hypercrown.pocket.PocketGateways.openFor(player.getUUID()) != null));
        Runnable press = () -> server(Minecraft.getInstance(), player -> {
            com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(POCKET, 0, 0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, POCKET, false, false);
            var open = com.hooman.hypercrown.pocket.PocketGateways.openFor(player.getUUID());
            if (open != null) gate[0] = open.middle();
        });
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), S.withGemAura(false).withBlades(0));
            server(mc, player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.serverLevel().setDayTime(6000);
                player.connection.teleport(player.getX() + 260, player.getY(), player.getZ() - 180, 0, 5);
            });
        }, 30);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.VOID_EMERALD), 15);
        // Torn open in front of the wearer: cracks, the tear opening, open.
        step("pocket_cracking", mc -> press.run(), 3);
        step("pocket_opening", mc -> {}, 9);
        step("pocket_open", mc -> where.accept("opened"), 25);
        // Seen from beside it.
        act(mc -> server(mc, player -> {
            player.connection.teleport(gate[0].x + 3.2, player.getY(), gate[0].z - 2.6, 0, 0);
            lookAt(player, gate[0]);
        }), 6);
        step("pocket_open_side", mc -> {}, 3);
        // Walked into it.
        act(mc -> server(mc, player -> player.connection.teleport(gate[0].x, gate[0].y - com.hooman.hypercrown.pocket.PocketDimension.GATE_HALF_HEIGHT,
                gate[0].z - 0.1, 0, 0)), 40);
        step("pocket_inside", mc -> where.accept("inside"), 3);
        act(mc -> server(mc, player -> player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, -35)), 6);
        step("pocket_sky", mc -> {}, 3);
        act(mc -> server(mc, player -> player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 5)), 6);
        step("pocket_way_out", mc -> {}, 3);
        // A little hut on the invisible floor, a few blocks off, and a torch.
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            net.minecraft.core.BlockPos o = net.minecraft.core.BlockPos.containing(player.getX() + 4, 1, player.getZ() + 3);
            for (int x = 0; x < 4; x++)
                for (int y = 0; y < 3; y++)
                    for (int z = 0; z < 4; z++)
                        if (x == 0 || x == 3 || z == 0 || z == 3 || y == 2)
                            level.setBlock(o.offset(x, y, z), (y == 2 ? net.minecraft.world.level.block.Blocks.DARK_OAK_PLANKS
                                    : net.minecraft.world.level.block.Blocks.STONE_BRICKS).defaultBlockState(), 2);
            level.setBlock(o.offset(1, 0, 0), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(o.offset(1, 1, 0), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(o.offset(-1, 0, 1), net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState(), 2);
            level.setBlock(o.offset(5, 0, 2), net.minecraft.world.level.block.Blocks.LANTERN.defaultBlockState(), 2);
            player.connection.teleport(player.getX() - 3, player.getY(), player.getZ() - 4, -30, 15);
        }), 20);
        step("pocket_built", mc -> {}, 3);
        // Along one of its edges.
        act(mc -> server(mc, player -> {
            double edge = com.hooman.hypercrown.pocket.PocketDimension.middleX(com.hooman.hypercrown.pocket.PocketDimension.cellAt(player.getX()))
                    + com.hooman.hypercrown.pocket.PocketDimension.HALF;
            player.connection.teleport(edge - 6, 1, 30, -150, 12);
        }), 30);
        step("pocket_edge", mc -> where.accept("at the edge"), 3);
        // Run at the wall (east): it stops them at the edge.
        act(mc -> server(mc, player -> player.connection.teleport(player.getX(), player.getY(), player.getZ(), -90, 20)), 5);
        for (int i = 0; i < 8; i++) act(mc -> mc.player.setDeltaMovement(1.0, mc.player.getDeltaMovement().y, 0), 2);
        step("pocket_edge_held", mc -> {
            where.accept("ran at the wall");
            HypercrownMod.LOGGER.info("[pocket shots] client after the wall: {}", mc.player.position());
        }, 3);
        // Out through the way out: back in front of the gateway, which is still open.
        act(mc -> server(mc, player -> {
            Vec3 exit = com.hooman.hypercrown.pocket.PocketDimension.exit(com.hooman.hypercrown.pocket.PocketDimension.cellAt(player.getX()));
            player.connection.teleport(exit.x, 1, exit.z + 0.1, 180, 0);
        }), 40);
        step("pocket_back_out", mc -> where.accept("back out"), 3);
        act(mc -> server(mc, player -> player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 0)), 4);
        step("pocket_back_gateway", mc -> {}, 3);
        // Closed with a second press.
        step("pocket_closing", mc -> press.run(), 5);
        step("pocket_closed", mc -> where.accept("closed"), 20);
    }

    /**
     * Crown Powers and the progression: the screen on a crown of five gems (one fully unlocked, one partly, the rest
     * locked; carrying two Crown Upgrader Is and a II), a move unlocked from it, passives chosen, the gem bar's locked
     * moves and a locked key pressed, the upgraders' and crown's tooltips, the Atelier's button and the manual's section.
     */
    private static void hyperswapShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        var A = com.hooman.hypercrown.ability.Ability.class;
        CatastropheGem SAPPHIRE = CatastropheGem.CELESTIAL_SAPPHIRE, EMERALD = CatastropheGem.VOID_EMERALD, RUBY = CatastropheGem.APOCALYPTIC_RUBY,
                FROST = CatastropheGem.FROST_TOPAZ;
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(SAPPHIRE, EMERALD, CatastropheGem.SHADOW_AMETHYST, RUBY, FROST), S.withBlades(0));
        }, 30);
        act(mc -> server(mc, player -> {
            ItemStack crown = com.hooman.hypercrown.ability.CrownHelper.wornCrown(player);
            com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown);
            com.hooman.hypercrown.crown.CrownMoves.setUnlocked(crown, SAPPHIRE, 1);
            crown.remove(ModRegistries.CROWN_HYPERSWAP.get());
            crown.remove(ModRegistries.CROWN_HYPERSWAP_AURA.get());
            com.hooman.hypercrown.crown.CrownGems.select(crown, SAPPHIRE);
            player.setGameMode(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.getInventory().items.clear();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            player.getInventory().setItem(1, new ItemStack(ModRegistries.HYPERSWAP_MODULE.get()));
            player.serverLevel().setDayTime(6000);
            var data = com.hooman.hypercrown.ability.CrownHelper.data(player);
            data.lastPvpTick = -10_000;
            data.noCooldowns = true;
        }), 20);
        step("hyperswap_powers_missing", mc -> com.hooman.hypercrown.client.CrownPowersScreen.openHyperswap(), 15);
        step("hyperswap_powers_installed", mc -> server(mc, player -> com.hooman.hypercrown.crown.CrownPowers.install(player)), 15);
        step("hyperswap_powers_keys", mc -> server(mc, player -> {
            com.hooman.hypercrown.crown.CrownPowers.assign(player, 0, com.hooman.hypercrown.ability.Ability.PERMAFROST);
            com.hooman.hypercrown.crown.CrownPowers.assign(player, 1, com.hooman.hypercrown.ability.Ability.BLINK);
            com.hooman.hypercrown.crown.CrownPowers.assign(player, 2, com.hooman.hypercrown.ability.Ability.BACKBLAST);
        }), 15);
        act(mc -> {
            mc.setScreen(null);
            mc.player.setXRot(8);
            mc.player.xRotO = 8;
        }, 5);
        step("hyperswap_bar", mc -> com.hooman.hypercrown.client.CrownBar.selectHyperswap(mc.player), 10);
        step("hyperswap_empty_key", mc -> server(mc, player -> player.displayClientMessage(
                net.minecraft.network.chat.Component.translatable("message.hypercrown.hyperswap.empty_key", 4), true)), 6);
        // The aura follows the moves used from it: the first key's gem at first, then each gem used.
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 10);
        step("hyperswap_aura_first", mc -> {}, 20);
        step("hyperswap_aura_void", mc -> server(mc, player -> com.hooman.hypercrown.ability.ActiveAbilities.handle(player,
                com.hooman.hypercrown.ability.Ability.BLINK, false, false)), 30);
        step("hyperswap_aura_ruby", mc -> server(mc, player -> {
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.BACKBLAST, false, false);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.BACKBLAST, false, true);
        }), 30);
        act(mc -> server(mc, player -> HypercrownMod.LOGGER.info("[hyperswap shots] on the slot {}, aura {}, keys {}",
                com.hooman.hypercrown.crown.Hyperswap.on(com.hooman.hypercrown.ability.CrownHelper.wornCrown(player)),
                com.hooman.hypercrown.crown.CrownGems.active(com.hooman.hypercrown.ability.CrownHelper.wornCrown(player)).gem(),
                java.util.Arrays.toString(com.hooman.hypercrown.crown.Hyperswap.keys(com.hooman.hypercrown.ability.CrownHelper.wornCrown(player))))), 1);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 5);
        step("hyperswap_bar_switch_back", mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, EMERALD), 10);
        step("hyperswap_module_tooltip", mc -> mc.setScreen(new TooltipPreview(new ItemStack(ModRegistries.HYPERSWAP_MODULE.get()), 8 + 8, 142 + 8)), 10);
        act(mc -> com.hooman.hypercrown.client.CrownBar.selectHyperswap(mc.player), 5);
        step("hyperswap_crown_tooltip", mc -> mc.setScreen(new TooltipPreview(com.hooman.hypercrown.ability.CrownHelper.wornCrown(mc.player).copy(),
                8 + 8 * 18 + 8, 142 + 8)), 10);
        step("hyperswap_powers_reopened", mc -> com.hooman.hypercrown.client.CrownPowersScreen.open(), 12);
        step("hyperswap_manual", mc -> com.hooman.hypercrown.client.CrownManualScreen.openAt("crown", 0), 10);
        act(mc -> mc.setScreen(null), 5);
    }

    private static void powersShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        CatastropheGem SAPPHIRE = CatastropheGem.CELESTIAL_SAPPHIRE, EMERALD = CatastropheGem.VOID_EMERALD, AMETHYST = CatastropheGem.SHADOW_AMETHYST;
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(SAPPHIRE, EMERALD, AMETHYST, CatastropheGem.APOCALYPTIC_RUBY, CatastropheGem.FROST_TOPAZ),
                    S.withGemAura(false).withBlades(0));
        }, 30);
        act(mc -> server(mc, player -> {
            ItemStack crown = com.hooman.hypercrown.ability.CrownHelper.wornCrown(player);
            for (CatastropheGem gem : CatastropheGem.values()) com.hooman.hypercrown.crown.CrownMoves.setUnlocked(crown, gem, 0);
            com.hooman.hypercrown.crown.CrownMoves.setUnlocked(crown, SAPPHIRE, 1);
            com.hooman.hypercrown.crown.CrownMoves.setUnlocked(crown, EMERALD, 3);
            crown.remove(ModRegistries.CROWN_PASSIVES.get());
            com.hooman.hypercrown.crown.CrownGems.select(crown, SAPPHIRE);
            player.setGameMode(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.getInventory().items.clear();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            player.getInventory().setItem(1, new ItemStack(ModRegistries.upgrader(1), 2));
            player.getInventory().setItem(2, new ItemStack(ModRegistries.upgrader(2)));
            player.getInventory().setItem(3, new ItemStack(ModRegistries.upgrader(3)));
            // No second copy of the crown in the inventory: the world's crown always goes back onto the head.
            player.serverLevel().setDayTime(6000);
            com.hooman.hypercrown.ability.CrownHelper.data(player).lastPvpTick = -10_000;
        }), 20);
        // Carrying only the Is and the II for the screen.
        act(mc -> server(mc, player -> player.getInventory().setItem(3, ItemStack.EMPTY)), 5);
        step("powers_sapphire", mc -> com.hooman.hypercrown.client.CrownPowersScreen.open(SAPPHIRE), 15);
        step("powers_shadow", mc -> com.hooman.hypercrown.client.CrownPowersScreen.open(AMETHYST), 10);
        step("powers_unlocked", mc -> server(mc, player -> com.hooman.hypercrown.crown.CrownPowers.unlock(player, AMETHYST, 1)), 15);
        step("powers_passives", mc -> {
            server(mc, player -> com.hooman.hypercrown.crown.CrownPowers.choosePassives(player, List.of("flight", "instant_mining", "status_immunity")));
            com.hooman.hypercrown.client.CrownPowersScreen.open(EMERALD);
        }, 15);
        act(mc -> mc.setScreen(null), 5);
        step("powers_hud_locked", mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, AMETHYST), 10);
        step("powers_locked_key", mc -> server(mc, player -> {
            var crown = com.hooman.hypercrown.ability.CrownHelper.wornCrown(player);
            HypercrownMod.LOGGER.info("[powers shots] active gem {}, Shadow Summon locked {}, on the active gem {}",
                    com.hooman.hypercrown.crown.CrownGems.active(crown).gem(),
                    com.hooman.hypercrown.ability.CrownHelper.locked(player, com.hooman.hypercrown.ability.Ability.SHADOW_SUMMON),
                    com.hooman.hypercrown.ability.CrownHelper.onActiveGem(player, com.hooman.hypercrown.ability.Ability.SHADOW_SUMMON));
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.SHADOW_SUMMON, false, false);
        }), 10);
        act(mc -> server(mc, player -> player.getInventory().setItem(3, new ItemStack(ModRegistries.upgrader(3)))), 5);
        step("powers_upgrader_tooltip", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(3), 8 + 3 * 18 + 8, 142 + 8)), 10);
        step("powers_crown_tooltip", mc -> mc.setScreen(new TooltipPreview(com.hooman.hypercrown.ability.CrownHelper.wornCrown(mc.player).copy(),
                8 + 8 * 18 + 8, 142 + 8)), 10);
        step("powers_atelier", mc -> com.hooman.hypercrown.client.CrownAtelierScreen.open(), 15);
        step("powers_manual", mc -> com.hooman.hypercrown.client.CrownManualScreen.openAt("crown", 0), 10);
        act(mc -> mc.setScreen(null), 5);
    }

    /**
     * Guiding Light used for real: the shaft of light as it starts, the light about the weapon hand (from in front), the
     * ring on the husk the next swing would hit (first person, the husk off the crosshair), a blow landing as a streak and a
     * star, and an arrow shot straight ahead curving onto a husk off to the side.
     */
    private static void guideShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        var GUIDE = com.hooman.hypercrown.ability.Ability.GUIDING_LIGHT;
        List<net.minecraft.world.entity.monster.Husk> husks = new ArrayList<>();
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            crownWith(mc, List.of(CatastropheGem.CELESTIAL_SAPPHIRE), S.withGemAura(false).withBlades(0));
            server(mc, player -> {
                player.getServer().setDifficulty(Difficulty.NORMAL, true);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.serverLevel().setDayTime(6000);
                player.serverLevel().setWeatherParameters(6000, 0, false, false);
                player.connection.teleport(player.getX() + 220, player.getY(), player.getZ() - 260, 0, 0);
            });
        }, 60);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.CELESTIAL_SAPPHIRE), 10);
        act(mc -> server(mc, player -> {
            // Facing south: the player's right is west (-X). One husk ahead and to the right, one further off to the left.
            for (double[] at : new double[][]{{-1.3, 3.4}, {4.5, 11}}) {
                var husk = net.minecraft.world.entity.EntityType.HUSK.create(player.serverLevel());
                husk.moveTo(player.getX() + at[0], player.getY(), player.getZ() + at[1], 180, 0);
                husk.setNoAi(true);
                husk.setPersistenceRequired();
                player.serverLevel().addFreshEntity(husk);
                husks.add(husk);
            }
            com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(GUIDE, 0, 0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, GUIDE, false, false);
        }), 3);
        step("guide_start", mc -> {}, 4);
        step("guide_light", mc -> {}, 8);
        step("guide_hand", mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 16);
        // Mid-swing: the light goes with the hand (it used to hang at the hip).
        step("guide_hand_swing", mc -> mc.player.swing(InteractionHand.MAIN_HAND), 2);
        act(mc -> {}, 6);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 4);
        step("guide_mark", mc -> {}, 4);
        step("guide_hit", mc -> {
            mc.player.swing(InteractionHand.MAIN_HAND);
            server(mc, player -> player.attack(husks.get(0)));
        }, 2);
        step("guide_hit_star", mc -> {}, 2);
        act(mc -> server(mc, player -> husks.get(0).discard()), 10);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 4);
        act(mc -> server(mc, player -> player.serverLevel().getEntities(net.minecraft.world.entity.EntityType.SLIME,
                player.getBoundingBox().inflate(96), slime -> true).forEach(net.minecraft.world.entity.Entity::discard)), 1);
        step("guide_arrow", mc -> server(mc, player -> {
            var arrow = new net.minecraft.world.entity.projectile.Arrow(player.serverLevel(), player, new ItemStack(net.minecraft.world.item.Items.ARROW), null);
            arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 1.5f, 0);
            player.serverLevel().addFreshEntity(arrow);
            HypercrownMod.LOGGER.info("[guide shots] arrow curving onto {}", com.hooman.hypercrown.ability.GuidingLight.homingOn(arrow));
        }), 2);
        step("guide_arrow_curve", mc -> {}, 3);
        step("guide_arrow_hit", mc -> {}, 4);
        act(mc -> server(mc, player -> {
            HypercrownMod.LOGGER.info("[guide shots] the far husk has {} health", husks.get(1).getHealth());
            husks.forEach(net.minecraft.world.entity.Entity::discard);
            com.hooman.hypercrown.ability.GuidingLight.end(player);
            player.getServer().setDifficulty(Difficulty.PEACEFUL, true);
        }), 5);
    }


    /**
     * The item icons at Minecraft's own 16x16, beside vanilla items: the inventory filled with the mod's items and some
     * vanilla ones, at GUI scales 2 and 4, a gem held in the hand, and a few lying on the ground.
     */
    private static void iconShots() {
        act(mc -> {
            mc.setScreen(null);
            scale(mc, 2);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                var inventory = player.getInventory();
                inventory.items.clear();
                List<ItemStack> stacks = new ArrayList<>();
                for (var item : new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.DIAMOND, net.minecraft.world.item.Items.EMERALD,
                        net.minecraft.world.item.Items.AMETHYST_SHARD, net.minecraft.world.item.Items.NETHER_STAR, net.minecraft.world.item.Items.ECHO_SHARD,
                        net.minecraft.world.item.Items.TOTEM_OF_UNDYING, net.minecraft.world.item.Items.ENCHANTED_BOOK, net.minecraft.world.item.Items.HEART_OF_THE_SEA,
                        net.minecraft.world.item.Items.GOLDEN_APPLE})
                    stacks.add(new ItemStack(item));
                for (CatastropheGem gem : CatastropheGem.values()) stacks.add(gem.stack());
                for (CatastropheGem gem : CatastropheGem.values()) stacks.add(new ItemStack(ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(gem).get()));
                for (var item : List.of(ModRegistries.ABYSSAL_EYE.get(), ModRegistries.SCULK_HEART.get(), ModRegistries.APEX_CORE.get(),
                        ModRegistries.upgrader(1), ModRegistries.upgrader(2), ModRegistries.upgrader(3), ModRegistries.CROWN_MANUAL.get(),
                        ModRegistries.STRIDER_GEM.get(), ModRegistries.BULWARK_GEM.get(), ModRegistries.EDGE_GEM.get(), ModRegistries.GRAVITY_GEM.get(),
                        ModRegistries.SOUL_SHARD.get(), ModRegistries.TACTICAL_CROWN.get()))
                    stacks.add(new ItemStack(item));
                for (int i = 0; i < stacks.size() && i < inventory.items.size(); i++) inventory.items.set(i, stacks.get(i));
                player.serverLevel().setDayTime(6000);
            });
            mc.player.getInventory().selected = 0;
        }, 30);
        act(mc -> {
            var sprite = mc.getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS).apply(com.hooman.hypercrown.HypercrownMod.id("item/chaos_dice"));
            com.hooman.hypercrown.HypercrownMod.LOGGER.info("[uishots] chaos_dice sprite {} {}x{} frames={} ticker={}", sprite.contents().name(),
                    sprite.contents().width(), sprite.contents().height(), sprite.contents().getUniqueFrames().count(), sprite.createTicker() != null);
        }, 1);
        step("icons_inventory", mc -> mc.setScreen(new InventoryScreen(mc.player)), 15);
        act(mc -> { mc.setScreen(null); scale(mc, 4); }, 5);
        step("icons_inventory_scale4", mc -> mc.setScreen(new InventoryScreen(mc.player)), 15);
        act(mc -> { mc.setScreen(null); scale(mc, 2); }, 5);
        act(mc -> server(mc, player -> {
            player.getInventory().items.clear();
            for (int i = 0; i < 9; i++)
                player.getInventory().items.set(i, List.of(CatastropheGem.CELESTIAL_SAPPHIRE.stack(), new ItemStack(net.minecraft.world.item.Items.DIAMOND),
                        new ItemStack(ModRegistries.ARTIFACTS.get(com.hooman.hypercrown.relic.Artifact.CHAOS_DICE).get()),
                        new ItemStack(ModRegistries.ARTIFACTS.get(com.hooman.hypercrown.relic.Artifact.RUBBER_CHICKEN_OF_DESTINY).get()),
                        new ItemStack(net.minecraft.world.item.Items.POTION), new ItemStack(ModRegistries.APEX_CORE.get()),
                        new ItemStack(net.minecraft.world.item.Items.COOKIE),
                        new ItemStack(ModRegistries.ARTIFACTS.get(com.hooman.hypercrown.relic.Artifact.GRANDMAS_LAST_COOKIE).get()),
                        new ItemStack(ModRegistries.upgrader(2))).get(i));
            for (int i = 0; i < 4; i++) {
                ItemStack stack = i % 2 == 0 ? CatastropheGem.values()[i].stack() : new ItemStack(net.minecraft.world.item.Items.EMERALD);
                var drop = new net.minecraft.world.entity.item.ItemEntity(player.serverLevel(), player.getX() - 1.5 + i, player.getY(), player.getZ() + 2.5, stack, 0, 0, 0);
                drop.setNoPickUpDelay();
                drop.setPickUpDelay(32767);
                player.serverLevel().addFreshEntity(drop);
            }
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 35);
        }), 20);
        step("icons_hotbar_held", mc -> mc.player.getInventory().selected = 0, 10);
        // The Chaos Dice's animation over a loop (it is in the third hotbar slot): a shot every 3 ticks, to see it move.
        for (int i = 0; i < 40; i++) step(String.format("icons_dice_%02d", i), mc -> {}, 3);
        act(mc -> mc.setScreen(null), 5);
    }

    /**
     * A grand Hyperwarp, up close (its length lowered for the shots): the warper looks at the far end, 60 blocks off and
     * 30 up in open air, while space cracks there, then comes out of the hole it opens and floats down, looking back up
     * at it as it stays open and closes.
     */
    private static void grandWarpShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        int[] target = new int[3];
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), S.withGemAura(false).withBlades(0));
            server(mc, player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.serverLevel().setDayTime(6000);
                player.serverLevel().setWeatherParameters(6000, 0, false, false);
                var level = player.serverLevel();
                int x = (int) player.getX() - 500, z = (int) player.getZ() + 400;
                int y = level.getChunk(x >> 4, z >> 4).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
                player.connection.teleport(x + 0.5, y, z + 0.5, 0, 0);
            });
        }, 80);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.VOID_EMERALD), 15);
        step("grand_rift_starting", mc -> server(mc, player -> {
            com.hooman.hypercrown.ability.Hyperwarp.grandDistance = 30;
            var data = com.hooman.hypercrown.ability.CrownHelper.data(player);
            data.startCooldown(com.hooman.hypercrown.ability.Ability.HYPERWARP, 0, 0);
            target[0] = (int) Math.floor(player.getX());
            target[1] = (int) Math.floor(player.getY()) + 30;
            target[2] = (int) Math.floor(player.getZ()) + 60;
            lookAt(player, new Vec3(target[0] + 0.5, target[1] + 1, target[2] + 0.5));
            com.hooman.hypercrown.ability.ActiveAbilities.target(player, com.hooman.hypercrown.ability.Ability.HYPERWARP, target[0], target[2], target[1]);
        }), 25);
        step("grand_rift_spreading", mc -> {}, 30);
        step("grand_rift_full", mc -> {}, 33);
        // ~100 ticks in: the shatter, and out of the hole.
        step("grand_shatter", mc -> {}, 9);
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server(mc, player -> {
                HypercrownMod.LOGGER.info("[grand warp shots] arrived at {} (picked {} {} {}), floating {}", player.position(),
                        target[0], target[1], target[2], com.hooman.hypercrown.ability.Hyperwarp.floating(player));
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, -40);
            });
        }, 14);
        step("grand_hole", mc -> {}, 3);
        step("grand_hole_open", mc -> {}, 25);
        step("grand_hole_closing", mc -> {}, 25);
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            com.hooman.hypercrown.ability.Hyperwarp.grandDistance = com.hooman.hypercrown.crown.CrownTuning.WARP_GRAND_DISTANCE;
        }, 5);
    }

    /**
     * The ultimates, played for real by the harness's own player. Hyperwarp: the crown's map opened by its key (what has
     * been seen, the player, a mark), a place picked and the map framed on it, zoomed out to show its reach about the
     * middle of the world; then space cracking (first person and from behind), the shatter, and the arrival, looking back
     * at the hole left behind. True Orbital: its map with the crater and shockwave drawn at the target, the call (a column
     * of light from the wearer), and the strike watched from 40 blocks off: landing, held, fading, the crater after, and the
     * shaft from its rim. Where things are is logged.
     */
    private static void ultimateShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        var WARP = com.hooman.hypercrown.ability.Ability.HYPERWARP;
        var ORBITAL = com.hooman.hypercrown.ability.Ability.TRUE_ORBITAL;
        int[] target = new int[2];
        Runnable openWarp = () -> server(Minecraft.getInstance(), player -> {
            com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(WARP, 0, 0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, WARP, false, false);
        });
        Runnable openOrbital = () -> server(Minecraft.getInstance(), player -> {
            com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(ORBITAL, 0, 0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, ORBITAL, false, false);
        });
        java.util.function.Consumer<Minecraft> confirm = mc -> {
            if (mc.screen instanceof com.hooman.hypercrown.client.map.CrownMapScreen map) map.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0);
            else HypercrownMod.LOGGER.info("[ultimate shots] no map open to confirm");
        };
        java.util.function.BiConsumer<Integer, Double> frame = (ahead, zoom) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof com.hooman.hypercrown.client.map.CrownMapScreen map) map.show(target[0], target[1], zoom);
            else HypercrownMod.LOGGER.info("[ultimate shots] the map didn't open");
        };
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), S.withGemAura(false).withBlades(0));
            server(mc, player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.serverLevel().setDayTime(6000);
                player.serverLevel().setWeatherParameters(6000, 0, false, false);
                var level = player.serverLevel();
                int x = (int) player.getX() + 700, z = (int) player.getZ() - 300;
                int y = level.getChunk(x >> 4, z >> 4).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
                player.connection.teleport(x + 0.5, y, z + 0.5, 0, 10);
            });
        }, 80);
        act(mc -> com.hooman.hypercrown.client.map.CrownMap.readAround(mc.player, 10), 4);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.VOID_EMERALD), 15);

        // Hyperwarp: the map, a place picked 48 blocks ahead, its reach.
        step("ult_map_hyperwarp", mc -> {
            target[0] = (int) Math.floor(mc.player.getX());
            target[1] = (int) Math.floor(mc.player.getZ()) + 48;
            com.hooman.hypercrown.client.map.CrownMap.addMark(target[0] + 30, target[1] - 70);
            openWarp.run();
        }, 10);
        step("ult_map_hyperwarp_target", mc -> frame.accept(48, 2.0), 3);
        step("ult_map_hyperwarp_reach", mc -> frame.accept(48, 1 / 48.0), 3);
        act(mc -> frame.accept(48, 1.0), 2);
        // Warping: space cracks (first person, then from behind), then shatters.
        act(confirm, 2);
        step("ult_warp_cracking", mc -> {}, 18);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 1);
        step("ult_warp_cracking_behind", mc -> {}, 14);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 1);
        step("ult_warp_cracking_late", mc -> {}, 16);
        // ~60 ticks in: the shatter.
        step("ult_warp_shatter", mc -> {}, 4);
        step("ult_warp_shards", mc -> server(mc, player -> HypercrownMod.LOGGER.info("[ultimate shots] warped to {} (picked {} {})",
                player.position(), target[0], target[1])), 2);
        step("ult_warp_arrived", mc -> {}, 14);
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server(mc, player -> player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 5));
        }, 3);
        step("ult_warp_left_behind", mc -> {}, 3);
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            for (var mark : new java.util.ArrayList<>(com.hooman.hypercrown.client.map.CrownMap.marks()))
                com.hooman.hypercrown.client.map.CrownMap.removeMark(mark);
        }, 40);

        // True Orbital: the map, the call, the strike watched from 40 blocks off.
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.CELESTIAL_SAPPHIRE), 15);
        act(mc -> server(mc, player -> player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 12)), 4);
        step("ult_map_orbital", mc -> {
            target[0] = (int) Math.floor(mc.player.getX());
            target[1] = (int) Math.floor(mc.player.getZ()) + 40;
            openOrbital.run();
        }, 10);
        step("ult_map_orbital_target", mc -> frame.accept(40, 3.0), 3);
        act(confirm, 1);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 1);
        step("ult_orbital_call", mc -> {}, 6);
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                var level = player.serverLevel();
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target[0], target[1]);
                lookAt(player, new Vec3(target[0] + 0.5, y + 6, target[1] + 0.5));
            });
        }, 8);
        // ~20 ticks after it was picked: the strike.
        step("ult_orbital_strike", mc -> {}, 3);
        step("ult_orbital_beam", mc -> {}, 10);
        step("ult_orbital_fading", mc -> {}, 22);
        step("ult_orbital_after", mc -> {}, 40);
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target[0] + 11, target[1]);
            int bottom = com.hooman.hypercrown.ability.TrueOrbital.bottom(level, target[0], level.getMaxBuildHeight() - 1, target[1]);
            HypercrownMod.LOGGER.info("[ultimate shots] the shaft at {} {}: open down to {} ({} at the bottom)", target[0], target[1], bottom,
                    level.getBlockState(new net.minecraft.core.BlockPos(target[0], bottom, target[1])));
            // Hovering over it (the rim is burning, the shaft full of lava).
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.clearFire();
            player.connection.teleport(target[0] + 14.5, top + 10, target[1] + 0.5, 90, 35);
        }), 20);
        step("ult_orbital_crater", mc -> {}, 3);
        act(mc -> server(mc, player -> {
            player.clearFire();
            player.connection.teleport(target[0] + 0.5, player.getY() + 6, target[1] - 3.5, 0, 75);
        }), 10);
        step("ult_orbital_shaft", mc -> {}, 3);
    }

    /**
     * Shadowstalk, played for real by the harness's own (ticking) player: into the shadows, forward through a stone room's
     * wall and into it, on until an obsidian wall stops them, down through the ground until bedrock does, and out again
     * inside the ground (brought up to the nearest open place). Where the player ends up at each stop is logged.
     */
    private static void shadowstalkShots() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        java.util.function.Consumer<String> where = label -> {
            Minecraft mc = Minecraft.getInstance();
            HypercrownMod.LOGGER.info("[shadowstalk shots] {}: client {} phased={}", label, mc.player.position(), com.hooman.hypercrown.ability.Shadowstalk.localPhased);
            server(mc, player -> HypercrownMod.LOGGER.info("[shadowstalk shots] {}: server {} phased={} flying={} cooldown={}", label, player.position(),
                    com.hooman.hypercrown.ability.Shadowstalk.phased(player), player.getAbilities().flying,
                    com.hooman.hypercrown.ability.CrownHelper.data(player).remaining(com.hooman.hypercrown.ability.Ability.SHADOWSTALK,
                            com.hooman.hypercrown.ability.CrownHelper.serverTime(player))));
        };
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.values()), S.withGemAura(false));
            server(mc, player -> {
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.serverLevel().setDayTime(6000);
                player.connection.teleport(player.getX() + 120, player.getY(), player.getZ() + 120, 0, 0);
            });
        }, 30);
        act(mc -> server(mc, player -> {
            // Facing south (+Z): a hollow stone room 4 to 10 blocks ahead, with a chest and a lantern, and a wall of obsidian beyond it.
            var level = player.serverLevel();
            net.minecraft.core.BlockPos o = player.blockPosition();
            for (int x = -3; x <= 3; x++)
                for (int y = 0; y <= 4; y++)
                    for (int z = 4; z <= 10; z++) {
                        boolean shell = x == -3 || x == 3 || y == 0 || y == 4 || z == 4 || z == 10;
                        level.setBlockAndUpdate(o.offset(x, y, z), shell ? net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState()
                                : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    }
            level.setBlockAndUpdate(o.offset(0, 1, 9), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.ChestBlock.FACING, net.minecraft.core.Direction.NORTH));
            level.setBlockAndUpdate(o.offset(2, 1, 9), net.minecraft.world.level.block.Blocks.LANTERN.defaultBlockState());
            level.setBlockAndUpdate(o.offset(-2, 1, 5), net.minecraft.world.level.block.Blocks.LANTERN.defaultBlockState());
            for (int x = -5; x <= 5; x++)
                for (int y = 0; y <= 5; y++) level.setBlockAndUpdate(o.offset(x, y, 15), net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState());
        }), 20);
        step("shadow_before", mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.SHADOW_AMETHYST), 10);
        step("shadow_in", mc -> server(mc, player -> com.hooman.hypercrown.ability.ActiveAbilities.handle(player,
                com.hooman.hypercrown.ability.Ability.SHADOWSTALK, false, false)), 12);
        act(mc -> where.accept("in"), 2);
        // Forward into the room's wall and through it.
        act(mc -> mc.options.keyUp.setDown(true), 13);
        step("shadow_in_the_wall", mc -> mc.options.keyUp.setDown(false), 4);
        act(mc -> mc.options.keyUp.setDown(true), 6);
        act(mc -> mc.options.keyUp.setDown(false), 6);
        step("shadow_inside_the_room", mc -> where.accept("inside the room"), 4);
        // On until the obsidian stops them.
        act(mc -> mc.options.keyUp.setDown(true), 40);
        act(mc -> mc.options.keyUp.setDown(false), 8);
        act(mc -> where.accept("against the obsidian"), 2);
        step("shadow_against_obsidian", mc -> {}, 2);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 4);
        step("shadow_against_obsidian_third", mc -> {}, 4);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 2);
        // Down through the ground until bedrock stops them.
        act(mc -> mc.options.keyShift.setDown(true), 30);
        act(mc -> mc.options.keyShift.setDown(false), 6);
        act(mc -> where.accept("on bedrock"), 2);
        step("shadow_underground", mc -> {}, 2);
        // Out, inside the ground: up to the nearest open place.
        step("shadow_out", mc -> server(mc, player -> com.hooman.hypercrown.ability.ActiveAbilities.handle(player,
                com.hooman.hypercrown.ability.Ability.SHADOWSTALK, false, false)), 12);
        act(mc -> where.accept("out"), 2);
        step("shadow_cooldown_card", mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.TIME_QUARTZ), 4);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.SHADOW_AMETHYST), 4);
        step("shadow_cooldown_card_amethyst", mc -> {}, 6);
    }

    /**
     * Fixes from the design sheet's bug list: the title sequence's letters (which other mods' HUD layers could hide), a
     * tooltip over the atelier's gem strip, and the wings spread while gliding with all ten gems.
     */
    /** Runs a sequence of shots: the first sets something off, the rest wait to the given ticks after it. */
    /** Like {@link #sequence}, but {@code camera} is put back before every frame (something may have taken it). */
    private static void watched(String prefix, Consumer<Minecraft> camera, int... ticks) {
        for (int i = 0; i < ticks.length; i++) {
            int wait = i == 0 ? ticks[0] : ticks[i] - ticks[i - 1];
            act(camera, Math.max(1, wait - 1));
            step(prefix + String.format("%02d", ticks[i]), camera, 1);
        }
        act(mc -> {}, 20);
    }

    private static void sequence(String prefix, Consumer<Minecraft> fire, int... ticks) {
        for (int i = 0; i < ticks.length; i++) {
            int wait = i == 0 ? ticks[0] : ticks[i] - ticks[i - 1];
            Consumer<Minecraft> setup = i == 0 ? fire : mc -> {};
            step(prefix + String.format("%02d", ticks[i]), setup, wait);
        }
        act(mc -> {}, 70);
    }

    /** A large ruby blast's mushroom cloud, 32 blocks off, over its twelve seconds; then a large jet seen side on. */
    private static void rubyCloudShots() {
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, player -> {
                player.serverLevel().setDayTime(6000);
                lookAt(player, player.position().add(0, 9, 32));
            });
        }, 30);
        sequence("rubycloud_", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.play(player.serverLevel(),
                player.position().add(0, 0, 32), 8, null)), 4, 20, 45, 80, 110, 150, 190, 235);
        act(mc -> server(mc, player -> lookAt(player, player.position().add(0, 2, 24))), 10);
        sequence("rubycloud_jet_", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.jet(player.serverLevel(),
                player.position().add(-12, 2, 26), 8, new Vec3(1, 0.1, 0))), 3, 8, 16, 30, 50);
        sequence("rubycloud_wide_", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.jet(player.serverLevel(),
                player.position().add(-8, 2, 20), 5, new Vec3(1, 0.1, 0), 1)), 3, 8, 20);
        act(mc -> mc.options.hideGui = false, 2);
    }

    /** Fires one of the ruby's moves for real, as if its key were pressed (a full charge, for Backblast). */
    private static void rubyMove(ServerPlayer player, com.hooman.hypercrown.ability.Ability move) {
        var data = com.hooman.hypercrown.ability.CrownHelper.data(player);
        data.startCooldown(move, 0, 0);
        data.lastPvpTick = -10_000;
        com.hooman.hypercrown.crown.CrownGems.select(com.hooman.hypercrown.ability.CrownHelper.wornCrown(player), CatastropheGem.APOCALYPTIC_RUBY);
        com.hooman.hypercrown.ability.ActiveAbilities.handle(player, move, false, false);
        if (move == com.hooman.hypercrown.ability.Ability.BACKBLAST) {
            com.hooman.hypercrown.ability.RubyMoves.startCharge(player, com.hooman.hypercrown.ability.CrownHelper.serverTime(player) - 40);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, move, false, true);
        }
    }

    /** Still husks (no goals) to show what a move does to creatures. */
    private static void husks(ServerPlayer player, Vec3... at) {
        for (Vec3 pos : at) {
            var husk = net.minecraft.world.entity.EntityType.HUSK.create(player.serverLevel());
            husk.moveTo(pos.x, pos.y, pos.z, 180, 0);
            husk.goalSelector.removeAllGoals(goal -> true);
            husk.targetSelector.removeAllGoals(goal -> true);
            player.serverLevel().addFreshEntity(husk);
        }
    }

    /** Views the world from a fixed point (an invisible armour stand), looking toward {@code at}: a move seen from the side. */
    private static void fixedCamera(Minecraft mc, int[] stand, Vec3 from, Vec3 at) {
        server(mc, player -> {
            var level = player.serverLevel();
            var old = stand[0] == 0 ? null : level.getEntity(stand[0]);
            if (old != null) old.discard();
            var camera = new net.minecraft.world.entity.decoration.ArmorStand(level, from.x, from.y, from.z);
            camera.setInvisible(true);
            camera.setNoGravity(true);
            Vec3 d = at.subtract(from.add(0, camera.getEyeHeight(), 0));
            float yaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90);
            float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
            camera.moveTo(from.x, from.y, from.z, yaw, pitch);
            camera.setYHeadRot(yaw);
            level.addFreshEntity(camera);
            stand[0] = camera.getId();
        });
    }

    /** The ruby's crown moves played for real, seen from the side: Backblast (a full charge), Third Law (fast), Liftoff on husks. */
    /**
     * The sparring fixes of Dec 27: an elytra bot taking off against a player (its doings logged with [sparfix]), a bot
     * stepping round a cobweb, the Solar Opal's sunburst on a crouching head and one looking down, and Whiteout keeping a
     * player in colour (run it with Iris and a pack in run-uishots too, for the pack's path).
     */
    private static void sparFixShots() {
        double[] o = new double[3];
        int[] stand = new int[1];
        Consumer<Minecraft> watch = mc -> {
            var camera = mc.level.getEntity(stand[0]);
            if (camera != null) mc.setCameraEntity(camera);
        };
        Consumer<Minecraft> log = mc -> server(mc, player -> {
            for (var bot : com.hooman.hypercrown.bot.SparringBots.all())
                com.hooman.hypercrown.HypercrownMod.LOGGER.info("[sparfix] t={} {} doing={} flying={} ground={} y={} dist={} chest={}", player.level().getGameTime(),
                        bot.getGameProfile().getName(), bot.doing(), bot.isFallFlying(), bot.onGround(), String.format("%.1f", bot.getY() - o[1]),
                        String.format("%.1f", bot.distanceTo(player)), bot.getItemBySlot(EquipmentSlot.CHEST).getItem());
        });
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            scale(mc, 2);
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            o[0] = mc.player.getBlockX() + 0.5 + 400; o[1] = mc.player.getY(); o[2] = mc.player.getBlockZ() + 0.5;
            server(mc, player -> {
                var level = player.serverLevel();
                player.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, player.getServer());
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.setDayTime(6000);
                player.connection.teleport(o[0], o[1] + 40, o[2], 0, 0);
            });
        }, 40);
        // A flat stone floor to fight on, open sky above.
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(o[0]), (int) Math.floor(o[2]));
            o[1] = top;
            var base = net.minecraft.core.BlockPos.containing(o[0], top - 1, o[2]);
            for (int x = -24; x <= 24; x++)
                for (int z = -24; z <= 24; z++) {
                    level.setBlock(base.offset(x, 0, z), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                    for (int y = 1; y < 30; y++) level.setBlock(base.offset(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 20 * 600, 4, false, false));
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 20 * 600, 4, false, false));
            player.connection.teleport(o[0], o[1], o[2], 0, 0);
        }), 30);
        // An elytra bot, as it would be spawned beside you, fighting you.
        act(mc -> {
            server(mc, player -> com.hooman.hypercrown.bot.SparringBots.spawn(player.serverLevel(), new Vec3(o[0], o[1], o[2] + 4), 180,
                    com.hooman.hypercrown.bot.BotSkill.NORMAL, com.hooman.hypercrown.bot.BotKit.ELYTRA, List.of(), null, player));
            fixedCamera(mc, stand, new Vec3(o[0] + 16, o[1] + 4, o[2] - 10), new Vec3(o[0], o[1] + 10, o[2] + 4));
        }, 5);
        for (int i = 0; i < 80; i++) act(i % 2 == 0 ? watch.andThen(log) : watch, 5);
        watched("sparfix_elytra_", watch.andThen(log), 10, 30, 50, 70, 90, 110, 130, 150);
        act(mc -> {
            mc.setCameraEntity(mc.player);
            server(mc, player -> { for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot); });
        }, 10);
        // A sword bot coming at you through a gap beside a cobweb: it steps round it, and leaves it.
        act(mc -> {
            server(mc, player -> {
                var level = player.serverLevel();
                player.connection.teleport(o[0], o[1], o[2], 180, 0);
                var web = net.minecraft.core.BlockPos.containing(o[0], o[1], o[2] + 5);
                level.setBlock(web, net.minecraft.world.level.block.Blocks.COBWEB.defaultBlockState(), 2);
                level.setBlock(web.above(), net.minecraft.world.level.block.Blocks.COBWEB.defaultBlockState(), 2);
                com.hooman.hypercrown.bot.SparringBots.spawn(level, new Vec3(o[0], o[1], o[2] + 10), 180,
                        com.hooman.hypercrown.bot.BotSkill.NORMAL, com.hooman.hypercrown.bot.BotKit.SWORD_NOSHIELD, List.of(), null, player);
            });
            fixedCamera(mc, stand, new Vec3(o[0] + 9, o[1] + 3, o[2] + 5), new Vec3(o[0], o[1] + 1, o[2] + 5));
        }, 5);
        watched("sparfix_web_", watch.andThen(log), 10, 20, 30, 45, 60);
        act(mc -> {
            mc.setCameraEntity(mc.player);
            server(mc, player -> {
                com.hooman.hypercrown.HypercrownMod.LOGGER.info("[sparfix] web still there: {}", player.level().getBlockState(
                        net.minecraft.core.BlockPos.containing(o[0], o[1], o[2] + 5)).is(net.minecraft.world.level.block.Blocks.COBWEB));
                for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot);
                player.level().setBlock(net.minecraft.core.BlockPos.containing(o[0], o[1], o[2] + 5), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                player.level().setBlock(net.minecraft.core.BlockPos.containing(o[0], o[1] + 1, o[2] + 5), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            });
        }, 10);
        // The Solar Opal's sunburst: standing, crouching, looking down, looking up.
        act(mc -> {
            crownWith(mc, List.of(CatastropheGem.SOLAR_OPAL), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withBlades(0));
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }, 30);
        java.util.function.BiConsumer<Float, Float> look = (yaw, pitch) -> {
            var p = Minecraft.getInstance().player;
            p.setYRot(yaw); p.yRotO = yaw; p.setXRot(pitch); p.xRotO = pitch;
        };
        step("sparfix_solar_standing", mc -> look.accept(0f, 0f), 6);
        step("sparfix_solar_crouching", mc -> { look.accept(0f, 0f); mc.options.keyShift.setDown(true); }, 10);
        step("sparfix_solar_down", mc -> { mc.options.keyShift.setDown(false); look.accept(0f, 70f); }, 10);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT), 3);
        step("sparfix_solar_up_front", mc -> look.accept(0f, -60f), 6);
        step("sparfix_solar_crouching_front", mc -> { look.accept(0f, 0f); mc.options.keyShift.setDown(true); }, 10);
        act(mc -> {
            mc.options.keyShift.setDown(false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.SOLAR_OPAL), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(0));
        }, 5);
        // Whiteout: a stand-in wearer behind us calls it; a bot ahead stays in colour.
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            player.connection.teleport(o[0], o[1], o[2], 0, 8);
            var bot = com.hooman.hypercrown.bot.SparringBots.spawn(level, new Vec3(o[0] + 1, o[1], o[2] + 6), 180,
                    com.hooman.hypercrown.bot.BotSkill.NORMAL, com.hooman.hypercrown.bot.BotKit.ALL_ROUND, List.of(), null, null);
            bot.setPassive(true);
            var far = com.hooman.hypercrown.bot.SparringBots.spawn(level, new Vec3(o[0] - 3, o[1], o[2] + 22), 180,
                    com.hooman.hypercrown.bot.BotSkill.NORMAL, com.hooman.hypercrown.bot.BotKit.SWORD, List.of(), null, null);
            far.setPassive(true);
            var fake = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Stormcaller"));
            fake.moveTo(o[0], o[1], o[2] - 6, 0, 0);
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            com.hooman.hypercrown.crown.CrownGems.add(crown, CatastropheGem.FROST_TOPAZ, false);
            com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown);
            com.hooman.hypercrown.crown.CrownGems.select(crown, CatastropheGem.FROST_TOPAZ);
            fake.setItemSlot(EquipmentSlot.HEAD, crown);
            com.hooman.hypercrown.ability.Whiteout.use(fake);
        }), 1);
        step("sparfix_whiteout_inside", mc -> look.accept(0f, 8f), 80);
        step("sparfix_whiteout_inside_2", mc -> look.accept(10f, 4f), 20);
        act(mc -> server(mc, player -> { for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot); }), 5);
    }

    /**
     * Star Wheel: thrown at a still bot ten blocks off and caught each time it comes back, all four throws, seen from the
     * side and as its thrower sees it (the ring that says a catch will take); then a bot wearing the Thunder Diamond
     * charging the Energy Beam, as anyone near sees it, and firing it.
     */
    /** Runs {@code each} every tick for {@code length} ticks, with a shot (named by its tick) at each of {@code shots}. */
    private static void everyTick(String prefix, Consumer<Minecraft> each, int length, int... shots) {
        java.util.Set<Integer> at = new java.util.HashSet<>();
        for (int shot : shots) at.add(shot);
        for (int t = 1; t <= length; t++) {
            if (at.contains(t)) step(prefix + String.format("%02d", t), each, 1);
            else act(each, 1);
        }
    }

    private static void starWheelShots() {
        double[] o = new double[3];
        int[] stand = new int[1];
        Consumer<Minecraft> watch = mc -> {
            var camera = mc.level.getEntity(stand[0]);
            if (camera != null) mc.setCameraEntity(camera);
        };
        // Opens the catch window as the star comes home, as a good thrower would (it runs on the server each frame it is called).
        Consumer<Minecraft> catcher = mc -> server(mc, player -> {
            var star = com.hooman.hypercrown.ability.StarWheel.star(player);
            if (star != null && star.windowReady() && star.ticksHome(player) >= 0 && star.ticksHome(player) <= 4) {
                com.hooman.hypercrown.HypercrownMod.LOGGER.info("[starwheel] window on throw {}", star.throwNumber());
                com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.STAR_WHEEL, false, false);
            }
        });
        Consumer<Minecraft> throwIt = mc -> server(mc, player -> {
            var data = com.hooman.hypercrown.ability.CrownHelper.data(player);
            data.startCooldown(com.hooman.hypercrown.ability.Ability.STAR_WHEEL, 0, 0);
            player.connection.teleport(o[0], o[1], o[2], 0, 0);
            player.setYRot(0); player.setXRot(0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.STAR_WHEEL, false, false);
        });
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            scale(mc, 2);
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            o[0] = mc.player.getBlockX() + 0.5 + 600; o[1] = mc.player.getY(); o[2] = mc.player.getBlockZ() + 0.5;
            server(mc, player -> {
                var level = player.serverLevel();
                player.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, player.getServer());
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.setDayTime(13000);
                player.connection.teleport(o[0], o[1] + 40, o[2], 0, 0);
            });
        }, 40);
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(o[0]), (int) Math.floor(o[2]));
            o[1] = top;
            var base = net.minecraft.core.BlockPos.containing(o[0], top - 1, o[2]);
            for (int x = -20; x <= 20; x++)
                for (int z = -12; z <= 30; z++) {
                    level.setBlock(base.offset(x, 0, z), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                    for (int y = 1; y < 16; y++) level.setBlock(base.offset(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 20 * 600, 4, false, false));
            player.connection.teleport(o[0], o[1], o[2], 0, 0);
            var bot = com.hooman.hypercrown.bot.SparringBots.spawn(level, new Vec3(o[0], o[1], o[2] + 10), 180,
                    com.hooman.hypercrown.bot.BotSkill.NORMAL, com.hooman.hypercrown.bot.BotKit.SWORD, List.of(), null, null);
            bot.setPassive(true);
        }), 30);
        act(mc -> crownWith(mc, List.of(CatastropheGem.CELESTIAL_SAPPHIRE), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withBlades(0)), 30);
        // From the side: the throw out, the turn, back to the hand, and the faster throws after each catch.
        act(mc -> fixedCamera(mc, stand, new Vec3(o[0] + 11, o[1] + 2, o[2] + 6), new Vec3(o[0], o[1] + 1.3, o[2] + 7)), 5);
        act(watch.andThen(throwIt), 1);
        everyTick("starwheel_side_", watch.andThen(catcher), 52, 3, 6, 9, 13, 17, 21, 25, 29, 33, 37, 41, 45, 50);
        act(mc -> mc.setCameraEntity(mc.player), 60);
        // Close up, beside its path a few blocks out: the solid four-pointed star going by, and coming back off the bot.
        act(mc -> fixedCamera(mc, stand, new Vec3(o[0] + 2.6, o[1] + 2.3, o[2] + 3.2), new Vec3(o[0], o[1] + 1.35, o[2] + 4.5)), 5);
        act(watch.andThen(throwIt), 1);
        everyTick("starwheel_close_", watch, 40, 1, 2, 3, 14, 16, 18, 20, 22);
        act(mc -> mc.setCameraEntity(mc.player), 40);
        // From above, looking down on its flight: the flat star, its curved sides and its point standing up.
        act(mc -> fixedCamera(mc, stand, new Vec3(o[0] + 1.2, o[1] + 6, o[2] + 2.5), new Vec3(o[0], o[1] + 1.35, o[2] + 5)), 5);
        act(watch.andThen(throwIt), 1);
        everyTick("starwheel_top_", watch, 40, 1, 2, 3, 18, 20);
        act(mc -> mc.setCameraEntity(mc.player), 40);
        // As its thrower sees it: out, coming back with the ring that says a catch will take, waiting at the hand.
        act(mc -> mc.options.hideGui = false, 1);
        act(throwIt, 1);
        step("starwheel_first_04", mc -> {}, 3);
        step("starwheel_first_10", mc -> {}, 6);
        step("starwheel_first_18", mc -> {}, 8);
        step("starwheel_first_24", mc -> {}, 6);
        step("starwheel_first_27", mc -> {}, 3);
        step("starwheel_first_31", mc -> {}, 4);
        act(mc -> {}, 30);
        // Thrown and caught at the last moment, three times over, as its thrower sees it: the fourth throw's whiter star.
        act(throwIt, 1);
        everyTick("starwheel_run_", catcher, 56, 8, 26, 34, 40, 44, 48, 52);
        // The last throw home: caught, it breaks up in a flash a little out ahead of its thrower.
        act(mc -> {}, 30);
        act(throwIt, 1);
        everyTick("starwheel_shatter_", catcher, 50, java.util.stream.IntStream.rangeClosed(16, 44).toArray());
        act(mc -> {}, 20);
        // The catch window as its thrower sees it: opened early (8 ticks out), the ring closing in round the crosshair.
        Consumer<Minecraft> early = mc -> server(mc, player -> {
            var star = com.hooman.hypercrown.ability.StarWheel.star(player);
            if (star != null && star.windowReady() && star.ticksHome(player) >= 0 && star.ticksHome(player) <= 8) {
                com.hooman.hypercrown.HypercrownMod.LOGGER.info("[starwheel] early window, {} ticks out", star.ticksHome(player));
                com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.STAR_WHEEL, false, false);
            }
        });
        act(throwIt, 1);
        everyTick("starwheel_window_", early, 46, 18, 22, 24, 26, 27, 28, 29, 30, 31, 32, 34, 36, 38, 40);
        act(mc -> {}, 30);
        // Coming back from off to the side: the marker round the crosshair points the way to it, with how far off it is.
        Consumer<Minecraft> turned = mc -> { mc.player.setYRot(110); mc.player.setXRot(0); };
        act(throwIt, 1);
        act(mc -> {}, 5);
        everyTick("starwheel_marker_", turned, 30, 2, 8, 14, 20, 24);
        act(mc -> { mc.player.setYRot(0); }, 30);
        // From a shooting star in flight, a comet: the flyer stops dead and the star fires off down ahead and bursts.
        act(mc -> server(mc, player -> com.hooman.hypercrown.ability.ShootingStar.start(player)), 1);
        act(mc -> { mc.player.setYRot(0); mc.player.setXRot(-10); }, 20);
        act(mc -> { mc.player.setYRot(0); mc.player.setXRot(28); }, 3);
        step("starwheel_comet_00", mc -> server(mc, player -> {
            player.setYRot(0); player.setXRot(28);
            com.hooman.hypercrown.ability.CrownHelper.data(player).startCooldown(com.hooman.hypercrown.ability.Ability.STAR_WHEEL, 0, 0);
            com.hooman.hypercrown.HypercrownMod.LOGGER.info("[starwheel] comet from flight {} fast, flying {}",
                    com.hooman.hypercrown.entity.StarWheelEntity.flight(player).length(), player.isFallFlying());
            com.hooman.hypercrown.ability.ActiveAbilities.handle(player, com.hooman.hypercrown.ability.Ability.STAR_WHEEL, false, false);
        }), 1);
        everyTick("starwheel_comet_", mc -> mc.player.setXRot(28), 20, 1, 2, 3, 5, 7, 10, 14);
        act(mc -> server(mc, player -> com.hooman.hypercrown.ability.ShootingStar.end(player, true)), 60);
        act(mc -> {
            mc.options.hideGui = true;
            server(mc, player -> { for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot); });
        }, 30);
        // The Energy Beam on the Thunder Diamond: a bot wearing it charges, and everyone near sees the lightning gather.
        int[] charger = new int[1];
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            player.connection.teleport(o[0], o[1], o[2], 0, 0);
            var bot = com.hooman.hypercrown.bot.SparringBots.spawn(level, new Vec3(o[0] + 2, o[1], o[2] + 8), 160,
                    com.hooman.hypercrown.bot.BotSkill.NORMAL, com.hooman.hypercrown.bot.BotKit.SWORD, List.of(CatastropheGem.THUNDER_DIAMOND), null, null);
            bot.setPassive(true);
            charger[0] = bot.getId();
        }), 30);
        act(mc -> fixedCamera(mc, stand, new Vec3(o[0] - 3, o[1] + 1, o[2] + 3), new Vec3(o[0] + 2, o[1] + 1.6, o[2] + 8)), 5);
        act(watch.andThen(mc -> server(mc, player -> {
            var bot = (ServerPlayer) player.serverLevel().getEntity(charger[0]);
            bot.setYRot(160); bot.setYHeadRot(160); bot.setXRot(-5);
            var data = com.hooman.hypercrown.ability.CrownHelper.data(bot);
            data.startCooldown(com.hooman.hypercrown.ability.Ability.ENERGY_BEAM, 0, 0);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(bot, com.hooman.hypercrown.ability.Ability.ENERGY_BEAM, false, false);
        })), 1);
        watched("starwheel_beamcharge_", watch, 6, 16, 28, 40);
        act(watch.andThen(mc -> server(mc, player -> {
            var bot = (ServerPlayer) player.serverLevel().getEntity(charger[0]);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(bot, com.hooman.hypercrown.ability.Ability.ENERGY_BEAM, false, true);
        })), 1);
        watched("starwheel_beam_", watch, 2, 6, 12);
        act(mc -> {
            mc.setCameraEntity(mc.player);
            mc.options.hideGui = false;
            server(mc, player -> { for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot); });
        }, 10);
    }

    private static void botShots() {
        double[] o = new double[3];
        int[] stand = new int[1];
        Consumer<Minecraft> watch = mc -> {
            var camera = mc.level.getEntity(stand[0]);
            if (camera != null) mc.setCameraEntity(camera);
        };
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            scale(mc, 2);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            o[0] = mc.player.getX(); o[1] = mc.player.getY(); o[2] = mc.player.getZ();
            server(mc, player -> {
                player.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                player.serverLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, player.getServer());
                player.serverLevel().setDayTime(6000);
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.connection.teleport(o[0], o[1], o[2], 0, 0);
            });
        }, 30);
        // Up close: a bot with the Apocalyptic Ruby and the all-round kit, its name over its head.
        act(mc -> server(mc, player -> {
            var bot = com.hooman.hypercrown.bot.SparringBots.spawn(player.serverLevel(), new Vec3(o[0], o[1], o[2] + 3.2), 180,
                    com.hooman.hypercrown.bot.BotSkill.NORMAL, com.hooman.hypercrown.bot.BotKit.ALL_ROUND, List.of(CatastropheGem.APOCALYPTIC_RUBY), null, null);
            bot.setPassive(true);
            bot.getInventory().selected = 0;
        }), 30);
        step("bots_closeup", mc -> {}, 5);
        act(mc -> server(mc, player -> {
            for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot);
        }), 5);
        // A duel: Apocalyptic Ruby against Frost Topaz, both pro, watched from the side.
        act(mc -> {
            server(mc, player -> {
                var level = player.serverLevel();
                Vec3 a = new Vec3(o[0] - 5, o[1], o[2] + 12), b = new Vec3(o[0] + 5, o[1], o[2] + 12);
                var first = com.hooman.hypercrown.bot.SparringBots.spawn(level, a, -90, com.hooman.hypercrown.bot.BotSkill.PRO,
                        com.hooman.hypercrown.bot.BotKit.ALL_ROUND, List.of(CatastropheGem.APOCALYPTIC_RUBY), null, null);
                var second = com.hooman.hypercrown.bot.SparringBots.spawn(level, b, 90, com.hooman.hypercrown.bot.BotSkill.PRO,
                        com.hooman.hypercrown.bot.BotKit.ALL_ROUND, List.of(CatastropheGem.FROST_TOPAZ), null, first);
                first.setTarget(second);
            });
            fixedCamera(mc, stand, new Vec3(o[0], o[1] + 4, o[2] - 2), new Vec3(o[0], o[1] + 1, o[2] + 12));
        }, 5);
        act(watch, 5);
        sequence("bots_duel_", mc -> {}, 15, 40, 70, 100, 140, 180, 240, 300, 380, 460);
        act(mc -> {
            mc.setCameraEntity(mc.player);
            server(mc, player -> {
                for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot);
            });
        }, 10);
        // One fighting you (in survival, in netherite): coming in, then at it.
        act(mc -> server(mc, player -> {
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.connection.teleport(o[0], o[1], o[2], 0, 0);
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE));
            player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(net.minecraft.world.item.Items.NETHERITE_LEGGINGS));
            player.setHealth(player.getMaxHealth());
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            com.hooman.hypercrown.bot.SparringBots.spawn(player.serverLevel(), new Vec3(o[0], o[1], o[2] + 10), 180,
                    com.hooman.hypercrown.bot.BotSkill.NORMAL, com.hooman.hypercrown.bot.BotKit.SWORD, List.of(), null, player);
        }), 5);
        sequence("bots_fight_", mc -> {}, 10, 25, 45, 70);
        // Swing back at it now and then (from the game, as a player does: misses count), for the report.
        for (int i = 0; i < 10; i++) act(mc -> {
            for (var e : mc.level.players()) {
                if (e == mc.player || mc.player.distanceTo(e) > 3.2) continue;
                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, e.getEyePosition());
                mc.gameMode.attack(mc.player, e);
            }
            mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }, 14);
        // Eat a golden apple mid-round, from the game (this once disconnected singleplayer: the client fired the tracker).
        act(mc -> {
            server(mc, player -> player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 4)));
            mc.player.getInventory().selected = 1;
        }, 3);
        act(mc -> mc.options.keyUse.setDown(true), 40);
        act(mc -> {
            mc.options.keyUse.setDown(false);
            mc.player.getInventory().selected = 0;
        }, 5);
        step("bots_ate", mc -> {}, 2);
        // The round ended early: the summary in chat, then the report.
        act(mc -> server(mc, player -> player.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "hypercrown bot report")), 15);
        act(mc -> mc.setScreen(null), 5);
        step("bots_summary", mc -> {}, 5);
        act(mc -> server(mc, player -> player.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "fightreport")), 15);
        step("bots_report", mc -> {}, 5);
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot);
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.setHealth(player.getMaxHealth());
            });
        }, 10);
        // A TNT carter on a husk: rail, cart, flaming arrow. Watched from the side.
        int[] dummy = new int[1];
        act(mc -> {
            server(mc, player -> {
                var level = player.serverLevel();
                var husk = net.minecraft.world.entity.EntityType.HUSK.create(level);
                husk.moveTo(o[0] + 2, o[1], o[2] + 12, -90, 0);
                husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                husk.goalSelector.removeAllGoals(g -> true);
                husk.targetSelector.removeAllGoals(g -> true);
                husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400);
                husk.setHealth(400);
                level.addFreshEntity(husk);
                dummy[0] = husk.getId();
                com.hooman.hypercrown.bot.SparringBots.spawn(level, new Vec3(o[0] - 2, o[1], o[2] + 12), -90, com.hooman.hypercrown.bot.BotSkill.PRO,
                        com.hooman.hypercrown.bot.BotKit.CART, List.of(), null, husk);
            });
            fixedCamera(mc, stand, new Vec3(o[0], o[1] + 3, o[2] + 3), new Vec3(o[0], o[1] + 0.5, o[2] + 12));
        }, 5);
        act(watch, 5);
        watched("bots_cart_", watch, 10, 30, 50, 70, 90, 110, 130, 160, 190, 220);
        act(mc -> {
            mc.setCameraEntity(mc.player);
            server(mc, player -> {
                for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot);
                var husk = player.serverLevel().getEntity(dummy[0]);
                if (husk != null) husk.discard();
            });
        }, 10);
        // An elytra macer: up, round, and down onto a husk. Watched from well back.
        act(mc -> {
            server(mc, player -> {
                var level = player.serverLevel();
                var husk = net.minecraft.world.entity.EntityType.HUSK.create(level);
                husk.moveTo(o[0], o[1], o[2] + 16, 180, 0);
                husk.goalSelector.removeAllGoals(g -> true);
                husk.targetSelector.removeAllGoals(g -> true);
                husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400);
                husk.setHealth(400);
                level.addFreshEntity(husk);
                dummy[0] = husk.getId();
                com.hooman.hypercrown.bot.SparringBots.spawn(level, new Vec3(o[0], o[1], o[2] + 8), 0, com.hooman.hypercrown.bot.BotSkill.PRO,
                        com.hooman.hypercrown.bot.BotKit.ELYTRA, List.of(), null, husk);
            });
            fixedCamera(mc, stand, new Vec3(o[0] + 14, o[1] + 6, o[2] - 4), new Vec3(o[0], o[1] + 9, o[2] + 14));
        }, 5);
        act(watch, 5);
        watched("bots_elytra_", watch, 10, 20, 30, 40, 50, 60, 70, 80, 95, 115);
        act(mc -> {
            mc.setCameraEntity(mc.player);
            server(mc, player -> {
                for (var bot : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(bot);
                var husk = player.serverLevel().getEntity(dummy[0]);
                if (husk != null) husk.discard();
            });
        }, 10);
    }

    private static void rubyMovesShots() {
        double[] o = new double[3];
        int[] stand = new int[1];
        Consumer<Minecraft> watch = mc -> {
            var camera = mc.level.getEntity(stand[0]);
            if (camera != null) mc.setCameraEntity(camera);
        };
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.APOCALYPTIC_RUBY), com.hooman.hypercrown.crown.CrownStyle.DEFAULT);
            o[0] = mc.player.getX(); o[1] = mc.player.getY(); o[2] = mc.player.getZ();
            server(mc, player -> {
                player.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                player.serverLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, player.getServer());
                player.serverLevel().setDayTime(6000);
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.setHealth(player.getMaxHealth());
            });
        }, 30);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.APOCALYPTIC_RUBY), 10);
        // Backblast: the wide jet behind, husks caught in it, the wearer thrown up and forward along +Z.
        act(mc -> {
            server(mc, player -> {
                player.connection.teleport(o[0], o[1], o[2], 0, -20);
                husks(player, new Vec3(o[0] - 0.5, o[1], o[2] - 3), new Vec3(o[0] + 1, o[1], o[2] - 4.5));
            });
            fixedCamera(mc, stand, new Vec3(o[0] + 20, o[1] + 2, o[2] + 10), new Vec3(o[0], o[1] + 4, o[2] + 10));
        }, 10);
        act(watch, 15);
        sequence("rubymoves_backblast_", mc -> server(mc, player -> rubyMove(player, com.hooman.hypercrown.ability.Ability.BACKBLAST)), 2, 6, 12, 20, 32);
        act(mc -> {}, 60);
        // Third Law at a full Backblast's speed: a big narrow jet ahead (+Z) into husks, the wearer thrown back.
        act(mc -> {
            server(mc, player -> {
                player.connection.teleport(o[0], o[1], o[2], 0, 0);
                husks(player, new Vec3(o[0], o[1], o[2] + 7), new Vec3(o[0] + 1.5, o[1], o[2] + 10));
            });
            fixedCamera(mc, stand, new Vec3(o[0] + 20, o[1] + 2, o[2] + 2), new Vec3(o[0], o[1] + 2, o[2] + 2));
        }, 10);
        act(watch, 15);
        // (Seen from another entity, the client doesn't send the wearer's moves to the server: only the client's own physics shows the throw.)
        sequence("rubymoves_thirdlaw_", mc -> server(mc, player -> {
            com.hooman.hypercrown.ability.RubyMoves.setSpeed(player, 2.0);
            rubyMove(player, com.hooman.hypercrown.ability.Ability.THIRD_LAW);
        }), 2, 6, 12, 20);
        act(mc -> {}, 60);
        // Liftoff on husks 16 ahead: the marker for a second, then the blast and the lift.
        act(mc -> {
            server(mc, player -> {
                player.connection.teleport(o[0], o[1], o[2], 0, 0);
                lookAt(player, new Vec3(o[0], o[1] + 1, o[2] + 16));
                husks(player, new Vec3(o[0], o[1], o[2] + 16), new Vec3(o[0] + 2.5, o[1], o[2] + 17), new Vec3(o[0] - 2, o[1], o[2] + 15));
            });
            fixedCamera(mc, stand, new Vec3(o[0] + 18, o[1] + 1, o[2] + 10), new Vec3(o[0], o[1] + 4, o[2] + 15));
        }, 10);
        act(watch, 15);
        sequence("rubymoves_liftoff_", mc -> server(mc, player -> rubyMove(player, com.hooman.hypercrown.ability.Ability.LIFTOFF)), 4, 14, 22, 28, 40, 70);
        act(mc -> {
            mc.setCameraEntity(mc.player);
            mc.options.hideGui = false;
            server(mc, player -> player.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true));
        }, 2);
    }

    /**
     * ATOMIC played for real by a stand-in wearer: the charge from near and far, the hush and the blast from 80 blocks off,
     * the cloud over its minute, the crater; then the charge as its own wearer sees it, and what it costs them.
     */
    private static void atomicShots(boolean wearerOnly) {
        double[] o = new double[3];
        java.util.function.BiConsumer<Float, Float> look = (yaw, pitch) -> {
            var p = Minecraft.getInstance().player;
            p.setYRot(yaw); p.yRotO = yaw; p.setXRot(pitch); p.xRotO = pitch;
        };
        ServerPlayer[] bomb = new ServerPlayer[1];
        Consumer<Minecraft> call = mc -> server(mc, player -> {
            var level = player.serverLevel();
            var fake = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Shadow"));
            fake.moveTo(o[0], o[1] + 4, o[2], 0, 0);
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            com.hooman.hypercrown.crown.CrownGems.add(crown, CatastropheGem.APOCALYPTIC_RUBY, false);
            com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown);
            fake.setItemSlot(EquipmentSlot.HEAD, crown);
            bomb[0] = fake;
            com.hooman.hypercrown.ability.Atomic.use(fake);
        });
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.APOCALYPTIC_RUBY), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(0));
            o[0] = mc.player.getBlockX() + 0.5 + 400;
            o[1] = mc.player.getY();
            o[2] = mc.player.getBlockZ() + 0.5 - 300;
            server(mc, player -> {
                var level = player.serverLevel();
                com.hooman.hypercrown.ability.CrownHelper.data(player).noCooldowns = true;
                com.hooman.hypercrown.data.CrownWorldData.get(level.getServer()).setNetherOpened(true); // before that, gems leave the ground alone
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
                level.setDayTime(5000);
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.connection.teleport(o[0], o[1], o[2] - 22, 0, -6);
            });
        }, 60);
        if (!wearerOnly) {
        // Near: the charge.
        act(call, 1);
        act(mc -> look.accept(0f, -6f), 1);
        step("atomic_charge_020", mc -> {}, 20);
        step("atomic_charge_050", mc -> {}, 30);
        step("atomic_charge_085", mc -> {}, 35);
        step("atomic_charge_098", mc -> {}, 12);
        step("atomic_hush_104", mc -> {}, 5);
        step("atomic_white_111", mc -> {}, 7);
        act(mc -> {}, 60);
        // Far: the charge's last moment, then the blast and its cloud (over ground of its own, with a clear sky).
        act(mc -> { com.hooman.hypercrown.gem.GemVisuals.clear(); com.hooman.hypercrown.client.fx.GemFxClient.clear(); o[2] += 130; }, 1);
        act(mc -> server(mc, player -> { player.getAbilities().flying = true; player.onUpdateAbilities(); player.connection.teleport(o[0] + 90, o[1] + 6, o[2], 90, -22); }), 60);
        act(call, 1);
        act(mc -> look.accept(90f, -22f), 1);
        step("atomic_far_090", mc -> {}, 90);
        act(mc -> {}, 21);
        String[] names = {"atomic_far_blast_004", "atomic_far_blast_010", "atomic_far_blast_018", "atomic_far_blast_030", "atomic_far_blast_050", "atomic_far_blast_080",
                "atomic_far_blast_130", "atomic_far_blast_240", "atomic_far_blast_450", "atomic_far_blast_800"};
        int[] at = {10, 16, 24, 36, 56, 86, 136, 246, 456, 806};
        int last = 0;
        for (int i = 0; i < names.length; i++) {
            step(names[i], mc -> look.accept(90f, -22f), at[i] - last);
            last = at[i];
        }
        // The crater under it, and the ash.
        act(mc -> server(mc, player -> player.connection.teleport(o[0] + 24, o[1] + 14, o[2], 90, 35)), 30);
        step("atomic_crater", mc -> look.accept(90f, 35f), 4);
        step("atomic_cloud_under", mc -> look.accept(90f, -40f), 4);
        act(mc -> { com.hooman.hypercrown.gem.GemVisuals.clear(); com.hooman.hypercrown.client.fx.GemFxClient.clear(); }, 5);
        }
        // As its own wearer: the charge in first person and from behind, then what it leaves them.
        act(mc -> server(mc, player -> {
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            com.hooman.hypercrown.ability.CrownHelper.data(player).noCooldowns = false;
            player.getServer().setDifficulty(Difficulty.NORMAL, true); // on Peaceful the game itself heals them
            player.connection.teleport(o[0] + 200, o[1], o[2], 0, 0);
        }), 60);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.APOCALYPTIC_RUBY), 10);
        act(mc -> server(mc, player -> rubyMove(player, com.hooman.hypercrown.ability.Ability.ATOMIC)), 1);
        step("atomic_wearer_050", mc -> look.accept(0f, 0f), 50);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK), 1);
        step("atomic_wearer_behind", mc -> {}, 38);
        act(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON), 1);
        act(mc -> look.accept(0f, 20f), 27);
        for (int i = 0; i < 5; i++)
            act(mc -> server(mc, player -> HypercrownMod.LOGGER.info("[atomic] wearer: {} health, food {} / {}, difficulty {}", player.getHealth(),
                    player.getFoodData().getFoodLevel(), player.getFoodData().getSaturationLevel(), player.level().getDifficulty())), 10);
        step("atomic_wearer_after", mc -> {}, 2);
        act(mc -> server(mc, player -> {
            com.hooman.hypercrown.ability.CrownHelper.data(player).noCooldowns = true;
            player.setHealth(player.getMaxHealth());
        }), 2);
    }

    /** Gems in the hand: in first person beside a vanilla diamond, then on the character from the front, both sides and behind. */
    private static void heldGemShots() {
        int[] stand = {0};
        act(mc -> {
            mc.setScreen(null);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 0));
        }, 40);
        java.util.function.BiConsumer<String, java.util.function.Supplier<ItemStack[]>> shots = (name, items) -> {
            step("held_" + name, mc -> {
                mc.setCameraEntity(mc.player); mc.options.hideGui = false;
                server(mc, player -> {
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, items.get()[0]);
                    player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, items.get()[1]);
                });
            }, 25);
            Object[][] views = {{"front", new Vec3(0, 0.1, 2)}, {"right", new Vec3(-2, 0.1, 0.4)}, {"left", new Vec3(2, 0.1, 0.4)}, {"angle", new Vec3(-1.4, 0.6, 1.6)}};
            for (Object[] view : views) {
                act(mc -> { mc.options.hideGui = true;
                    Vec3 at = mc.player.position().add(0, 0.9, 0);
                    fixedCamera(mc, stand, at.add((Vec3) view[1]).subtract(0, 1.78, 0), at);
                }, 6);
                step("held_" + name + "_" + view[0], mc -> {
                    var camera = mc.level.getEntity(stand[0]);
                    if (camera != null) mc.setCameraEntity(camera);
                }, 4);
            }
        };
        shots.accept("vanilla", () -> new ItemStack[]{new ItemStack(net.minecraft.world.item.Items.DIAMOND), new ItemStack(net.minecraft.world.item.Items.DIAMOND)});
        shots.accept("thunder", () -> new ItemStack[]{new ItemStack(ModRegistries.CATASTROPHE_GEMS.get(CatastropheGem.THUNDER_DIAMOND).get()),
                new ItemStack(ModRegistries.CATASTROPHE_GEMS.get(CatastropheGem.APOCALYPTIC_RUBY).get())});
        act(mc -> { mc.setCameraEntity(mc.player); mc.options.hideGui = false; }, 1);
    }

    /** Lightning Rush, Speedblitz and Overdrive, each by a bot seen from the side, then as the wearer sees it. */
    private static void thunderShots() {
        var RUSH = com.hooman.hypercrown.ability.Ability.LIGHTNING_RUSH;
        var BLITZ = com.hooman.hypercrown.ability.Ability.SPEEDBLITZ;
        var DRIVE = com.hooman.hypercrown.ability.Ability.OVERDRIVE;
        double[] o = new double[3];
        java.util.function.BiConsumer<Float, Float> look = (yaw, pitch) -> {
            var p = Minecraft.getInstance().player;
            p.setYRot(yaw); p.yRotO = yaw; p.setXRot(pitch); p.xRotO = pitch;
        };
        com.hooman.hypercrown.bot.SparringBot[] bot = new com.hooman.hypercrown.bot.SparringBot[1];
        net.minecraft.world.entity.monster.Husk[] foe = new net.minecraft.world.entity.monster.Husk[1];
        java.util.function.BiConsumer<ServerPlayer, com.hooman.hypercrown.ability.Ability> use = (who, move) -> {
            com.hooman.hypercrown.ability.CrownHelper.data(who).startCooldown(move, 0, 0);
            com.hooman.hypercrown.ability.CrownHelper.data(who).lastPvpTick = -10_000;
            com.hooman.hypercrown.crown.CrownGems.select(com.hooman.hypercrown.ability.CrownHelper.wornCrown(who), CatastropheGem.THUNDER_DIAMOND);
            com.hooman.hypercrown.ability.ActiveAbilities.handle(who, move, false, false);
        };
        Consumer<Vec3> victim = at -> server(Minecraft.getInstance(), player -> {
            if (foe[0] != null) foe[0].discard();
            var husk = net.minecraft.world.entity.EntityType.HUSK.create(player.serverLevel());
            husk.moveTo(at.x, at.y, at.z, 180, 0);
            husk.goalSelector.removeAllGoals(goal -> true);
            husk.targetSelector.removeAllGoals(goal -> true);
            husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
            husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            husk.setHealth(500);
            player.serverLevel().addFreshEntity(husk);
            foe[0] = husk;
        });
        java.util.function.BiConsumer<Minecraft, Boolean> hit = (mc, own) -> server(mc, player -> {
            foe[0].invulnerableTime = 0;
            ServerPlayer who = own ? player : bot[0];
            who.swing(InteractionHand.MAIN_HAND, true);
            who.attack(foe[0]);
        });
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.THUNDER_DIAMOND), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(0));
            o[0] = mc.player.getBlockX() + 0.5 + 700;
            o[1] = mc.player.getY();
            o[2] = mc.player.getBlockZ() + 0.5;
            server(mc, player -> {
                var level = player.serverLevel();
                com.hooman.hypercrown.ability.CrownHelper.data(player).noCooldowns = true;
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.NETHERITE_SWORD));
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
                level.setDayTime(13500);
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.connection.teleport(o[0] - 11, o[1], o[2] + 5, -90, 5);
            });
        }, 60);
        act(mc -> server(mc, player -> {
            bot[0] = com.hooman.hypercrown.bot.SparringBots.spawn(player.serverLevel(), new Vec3(o[0], o[1], o[2]), 0,
                    com.hooman.hypercrown.bot.BotSkill.NORMAL, com.hooman.hypercrown.bot.BotKit.SWORD, List.of(), null, null);
            bot[0].setPassive(true);
            ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
            com.hooman.hypercrown.crown.CrownGems.add(crown, CatastropheGem.THUNDER_DIAMOND, false);
            com.hooman.hypercrown.crown.CrownMoves.unlockAll(crown);
            crown.set(ModRegistries.CROWN_STYLE.get(), com.hooman.hypercrown.crown.CrownStyle.DEFAULT.withGemAura(false).withBlades(0));
            bot[0].setItemSlot(EquipmentSlot.HEAD, crown);
        }), 20);
        // Lightning Rush, from the side.
        act(mc -> victim.accept(new Vec3(o[0], o[1], o[2] + 6)), 10);
        act(mc -> { look.accept(-90f, 5f); server(mc, player -> use.accept(bot[0], RUSH)); }, 1);
        step("thunder_rush_02", mc -> {}, 1);
        step("thunder_rush_06", mc -> {}, 4);
        step("thunder_rush_11", mc -> {}, 5);
        // Speedblitz, from the side: hit three's afterimages, then the sixth hit.
        act(mc -> server(mc, player -> {
            bot[0].teleportTo(player.serverLevel(), o[0], o[1], o[2] + 4, 0, 0);
            player.connection.teleport(o[0] - 7, o[1], o[2] + 5, -90, 8);
        }), 90);
        act(mc -> server(mc, player -> use.accept(bot[0], BLITZ)), 4);
        step("thunder_blitz_on", mc -> look.accept(-90f, 8f), 2);
        act(mc -> hit.accept(mc, false), 14);
        act(mc -> hit.accept(mc, false), 16);
        act(mc -> hit.accept(mc, false), 5);
        step("thunder_echo3_06", mc -> {}, 2);
        step("thunder_echo3_10", mc -> {}, 4);
        act(mc -> {}, 10);
        act(mc -> hit.accept(mc, false), 20);
        act(mc -> hit.accept(mc, false), 24);
        act(mc -> hit.accept(mc, false), 4);
        step("thunder_finish_05", mc -> {}, 2);
        step("thunder_finish_11", mc -> {}, 6);
        step("thunder_finish_20", mc -> {}, 9);
        step("thunder_finish_30", mc -> {}, 10);
        step("thunder_finish_35", mc -> {}, 5);
        step("thunder_finish_36", mc -> {}, 1);
        step("thunder_finish_40", mc -> {}, 4);
        // Overdrive, from outside: the bot runs in a circle, then calls for the shot, over our heads.
        act(mc -> {
            victim.accept(new Vec3(o[0] + 7, o[1], o[2] + 24));
            server(mc, player -> {
                bot[0].teleportTo(player.serverLevel(), o[0], o[1], o[2], 0, 0);
                player.connection.teleport(o[0] - 32, o[1] + 6, o[2] + 4, -90, 12);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
        }, 60);
        act(mc -> { look.accept(-90f, 12f); server(mc, player -> use.accept(bot[0], DRIVE)); }, 5);
        step("thunder_drive_open", mc -> {}, 2);
        act(mc -> server(mc, player -> player.connection.teleport(o[0] - 9, o[1] + 1, o[2] + 4, -90, 5)), 6);
        for (int i = 0; i < 14; i++) {
            int n = i;
            act(mc -> server(mc, player -> bot[0].teleportTo(o[0] + 3 * Math.sin(n * 0.25), o[1], o[2] + n * 0.6)), 1);
        }
        step("thunder_drive_trail", mc -> look.accept(-90f, 5f), 1);
        act(mc -> server(mc, player -> { bot[0].teleportTo(player.serverLevel(), o[0], o[1], o[2], 0, 0); com.hooman.hypercrown.ability.Overdrive.overcharge(bot[0]); }), 14);
        step("thunder_charge_015", mc -> look.accept(-90f, 0f), 1);
        step("thunder_charge_035", mc -> {}, 20);
        step("thunder_charge_055", mc -> {}, 20);
        act(mc -> {}, 3);
        for (int i = 0; i < 12; i++) step(String.format("thunder_beam_side_%02d", i), mc -> {}, 1);
        step("thunder_beam_side_20", mc -> {}, 8);
        step("thunder_beam_side_35", mc -> {}, 15);
        act(mc -> server(mc, player -> { for (var one : com.hooman.hypercrown.bot.SparringBots.all()) com.hooman.hypercrown.bot.SparringBots.remove(one); }), 40);
        // As the wearer: the dashes, Speedblitz's count, Overdrive's prompt, the charge and the shot.
        act(mc -> {
            server(mc, player -> {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                player.connection.teleport(o[0], o[1], o[2] + 100, 0, 0);
            });
        }, 60);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.THUNDER_DIAMOND), 5);
        act(mc -> { look.accept(0f, 0f); server(mc, player -> use.accept(player, RUSH)); }, 3);
        step("thunder_own_rush", mc -> {}, 2);
        act(mc -> victim.accept(new Vec3(o[0], o[1], mc.player.getZ() + 3)), 90);
        act(mc -> server(mc, player -> use.accept(player, BLITZ)), 5);
        for (int i = 0; i < 4; i++) act(mc -> { look.accept(0f, 0f); hit.accept(mc, true); }, 16);
        act(mc -> hit.accept(mc, true), 9);
        step("thunder_own_blitz", mc -> {}, 1);
        act(mc -> {}, 14);
        act(mc -> hit.accept(mc, true), 14);
        step("thunder_own_finish", mc -> {}, 2);
        act(mc -> {}, 100);
        act(mc -> { look.accept(0f, 0f); server(mc, player -> { player.connection.teleport(o[0], o[1] + 0, o[2] + 130, 0, 0); }); }, 30);
        act(mc -> server(mc, player -> use.accept(player, DRIVE)), 30);
        step("thunder_own_drive", mc -> look.accept(0f, 0f), 6);
        act(mc -> { look.accept(0f, 0f); server(mc, player -> com.hooman.hypercrown.ability.Overdrive.overcharge(player)); }, 3);
        step("thunder_own_charge_020", mc -> look.accept(28f, -6f), 17);
        step("thunder_own_charge_050", mc -> look.accept(28f, -6f), 30);
        act(mc -> {}, 8);
        for (int i = 0; i < 12; i++) step(String.format("thunder_beam_own_%02d", i), mc -> {}, 1);
        step("thunder_beam_own_20", mc -> {}, 8);
        act(mc -> {}, 60);
        // Charging it in the air: thrown up, running, and brought to a stop there (logged, as a picture can't show it).
        act(mc -> server(mc, player -> { use.accept(player, DRIVE); player.connection.teleport(o[0], o[1] + 14, o[2] + 130, 0, 0); }), 8);
        act(mc -> { mc.player.setDeltaMovement(0.3, 0.5, 0.4); server(mc, player -> com.hooman.hypercrown.ability.Overdrive.overcharge(player)); }, 2);
        for (int i = 0; i < 6; i++) act(mc -> HypercrownMod.LOGGER.info("[thunder] charging in the air: at {}, moving {}", mc.player.position(), mc.player.getDeltaMovement()), 8);
        act(mc -> {}, 90);
        // From behind.
        act(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); server(mc, player -> use.accept(player, DRIVE)); }, 10);
        act(mc -> { look.accept(0f, 5f); server(mc, player -> com.hooman.hypercrown.ability.Overdrive.overcharge(player)); }, 48);
        step("thunder_behind_charge", mc -> {}, 2);
        act(mc -> {}, 18);
        step("thunder_behind_beam", mc -> {}, 3);
        act(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> { if (foe[0] != null) foe[0].discard(); player.getServer().setDifficulty(Difficulty.PEACEFUL, true); });
        }, 5);
    }

    /** Backblast's charge rig from behind and the side, the crosshair gauges, and Liftoff's marker projected onto steps. */
    private static void rubyChargeShots() {
        double[] o = new double[3];
        int[] stand = new int[1];
        Consumer<Minecraft> watch = mc -> {
            var camera = mc.level.getEntity(stand[0]);
            if (camera != null) mc.setCameraEntity(camera);
        };
        Consumer<Minecraft> charge = mc -> server(mc, player -> com.hooman.hypercrown.ability.RubyMoves.startCharge(player,
                com.hooman.hypercrown.ability.CrownHelper.serverTime(player)));
        Consumer<Minecraft> stop = mc -> server(mc, player -> com.hooman.hypercrown.ability.RubyMoves.takeCharge(player,
                com.hooman.hypercrown.ability.CrownHelper.serverTime(player)));
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            crownWith(mc, List.of(CatastropheGem.APOCALYPTIC_RUBY), com.hooman.hypercrown.crown.CrownStyle.DEFAULT);
            o[0] = mc.player.getX(); o[1] = mc.player.getY(); o[2] = mc.player.getZ();
            server(mc, player -> {
                player.serverLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, player.getServer());
                player.serverLevel().setDayTime(6000);
                player.connection.teleport(o[0], o[1], o[2], 0, -15);
            });
        }, 30);
        act(mc -> com.hooman.hypercrown.client.CrownBar.select(mc.player, CatastropheGem.APOCALYPTIC_RUBY), 10);
        // From behind and to one side: the rig on the wearer's back, looking ahead (+Z).
        act(mc -> fixedCamera(mc, stand, new Vec3(o[0] + 2.2, o[1] + 0.3, o[2] - 3.2), new Vec3(o[0], o[1] + 1.2, o[2])), 10);
        act(watch, 15);
        sequence("rubycharge_back_", charge, 3, 8, 14, 22, 34);
        act(stop, 20);
        // From the side, looking up: the rig turns round the torso with the look.
        act(mc -> {
            server(mc, player -> player.connection.teleport(o[0], o[1], o[2], 0, -55));
            fixedCamera(mc, stand, new Vec3(o[0] + 3.6, o[1] + 0.2, o[2] - 0.3), new Vec3(o[0], o[1] + 1.2, o[2] - 0.3));
        }, 10);
        act(watch, 15);
        sequence("rubycharge_up_", charge, 10, 30);
        act(stop, 20);
        // The gauges, first person: Backblast part charged and full, then Third Law weak and strong.
        act(mc -> {
            mc.setCameraEntity(mc.player);
            mc.options.hideGui = false;
            server(mc, player -> player.connection.teleport(o[0], o[1], o[2], 0, 0));
        }, 15);
        step("rubygauge_backblast_45", mc -> com.hooman.hypercrown.client.RubyGaugeHud.devFill = 0.45f, 4);
        step("rubygauge_backblast_full", mc -> com.hooman.hypercrown.client.RubyGaugeHud.devFill = 1f, 12);
        step("rubygauge_thirdlaw_low", mc -> {
            com.hooman.hypercrown.client.RubyGaugeHud.devFill = -1;
            com.hooman.hypercrown.client.RubyGaugeHud.thirdLaw(0.25f, mc.level.getGameTime());
        }, 9);
        act(mc -> {}, 30);
        step("rubygauge_thirdlaw_high", mc -> com.hooman.hypercrown.client.RubyGaugeHud.thirdLaw(1f, mc.level.getGameTime()), 9);
        act(mc -> {}, 30);
        // Liftoff on a husk among steps: the ring round it, the column fading up, the reach lying on the blocks.
        act(mc -> {
            mc.options.hideGui = true;
            server(mc, player -> {
                player.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                var level = player.serverLevel();
                var base = net.minecraft.core.BlockPos.containing(o[0], o[1], o[2] + 12);
                for (int x = -6; x <= 6; x++)
                    for (int z = -6; z <= 6; z++) {
                        int h = (x + 6) / 4 + (z > 2 ? 1 : 0);
                        for (int y = 0; y < h; y++) level.setBlockAndUpdate(base.offset(x, y, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                    }
                level.setBlockAndUpdate(base.offset(-3, 0, -2), net.minecraft.world.level.block.Blocks.SHORT_GRASS.defaultBlockState());
                husks(player, new Vec3(o[0] + 0.5, o[1] + 1, o[2] + 12.5));
                player.connection.teleport(o[0], o[1], o[2], 0, 0);
                lookAt(player, new Vec3(o[0] + 0.5, o[1] + 2, o[2] + 12.5));
            });
            fixedCamera(mc, stand, new Vec3(o[0] - 7, o[1] + 6, o[2] + 3), new Vec3(o[0], o[1] + 1, o[2] + 12));
        }, 20);
        act(watch, 15);
        sequence("rubycharge_liftoff_", mc -> server(mc, player -> rubyMove(player, com.hooman.hypercrown.ability.Ability.LIFTOFF)), 3, 8, 13, 17);
        act(mc -> {
            mc.setCameraEntity(mc.player);
            mc.options.hideGui = false;
            server(mc, player -> player.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true));
        }, 2);
    }

    /** The ruby's jet (gem/RubyBlast.jet): side on, fired into the ground, into a wall, and from the player's eye. */
    private static void rubyJetShots() {
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, player -> {
                player.serverLevel().setDayTime(6000);
                lookAt(player, player.position().add(0, 1.0, 14));
            });
        }, 30);
        sequence("rubyjet_side_", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.jet(player.serverLevel(),
                player.position().add(-7, 1.5, 16), 5, new Vec3(1, 0.15, 0))), 2, 5, 10, 20, 40);
        sequence("rubyjet_ground_", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.jet(player.serverLevel(),
                player.position().add(-2, 6, 15), 5, new Vec3(0.25, -1, 0.1))), 4, 12, 30, 50);
        // A stone wall 20 blocks ahead: a blast beside it, then a jet into it.
        act(mc -> server(mc, player -> {
            var level = player.serverLevel();
            var base = player.blockPosition();
            for (int x = -10; x <= 10; x++)
                for (int y = 0; y < 5; y++) level.setBlockAndUpdate(base.offset(x, y, 20), net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState());
            lookAt(player, player.position().add(0, 2.5, 20));
        }), 10);
        sequence("rubyjet_wallblast_", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.play(player.serverLevel(),
                player.position().add(0, 0, 17.5), 5, null)), 10, 25, 45);
        sequence("rubyjet_wall_", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.jet(player.serverLevel(),
                player.position().add(3, 1.5, 11), 5, new Vec3(0, 0, 1))), 4, 14, 35);
        // From the player's own eye, the way the command fires it.
        act(mc -> server(mc, player -> lookAt(player, player.position().add(0, 0.5, 12))), 10);
        sequence("rubyjet_eye_", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.previewJet(player,
                com.hooman.hypercrown.gem.RubyBlast.Size.MEDIUM, 0)), 3, 10, 25);
        act(mc -> mc.options.hideGui = false, 2);
    }

    /** The Apocalyptic Ruby's blast (gem/RubyBlast) played out: medium frame by frame, then large, then small thrown to one side. */
    private static void rubyBlastShots() {
        act(mc -> {
            mc.player.closeContainer();
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, player -> {
                player.serverLevel().setDayTime(6000);
                player.setYRot(0);
                player.setXRot(0);
                lookAt(player, player.position().add(0, 0.5, 14));
            });
        }, 30);
        String[] names = {"01", "03", "06", "10", "16", "28", "50"};
        int[] at = {1, 3, 6, 10, 16, 28, 50};
        for (int i = 0; i < names.length; i++) {
            int wait = i == 0 ? 1 : at[i] - at[i - 1];
            boolean first = i == 0;
            step("rubyblast_medium_" + names[i], mc -> {
                if (first) server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.play(player.serverLevel(),
                        new Vec3(player.getX(), player.getY(), player.getZ() + 14), 5, null));
            }, wait);
        }
        act(mc -> {}, 60);
        step("rubyblast_large_03", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.play(player.serverLevel(),
                new Vec3(player.getX(), player.getY(), player.getZ() + 26), 8, null)), 3);
        step("rubyblast_large_12", mc -> {}, 9);
        step("rubyblast_large_30", mc -> {}, 18);
        act(mc -> {}, 70);
        step("rubyblast_small_dir_04", mc -> server(mc, player -> com.hooman.hypercrown.gem.RubyBlast.play(player.serverLevel(),
                new Vec3(player.getX(), player.getY() + 1, player.getZ() + 10), 3, new Vec3(-1, 0.3, 0))), 4);
        step("rubyblast_small_dir_14", mc -> {}, 10);
        act(mc -> mc.options.hideGui = false, 2);
    }

    private static void feedbackShots() {
        act(mc -> { mc.player.closeContainer(); mc.setScreen(null); scale(mc, 2); }, 10);
        List<Integer> pool = StarterGems.pool().stream().map(Enum::ordinal).toList();
        step("fb_starter_browse", mc -> {
            GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), mc.getWindow().getWidth() * 0.5, mc.getWindow().getHeight() * 0.9);
            StarterGemScreen.open(pool, false);
            if (mc.screen instanceof StarterGemScreen screen) screen.previewSelect(3);
        }, 40);
        // The gem a quarter and then half way round (a turn is six seconds: 30 and 60 ticks on).
        step("fb_starter_turn_a", mc -> {}, 30);
        step("fb_starter_turn_b", mc -> {}, 30);
        step("fb_starter_select", mc -> {
            if (mc.screen instanceof StarterGemScreen screen) screen.previewSelect(6);
        }, 3);
        step("fb_starter_select_settled", mc -> {}, 25);
        step("fb_starter_hover", mc -> {
            // The mouse over the second card, toward the left of the screen (the layers lean that way).
            var w = mc.getWindow();
            double perGui = w.getGuiScale();
            int rows = pool.size();
            double listTop = (w.getGuiScaledHeight() - Math.min(w.getGuiScaledHeight() - 8, 380)) / 2.0 + 34;
            double rowH = Math.max(16, Math.min(26, (Math.min(w.getGuiScaledHeight() - 8, 380) - 56) / (double) rows));
            double listX = (w.getGuiScaledWidth() - Math.min(w.getGuiScaledWidth() - 16, 660)) / 2.0 + 30;
            GLFW.glfwSetCursorPos(w.getWindow(), listX * perGui, (listTop + rowH * 1.5) * perGui);
        }, 20);
        step("fb_starter_spin", mc -> { if (mc.screen instanceof StarterGemScreen screen) screen.previewReveal(CatastropheGem.TECTONIC_JADE); }, 28);
        step("fb_starter_reveal", mc -> {}, 120);
        step("fb_tracker_screen", mc -> {
            String dim = mc.player.level().dimension().location().toString();
            int px = (int) mc.player.getX(), pz = (int) mc.player.getZ();
            com.hooman.hypercrown.client.TrackerTabletScreen.open(new com.hooman.hypercrown.network.TrackerPayload(true, List.of(
                    new com.hooman.hypercrown.network.TrackerPayload.Card("crown", "contest", Component.literal("The Hypercrown"), 0xFFF2C14E,
                            List.of(Component.literal("Steve holds it, 41:20 left \u2022 near " + (px + 160) + ", " + (pz - 96))),
                            List.of(new com.hooman.hypercrown.network.TrackerPayload.Spot(Component.literal("The Hypercrown"), dim, px + 160, pz - 96, 64))),
                    new com.hooman.hypercrown.network.TrackerPayload.Card("egg", "contest", Component.literal("The Dragon Egg"), 0xFFB070FF,
                            List.of(Component.literal("Dropped in the End, near 30, 12")),
                            List.of(new com.hooman.hypercrown.network.TrackerPayload.Spot(Component.literal("The Dragon Egg"), "minecraft:the_end", 30, 12, 64))),
                    new com.hooman.hypercrown.network.TrackerPayload.Card("stars", "world", Component.literal("Fallen stars"), 0xFFFFE27A,
                            List.of(Component.literal("Near " + (px - 700) + ", " + (pz + 420) + " in the Overworld, fell 20 min ago")),
                            List.of(new com.hooman.hypercrown.network.TrackerPayload.Spot(Component.literal("Fallen star"), dim, px - 700, pz + 420, 64))))));
        }, 20);
        step("fb_tracker_world", mc -> {
            if (mc.screen instanceof com.hooman.hypercrown.client.TrackerTabletScreen screen) screen.showTab("world");
        }, 4);
        step("fb_tracker_none", mc -> com.hooman.hypercrown.client.TrackerTabletScreen.open(new com.hooman.hypercrown.network.TrackerPayload(true,
                List.of(new com.hooman.hypercrown.network.TrackerPayload.Card("contest_off", "contest", Component.translatable("screen.hypercrown.tracker.no_contest_title"),
                        0xFF3FB8A4, List.of(Component.translatable("screen.hypercrown.tracker.no_contest")))))), 10);
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(ModRegistries.TRACKER_TABLET.get())));
        }, 10);
        step("fb_tracker_offhand", mc -> {
            String dim = mc.player.level().dimension().location().toString();
            int px = (int) mc.player.getX(), pz = (int) mc.player.getZ();
            mc.player.setXRot(35);
            com.hooman.hypercrown.client.TrackerClient.receive(new com.hooman.hypercrown.network.TrackerPayload(false, List.of(
                    new com.hooman.hypercrown.network.TrackerPayload.Card("crown", "contest", Component.literal("The Hypercrown"), 0xFFF2C14E, List.of(),
                            List.of(new com.hooman.hypercrown.network.TrackerPayload.Spot(Component.literal("The Hypercrown"), dim, px + 90, pz - 120, 64))),
                    new com.hooman.hypercrown.network.TrackerPayload.Card("egg", "contest", Component.literal("The Dragon Egg"), 0xFFB070FF, List.of(),
                            List.of(new com.hooman.hypercrown.network.TrackerPayload.Spot(Component.literal("The Dragon Egg"), dim, px - 900, pz - 300, 64))))));
        }, 3);
        act(mc -> {
            mc.player.setXRot(0);
            server(mc, player -> player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY));
        }, 2);
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                player.getInventory().clearContent();
                ItemStack bundle = new ItemStack(ModRegistries.ENDER_BUNDLE.get());
                net.minecraft.core.NonNullList<ItemStack> items = net.minecraft.core.NonNullList.withSize(com.hooman.hypercrown.item.EnderBundleItem.SIZE, ItemStack.EMPTY);
                items.set(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                items.set(1, new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
                items.set(2, new ItemStack(net.minecraft.world.item.Items.COOKED_BEEF, 23));
                items.set(3, new ItemStack(net.minecraft.world.item.Items.TORCH, 48));
                items.set(12, new ItemStack(net.minecraft.world.item.Items.OAK_LOG, 64));
                items.set(20, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
                items.set(21, new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 17));
                items.set(36, new ItemStack(net.minecraft.world.item.Items.DIAMOND_BOOTS));
                items.set(37, new ItemStack(net.minecraft.world.item.Items.DIAMOND_LEGGINGS));
                items.set(38, new ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE));
                items.set(39, new ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
                items.set(40, new ItemStack(net.minecraft.world.item.Items.SHIELD));
                com.hooman.hypercrown.item.EnderBundleItem.setContents(bundle, items);
                bundle.set(ModRegistries.BUNDLE_OWNER.get(), new CrownOwner(player.getUUID(), player.getGameProfile().getName()));
                player.getInventory().selected = 8;
                player.getInventory().setItem(8, bundle);
            });
        }, 10);
        step("fb_bundle_tooltip", mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)), 10);
        step("fb_bundle_open", mc -> {
            mc.setScreen(null);
            server(mc, player -> player.getInventory().getItem(8).use(player.level(), player, InteractionHand.MAIN_HAND));
        }, 15);
        step("fb_bundle_taken", mc -> {
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen)
                mc.gameMode.handleInventoryButtonClick(screen.getMenu().containerId, com.hooman.hypercrown.item.EnderBundleMenu.TAKE_ALL);
        }, 10);
        act(mc -> mc.player.closeContainer(), 5);
        step("fb_bundle_inventory", mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)), 10);
        act(mc -> mc.setScreen(null), 5);
        List<ItemStack> gems = List.of(CatastropheGem.VOID_EMERALD.stack(), CatastropheGem.SOLAR_OPAL.stack(), CatastropheGem.THUNDER_DIAMOND.stack());
        com.hooman.hypercrown.gem.GemQuality.set(gems.get(1), com.hooman.hypercrown.gem.GemQuality.WORN);
        ItemStack theirs = CatastropheGem.CELESTIAL_SAPPHIRE.stack();
        step("fb_trade_pick", mc -> com.hooman.hypercrown.client.GemTradeScreen.update(new com.hooman.hypercrown.network.TradeStatePayload(true,
                Component.literal("Alex"), List.of(2, 5, 9), gems, 2, theirs, false, true)), 15);
        ItemStack worn = CatastropheGem.TIME_QUARTZ.stack();
        com.hooman.hypercrown.gem.GemQuality.set(worn, com.hooman.hypercrown.gem.GemQuality.CRACKED);
        step("fb_trade_quality", mc -> com.hooman.hypercrown.client.GemTradeScreen.update(new com.hooman.hypercrown.network.TradeStatePayload(true,
                Component.literal("Alex"), List.of(2, 5, 9), gems, 5, worn, false, false)), 10);
        // The tablet for real: a Regalia piece and a forged weapon carried, so its cards have something to say.
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                var server = player.getServer();
                var omens = com.hooman.hypercrown.omen.OmenData.get(server);
                omens.giveRegalia(com.hooman.hypercrown.relic.RegaliaItem.Piece.VISOR.ordinal());
                omens.giveRegalia(com.hooman.hypercrown.relic.RegaliaItem.Piece.GREAVES.ordinal());
                var kind = com.hooman.hypercrown.forge.CrownWeaponKind.values()[0];
                com.hooman.hypercrown.forge.ForgedWeaponRegistry.get(server).claim(kind, player.getUUID(), player.getGameProfile().getName());
                player.getInventory().clearContent();
                player.getInventory().setItem(3, com.hooman.hypercrown.relic.RegaliaItem.create(com.hooman.hypercrown.relic.RegaliaItem.Piece.VISOR, server.registryAccess(), false));
                player.getInventory().setItem(4, kind.outputStack());
                player.getInventory().selected = 0;
                player.getInventory().setItem(0, new ItemStack(ModRegistries.TRACKER_TABLET.get()));
            });
        }, 10);
        step("fb_tracker_cards", mc -> server(mc, player -> player.getInventory().getItem(0).use(player.level(), player, InteractionHand.MAIN_HAND)), 15);
        step("fb_tracker_cards_scrolled", mc -> {
            if (mc.screen != null) mc.screen.mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, -10);
        }, 5);
        // The Hyper Enchanted Book: its offers, then the book picked.
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                player.setExperienceLevels(30);
                player.getInventory().setItem(0, com.hooman.hypercrown.relic.Artifacts.stack(com.hooman.hypercrown.relic.Artifact.HYPER_ENCHANTED_BOOK));
            });
        }, 10);
        step("fb_hyper_book", mc -> server(mc, player -> player.getInventory().getItem(0).use(player.level(), player, InteractionHand.MAIN_HAND)), 25);
        step("fb_hyper_book_hover", mc -> {
            var w = mc.getWindow();
            GLFW.glfwSetCursorPos(w.getWindow(), w.getWidth() / 2.0, w.getHeight() / 2.0);
        }, 15);
        step("fb_hyper_book_picked", mc -> {
            mc.setScreen(null);
            server(mc, player -> com.hooman.hypercrown.relic.HyperBook.choose(player, 1));
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        }, 10);
        // /deaths after two deaths.
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                player.setPos(player.getX() + 40, player.getY(), player.getZ() - 12);
                com.hooman.hypercrown.event.DeathLog.record(player, "UiShots was slain by Zombie");
                player.setPos(player.getX() - 300, player.getY(), player.getZ() + 77);
                com.hooman.hypercrown.event.DeathLog.record(player, "UiShots fell from a high place");
                player.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "deaths");
            });
        }, 10);
        step("fb_deaths", mc -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")), 10);
        act(mc -> mc.setScreen(null), 3);
        step("fb_manual_bundle", mc -> com.hooman.hypercrown.client.CrownManualScreen.openFor(new ItemStack(ModRegistries.ENDER_BUNDLE.get()), null), 10);
        step("fb_manual_tablet", mc -> com.hooman.hypercrown.client.CrownManualScreen.openFor(new ItemStack(ModRegistries.TRACKER_TABLET.get()), null), 10);
        act(mc -> { mc.setScreen(null); server(mc, player -> player.getInventory().clearContent()); }, 5);
    }

    private static void balanceShots() {
        act(mc -> scale(mc, 2), 5);
        for (var kind : new com.hooman.hypercrown.forge.CrownWeaponKind[]{com.hooman.hypercrown.forge.CrownWeaponKind.APOCALYPSE_BLADE,
                com.hooman.hypercrown.forge.CrownWeaponKind.LAST_HOUR, com.hooman.hypercrown.forge.CrownWeaponKind.DIAMONDBACK,
                com.hooman.hypercrown.forge.CrownWeaponKind.FROSTMAW}) {
            step("bal_manual_" + kind.id(), mc -> com.hooman.hypercrown.client.CrownManualScreen.openFor(kind.outputStack(), null), 10);
            act(mc -> mc.setScreen(null), 3);
        }
        act(mc -> server(mc, player -> {
            com.hooman.hypercrown.data.CrownWorldData.get(player.server).setNetherOpened(false);
            com.hooman.hypercrown.gem.EarlyGems.open(player.server, player);
            ItemStack diamond = new ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE);
            ItemStack made = new ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE);
            com.hooman.hypercrown.forge.NetheriteLimit.get(player.server).release("chestplate");
            com.hooman.hypercrown.forge.NetheriteLimit.mark(diamond, made);
            com.hooman.hypercrown.forge.NetheriteLimit.taken(player, diamond, made);
            com.hooman.hypercrown.forge.NetheriteLimit.mayTake(player, diamond, made.copy());
            com.hooman.hypercrown.forge.NetheriteLimit.lost(player.serverLevel(), made);
        }), 10);
        step("bal_messages", mc -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")), 10);
        act(mc -> mc.setScreen(null), 3);
    }

    /** The Forging Altar's platform at spawn, a questline begun by dropping a gem with its book, the ritual's four parts, and the manual. */
    private static void questShots() {
        var kind = com.hooman.hypercrown.forge.CrownWeaponKind.APOCALYPSE_BLADE;
        java.util.function.Function<ServerPlayer, net.minecraft.core.BlockPos> altarOf = player -> {
            var at = com.hooman.hypercrown.quest.WeaponQuestData.get(player.server).altar();
            return at != null ? at : com.hooman.hypercrown.block.ForgingAltarBlock.relocate(player.server, player.blockPosition().below().offset(0, 0, -10));
        };
        act(mc -> {
            scale(mc, 2);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                net.minecraft.core.BlockPos at = altarOf.apply(player);
                player.getInventory().clearContent();
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.connection.teleport(at.getX() + 0.5, at.getY() + 9, at.getZ() + 14.5, 180, 32);
            });
        }, 60);
        step("quest_altar", mc -> {}, 5);
        act(mc -> server(mc, player -> {
            net.minecraft.core.BlockPos at = altarOf.apply(player);
            player.connection.teleport(at.getX() + 9.5, at.getY() + 3, at.getZ() + 6.5, 125, 22);
        }), 20);
        step("quest_altar_side", mc -> {}, 5);
        act(mc -> server(mc, player -> {
            net.minecraft.core.BlockPos at = altarOf.apply(player);
            player.connection.teleport(at.getX() + 0.5, at.getY() + 1.6, at.getZ() + 1.6, 180, 62);
        }), 20);
        step("quest_altar_top", mc -> {}, 5);
        act(mc -> server(mc, player -> {
            net.minecraft.core.BlockPos at = altarOf.apply(player);
            com.hooman.hypercrown.forge.ForgedWeaponRegistry.get(player.server).release(kind);
            com.hooman.hypercrown.quest.WeaponQuestData.get(player.server).finish(player.getUUID());
            player.connection.teleport(at.getX() + 0.5, at.getY() - 1, at.getZ() + 5.5, 180, -8);
            player.drop(boundGem(player, kind), true);
        }), 14);
        step("quest_gem_float", mc -> {}, 1);
        act(mc -> {}, 40);
        step("quest_gem_spin", mc -> {}, 1);
        act(mc -> {}, 25);
        step("quest_gem_spin_fast", mc -> {}, 1);
        act(mc -> {}, 34);
        step("quest_gem_book", mc -> {}, 1);
        act(mc -> {}, 8);
        step("quest_gem_return", mc -> {}, 1);
        act(mc -> {}, 30);
        act(mc -> server(mc, player -> {
            for (var book : player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(12),
                    e -> com.hooman.hypercrown.quest.QuestBook.is(e.getItem(), kind))) book.playerTouch(player);
        }), 10);
        step("quest_chat", mc -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")), 10);
        act(mc -> mc.setScreen(null), 3);
        step("quest_book", mc -> {
            for (ItemStack stack : mc.player.getInventory().items) if (com.hooman.hypercrown.quest.QuestBook.is(stack, kind))
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.BookViewScreen(net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess.fromItem(stack)));
        }, 10);
        act(mc -> mc.setScreen(null), 3);
        act(mc -> server(mc, player -> {
            player.drop(new ItemStack(net.minecraft.world.item.Items.BLAZE_ROD, 40), true);
            var quest = com.hooman.hypercrown.quest.ForgingQuests.quest(player);
            com.hooman.hypercrown.quest.ForgingQuests.journey(player, quest);
            com.hooman.hypercrown.quest.ForgingQuests.deed(player, quest, 1);
        }), 30);
        step("quest_book_done", mc -> {
            for (ItemStack stack : mc.player.getInventory().items) if (com.hooman.hypercrown.quest.QuestBook.is(stack, kind))
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.BookViewScreen(net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess.fromItem(stack)));
        }, 10);
        step("quest_book_forging", mc -> {
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.BookViewScreen book) book.setPage(1);
        }, 5);
        step("quest_book_ritual", mc -> {
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.BookViewScreen book) book.setPage(2);
        }, 5);
        act(mc -> mc.setScreen(null), 3);
        act(mc -> server(mc, player -> {
            net.minecraft.core.BlockPos at = altarOf.apply(player);
            for (ItemStack stack : player.getInventory().items) if (stack.getItem() instanceof com.hooman.hypercrown.item.CatastropheGemItem) stack.setCount(0);
            player.connection.teleport(at.getX() + 0.5, at.getY() - 1, at.getZ() + 5.5, 180, -8);
            player.drop(new ItemStack(kind.baseWeapon()), true);
            player.drop(new ItemStack(kind.catalyst()), true);
            player.drop(boundGem(player, kind), true);
        }), 60);
        step("quest_forge_gem", mc -> {}, 1);
        act(mc -> server(mc, player -> {
            net.minecraft.core.BlockPos at = altarOf.apply(player);
            player.connection.teleport(at.getX() + 0.5, at.getY() + 1.5, at.getZ() + 7.3, 180, 12);
        }), 140);
        step("quest_ritual_rise", mc -> {}, 1);
        act(mc -> {}, 340);
        step("quest_ritual_braziers", mc -> {}, 1);
        act(mc -> {}, 420);
        step("quest_ritual_lit", mc -> {}, 1);
        act(mc -> {}, 200);
        step("quest_ritual_merge", mc -> {}, 1);
        act(mc -> {}, 34);
        step("quest_ritual_strike", mc -> {}, 1);
        act(mc -> {}, 30);
        step("quest_ritual_weapon", mc -> {}, 1);
        act(mc -> {}, 30);
        step("quest_ritual_descend", mc -> {}, 1);
        act(mc -> {}, 40);
        step("quest_forged_inventory", mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)), 10);
        act(mc -> mc.setScreen(null), 3);
        step("quest_forged_chat", mc -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")), 10);
        act(mc -> mc.setScreen(null), 3);
        step("quest_manual_altar", mc -> com.hooman.hypercrown.client.CrownManualScreen.openFor(new ItemStack(ModRegistries.FORGING_ALTAR.get()), null), 10);
        act(mc -> mc.setScreen(null), 3);
        step("quest_manual_weapon", mc -> com.hooman.hypercrown.client.CrownManualScreen.openFor(kind.outputStack(), null), 10);
        act(mc -> mc.setScreen(null), 3);
    }

    /** A catastrophe gem bound to this player, as theirs would be. */
    private static ItemStack boundGem(ServerPlayer player, com.hooman.hypercrown.forge.CrownWeaponKind kind) {
        ItemStack gem = kind.gemStack();
        gem.set(ModRegistries.OWNER.get(), new com.hooman.hypercrown.item.CrownOwner(player.getUUID(), player.getGameProfile().getName()));
        com.hooman.hypercrown.gem.GemDuplicates.stamp(player.server, gem);
        return gem;
    }

    private static void sheetFixes() {
        var S = com.hooman.hypercrown.crown.CrownStyle.DEFAULT;
        List<CatastropheGem> all = List.of(CatastropheGem.values());
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.connection.teleport(player.getX() + 60, player.getY(), player.getZ() + 60, 0, 0);
            });
            crownWith(mc, all, S.withGemAura(false));
        }, 30);
        for (float at : new float[]{0.7f, 1.6f, 2.2f, 3.2f}) {
            step("fix_intro_" + Math.round(at * 100), mc -> com.hooman.hypercrown.client.CrownIntro.holdAt(at), 3);
        }
        act(mc -> com.hooman.hypercrown.client.CrownIntro.holdAt(9), 3);
        step("fix_atelier_tooltip", mc -> {
            com.hooman.hypercrown.client.CrownAtelierScreen.previewHover(2);
            com.hooman.hypercrown.client.CrownAtelierScreen.open();
        }, 25);
        act(mc -> {
            com.hooman.hypercrown.client.CrownAtelierScreen.previewHover(-1);
            mc.setScreen(null);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server(mc, player -> player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.ELYTRA)));
        }, 10);
        act(mc -> server(mc, player -> {
            player.connection.teleport(player.getX(), player.getY() + 30, player.getZ(), 0, 10);
            player.setDeltaMovement(0, 0, 0);
        }), 4);
        act(mc -> server(mc, player -> {
            player.startFallFlying();
            player.setDeltaMovement(0, -0.1, 1.4);
            player.hurtMarked = true;
        }), 3);
        step("fix_glide_1", mc -> {}, 10);
        step("fix_glide_2", mc -> {}, 6);
        step("fix_glide_turn", mc -> mc.player.setYRot(mc.player.getYRot() + 50), 6);
        act(mc -> server(mc, player -> {
            player.stopFallFlying();
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            int ground = player.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
            player.connection.teleport(player.getX(), ground, player.getZ(), 0, 0);
        }), 20);
        step("fix_wings_standing", mc -> style(mc, S.withGemAura(false).withBlades(2)), 15);
    }

    /** The ban board, crossed-out items and their tooltips, the vote bars and chat, the gem bar's crossed gem, and the manual's pages. */
    private static void bans() {
        act(mc -> {
            mc.setScreen(null);
            scale(mc, 2);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, player -> {
                var server = player.getServer();
                com.hooman.hypercrown.config.HypercrownConfig.BAN_MIN_VOTERS.set(1);
                com.hooman.hypercrown.config.HypercrownConfig.BAN_PROPOSAL_COOLDOWN_HOURS.set(0);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.connection.teleport(player.getX() + 30, player.getY(), player.getZ() - 30, 0, 0);
                com.hooman.hypercrown.ban.Bans.propose(player, com.hooman.hypercrown.ban.BanTarget.item(net.minecraft.world.item.Items.END_CRYSTAL), false, 72, "crystal pvp ends fights in a second");
                com.hooman.hypercrown.ban.Bans.closeNow(server, com.hooman.hypercrown.ban.BanData.get(server).votes().get(0).id);
                com.hooman.hypercrown.ban.Bans.adminBan(server, com.hooman.hypercrown.ban.BanTarget.item(net.minecraft.world.item.Items.TOTEM_OF_UNDYING), 168, "totem stacking for the event", "Server");
                com.hooman.hypercrown.ban.Bans.adminBan(server, com.hooman.hypercrown.ban.BanTarget.item(net.minecraft.world.item.Items.ELYTRA), 24, "", "Server");
                com.hooman.hypercrown.ban.Bans.adminBan(server, com.hooman.hypercrown.ban.BanTarget.item(CatastropheGem.VOID_EMERALD.stack().getItem()), 0, "instant kill is a bit much", "Server");
                com.hooman.hypercrown.ban.Bans.adminBan(server, com.hooman.hypercrown.ban.BanTarget.tag(net.minecraft.resources.ResourceLocation.withDefaultNamespace("axes")), 72, "axes break shields", "Server");
                com.hooman.hypercrown.ban.Bans.adminBan(server, com.hooman.hypercrown.ban.BanTarget.set(List.of(net.minecraft.world.item.Items.BOW, net.minecraft.world.item.Items.CROSSBOW,
                        net.minecraft.world.item.Items.ARROW)), 24, "melee-only event", "Server");
                com.hooman.hypercrown.ban.Bans.propose(player, com.hooman.hypercrown.ban.BanTarget.item(net.minecraft.world.item.Items.MACE), false, 24, "one-shots everyone");
                com.hooman.hypercrown.ban.Bans.propose(player, com.hooman.hypercrown.ban.BanTarget.item(net.minecraft.world.item.Items.END_CRYSTAL), true, 0, "it was fun");
                // Crafting bans: these can still be used, but not crafted; and a vote on one.
                com.hooman.hypercrown.ban.Bans.adminBan(server, com.hooman.hypercrown.ban.BanTarget.item(net.minecraft.world.item.Items.GOLDEN_APPLE), 72, "too many in the economy", "Server", true);
                com.hooman.hypercrown.ban.Bans.adminBan(server, com.hooman.hypercrown.ban.BanTarget.item(net.minecraft.world.item.Items.CRAFTING_TABLE), 0, "", "Server", true);
                com.hooman.hypercrown.ban.Bans.propose(player, com.hooman.hypercrown.ban.BanTarget.item(net.minecraft.world.item.Items.TNT), false, true, 24, "keep the old stock, stop new");
                player.getInventory().items.clear(); // the crown stays on, so the gem bar shows its banned gem
                player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.TRIDENT));
                player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.MACE));
                player.getInventory().setItem(2, new ItemStack(net.minecraft.world.item.Items.END_CRYSTAL, 4));
                player.getInventory().setItem(3, new ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING));
                ItemStack sword = new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
                com.hooman.hypercrown.item.CraftedBy.sign(player, sword, null);
                player.getInventory().setItem(4, sword);
                player.getInventory().setItem(5, CatastropheGem.VOID_EMERALD.stack());
                player.getInventory().setItem(6, new ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 3));
                player.getInventory().setItem(7, new ItemStack(net.minecraft.world.item.Items.IRON_AXE));
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.ELYTRA));
            });
            mc.player.getInventory().selected = 0;
        }, 40);
        step("bans_hud", mc -> {}, 10);
        step("bans_board", mc -> com.hooman.hypercrown.client.BanBoardScreen.open(), 15);
        step("bans_board_tag", mc -> com.hooman.hypercrown.client.BanBoardScreen.previewChoice("TAG"), 5);
        step("bans_board_set", mc -> com.hooman.hypercrown.client.BanBoardScreen.previewChoice("SET"), 5);
        act(mc -> com.hooman.hypercrown.client.BanBoardScreen.previewChoice("ITEM"), 2);
        act(mc -> { mc.setScreen(null); scale(mc, 3); }, 5);
        step("bans_board_scale3", mc -> com.hooman.hypercrown.client.BanBoardScreen.open(), 15);
        act(mc -> { mc.setScreen(null); scale(mc, 2); }, 5);
        step("bans_inventory", mc -> mc.setScreen(new InventoryScreen(mc.player)), 10);
        // Four planks in the inventory's grid: a crafting table, banned from crafting, waits in the result with the cross.
        act(mc -> mc.setScreen(null), 3);
        act(mc -> server(mc, player -> {
            for (int i = 1; i <= 4; i++) player.inventoryMenu.getSlot(i).set(new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS));
            player.inventoryMenu.slotsChanged(player.inventoryMenu.getCraftSlots());
            player.inventoryMenu.broadcastChanges();
        }), 5);
        step("bans_craft_result", mc -> mc.setScreen(new InventoryScreen(mc.player)), 10);
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                for (int i = 1; i <= 4; i++) player.inventoryMenu.getSlot(i).set(ItemStack.EMPTY);
                player.inventoryMenu.slotsChanged(player.inventoryMenu.getCraftSlots());
            });
        }, 5);
        step("bans_tooltip_craft", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(6), 8 + 6 * 18 + 8, 142 + 8)), 10);
        act(mc -> mc.setScreen(null), 3);
        step("bans_board_craft", mc -> {
            com.hooman.hypercrown.client.BanBoardScreen.previewCraftOnly(true);
            com.hooman.hypercrown.client.BanBoardScreen.open();
        }, 15);
        act(mc -> com.hooman.hypercrown.client.BanBoardScreen.previewCraftOnly(false), 2);
        step("bans_tooltip_banned", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(3), 8 + 3 * 18 + 8, 142 + 8)), 10);
        step("bans_tooltip_vote", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(1), 8 + 18 + 8, 142 + 8)), 10);
        step("bans_tooltip_crafted", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(4), 8 + 4 * 18 + 8, 142 + 8)), 10);
        step("bans_manual", mc -> com.hooman.hypercrown.client.CrownManualScreen.openAt("server", 0), 10);
        step("bans_manual_drops", mc -> com.hooman.hypercrown.client.CrownManualScreen.openAt("server", 3), 10);
        act(mc -> mc.setScreen(null), 5);
    }

    private static void plan() {
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> {
                // Starter gem out of the way first, so the HUD shows the gem set below; then the kit for the screenshots.
                StarterGems.grant(player, CatastropheGem.SOLAR_OPAL);
                player.getInventory().clearContent();
                // The world's real crown, so the Crown Forge opens. (Its title sequence is taken as seen: it would cover the shots.)
                com.hooman.hypercrown.ability.CrownHelper.data(player).crownIntroSeen = true;
                java.util.UUID crownId = java.util.UUID.randomUUID();
                com.hooman.hypercrown.data.CrownWorldData.get(player.getServer()).recordUncountedForge(player.getUUID(), crownId);
                ItemStack crown = new ItemStack(ModRegistries.HYPERCROWN.get());
                crown.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), player.getGameProfile().getName()));
                crown.set(ModRegistries.CROWN_ID.get(), crownId);
                for (CatastropheGem set : List.of(CatastropheGem.CELESTIAL_SAPPHIRE, CatastropheGem.APOCALYPTIC_RUBY, CatastropheGem.VOID_EMERALD,
                        CatastropheGem.FROST_TOPAZ, CatastropheGem.THUNDER_DIAMOND, CatastropheGem.SOLAR_OPAL, CatastropheGem.TIME_QUARTZ))
                    com.hooman.hypercrown.crown.CrownGems.add(crown, set, false);
                player.setItemSlot(EquipmentSlot.HEAD, crown);
                player.serverLevel().setBlockAndUpdate(player.blockPosition().offset(3, 0, 0), ModRegistries.CELESTIAL_FOCUSING_TABLE_BLOCK.get().defaultBlockState());
                ItemStack gem = CatastropheGem.FROST_TOPAZ.stack();
                gem.set(ModRegistries.OWNER.get(), new CrownOwner(player.getUUID(), player.getGameProfile().getName()));
                player.setItemInHand(InteractionHand.OFF_HAND, gem);
                player.getInventory().setItem(0, CrownWeaponKind.STARCASTER.outputStack());
                player.getInventory().setItem(1, CatastropheGem.APOCALYPTIC_RUBY.stack());
                player.serverLevel().setDayTime(6000);
            });
        }, 40);
        // -Dhypercrown.uiShotsOnly=stands: just the stands, for quick checks of how they look and move
        // (stands:solar_opal,tectonic_jade for only some).
        String only = System.getProperty("hypercrown.uiShotsOnly", "");
        if (only.equals("stands") || only.startsWith("stands:")) {
            act(mc -> scale(mc, 2), 10);
            stands(only.startsWith("stands:") ? List.of(only.substring(7).split(",")) : null);
            return;
        }
        // -Dhypercrown.uiShotsOnly=bans: the ban board, banned items, vote bars, makers' marks and the manual's server pages.
        if (only.equals("bans")) {
            bans();
            return;
        }
        // -Dhypercrown.uiShotsOnly=crown: the Hypercrown's gem bar, title sequence, blades and wings, trims and atelier.
        if (only.equals("crown")) {
            crownRework();
            return;
        }
        // -Dhypercrown.uiShotsOnly=fixes: the fixes from the design sheet's bug list (intro letters, atelier tooltip, gliding wings).
        if (only.equals("fixes")) {
            sheetFixes();
            return;
        }
        // -Dhypercrown.uiShotsOnly=balance: the balance pass: forged weapons' manual pages, and the messages for the Nether
        // waking the gems and the world's netherite pieces.
        // -Dhypercrown.uiShotsOnly=quests: the Forging Altar, a weapon questline and its ritual.
        if (SECTIONS.containsKey(only)) {
            SECTIONS.get(only).run();
            return;
        }
        if (only.equals("quests")) {
            questShots();
            return;
        }
        if (only.equals("balance")) {
            balanceShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=feedback: the new starter screen (browsing, a card hovered, the spin and reveal), the
        // Tracker Tablet's screen, an Ender Bundle opened after a death, and the gem trade window.
        if (only.equals("feedback")) {
            feedbackShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=rubyblast: the Apocalyptic Ruby's blast, frame by frame, at each size.
        if (only.equals("rubyblast")) {
            rubyBlastShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=rubyjet: the ruby's directional blast (side on, into the ground, into a wall, from the eye) and smoke against a wall.
        if (only.equals("rubyjet")) {
            rubyJetShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=rubycloud: a large ruby blast's mushroom cloud over its life, and a large jet side on.
        // -Dhypercrown.uiShotsOnly=rubymoves: the ruby's crown moves played for real (Backblast, Third Law, Liftoff).
        // -Dhypercrown.uiShotsOnly=bots: a sparring bot up close, two bots duelling, and one fighting you.
        if (only.equals("bots")) {
            botShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=atomic: ATOMIC played for real, near and far, over the cloud's minute, and as its wearer.
        // ("atomicwearer": only that last part.)
        if (only.equals("atomic") || only.equals("atomicwearer")) {
            atomicShots(only.equals("atomicwearer"));
            return;
        }
        // -Dhypercrown.uiShotsOnly=heldgems: how gems sit in the hand, in first person and on the character, beside a vanilla diamond.
        if (only.equals("heldgems")) {
            heldGemShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=thunder: the Thunder Diamond's moves, played by a bot seen from the side and by the player.
        if (only.equals("thunder")) {
            thunderShots();
            return;
        }
        if (only.equals("rubymoves")) {
            rubyMovesShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=rubycharge: Backblast's charge rig, the ruby's crosshair gauges, Liftoff's marker on uneven ground.
        if (only.equals("rubycharge")) {
            rubyChargeShots();
            return;
        }
        if (only.equals("rubycloud")) {
            rubyCloudShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=shadowstalk: Shadowstalk played for real (through stone, stopped by obsidian and bedrock, out of a wall).
        if (only.equals("shadowstalk")) {
            shadowstalkShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=reap: REAP's chains, drawn on an armour stand (the harness has just its own player): the
        // five-chain hold a player gets, then the one chain anything else gets, each through to the snap.
        if (only.equals("reap")) {
            reapShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=summon: Shadow Summon played for real: a build marked, taken and set down; a pig taken and let out.
        if (only.equals("summon")) {
            shadowSummonShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=camera: the filming camera driven by its own commands (a path through three points, an
        // orbit, a chase behind a shooting star), with cooldowns turned off by command.
        if (only.equals("camera")) {
            cameraShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=star: Shooting Star flown for real: the launch, gliding, the throttle (the sprint key held)
        // up past the sound barrier, seen from behind and in front, a crash into a stone wall and its crater, and the end.
        if (only.equals("star")) {
            starShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=pocket: Pocket Dimension played for real: a gateway torn open, gone through, the pocket
        // inside (its glowing edge, the tears in its sky, its way out, something built on its floor), back out, and closed.
        if (only.equals("pocket")) {
            pocketShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=hook: Zero Hook played for real: a husk caught and hauled in, a pull to a wall, a swing
        // from an overhang, and the wave among husks, seen from behind (and the chain from the wearer's own eyes).
        if (only.equals("hook")) {
            hookShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=hook_tweaks: the hold's mark by the crosshair (filling, full, a tap), a creature in the
        // air swung down into the ground, a tap at a close wall above pulling (not swinging), the ice slide after a long pull
        // along flat ground, the slam from the side, its cone running on ahead, and a creature caught in the air reeled, swung,
        // slammed down and spun until its chain snaps.
        if (only.equals("hook_tweaks")) {
            hookTweakShots(false);
            return;
        }
        // -Dhypercrown.uiShotsOnly=hook_whip: a creature on the reel and a sharp turn, the turn running out along the chain.
        if (only.equals("hook_whip")) {
            hookTweakShots(true);
            return;
        }
        // -Dhypercrown.uiShotsOnly=glaciate: Glaciate's ice hammer, spear and shield in hand (from the front and from the
        // wearer's own eyes), the hammer slammed among pigs for its shockwave, and it shattering.
        if (only.equals("glaciate")) {
            glaciateShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=bow: the Permafrost Bow at rest, drawn to a shot, a heavy shot and a great shot (from the
        // front and from the wearer's own eyes), and its arrows in flight and landing among pigs.
        if (only.equals("bow")) {
            bowShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=bowpack: the same, drawn as under a shader pack (over the finished picture, the hand's ice
        // just before the HUD), to check that path without a pack installed.
        if (only.equals("bowpack")) {
            com.hooman.hypercrown.client.fx.GemFxRenderer.pretendShaderPack = true;
            bowShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=whiteout: Whiteout from inside as one caught in it (a stand-in wearer casts it), from outside
        // (the wall of the storm), as its own wearer sees it, the icefall, and its end.
        if (only.equals("whiteout")) {
            whiteoutShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=sparfix: the sparring fixes of Dec 27 (an elytra bot fighting you, cobwebs, the Solar
        // Opal's sunburst on the head, Whiteout keeping players in colour).
        if (only.equals("sparfix")) {
            sparFixShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=starwheel: the Celestial Sapphire's Star Wheel thrown and caught (seen from the side and as
        // its thrower sees it), and the Energy Beam on the Thunder Diamond: another wearer's charge, seen, and its beam.
        if (only.equals("starwheel")) {
            starWheelShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=ice: the Frost Topaz's ice (client.fx.IceFx) on its own: a cluster near and far, by day,
        // at sunset and at night, growing and shattering, and single shards in a row.
        if (only.equals("ice")) {
            iceShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=title: Hyperwarp's arrival title for the longest name a player can have, at two GUI scales.
        if (only.equals("title")) {
            for (int scale : new int[]{2, 4}) {
                act(mc -> scale(mc, scale), 5);
                step("title_scale" + scale, mc -> {
                    mc.gui.setTimes(0, 200, 0);
                    mc.gui.setTitle(net.minecraft.network.chat.Component.translatable("message.hypercrown.hyperwarp.alert", net.minecraft.network.chat.Component.literal("ABCDEFGHIJKLMNOP"))
                            .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE, net.minecraft.ChatFormatting.BOLD));
                    mc.gui.setSubtitle(net.minecraft.network.chat.Component.literal("a subtitle long enough that at twice the size it would not fit either, not at all"));
                }, 10);
            }
            return;
        }
        // -Dhypercrown.uiShotsOnly=icons: the item icons at 16x16 beside vanilla items.
        if (only.equals("icons")) {
            iconShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=powers: Crown Powers, the Crown Upgraders and locked moves.
        // -Dhypercrown.uiShotsOnly=hyperswap: the Hyperswap Module in Crown Powers (before and after it is set in, its keys
        // filled), its slot on the gem bar, the aura following the moves used from it, and its tooltips.
        if (only.equals("hyperswap")) {
            hyperswapShots();
            return;
        }
        if (only.equals("powers")) {
            powersShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=guide: Guiding Light used for real (the light, the ring on the mark, a blow, a curving arrow).
        if (only.equals("guide")) {
            guideShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=grandwarp: a grand Hyperwarp up close: the far end cracking and the hole it opens.
        if (only.equals("grandwarp")) {
            grandWarpShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=ultimates: Hyperwarp and True Orbital played for real, the crown's map included.
        if (only.equals("ultimates")) {
            ultimateShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=blackhole: Black Hole cast for real (growing, pulling, eating, collapsing; and closed early).
        if (only.equals("blackhole")) {
            blackHoleShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=bad_omens: each bad omen's title and bar, staring at the sun, a cow swelling and blowing
        // up, animals turning on the player, the manual's bad omens, and The Second Opinion's tooltip and a real void save.
        if (only.equals("bad_omens")) {
            badOmenShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=workshop: the Developer Workshop opened on a workspace with config backups (larger
        // than the old 30,000-character limit), at Whiteout, showing the config's cooldown rather than 0.
        // -Dhypercrown.uiShotsOnly=commands: the manual's command pages, for players and (only for operators) the operator chapter.
        if (only.equals("commands")) {
            commandShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=neon_trims: neon trims worn at night (plain, steady, pulse, wave), the Prismatic trim
        // (glowing, waving, and by day), and the icons and tooltips.
        if (only.equals("neon_trims")) {
            neonTrimShots();
            return;
        }
        if (only.equals("guns")) {
            gunShots();
            return;
        }
        if (only.equals("style_manual")) {
            styleManualShots();
            return;
        }
        if (only.equals("rainbow_names")) {
            rainbowNameShots();
            return;
        }
        if (only.equals("neon_moving")) {
            neonMovingShots();
            return;
        }
        if (only.equals("workshop")) {
            workshopShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=regalia_trim: the Old King's Regalia, mended and trimmed, worn (from the front) and in a tooltip.
        if (only.equals("regalia_trim")) {
            regaliaTrimShots();
            return;
        }
        // -Dhypercrown.uiShotsOnly=auras (or auras:thunder_diamond,time_quartz): just the gem auras.
        if (only.equals("auras") || only.startsWith("auras:")) {
            act(mc -> scale(mc, 2), 10);
            auras(only.startsWith("auras:") ? List.of(only.substring(6).split(",")) : null);
            return;
        }
        for (String token : SCALES.split(",")) {
            int scale = Integer.parseInt(token.trim());
            String s = "scale" + scale + "_";
            act(mc -> { mc.setScreen(null); scale(mc, scale); }, 10);
            step(s + "hud", mc -> mc.setScreen(null), 30);
            step(s + "starter_browse", mc -> {
                StarterGemScreen.open(StarterGems.pool().stream().map(Enum::ordinal).toList(), false);
                if (mc.screen instanceof StarterGemScreen screen) screen.previewSelect(3);
            }, 20);
            step(s + "starter_spin", mc -> { if (mc.screen instanceof StarterGemScreen screen) screen.previewReveal(CatastropheGem.TECTONIC_JADE); }, 28);
            step(s + "starter_reveal", mc -> {}, 120);
            step(s + "manual_home", mc -> CrownManualScreen.openFor(ItemStack.EMPTY, null), 10);
            step(s + "manual_gem", mc -> CrownManualScreen.openFor(CatastropheGem.CELESTIAL_SAPPHIRE.stack(), null), 10);
            step(s + "manual_weapon", mc -> CrownManualScreen.openFor(CrownWeaponKind.EVENT_HORIZON.outputStack(), null), 10);
            step(s + "manual_recipe", mc -> CrownManualScreen.openFor(new ItemStack(ModRegistries.APEX_CORE.get()), null), 10);
            step(s + "manual_crown", mc -> CrownManualScreen.openFor(new ItemStack(ModRegistries.HYPERCROWN.get()), null), 10);
            step(s + "tooltip_crown", mc -> mc.setScreen(new TooltipPreview(mc.player.getItemBySlot(EquipmentSlot.HEAD), 8 + 8, 8 + 8)), 10);
            step(s + "atelier", mc -> { mc.setScreen(null); style(mc, com.hooman.hypercrown.crown.CrownStyle.DEFAULT); com.hooman.hypercrown.client.CrownAtelierScreen.open(); }, 25);
            step(s + "tooltip_gem", mc -> mc.setScreen(new TooltipPreview(mc.player.getOffhandItem(), 77 + 8, 62 + 8)), 10);
            step(s + "tooltip_weapon", mc -> mc.setScreen(new TooltipPreview(mc.player.getInventory().getItem(0), 8 + 8, 142 + 8)), 10);
            step(s + "developer", mc -> { mc.setScreen(null); DeveloperToolClient.open(); }, 30);
            step(s + "forge", mc -> { mc.setScreen(null); net.neoforged.neoforge.network.PacketDistributor.sendToServer(com.hooman.hypercrown.network.OpenCrownForgePayload.INSTANCE); }, 20);
            step(s + "focusing", mc -> {
                mc.setScreen(null);
                server(mc, player -> {
                    var pos = player.blockPosition().offset(3, 0, 0);
                    var state = player.level().getBlockState(pos);
                    var provider = state.getMenuProvider(player.level(), pos);
                    if (provider != null) player.openMenu(provider);
                });
            }, 20);
            step(s + "reliquary", mc -> {
                mc.setScreen(null);
                server(mc, player -> {
                    var vault = com.hooman.hypercrown.ability.CrownHelper.data(player).reliquary;
                    vault.clearContent();
                    int at = 0;
                    for (CatastropheGem gem : List.of(CatastropheGem.CELESTIAL_SAPPHIRE, CatastropheGem.VOID_EMERALD, CatastropheGem.SOLAR_OPAL, CatastropheGem.TIME_QUARTZ))
                        vault.setItem(at++, gem.stack());
                    vault.setItem(9, new ItemStack(ModRegistries.ENHANCED_CATASTROPHE_GEMS.get(CatastropheGem.THUNDER_DIAMOND).get()));
                    player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, user) -> new com.hooman.hypercrown.block.GemReliquaryBlock.Menu(id, inventory,
                            vault, net.minecraft.world.inventory.ContainerLevelAccess.NULL), net.minecraft.network.chat.Component.translatable("container.hypercrown.gem_reliquary")));
                });
            }, 20);
            step(s + "confirm", mc -> { mc.setScreen(null); com.hooman.hypercrown.client.GemConfirmationScreen.open(CatastropheGem.APOCALYPTIC_RUBY, true, false); }, 10);
        }
        crownInTheWorld();
        omensAndRelics();
        stands(null);
        auras(null);
        act(mc -> {
            mc.setScreen(null);
            server(mc, player -> player.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4), "hypercrown startergem reset " + player.getGameProfile().getName()));
        }, 10);
        // The real thing once: the server rolls a gem and the screen reveals it.
        step("real_starter_offer", mc -> server(mc, StarterGems::offer), 20);
        step("real_starter_reveal", mc -> {
            if (mc.screen instanceof StarterGemScreen) GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), 0, 0);
            if (mc.screen instanceof StarterGemScreen screen) screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        }, 120);
    }
}
