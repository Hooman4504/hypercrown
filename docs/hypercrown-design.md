# Hypercrown balance and server rules

## Runtime target

This implementation targets Minecraft 1.21.1, NeoForge 21.1.264, and Java 21. All ability requests arrive as client packets and are checked and executed on the logical server. The client HUD is informational; it is not authoritative.

## Crown progression

The Hypercrown is forged once per world (the world record is saved in `hypercrown_world`). Craft three Crown Fragments into an Unawakened Crown, defeat the Wither and Elder Guardian within 128 blocks to earn each boss credit, then use the Unawakened Crown on the Dragon Egg in the End while carrying 50 XP levels. The egg only appears after the world's first dragon fight, so it is proof enough of the dragon; `ritualRequiresDragonKill = true` brings back the separate dragon credit. The ritual consumes the egg and costs the player all 50 levels, leaves a noncreative player at one health and one food point, and records the current owner.

The Hypercrown retains its original strong ability package. The separate Crown of Tactics is the balanced alternative; its passive powers are not granted by default. Use a crafted gem while wearing the Crown of Tactics; the gem is consumed and the unlock is saved on that crown:

| Gem | Passive | Limit |
| --- | --- | --- |
| Strider | Movement speed | +5% |
| Bulwark | Damage reduction | 10% |
| Edge | Attack damage | +8% |
| Gravity | Knockback resistance | +25% |

Recipes are deliberately costly and the four passives are independent, so the server can pace progression by controlling access to the ingredients. Other legacy passives (flight, immunity, invincibility frames, instant mining, and similar effects) are not socketable and remain unavailable.

## Active abilities

All cooldowns use the overworld game clock and player attachment data, so item swapping, death, logout, dimension changes, and server restarts do not reset them. The four Crown of Tactics cooldowns have code-enforced minimums (config values may lengthen but not shorten them); the original Hypercrown cooldowns accept any configured value, including 0. On the Hypercrown, each key slot's two powers (Blink/Phase Dash, Anchor/Time Snare, Energy Beam/Chain Lightning, Weather Control/Crown Nova) share a cooldown: using either one locks the other for at least as long.

| Ability | Activation and exact effect | Cooldown | Counterplay |
| --- | --- | --- | --- |
| Hyperstep (Crown of Tactics only) | Press C for a short look-directed velocity burst (strength 1.05); no teleport, damage, fall protection, or collision bypass. | 12 seconds | Block the line, force it to be spent early, then pursue; terrain and fall hazards still matter. |
| Momentum | A successful non-explosive hit against another living entity grants 1 stack no more than once every 2 seconds; maximum 3. After 5 seconds without a successful hit, 1 stack decays each second. | Resource, not an ability cooldown | Avoid feeding hits, disengage until it decays, or pressure while the owner has fewer than 3 stacks. |
| Hyperbreak | Press B with 3 stacks to consume all of them and prime the next non-explosive player-attributed hit for 5 seconds. That hit gains at most 25% and at most 3 raw damage, before normal armor and invulnerability handling. One hit consumes it. | 30 seconds | Disengage or block during the 5-second tell; armor still applies and the bonus cannot be stacked across a rapid-hit attack. |
| Crown Guard | Press N to activate a 4-second window with a shared pool of 6 raw damage absorbed across hits. It does not cancel a hit that exceeds the remaining pool. | 35 seconds | Coordinate repeated hits, bait the activation, or use sustained pressure to exhaust its pool. |
| Tactical Awareness | Press M to pulse once for the nearest visible, non-invisible player within 16 blocks. Gives only an approximate eight-way direction, never coordinates or through-wall tracking. | 15 seconds | Break line of sight, use stealth/invisibility, or approach outside the radius. The wearer and nearby players receive audible/visual activation feedback. |

Hypercrown keys V, H, G, and J each select between two powers. Hold Alt and press a key to switch its selection; press the key normally to activate the displayed selection. V toggles between Blink and Phase Dash (an 8-block collision-checked directional teleport, 18-second cooldown); H toggles between Anchor and Time Snare (applies Slowness II for 4 seconds to non-allied living entities within 8 blocks, 30-second cooldown); G toggles between Energy Beam and Chain Lightning (strikes up to four visible targets, 24-block initial range and 8-block chaining range, 12 damage each, 25-second cooldown); J toggles between Weather Control and Crown Nova (10 damage and knockback within 7 blocks, 35-second cooldown). Damage is multiplied by the server power scale and capped at 40 for Chain Lightning and 30 for Nova. All cooldowns are tracked independently and persist like the original active abilities.

The compact crown HUD is anchored to the bottom-left, scaled to 80%, and stacks its ability rows vertically above the hotbar to avoid covering it. The Hypercrown title has a continuously changing rainbow hue and a subtle per-letter wave; its rows show each selected power and cooldown. Tactical Crown uses the same compact placement without the animated title.

The craftable Crown Field Manual is a right-click reference that prints controls and detailed descriptions of the Hypercrown's original passives, all original and alternate active powers, and the Crown of Tactics' abilities and gem effects. Successful active ability use and ability selection each provide an audible cue.

The Crown of Tactics is a separate, balanced item: it provides 2 helmet armor and has Hyperstep, Momentum, Hyperbreak, Crown Guard, Tactical Awareness, and optional gem sockets. It is crafted from five gold ingots. The Hypercrown retains its original powerful state: 10 armor, 5 toughness, flight, its full passive package, Blink, Anchor, Energy Beam, and Weather Control, with the four additional alternate powers above.

## Ownership and recovery

### The crown contest (`crownContest = true`, the default)

The crown is the server's single goal, so these rules keep it in play. They replace `keepOnDeath` and `allowTransfer`, which only apply with `crownContest = false`.

- **Always worn.** Carried anywhere else in a survival player's inventory, the world's crown moves onto their head, and the helmet there takes its place.
- **Never stored.** It can't be put in any container screen (chests, ender chests, shulker boxes, barrels, hoppers, animal chests and so on), an item frame or a decorated pot. Mobs and armor stands that pick it up or are given it let go of it.
- **Taken by the killer.** A player who kills the holder gets the crown straight onto their head and becomes its owner. Any other death leaves it where the holder fell.
- **Claimed by pickup.** Whoever picks up a crown from the ground becomes its owner.
- **Logging out.** The crown hangs, glowing and still, where the holder stood for `logoutGraceSeconds` (30). If they log back in before then, it goes back on their head. Otherwise it falls, and anyone can take it.
- **Combat logging.** A holder who logs out within `combatLogSeconds` (15) of hitting or being hit by another player gets no grace: the crown falls at once.
- **Indestructible on the ground.** A dropped crown never despawns and can't be destroyed. It floats above the void instead of falling into it, and stays above hoppers and hopper minecarts. A chunk ticket keeps its chunk loaded, so it is never out of the world's reach.

The Dragon Egg gets the same protection (`guardDragonEgg = true`): it can't be stored in a container, an item frame or a decorated pot, or kept by a mob, and as a dropped item it can't be destroyed or despawn. Catastrophe gems and forged weapons never break the egg block. Creative-mode players are exempt from the storage rules so that operators can move either item.

Not yet covered: bundles (experimental in 1.21.1), dispensers that place an egg block, and third-party storage that doesn't open a container screen.

### Winning: the hold timer

Winning means holding the crown for `holdMinutesToWin` (600, ten hours) of counted time. Time counts once a second while the owner is online and wearing the crown outside Creative, and only while at least `minOtherPlayersOnline` (2) other non-spectators are online, so the crown can't be won while everyone else is asleep. The time starts over when the crown goes to someone else, or when it falls: a death with no player killer, a logout with no grace or one that runs out, or being thrown down. Coming back in time for a hanging crown, or picking your own crown back up after the hold was already reset, keeps whatever is left. The server is told at 25, 50, 75 and 90 percent, and everyone gets a title and a sound when the crown is won. After that no more time counts, and the winner ascends (see below).

### Revealing the crown and the egg

With `contestBars = true`, every player sees up to two bars at the top of the screen:

- **The crown:** who holds it, how long they have left, and roughly where they are. The position is the middle of a grid cell that narrows from `revealStartBlocks` (512) when they take the crown to `revealEndBlocks` (32) as they near the end. The bar says when the timer is paused for lack of players. A crown on the ground, or hanging after a logout, is shown at the precise size, with the seconds left for its holder to come back.
- **The Dragon Egg:** who carries it, or where it lies or was placed, to `eggRevealBlocks` (64). A player who logs out with the egg leaves it where they stood. A placed egg that teleports is followed to where it lands, and the egg the first dragon leaves on the exit portal is found without being placed. The record is saved, so it survives restarts and unloaded chunks. The ritual using the egg up clears it.

Since a placed egg is always on the bar, there is no "hidden too long" rule: hiding it doesn't work. What the tracker can't follow is an egg moved by a piston that lands as a falling block somewhere new; the bar then drops it until someone picks it up or it is seen as an item.

Operators can use `/hypercrown contest status`, `/hypercrown contest sethold <minutes>` (for testing or to correct a mistake; milestones already passed are not announced again) and `/hypercrown contest newseason` (clears the winner and the hold time).

### The Crown Pedestal

Craft a pedestal from two gold blocks, an end rod, crying obsidian and five polished blackstone. It is as hard to break as obsidian, needs a diamond pickaxe, can't be pushed, and survives explosions; gems and forged weapons can't break it either.

- **Whose it is.** A pedestal belongs to whoever placed it, or whoever last used it with nothing on it. A player has one pedestal at a time: the latest.
- **Setting the crown.** The owner uses the pedestal while wearing the crown to set it there. It only works under open sky in a dimension that has one, so pedestals work in the Overworld and not in the Nether or the End.
- **Logging out.** A holder who logs out out of combat has the crown sent to their pedestal if it still stands, is empty and has open sky. If not, the logout grace from the crown contest applies. Combat logging still drops the crown, pedestal or not.
- **Time on the pedestal** counts at `pedestalHoldRate` (0.5) of the normal speed, whether its owner is online or not, as long as enough players other than the owner are online and the sky above stays open. Covering it stops the clock but doesn't reset it. `pedestalHoldRate = 0` turns pedestal time off.
- **Taking the crown.** Anyone who uses the pedestal while it holds the crown takes it onto their head. If it was someone else's, they become the owner and the time starts over. The owner taking it back keeps their time.
- **Breaking the pedestal** drops the crown on the spot, and the time held is lost.
- **Being seen.** A crown on a pedestal turns above it under a gold beam that can be seen from 256 blocks. The contest bar shows its position to `revealEndBlocks`, and the time left in real time. While it holds the crown, the pedestal keeps its chunk loaded.

The pedestal isn't a container, so hoppers and storage mods can't take the crown out of it.

### The crown's ward

The Hypercrown's defenses make its wearer close to unkillable: 90% damage reduction, two seconds of invulnerability after each hit, half the damage reflected, full knockback immunity, and immunity to fire, explosions and falls. On their own, only one huge blow (a mace or Tectonic Breaker smash) could get through. The ward (`[ward]` in the server config, on by default) makes the holder a target a team brings down instead. It is called the ward so it isn't confused with the Crown of Tactics' Crown Guard ability.

- **Draining.** Every hit from an attacker (a player, mob or projectile; not the environment) drains the ward by its raw damage, before any reduction, even a hit the invulnerability frames then cancel. A lone attacker drains it at `soloFactor` (0.5) of the damage; each other player who has hit the wearer in the last `attackerWindowSeconds` (5) adds `factorPerPlayer` (0.5), up to `maxPlayers` (4). No one hit drains more than `maxHitShare` (40%) of the ward's `points` (100).
- **While it holds,** no single hit can kill the wearer, including the hit that breaks it: they are left at half a heart at worst.
- **When it breaks,** the wearer glows and is exposed for `exposedSeconds` (5). Their invulnerability frames, damage reflection and knockback immunity stop working, damage reduction drops to `exposedDamageReduction` (25%), and the one-hit protection is gone. Players within 64 blocks are told. Afterwards the ward comes back at `afterExposedShare` (40%).
- **Refilling.** The ward regains `regen` (4) points a second even under attack, and `fastRegen` (15) once the wearer hasn't been hit for `regenDelaySeconds` (3).
- **Feedback.** The wearer sees their ward's percentage while it isn't full, and an attacker sees it after each hit.

With the defaults and fully charged netherite sword hits (8 damage, 1.6 a second, no crits), a lone attacker drains about 6.4 points a second against 4 of regen, so breaking the ward alone takes around 40 seconds of unbroken pressure. Two players take about 5 seconds, three about 2. Mace smashes still help, but can't do the job alone.

### Ascension and seasons

Winning ends the season without wiping the world.

- **Ascension.** The winner ascends for `ascensionHours` (72) real-world hours, counted whether or not the server is running. While they wear the crown they can't be hurt by anything except `/kill` and the void, the ward doesn't apply, their crown's cooldowns are multiplied by `ascensionCooldownScale` (0.25), and light trails around them. Their crown can't be taken: no one else can pick it up or take it from a pedestal, and it stays with them when they log out. The hold timer is stopped, and the contest bar counts down to the end of the ascension.
- **The crown shatters** when the ascension ends: wherever it is, worn, carried, on a pedestal or on the ground, and in the inventory of a player who was offline when it happened, the next time they log in. Its ID is retired, so no copy of it works again.
- **A new season.** The season number goes up, and the world's crown record is cleared so a new one can be forged. With `newEggEachSeason` (true), a new Dragon Egg is set on top of the End's exit portal for the next ritual. Forged weapons, boss credits and pedestals are kept. Everyone gets a title and a sound.
- **Champions.** The winner gets a Champion's Circlet, an unbreakable glinting golden helmet inscribed with the season. If they were offline when they won (on a pedestal), they get it at their next login. With `championTitles` (true), every past winner has a gold crown symbol before their name in chat and the player list.

`/hypercrown contest newseason` ends the season at once, shattering the crown whether or not anyone has won. `/hypercrown contest status` shows the season and the champions. `ascensionHours = 0` ends the season the moment it is won.



The overworld SavedData record tracks the single current owner and canonical crown UUID; persistent owner and crown-ID components must agree with that record for server abilities to work. With `crownContest = false` and the defaults `keepOnDeath = true` and `allowTransfer = false`, the crown is removed from the owner's death drops and returned on respawn, so it never transfers. Only a crown in the player's own drop list is kept; a crown inside a container item (such as a shulker box), or drops captured earlier by a grave/corpse mod, are not. With `keepOnDeath = false` the crown is a normal death drop; if `allowTransfer = true` and the owner was killed by a player, that killer becomes the recorded owner. `allowTransfer` does not let other players use a crown they did not win this way. The item does not despawn or burn and is recovered from below the world rather than destroyed.

The server record and item components survive normal restarts. `/hypercrown status` shows the forge count; the existing operator-only `/hypercrown reset` is an administrative reset and invalidates the current ownership and crown-ID records, so use it only as a deliberate recovery action after securing/removing any old crown. Operators can use `/hypercrown resetgemcooldowns` to clear every gem cooldown for all online players, or `/hypercrown resetgemcooldowns <players>` to target selected players. Old worlds migrate the current owner from the saved forger list and claim an ID for the first legacy crown checked by the server.

There is no general NeoForge API for inspecting every third-party container or every region-protection plugin. Bare creative/command crowns (no owner) have powers while `allowUnforgedCrowns = true` (the default) and no crown has been forged in the world yet; once a crown is forged, or with that option off, they are inert. A creative-mode ritual makes an active test crown without using up the world's crown unless `creativeRitualCountsTowardLimit = true`; a later survival ritual replaces it. The Crown Forge requires the canonical crown. Also, the canonical UUID makes old/reset or mismatched items inert. However, an operator or a third-party duplication exploit that copies the full owner and crown-ID components can make indistinguishable copies; this implementation does not claim cryptographic item uniqueness or reliable deduplication across arbitrary containers. A production server requiring that guarantee needs a server-specific inventory/region integration and an audited item-instance ledger.

## Protection integration and known limits

This repository has no region-protection API dependency. Awareness is limited to direct line of sight, but active abilities are not currently blocked by third-party protected-region rules. Connect the server's protection plugin/mod to the ability and damage handlers before enabling the crown in protected PvP areas. Do not infer region safety from the global `allowTransfer` or `crownEnabled` settings.

The ritual is a final contest at the Dragon Egg and requires each credited boss kill. Offline holders are covered by the crown contest above, but this code does not enforce team-neutral scheduling, claim windows, or a server-wide challenge announcement before the ritual. Those are server policy decisions and need a server-specific event/claim module.

## Catastrophe gems and forged weapons

Gems are events: area or line effects with a channel or wind-up, a warning, a long cooldown and a finite number of charges. Forged weapons are tools for using that power by hand, each its own kind of weapon. All checks and effects run on the logical server; cooldowns use the overworld clock and player attachment data, exactly like the crown's abilities.

### Shared rules

- **Targeting.** One rule (`GemTargeting`) for every gem, socket and forged weapon. Gems skip the caster, scoreboard teammates, tamed animals, villagers, golems and armor stands (`spareTeamAndPets`, `spareVillagersAndGolems`). Creative and spectator players are never affected. Only the Celestial Sapphire and Apocalyptic Ruby can hurt their own caster, at `casterDamageMultiplier` (default 0.25) on top of `playerDamageFromGems` (0.5).
- **Bosses.** One activation removes at most `bossDamageCapPercent` (15%) of a `c:bosses` entity's max health, so gems help in boss fights without deleting them.
- **Telegraphs.** Every channeling gem warns players within its radius + `warningRangeBonus` (16) with an action-bar message, a sound and a ground ring. The Apocalyptic Ruby also tells the rest of the dimension a coarse eight-way direction, never coordinates.
- **Interrupts.** A single hit of `channelInterruptDamage` (8; Ruby 10) or more cancels a channel. Cancelling or interrupting refunds half the remaining cooldown, shown in the action bar.
- **Control limits.** Sustained Slowness from gems and weapons is capped at III and Weakness at I. Roots last at most 1 s and grant **Tempered** for the root plus `controlImmunitySeconds` (6): a visible status that blocks further roots and freezes.
- **Cooldowns.** Effective cooldown = base x 0.8 if enhanced x `cooldownMultiplier`, never below half the base.
- **Terrain.** Every block change goes through `GemTerrain`: it needs `mobGriefing`, obeys `terrainDamageMode` (OFF, NATURAL_ONLY by default, or FULL), skips block entities and unbreakable blocks, posts `GemProtectionCheckEvent` per chunk, counts against `maxBlocksPerActivation` (6,000), and applies at most `maxBlocksPerTick` (1,500) per tick. Fire respects `doFireTick`. NATURAL_ONLY limits breaking to the `hypercrown:gem_natural_terrain` block tag.
- **Procs.** A proc needs a direct, damaging, full-charge (attack strength 0.9 or more) melee hit. One swing triggers at most `maxProcsPerSwing` (2) gem-sourced procs; a proc's own damage never procs again. Sockets fire from the main-hand weapon and the worn Hypercrown only. Forged weapons cannot be socketed.

### Gems

| Gem | Activation | Effect | Cooldown / charges | Counterplay |
| --- | --- | --- | --- | --- |
| Celestial Sapphire | Target block within 100; confirm; 3 s channel | A star falls down the beam. 100 damage within 6 blocks, 55 within 15, 20 out to 30; a shockwave (the Starcaster's, without impact frames) throws everything out to 45, and hurts for up to 16 beyond 30; 10-block crater; fire within 12 | 360 s / 10 | Ring and warning; leave the core; interrupt the caster |
| Apocalyptic Ruby | Target block within 100; confirm; 7 s channel | 180 within 12, 90 within 30, 30 out to 50; Wither I 15 s, Slowness II 10 s; 18-block glass crater | 900 s / 5 | Dimension-wide warning; outer rings survivable; milk clears Wither |
| Void Emerald | 1 s wind-up (aim locks) | A horizontal crescent rift (up to 12 wide, 3.5 tall, with sharp trailing tips) travels 50 blocks at 20 blocks/s: 120 damage on contact, pulls targets within 9 blocks, carves exactly its own shape (any block type, even in `NATURAL_ONLY` mode; block entities are never cut), and delivers swallowed blocks' drops to the caster when it closes (`voidRiftDelivery` can leave them at its end instead); stops at blocks harder than 30 (obsidian) | 240 s / 12 | Visible line; time to sidestep or duck; hard cover |
| Thunder Diamond | 1 s charge (aim locks) | Instant 100-block railgun with recoil: 70 on the line, 35 around each impact, a shock wave that shoves targets within 6 blocks, then chain lightning (40, -25% per jump, 4 jumps, 8 blocks, line of sight). Tears a tunnel of radius 3, swelling every 14 blocks, through up to 48 solid blocks, with a 5-block blast where it first hits solid ground and an 8-block blast if it stops inside it. The slug's own path passes through any block up to hardness 50; the wider damage follows `terrainDamageMode` | 90 s / 3 | Stuttering aim line; 1 s to leave the line; very thick or unbreakable cover; a lightning rod within 2 blocks absorbs the chain |
| Frost Topaz | 2 s channel, centered on the caster | 18-block, 20 s zone: Slowness I to III with exposure; vanilla freezing; surface water to Frosted Ice (melts); lava to obsidian only in FULL mode | 600 s / 20 | Leave within 6 s; any leather armor piece prevents freezing; fire thaws |
| Solar Opal | Daytime and open sky; 2 s channel | 28-block flare: 28 fire damage (double to undead), 4 s burning, 4 s blindness on players; only targets under open sky; melts ice and snow (glass only with `solarMeltsGlass`) | 600 s / 15 | Roofs, caves and trees; Fire Resistance |
| Shadow Amethyst | 3 s channel, centered on the caster | 16-block, 15 s gravity well: pull 0.10 at the edge to 0.18 at the center; 2 magic damage per second; erodes up to 4 soft blocks per pulse | 720 s / 20 | Sprint out; Resistance applies |
| Tectonic Jade | 1 s rumble, centered on the caster | 3 waves 1 s apart out to 32 blocks: 8 damage and knockback to grounded targets; 20 fissures in natural terrain (at most 400 blocks) | 480 s / 15 | Jump, fly, ride or swim through each wave |
| Wind Sapphire | 2 s channel, centered on the caster | 14 s wandering tornado, 8-block radius: lifts foes up to 14 blocks, calm eye of 2 blocks, Slow Falling 3 s on release; caster and team gain Speed I within 10 blocks; picks up to 24 soft blocks as items | 600 s / 25 | Step into the eye; leave sideways; knockback resistance |
| Time Quartz | 1 s warning (Slowness II), centered on the caster | 24-block stasis for 6 s: frozen targets cannot act and cannot be harmed; then Slowness II 3 s and Tempered. Bosses, Wardens and Elder Guardians (`hypercrown:time_stop_immune`) are slowed instead | 900 s / single use | Leave the bubble; it buys time, not kills |

Enhanced gems (Celestial Focusing Table) deal 1.5x damage, or for zone gems (Frost, Shadow, Wind, Time) gain +25% duration or radius; all get 0.8x cooldown. A socketed enhanced gem has its own, stronger on-hit power (see below). Gem numbers live in `GemTuning` and `CatastropheGem`, and tooltips read the same constants.

### Forged weapons

Each gem forges its own kind of weapon, from the thing it grew out of. **One of each.** The Crown Forge makes each weapon once per world (`uniqueForgedWeapons`, default on): the world's record is saved in `hypercrown_forged_weapons`, the forge shows nothing for a weapon already made and says who made it, and taking one is announced to the server. A weapon destroyed outside a container (burned up, killed by the void or an explosion, or despawned) is given back automatically. `/hypercrown weapons` lists who forged what, and `/hypercrown weapons release <weapon>` gives one back, for a weapon lost some other way (deleted, or destroyed in creative). Each weapon deals its own damage type (`hypercrown:<weapon>`, plus `frostmaw_throw`), so deaths read "... was frozen solid by X's Frostmaw" and so on; the types carry the tags of the magic, freezing, fire and trident damage they replaced, so armor, knockback and immunities are unchanged. Advancements: `forge_weapon` (take any weapon from the forge), a goal for each weapon's signature use, `fire_and_forget` (a locked Event Horizon missile), and the challenge `armory` (use all ten). All carry 4,096 durability (the Helioscope, which has none, shows stored sunlight on its bar). Numbers live in `WeaponTuning`. Damage from weapon powers follows the same rules as gems: `gemDamageMultiplier`, `playerDamageFromGems`, and at most `bossDamageCapPercent` of a boss per activation. Terrain changes go through `GemTerrain`.

| Weapon | Type | Forged from | What it does | Controls |
| --- | --- | --- | --- | --- |
| Starcaster | Fishing rod | Fishing Rod + Nether Star | Reeling in calls a falling star: shells (14 damage, small craters) land around the bobber, then the star strikes and a shockwave runs outward, hurting and throwing what it reaches. Star: 70 core, 30 to 9 blocks, crater 6, shockwave 18 blocks. Comet: 110, 48 to 12 blocks, crater 8, shockwave 26. Supernova: 180, 75 to 16 blocks, crater 11, shockwave 40. They take 2, 2.5 and 3 s to arrive. Odds are 65/27/8%; each level of Luck of the Sea moves 14% from the star to the others, so Luck III gives 23/48/29%. A hooked target is followed until half a second before impact. 20 s cooldown. Reeled in on a bite it fishes instead, with no strike or cooldown, from `gameplay/starcaster_fishing`: about a third vanilla fishing, the rest celestial and rare things up to a Nether Star. It takes Lure. | Use: cast. Use: reel in. |
| Apocalypse Blade | Greatsword, 26 / 0.8, +1.5 reach | Netherite Sword + Wither Skeleton Skull | Full swings throw a 7-block arc of flame (12 damage, ignite). Full-charge hits explode (10 damage in 3.5 blocks) and break shields. Meltdown: a small nuclear blast (60 core, 28 to 14 blocks, crater 7, Wither), 40 s cooldown; hurts the wielder at `casterDamageMultiplier`. | Hold use 1.5 s, release. |
| Void Reaper | Scythe, 22 / 1.0, +2 reach | Netherite Hoe + Eye of Ender | Sharpened for 15 s (30 s cooldown after that), it takes a void form: each full swing cuts a rift 24 blocks long at 4.5 blocks per tick (16 damage, slight pull), with no terrain damage. Using it while sharpened moves you to the last rift while it is flying or for 0.7 s after it stops, and stops it there (1.5 s cooldown). | Use: sharpen, then step to a rift. Attack: slash. |
| Diamondback | Railgun | Crossbow + Lightning Rod | Stage I, tap: 1 diamond, 16 damage, no terrain. Stage II, 1.25 s: 4 diamonds, 34, small tunnel. Stage III, 2.75 s: 10 diamonds, 60, wide tunnel with blasts and chain lightning. Stage IV, 4.5 s: 20 diamonds, 110, the Thunder Diamond's full terrain damage. The stage is capped by diamonds carried. Fire-control HUD while in hand. | Hold use: scope. Hold attack: charge. Release: fire. |
| Frostmaw | Trident, 14 / 1.1 | Trident + Blue Ice | Takes all trident enchantments. A full-charge throw (1.2 s, +6 damage) freezes the target for 2.5 s inside a hollow shell of Flash Ice, then leaves it Tempered; bosses and Tempered targets are only slowed. Riptide needs no water, and rain makes it 1.6x stronger and longer. A downward riptide into the ground in rain or snow raises a 13-block ring of ice shards (16 damage, freeze). | Hold use, release: throw. Sneak on release: riptide. |
| Helioscope | Spyglass | Spyglass + Blaze Rod | Stores 10 s of sunlight, refilling under open daytime sky. Fires a 96-block ray at what you look at: 3 to 9 damage every 0.2 s as it focuses, x1.5 with the sun on you. Heats blocks away (sand becomes glass) and ignites what burns. | Hold use. |
| Event Horizon | Missile launcher | Crossbow + Echo Shard | Costs an Ender Pearl. Fired without a lock, the missile steers for whatever you look at while the launcher is in hand. Hold the sight on a creature or spot for 1.25 s (up to 200 blocks) to lock: the missile then hunts it fire-and-forget, flying high over a target more than 24 blocks away and diving on it. The missile opens a black hole for 7 s: pulls entities, items and projectiles within 16 blocks (rockets strapped to creatures burn out, gliding ends, and motion away from the hole is cancelled, so nothing can fly out), tears at what crosses the horizon (7 damage every 0.4 s), eats outward through up to 3,500 soft blocks within 13, then collapses in a blast (34 damage in 10 blocks) and spits out what it took. 12 s cooldown. | Tap use: fire. Hold use: sight and lock; release: fire. | A player the Event Horizon locks onto is warned: a slow beep and a message while the seeker holds them, then, once a missile is in flight, beeps that come faster and higher as it closes (`MissileWarning`), heard by that player alone. The missile detonates with its own explosion sound before the hole opens.
| Tectonic Breaker | War hammer, 14 / 0.6 | Mace + Lodestone | Takes all mace enchantments. Smash damage is 1.75x a mace's, and quakes around the target, growing with the fall (up to 44 damage in 11 blocks; a fall of 8+ also craters). Slam any surface in reach (5 blocks, 9 when aimed down) to launch up and back from the blow, with the fall back to the same height forgiven; sneak to slam without launching. 1.5 s cooldown. | Use on a surface. |
| Gale Dancer | War fan, 10 / 2.4 | Netherite Sword + Breeze Rod | Gust: a 12-block cone flings foes (4 damage; 14 more if they hit a wall) and turns projectiles back as yours. Three air steps per landing. Fall damage x0.25 while in hand. | Use on the ground: gust. In air or sneaking: air step. |
| The Last Hour | Halberd, 20 / 1.0, +1.5 reach | Netherite Axe + Totem of Undying | Each full-charge hit lands again 1 s later, with a clock over the target sweeping once around in that second. Blows on a target in Time Stop are banked at double and land when time resumes. Time Collapse: at the aimed point up to 32 blocks away, an 11-block sphere holds for 2 s, then everything in it takes 45 to 90 damage, armor loses 15% durability, blocks vanish, and the shell rots to gravel. 60 s cooldown. | Hold use 2 s, release. |

Impact frames (a flash of stark ink and its negative, about 110 ms) mark the biggest blows: the Starcaster's lance, Meltdown, Stage IV, a black hole's collapse, a smash from 16+ blocks, and Time Collapse. They fire only within 64 blocks and at most once a second, and turn off with `impactFrames`, `screenEffects` or a `flashIntensity` below 0.5.

Models come from `tools/texgen/weapon_models.py`, which writes each weapon's elements, palette texture and display transforms.

### Socketed gem powers

Any weapon with Gem Socket, or the Hypercrown, can hold a gem. Plain gems have the powers in their tooltips. An enhanced gem has a stronger power, built from stacks or marks:

| Enhanced gem | On full-charge hits | Cooldown |
| --- | --- | --- |
| Celestial Sapphire | First hit marks (Glowing 6 s); a later hit on the marked target detonates 8 damage in 4 blocks | 2.5 s |
| Apocalyptic Ruby | Ignite 6 s and stack Scorch; at 3 stacks a 10-damage blast in 4 blocks; breaks shields | 3.5 s |
| Void Emerald | Heals 12% of damage dealt (max 4); pulls foes within 6 blocks toward the target | 2 s |
| Thunder Diamond | Static stacks; at 3, chain lightning (10 damage, 4 targets, 7 blocks, line of sight) | 3 s |
| Frost Topaz | 3 freeze damage and a growing chill; at 3 Rime stacks a 1 s root (then Tempered) | 1.5 s |
| Solar Opal | Ignite 5 s, 8 damage in 3.5 blocks (10 in daylight under open sky), Branded 5 s (healing halved) | 2 s |
| Shadow Amethyst | Weakness I 6 s and a 2 HP heal from players and hostile mobs; from behind, +6 damage and 3 s blindness | 3 s |
| Tectonic Jade | A 5-block fault line ahead (8 damage, +30% to blocking targets); breaks shields | 2.5 s |
| Wind Sapphire | Sprinting hits launch the target and give Speed I 3 s; +15% damage to airborne targets | 2 s |
| Time Quartz | Slowness III 3 s and resets a player target's attack charge; once per target every 6 s | 3 s |

Proc damage to players is scaled by 0.75 (chain lightning uses the gem player multiplier instead).

### Acquisition

Natural deepslate from Y -60 to -40 rolls 1 in 10,000 per block for the nine ordinary gems combined, and 1 in 200,000 for Time Quartz. Deepslate-family blocks that players place in that layer are tracked per chunk and never roll (`deepslateNaturalOnly`); blocks moved by pistons lose that mark. Each gem type can drop from deepslate at most `deepslateWorldCapPerGem` (3) times per world; structure loot is not capped. Time Quartz structure chances are half of their old values.

### Crater shape

Celestial Sapphire and Apocalyptic Ruby craters follow `CraterProfile`, a deterministic shape built from the activation's seed: a sharp central basin about twice the old depth, an uneven bowl, a jagged rim whose radius varies with angle between 78% and 100% of the crater radius, and five to eight radial fractures that run from the bowl out to that radius (craters under 6 blocks have none). The bowl is scaled so the crater can never remove more blocks than the previous uniform radial profile of the same radius and depth. The radii are unchanged: Sapphire 10 (depth 3) and Ruby 18 (depth 6), both capped by `maxCraterSize`. The Ruby still lines its bowl with black stained glass (fractures beyond the rim are left as open cuts).

Every crater block goes through `GemTerrain` exactly like other gem edits. Columns are carved from the center outward, so if `maxBlocksPerActivation` runs out the crater stops growing at its edge rather than becoming lopsided. The surface search scans at most 12 blocks below the impact and skips unloaded chunks. The raised rim and ejecta are visual only (shader geometry), so no blocks are ever placed outside the carved area.

### Visual rendering

Gem visuals are drawn on the client with Hypercrown's own shaders; the server sends no particles for gem channels, activations, zones, warning rings, socket or weapon procs, or held gems.

- **Server events.** `GemVisuals` sends a compact `GemVisualPayload` to players in the effect's dimension within its viewing range (effect radius + 128 blocks, 48 to 320): instance id, kind (channel, ring, burst, zone, arc or proc), gem, dimension, anchor point and vector, sizes, duration, start game tick, seed and up to 96 small numbers (chain points, fissure segments, crater depth). Effects longer than 2 seconds are re-announced every second for late viewers; clients ignore repeats. Moving effects (the tornado) send position updates every 5 ticks; cancelled channels and ended zones send an end message. Clients compute each effect's age from the start tick, so every viewer sees the same phase, and nothing a client draws affects gameplay.
- **Client rendering.** `client/fx` draws world-space geometry (rings, shock fronts, domes, beams, lightning, funnels, crater rims, ember streaks) right after particles, into the particles target, so effects compose with Fabulous graphics and are depth-tested against the world without writing depth. Four core shaders (`shaders/core/gem_band`, `gem_arc`, `gem_disc`, `gem_smoke`, sharing `gem_fx.vsh`) turn effect-local UVs into procedural glow, electricity, radial cores and billowing smoke. A small post chain (`shaders/post/gem_accent.json`) adds only brief screen accents (impact flash, heat shimmer, Time Quartz desaturation for viewers inside the bubble) after the level and before the hand and HUD, so the HUD is never tinted; the flash is capped at 60%.
- **Distinct treatments.** Sapphire: a descending column during the channel, then a brilliant orbital lance, three sharp expanding rings, a short white flash and an electric afterglow with crackling arcs and a glowing jagged rim. Ruby: a dark swelling core during the fuse, then a shock dome and ground front, a layered hot core, a rising mushroom plume with a glowing underside, ballistic ember streaks, heat shimmer and a scorched glass rim that lingers about a minute. Void: the cut draws itself, then leaves a smoky violet tear. Thunder: a crackling aim line, a railgun core wrapped in a helix, and chain lightning (rods show the absorbed strike). Frost: an engraved frost face, a pale dome and drifting snow ring. Solar: a sun disc that grows overhead, then an expanding flare sphere and light shafts. Shadow: an accretion disc of inward-spinning rings around a black core. Tectonic: three expanding ground fronts with dust and glowing fissure lines from the server's actual cuts. Wind: a layered smoke-and-streak funnel that follows the tornado. Time: a bubble with a clock face and moving hands. Every channel also shows its warning ring at the gameplay radius.
- **Player settings** (`config/hypercrown-client.toml`, also under Mods → Hypercrown → Config): `shaderEffects` (turn gem visuals off), `screenEffects` (turn screen accents off), `flashIntensity` (0 to 1; scales screen flashes and bright in-world cores), `cameraShake` (0 to 1), `effectBrightness`, and `quality` (LOW, MEDIUM, HIGH geometry detail). Geometry per effect is capped, and effects fade beyond about 180 blocks.
- **Developer Workshop.** The `gem_*` visual profiles now control the shader effects: `enabled`, intensity (`density`, 0 to 2) and tint (`red/green/blue`). Sizes and timing follow gameplay. Particle layers saved in older workspaces for gem profiles are ignored; crown profiles still tune particles.
- **Failure handling.** If a gem shader fails to load, that family draws nothing and a warning is logged; if the post chain fails, screen accents turn off; if rendering throws, gem visuals turn off for the session. None of this touches gameplay or terrain, and there is no particle fallback.

### Textures and crafting screens

All item icons are 32x32 and share one palette, a one-pixel hue-tinted outline and upper-left lighting. They are generated by `tools/texgen/generate.py` (Python 3 with Pillow and NumPy); edit the generator rather than the PNGs so the set stays consistent. Gems use one faceting rule with a distinct cut each; enhanced gems sit in the shared gold crown setting; every forged weapon has the same netherite grip and gold crown guard holding its gem, with its own head shape. The Hypercrown keeps its 3D model in hand and on the ground and shows the flat icon in inventories (`neoforge:separate_transforms`). The Celestial Focusing Table block has its own 16x16 faces.

The Crown Forge and Celestial Focusing Table screens are 176x180 textured panels (`textures/gui/`, drawn by the same generator) with vanilla inventory placement. The forge shows ghost icons and tooltips for empty inputs and a status line (hint, ready recipe, invalid combination). Taking a forged weapon plays a 1.3 s client-only animation and sounds (inputs converge, three hammer strikes, the output flares); the focusing table plays a shorter one-strike version. The craft completes instantly on the server either way; the flash follows the client `flashIntensity` setting.

### Not yet verified in play

These need multiplayer and in-game testing: escape distances inside each warning window, the Shadow rift's pull against client movement, tornado lift with client prediction, Mace smashes on Gale Dancer launches, and how the Enhanced Time Quartz socket's server-side attack-charge reset looks on the victim's client. The gem shaders have been compiled only by review (no GLSL compiler was available), so the first in-game load must be checked for shader errors in the log, along with the look and readability of all ten effects at common distances, on both Fast and Fabulous graphics, and with shader packs such as Iris installed. Tectonic fissure glows and crater rims are drawn at the impact height, so on steep terrain they can float slightly above or sink below the actual cut. The new item icons, GUI panels and forging animation have been checked as image previews only, not in game.

## Balance test plan

No automated combat simulation or multiplayer balance run is included. Before production, test the same armor/enchantment tier and record time-to-kill, total damage absorbed, cooldown use, and escape success in repeated fights:

1. Melee specialist: Hyperbreak primed versus shield use, strafing, and a baited Guard.
2. Ranged specialist: bow/crossbow/trident pressure, blocked sightlines, projectile attribution, and Hyperstep escape potential.
3. Mobility specialist: repeated pursuits on open ground and uneven terrain; verify no fall protection or collision bypass.
4. Defensive specialist: high-quality armor, shield, Resistance effects, and the maximum Hyperbreak bonus.
5. Coordinated team: simultaneous hits against the six-damage Guard pool and focus fire during cooldowns.
6. Modded equipment: rapid-hit, area-damage, attributed projectiles, unusually large damage values, and external attribute modifiers; confirm explosions do not trigger Hyperbreak or Momentum.
7. Exploit checks: swap helmets, die, relog, change dimensions, restart, duplicate a command-created crown, copy a forged crown's full components, and attempt simultaneous transfers.

Tune only upward cooldowns or downward caps if fights show the crown deciding engagements too often. If it rarely changes outcomes, first shorten downtime cautiously rather than adding permanent damage, health, or immunity.
