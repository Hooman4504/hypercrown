# Changelog

Hypercrown's versions, newest first. The version is set by `mod_version` in `gradle.properties` and ends up in
the jar's name (`build/libs/hypercrown-<version>.jar`) and in the game's mod list.

Numbering: `0.x` while the mod is still being built; `1.0.0` when it goes on the server for real. After that, the
middle number goes up for new features and the last one for fixes only.

Versions 0.2.0 to 0.8.0 were filled in afterwards by comparing the builds saved in Downloads
(`hypercrown-2.0-SNAPSHOT.jar` to `hypercrown-8.0-SNAPSHOT.jar`, plus `hypercrown-v6.7.jar`); inside, every one of
them still called itself `1.0-SNAPSHOT`. The dates are when each jar was built.

## 0.10.0 (2026-11-25)

Three movesets finished (the Celestial Sapphire's, the Void Emerald's and the Shadow Amethyst's), and the crown's
progression.

- **Guiding Light** (Celestial Sapphire, move 2): for 15 seconds every swing finds its mark. A swing that would miss hits
  the creature nearest your crosshair in front of you, in sight and within 4.5 blocks (your reach while it lasts); arrows,
  bolts and tridents you shoot curve onto the creature nearest your crosshair, up to 64 blocks off. Still a normal hit:
  shields block it, and it never reaches through walls. Only you see a ring of light on your next mark. Ten minutes'
  cooldown.
- **Crown Upgraders I, II and III** unlock each crown gem's second, third and fourth move in turn. Each is crafted from
  the tier below and dearer materials (I: a Gold Block, Diamonds and Amethyst Shards; II: Netherite, Diamond Blocks and
  Echo Shards; III: a Nether Star, Netherite and Diamond Blocks). Unlocks belong to the crown. Existing crowns start
  with only their first moves; `/hypercrown moves unlock|lock` for operators, and `crownProgression` turns it off.
- **A passive limit**: only 4 of the crown's passives work at once (`crownPassiveLimit`), the first ones in its order
  until you choose; not changeable mid-fight. The crown's tooltip strikes through the ones that are off.
- **Item icons at 16x16**: every flat item icon is redrawn at Minecraft's own size (they were 32x32), so the gems,
  artifacts and the rest sit beside vanilla items at the same pixel size. Small details were redrawn pixel by pixel.
- **Permafrost Bow** (Frost Topaz, move 1, Z by default) replaces Permafrost, which froze everything around you for 20 with
  no warning. It makes a bow of ice in your hand with 4 arrows, for 15 seconds. Draw and let go: a shot (one arrow, 9
  damage, full in half a second); hold 1.5 seconds for a heavy shot of two arrows (17), or 4 seconds with all four left
  for a great shot of all four (32), each faster than the last. The arrows fly very fast with little drop, slow what they
  hit, knock anyone gliding on an elytra out of the air for 3 seconds, and put out fires within 6 blocks where they land.
  The bow is one jagged shard of the same ice as the Frost Topaz's, and as it charges shards build from its tips in
  toward the grip, with big crystals bursting from the tips and grip when the great shot is ready. The great shot fires
  with recoil, a flash and a tunnel of frost rings, shoving what is in front of the bow, and lands in a frost blast that
  throws everything within 5 blocks outward, slows it and hurts it a little, with rings and a burst of ice. It shares your hand with
  Glaciate's hammer and spear (making one ends the other). 20-second cooldown, from when the bow is gone.
- **3D ice weapons with shader packs**: Glaciate's weapons and the Permafrost Bow now show as ice under a shader pack too,
  drawn over the pack's picture like the rest of the Frost Topaz's ice. A client setting turns it off (Mods → Hypercrown →
  3D Ice Weapons with Shader Packs), which brings back their flat icons there.
- **Whiteout** (Frost Topaz, move 4, V by default, an ultimate): a blizzard rises about you and moves with you, 48 blocks
  out, for 30 seconds. It hurts no one, but inside it everyone except you and your team sees almost nothing but white:
  the world washed out to its outlines, white fog, snow driving across their eyes and the wind howling. You see
  through it, and other players stay in colour in the white. It buries the ground in snow and freezes water, and great
  icicles form in it and fall near your foes, each blasting a crater or building up into a spire of ice and throwing what
  is near out. As it ends, everyone still in it
  freezes in place for a moment. What it does to the land stays. 6-hour cooldown, in real time.
- **Frost vapour**: the Frost Topaz's ice gives off cold air, white mist that sinks and creeps along the ground from the
  slam's spikes, the great shot's crown and breaking ice, and a thin wisp off ice weapons others hold.
- **Zero Hook's chain snaps** when it pulls you hard against something you're caught on, so you no longer get stuck
  on blocks: after about a third of a second without getting anywhere, the chain breaks and lets you go.
- **Zero Hook's chain whips** like REAP's: it lashes as it flies out and as a miss comes back, and snaps taut when it
  catches.
- **Zero Hook has two throws**, each with its own cooldown, so you can pull yourself up and slam straight back down. The
  HUD shows how many are ready.
- **Faster ice**: the Frost Topaz's ice costs much less to draw. Ice is written and sorted with code of its own, standing ice
  is built once, ice off screen isn't drawn, and the gem effects are drawn in one batch per kind; a big Zero Hook slam's
  worst frames went from about 6 ms of the game's time (9 as its ice broke) to 2 or 3. The slam's ice breaks into fewer
  pieces that fade a little sooner.
- **Glaciate** (Frost Topaz, move 3, C by default): makes an ice hammer, spear or shield (the one you made last; press
  again while it's unused to change it, for free). The hammer and spear go in your hand, the shield in your off hand, and
  whatever was there is given back when the ice is gone. The hammer hits for 6 plus a mace's falling bonus (up to 24
  more), and every hit (or a slam, right-click) sets off a 5-block shockwave of ice spikes: 6 damage, thrown up,
  Slowness II. The spear reaches 5 blocks and hits for 7, more the faster you move at what it hits (up to 25); hold
  right-click to hold it out like a lance (no slowdown, sprinting allowed) and it strikes whatever you charge into. The
  shield, carried on the outside of your arm, takes the next blow from any side without being raised (not falls, fire or
  poison). Each is used once; unused, it melts after 30 seconds. 12-second cooldown, from when the ice is gone. All
  three are made of the same clear, faceted ice as the Frost Topaz's spikes, bending the world behind them and catching
  the sun, in your hand and held by others (the hammer a war hammer with flat striking plates; the spear long, and held far
  out when you hold it out); in your inventory they keep their flat icons.
- **Fixed**: the starter gem's chat message and the gem HUD and tooltips named the old gem keys; they now name Move 1
  and Move 4.
- **Zero Hook** (Frost Topaz, move 2): a hook of ice on a chain of ice, thrown where you look (32 blocks). A creature it
  catches takes 8 damage and is hauled in to you (a boss, Warden or Elder Guardian is too heavy: you are pulled to it).
  Terrain: a tap pulls you in fast and lets go just short, keeping your speed; held as it catches terrain above you, you
  swing from the chain until you let go of the key (up to 8 seconds). Not under the escape lock; no fall damage while the
  chain holds you, and a pull starts from the speed you already had instead of stopping you first. From up high (2+
  blocks), hook the ground straight below to dive all the way down to it; sneak (when you throw it or on the way down)
  and you slam: rings of ice spikes burst out where you land, pointing outward from you, 8 blocks around from a short drop up to 14 from 24 blocks
  or more, dealing 12 damage near the middle down to 5 at the edge, throwing what they hit up and slowing it
  (Slowness II, 4 s). The ice starts small where you land and grows toward the edge, the bigger the further you fell
  (taller than you from 24 blocks up). The wave runs out fast (8 blocks in under a third of a second) and its ice
  bursts up in a tick or two; a big slam is much lighter to draw than before. The hook and the slam each have a 5-second cooldown (a slam gives the hook's
  back); a hook that catches nothing, or the ground at your feet, only 1 second.
- **Four move keys for everything** (Z, X, C, V by default, under Controls → Hypercrown as Move 1 to 4): the
  Hypercrown's moves, the Crown of Tactics' four (Hyperstep, Hyperbreak, Crown Guard, Tactical Awareness, in that
  order) and an offhand gem's ability (Move 1) and ultimate (Move 4) all use them, instead of ten keys of their own.
  With a gem in the offhand under a Crown of Tactics, the gem has Moves 1 and 4 and the crown keeps 2 and 3. A game
  that has played an older version keeps its saved Move keys (V, H, G, J) until they are reset in Controls.
- **Ice, ready for the Frost Topaz's moves**: ice shards are drawn as real faceted crystal: clear, with the world
  behind bent and cooled through them, mirror-bright at glancing angles, glinting in the sun (and the moon), sharp
  edges, and frosted white toward the base. Clusters of spikes grow out of the ground and shatter into tumbling pieces,
  with their own crack and shatter sounds. No move uses them yet.
- **Shooting Star sounds like flight**: a rush of wind with a faint glitter of starlight follows a shooting star while
  they fly, louder and higher the faster they go (heard 48 blocks off, and in Flashback replays, since it comes with the
  glow). It was silent between the launch and the landing.
- **A mace smashes during Shooting Star**: a dive counts as the fall (what you have dropped since you last climbed or
  flew level), so a mace or the Tectonic Breaker smashes mid-flight as hard as a fall that far would, with no cap. The
  smash stops your drop, as it stops a fall, and the flight goes on. Flying level, it doesn't smash.
- **Safe while choosing a starter gem**: a new player can't be hurt and mobs leave them alone while the gem choice is
  open. It ends when they take their gem, close the screen, walk off or attack; reopening it mid-fight gives none.
- **The pocket dimension under shader packs**: packs drew it with their overworld program, so it had a night sky with
  stars (Eclipse, for one). With Iris it is now drawn as the End: the pack's dark void.
- **Titles fit the screen**: a title too wide for it, such as Hyperwarp's "NAME HAS ARRIVED" for a long name, is drawn
  smaller instead of running off both sides (any title, Hypercrown's or not).
- **The Chaos Dice glitches**: its icon is animated. Every couple of seconds it tears sideways, splits into magenta and
  cyan, crackles with static and flashes other numbers on its faces for a few ticks. It moves with Sodium too (which
  otherwise leaves animated item icons on their first frame).
- **Crown Powers**: a screen (a button in the Crown Atelier, using an upgrader, or its own key) with each gem's moves,
  unlocked or not, and its passives to turn on or off. Locked moves show a padlock on the gem bar.
- **Pocket Dimension** (Void Emerald, move 3): G opens a 30-second gateway to your own pocket dimension, a 256 × 256
  floor with a black sky, glowing edges and tears in space. Anyone can follow you in; a way out near the middle takes
  each back to where they came in.
- **Shooting Star** (Celestial Sapphire, move 3): 5 minutes of elytra-like flight without an elytra. Sprint is the
  throttle, up to 3.5× elytra speed; breaking the sound barrier booms; crashing at speed leaves a crater and a shockwave.
- The crown contest and Soul Shards name the pocket dimension properly.
- Shooting Star lasts a minute, not five (`tuning.shootingStar.flightSeconds`).
- REAP: a miss now spends a shorter cooldown (60 s) and lashes a chain out at nothing. Its portals are pure black with
  jagged dark edges and open on the ground when there is ground below; its chains are real chain links, and far more
  of them pour out and pile up in the air before being yanked taut.
- `/hypercrown cooldowns clear|off|on [players]` (operators): end every cooldown, or turn cooldowns (and the escape
  lock) off for testing.
- `/cam`: a filming camera on the client: smooth paths through points you set, an orbit, a chase camera, field of view
  and HUD control, and saved paths.
- Shooting Star: the glow is a comet (a teardrop drawn out behind you, longer the faster you go) instead of a sphere,
  and its trail no longer shows in front of you. Diving into the ground at speed is a crash too, with craters and
  shockwaves; crashes and the sound barrier flash an impact frame.
- REAP: the chain visibly pours out of each portal; the arm and head portals open 3 to 4 blocks out so the chains don't
  cover the target; the reel starts slowly and speeds up until the snap.
- Shadow Summon: only summoning starts the cooldown, so you can store things while it runs. After each store or
  summon the action bar says what comes out next, and the Shadow Amethyst's move card shows it too.
- **Black Hole redesigned:** it no longer eats blocks or explodes on its own. Held for up to 15 s, it grows from half a
  player's height across to a player's height, and its pull from 6 to 40 blocks, pulling players 1.5× as hard as mobs.
  A player who falls into it collapses it: 2 damage per second it was held to everything within 3 blocks except you.
  Mobs that reach it are torn at instead. Released, or when its time is up, it closes quietly.
- **The crown's map**: the ultimates pick their target on a map of what your game has seen of the world, remembered on
  your computer (`hypercrown_map` in the game folder). Click a place or type its coordinates; drag, zoom, and
  right-click to mark. It shows you, your spawn, where you last died and your marks, never anyone else.
- **Hyperwarp** (Void Emerald, move 4, an ultimate): warp to anywhere on the map within 10,000 blocks of the middle of
  the world. Space cracks around you (and across your screen) for 3 seconds, then shatters, and you land on the nearest
  safe ground. Everyone within 256 blocks is told "[NAME] HAS ARRIVED". Not under the escape lock; a fight or the key
  again calls it off for free. An hour's cooldown.
- **True Orbital** (Celestial Sapphire, move 4, an ultimate): a laser from orbit on anywhere in the Overworld. A second
  after you pick the spot it bores down to deepslate, hitting everything in the beam for 72 (just enough to kill a
  player in full Protection IV netherite), leaving a crater, molten walls and lava, with blocks flung out and a
  shockwave. Six hours' cooldown.
- Hyperwarp: a height typed in open air now lands you there (you float down) instead of saying there's nowhere safe.
  A long warp (256+ blocks) arriving high in open air is a grand one: 5 seconds of cracking, space cracking in the sky
  at the far end with loud cracking heard far around, then the sky shatters and you come out of a hole into the End
  with jagged glass edges.
- The ultimates' cooldowns count in real time, so time the server is off counts too. Cooldowns over an hour show as
  hours, minutes and seconds.
- Replays (Flashback, or a ReplayMod port such as ReForgedPlay) no longer open Hypercrown's screens over the footage.
  The screens the server opens (the starter gem's awakening, the crown's map, the ban board, the crown's intro) used
  to come back as the recorded packets played and stay until something else replaced them.

## 0.9.0 (2026-11-24)

The first build to carry its own version number.

- **Shadowstalk** (Shadow Amethyst, move 2), with the escape lock: a wearer who was just in a fight can't slip
  away into the shadows.
- **Black Hole** (Void Emerald, move 2). Holding H no longer closes it.
- **Shadow Summon** (Shadow Amethyst, move 3): store one item, one creature and one build (up to 30 × 30 × 30)
  in the shadows and summon them back, last in, first out.
- **REAP** (Shadow Amethyst, move 4): chains from dark portals hold the target, then snap for 80% of its health
  and destroy its totems. One chain on mobs; legs, then arms and head on players. Never kills.
- A key to reorder the crown's gems (hold it with the switch key, then scroll).
- The halo fix.

## 0.8.0 (2026-11-24, saved as `hypercrown-8.0-SNAPSHOT.jar`)

- **Bans**: players vote to ban an item, or a whole mod, for a set time, from the Ban Board (its own key) or
  chat, with admin commands, a history and announcements.
- **Maker's marks**: armour, weapons, tools and anything else with durability remember who crafted them, and
  when, for good.
- **Death drops**: what you drop on death lands in one heap that fire, lava, cactus and explosions can't destroy.
  Both are explained in the manual's new Server chapter.

## 0.7.0 (2026-11-21, saved as `hypercrown-7.0-SNAPSHOT.jar`)

- **Crown moves**: four move keys (Crown Move 1 to 4) replace the old "hold Alt to change" ability keys; each
  crown gem has its own set of moves, and holding the switch key and scrolling changes the gem.
- **Crown Blades**: a ring or wings of blades, toggled by a key.
- A crown intro when the crown is first put on, aura lighting and new shaders for auras, ghosts and the intro.
- Netherite as an armour trim material.

## 0.6.0 (2026-11-21, saved as `hypercrown-6.0-SNAPSHOT.jar`)

- **Gem auras and stands**: every gem has an aura and a stand of its own (Astral Herald, Crimson Catastrophe,
  Dawn Regent, Eternal Hourglass, Hollow Crescent, Howling Zephyr, Jade Colossus, Rime Warden, Umbral Shroud,
  Voltaic Lancer), shown with the Gem Aura / Stand key.
- **Gem Reliquary**: bound gems can't go in chests, so each reliquary opens your own 27-slot vault.
- Each gem now has its own identity, so duplicates are tracked in a ledger.
- Gems held in the hand are drawn with their effects.

## 0.5.0 (2026-11-17, saved as `hypercrown-5.0-SNAPSHOT.jar`)

- **Omens**, server-wide events: The Quickening, Starfall, Coronation Hour, The Marked, Golden Hour, The Deep
  Stirs, Soul Harvest, Gravity Lapse and The King's Bequest.
- **Artifacts**, joke items with real effects: Bottled Tuesday, Chaos Dice, Crown Polish, Deed to the Moon, Gem
  Glue (Patent Pending), Grandma's Last Cookie, Mirror of Somebody Else, Pocket Thunderstorm, Rubber Chicken of
  Destiny, Suspiciously Large Magnet, The Second Opinion and The Unfair Advantage.
- **The Old King's regalia**: visor, breastplate, greaves and sabatons, which can break.
- **Soul Shards**: feel where their player is, take a heart from them, or mend a gem.

## 0.4.0 (2026-11-16, saved as `hypercrown-4.0-SNAPSHOT.jar` and again as `gubbycrown.jar`)

- **Crown gems**: catastrophe gems set into the Hypercrown give it passives and abilities, with resonance.
- **Crown Atelier** (its own key), for choosing the crown's look, including netherite and 3D models.
- A new way to make the Hypercrown: the Apex Core, from a Sculk Heart and an Abyssal Eye. The Crown Fragment and
  Unawakened Crown are gone.
- New abilities: Corona and Permafrost. "Weather" renamed to "Weather Control".
- Advancements for awakening and completing the crown.

## 0.3.5 (saved as `hypercrown-v6.7.jar`)

Saved on 2026-11-16, but what's in it comes between 0.3.0 and 0.4.0 (0.4.0 has all of it and more).

- **Gem powers**: every catastrophe gem gets an ability, an ultimate and a passive when held in the off hand
  (Overheat, Guiding Star, Ice Wall, Shadowstep, Radiant Flash, Earthen Bulwark, Arc Dash, Moment Anchor, Fold,
  Updraft), with their own keys and HUD.
- **Starter gems**: new players choose their first gem. Gems now have a quality (pristine, worn, cracked,
  dormant) and can be repaired.
- **The crown contest**: the Crown Pedestal, holding the crown, the ward, seasons and the dragon egg tracker, plus
  the Champion's Circlet for the winner.
- Respects land claims from FTB Chunks and Open Parties and Claims.
- A rebuilt manual, with a key to open the page for the item held or hovered.

## 0.3.0 (2026-11-03, saved as `hypercrown-3.0-SNAPSHOT.jar`)

- The Void Reaper gets its sharpened form, a swing animation and sounds for its swing, blink and rift.
- The Starcaster gets a star shockwave, sounds and its own fishing loot (stars, comets and a supernova).

## 0.2.0 (2026-11-01, saved as `hypercrown-2.0-SNAPSHOT.jar`)

The oldest saved build.

- Ten catastrophe gems and their enhanced forms, plus the smaller gems (Bulwark, Edge, Gravity, Strider).
- The Hypercrown and the Crown of Tactics, with abilities including Blink, Anchor, Energy Beam, Weather, Flight,
  Phase Dash, Chain Lightning, Time Snare, Crown Nova and Instant Kill.
- The Crown Forge and Celestial Focusing Table, and eleven forged weapons: Apocalypse Blade, Diamondback, Event
  Horizon, Frostmaw, Gale Dancer, Helioscope, The Last Hour, Starcaster, Tectonic Breaker, Void Reaper and the
  Singularity Missile.
- The Crown Field Manual, JEI pages and the developer tool.

## Before 0.2.0

No build was saved. See the git history (from 2026-10-23).
