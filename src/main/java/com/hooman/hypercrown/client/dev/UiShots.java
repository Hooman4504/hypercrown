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

    private static void step(String name, Consumer<Minecraft> setup, int ticks) { STEPS.add(new Step(name, setup, ticks, true)); }
    private static void act(Consumer<Minecraft> setup, int ticks) { STEPS.add(new Step(null, setup, ticks, false)); }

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
        mc.createWorldOpenFlows().createFreshLevel(settings.levelName(), settings, new WorldOptions(1983L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
    }

    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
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
        step("world_nova", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.CROWN_NOVA), 6);
        act(mc -> {}, 40);
        step("world_permafrost", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.PERMAFROST), 14);
        act(mc -> {}, 50);
        step("world_chain_lightning", mc -> ability(mc, com.hooman.hypercrown.ability.Ability.CHAIN_LIGHTNING), 3);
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
                HypercrownMod.LOGGER.info("[black hole shots] hole at {} (in front: {}), growth {}, eaten {}", hole.center(),
                        com.hooman.hypercrown.ability.CrownBlackHole.inFrontOf(player), hole.growth(), hole.taken());
            }
        }), 8);
        act(mc -> {
            mc.player.closeContainer();
            scale(mc, 2);
            com.hooman.hypercrown.config.HypercrownClientConfig.setGemLook(true, false);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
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
        // ~80 ticks in. Toward the wall, a step at a time: from 40% grown it eats into the wall ahead of the wearer.
        for (int i = 0; i < 8; i++) walk.accept(0.5, 0f);
        step("hole_eating_the_wall", mc -> {}, 2);
        // Turning to face east: the hole swings round with them.
        for (int i = 1; i <= 6; i++) walk.accept(0.0, -15f * i);
        step("hole_turned", mc -> {}, 2);
        for (int i = 0; i < 4; i++) walk.accept(0.5, -90f);
        step("hole_grown", mc -> {}, 2);
        act(mc -> {}, 10);
        step("hole_full", mc -> {}, 12);
        step("hole_collapse", mc -> {}, 10);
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
        }), 10);
        for (boolean limbs : new boolean[]{true, false}) {
            String name = limbs ? "reap_player_" : "reap_mob_";
            act(mc -> server(mc, player -> {
                if (player.serverLevel().getEntity(stand[0]) instanceof net.minecraft.world.entity.LivingEntity target)
                    com.hooman.hypercrown.ability.Reap.showChains(player, target, limbs);
            }), 1);
            step(name + "legs", mc -> {}, 5);                     // ~5: the legs' chains shoot up and lock
            step(name + "arms", mc -> {}, 10);                    // ~15: the arms' and head's portals and chains
            step(name + "spooling", mc -> {}, 18);                // ~33: loose chain floating out
            step(name + "settled", mc -> {}, 16);                 // ~49: slowed almost to a stop
            step(name + "reeled", mc -> {}, 8);                   // ~57: reeled back hard
            act(mc -> server(mc, player -> {
                if (player.serverLevel().getEntity(stand[0]) instanceof net.minecraft.world.entity.LivingEntity target)
                    com.hooman.hypercrown.crown.CrownVisuals.send(player, com.hooman.hypercrown.ability.Ability.REAP,
                            com.hooman.hypercrown.crown.CrownVisuals.MODE_REAP_SNAP, target.position().add(0, target.getBbHeight() * 0.5, 0),
                            new Vec3(0, 0, 1), 1.2f, 14);
            }), 1);
            step(name + "snapped", mc -> {}, 3);                  // ~61: snapped, pieces flying
            step(name + "retracting", mc -> {}, 6);               // ~67: stubs going back in
            step(name + "after", mc -> {}, 16);
            act(mc -> {}, 10);
        }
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
        act(mc -> server(mc, player -> lookAt(player, Vec3.atLowerCornerOf(origin[0].offset(-4, -1, 6)).add(0.5, 1, 0.5))), 3);
        step("summon_pig_out", mc -> server(mc, player -> press.accept(player, false)), 3);
        step("summon_pig_after", mc -> {}, 20);
    }

    /**
     * Shooting Star, flown for real by the harness's own player: launched from the ground, gliding, then with the sprint
     * key held up to the top speed and past the sound barrier (from behind, and from in front), then put a little way
     * short of a stone wall at that speed (keeping it) to crash into it; the crater; and ended with a second press.
     * Speeds are logged at each stop.
     */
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
        // -Dhypercrown.uiShotsOnly=blackhole: Black Hole cast for real (growing, pulling, eating, collapsing; and closed early).
        if (only.equals("blackhole")) {
            blackHoleShots();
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
