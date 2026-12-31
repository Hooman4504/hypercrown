# Changelog

Hypercrown's versions, newest first. The version is set by `mod_version` in `gradle.properties` and ends up in
the jar's name (`build/libs/hypercrown-<version>.jar`) and in the game's mod list.

Numbering: `0.x` while the mod is still being built; `1.0.0` when it goes on the server for real. After that, the
middle number goes up for new features and the last one for fixes only.

Versions 0.2.0 to 0.8.0 were filled in afterwards by comparing the builds saved in Downloads
(`hypercrown-2.0-SNAPSHOT.jar` to `hypercrown-8.0-SNAPSHOT.jar`, plus `hypercrown-v6.7.jar`); inside, every one of
them still called itself `1.0-SNAPSHOT`. The dates are when each jar was built.

## Unreleased

- **A mace smash can't kill a fully armored player from full health.** With all four pieces on (a crown counts as the helmet,
  an elytra doesn't count as a chestplate), one smash takes at most 80% of your full health, absorption hearts first.
  `maceSmashCap` sets the share; 1 turns the limit off.
- **Breach only counts on a mace smash** (a fall of more than 1.5 blocks). Swapping from a sword to a Breach mace on the
  tick you hit did over double a sword's damage to full netherite on every hit, and skipped the Breach Mace's cooldown.
  Swaps still work, axe swaps on shields too. `breachOnlyOnSmash = false` brings the old way back.
- **Gems are held by their left side**, edge forward and centred in the fist, instead of lying flat. In first person
  they are held as before, a third smaller.
- **Messages to you alone now appear in one place**, above the hotbar. Each comes in with a click and moves the ones before it
  up instead of covering them; a cooldown or countdown just changes its number. Several that used to be in chat are there
  now: questline steps, gems returning or losing quality, artifacts, soul shards, trades. Chat keeps announcements, lists
  and anything you can click. `clickVolume` in the client settings turns the click down or off.
- **Fixed: a world from an older version could kick everyone who joined** with "Invalid player data". The Developer
  Workshop's saved copy in the world still listed Crown Nova, which Backblast replaced, and the mod refused to read it.
  Moves that no longer exist are now dropped from it when it loads.
- **The Thunder Diamond has all four moves.**
  - **Lightning Rush** (Z) replaces Chain Lightning: dash 12 blocks where you look as a bolt of lightning, up to three
    times within 4 s. Whoever you pass through takes 8, and lightning leaps from them to up to three others for 5. It
    needs no target. 15 s cooldown.
  - **Speedblitz** (C): for 12 s, every hit in a row on the same target brings out afterimages of you, one more each
    time up to five, that strike it with your weapon. The sixth hit is the speedblitz: you vanish, six afterimages zap
    across the target again and again, and a last blow launches it as you come out behind it. Nothing can hurt you
    during it. If they hit you back, you hit someone else, or 3 s pass without a hit, the move ends. 40 s cooldown.
  - **Overdrive** (V), an ultimate: for 12 s everyone else within 20 blocks is 35% slower and their shots fly at half
    speed, while you move and attack faster, eat, draw and reload twice as fast, and leave afterimages behind you.
    Press V again before it ends to put it all into one overcharged shot: you slow to a stop, even in the air, the
    area shrinks into you, and a cannon that turns only slowly toward where you look fires for 40. Don't press it and
    it simply ends. 6 h cooldown.
- **Fixed: ATOMIC could get its wearer kicked for flying** on servers that don't allow flight.
- **Star Wheel** (the Celestial Sapphire's new first move): throws a solid, spinning four-pointed star of energy flat,
  two blocks across with hollow curved sides and curved edges running in from its points, 20 blocks straight out where you look and straight back. What it meets, a
  creature or a wall, it hits for 8 and bounces off, carrying on out the new way for the rest of its run before it heads
  home; each creature takes it once a throw. Press the key while it is out to open a catch window (a ring closing in
  front of your eyes): if the star reaches you before the window closes, you strike it straight back out where you look,
  like a parry, half as fast again each throw (1x, 1.5x, 2x, 2.5x) and 25% harder, up to four throws. The window is
  half a second on the first throw and two ticks shorter each throw after, since each comes back faster. Press too
  soon and the star fizzles out in your hand. When a star's run ends (caught on its last throw, fizzled, or left too
  long) it breaks up in a flash of light, its points flying apart as shards. Each strike back flashes a flat pixel star with four arrows round it in
  front of you: the two spread out and drift a little way ahead at different rates while a wave of light runs out through the
  pixels and fades. While your star is out of sight (coming back from behind you, say), a small arrow round the
  crosshair points to it with how many blocks off it is. The 10 s cooldown starts when the run ends. With Guiding Light
  on it homes on the creature the light picks out. **Used while flying as a shooting star, it is a comet** instead: it
  takes all your speed (you stop dead in the air) and fires straight where you look faster for it, never coming back,
  and bursts on the first thing it meets (or 80 blocks out) in a shockwave that hits for 10 to 22 and throws, harder
  the faster you were flying. Everyone sees and hears it. Bots throw it and time their strikes as well as their skill
  allows.
- **The Energy Beam is the Thunder Diamond's** second move now (a Crown Upgrader unlocks it), in Thunder blue with
  lightning along it. Its full charge does 25 (was 90; new config key `thunderBeamDamage`). Other players now see the
  charge too: lightning crawling in onto a point of light before the wearer's brow, with a rising crackle.
- Developer tools: a workspace save is sent compressed, so it no longer nears the packet limit as moves are added.
- **Sparring bots** (operators: `/hypercrown bot spawn [kit] [gems] [skill]`, `duel`, `remove`, `list`): practice
  opponents that move and fight like a skilled PvP player, and wear a Hypercrown and use its moves. A bot is a real
  player body played by the server, so crits, sprint resets, shields, axes, knockback and every crown move work on it,
  and from it, exactly as they do between people. It strafes, W-taps and jump-crits, blocks and disables shields,
  water-clutches long falls, eats golden apples, pops a totem, pearls in, mace-smashes off a wind charge and shoots its
  crossbow. Kits: all_round, sword, sword_noshield, swap (attribute swapping), cart (TNT carting), elytra (elytra
  macing), mace, crossbow, or a copy of your gear. Skill: easy, normal, hard or pro. It isn't online (no tab list,
  votes or crown pause), drops nothing, and its moves and carts leave the ground alone. It sticks to its sword and
  takes out its axe only against a raised shield; the swap and all_round kits hit with the sword's speed and the
  mace's Breach by swapping on the tick they hit. The cart kit lays a rail at your feet, sets a TNT cart on it and
  lights it with a flame arrow; the elytra kit rockets up, dives and smashes, its chestplate swapped on for the fall.
  It steps round cobwebs (cutting only the one it is caught in, or one that has kept it from you a while), walks
  back for its clutch water if knocked away from it, and under Slow Falling it no longer tries mace smashes.
- **Fixed**: the Tectonic Breaker could keep its wielder in the air for good by slamming again and again on the way
  down; it now lifts once each time you leave the ground (a ground slam, then one in the air), and further slams hit
  without lifting until you land. Whiteout washed other players out along with everything else for anyone running a
  shader pack; they now stay in colour under a pack too. The Solar Opal aura's sunburst now stays behind the head when
  crouching or looking up or down. Without a shader pack, Whiteout still washed other players (and sparring bots)
  white for anyone running Sodium: the screen wash wrote over the world's depth there, so the players drawn back over
  it never showed. It no longer touches the depth, and they stay in colour out to half the fog's reach, as under a
  pack, without white patches flickering over them. Guiding Light's glow at the weapon hand now follows the hand
  through a swing, instead of hanging at the hip. With Winter SMP installed, sparring bots no longer try their elytra while it locks
  elytras in a fight; and a bot whose elytra won't glide for any other reason puts its chestplate back on, and after
  two failed take-offs fights on foot for a minute instead of shedding its armour every few seconds.
- **Fight reports**: after each round with a sparring bot you get a summary in chat with a **[Report]** button (or
  `/fightreport`, or end the round early with `/hypercrown bot report`). The report shows you and the bot side by side
  (hits, damage, crits, sprint hits, charge, missed swings, combos, shields, crown moves, items, fall and blast damage),
  your health over time with every hit, crit, move and item marked, how far apart you fought, and a few plain tips on
  what went wrong and one on what went well.
- **Crafting bans**: a second kind of ban, where the thing can still be used but no one can craft it. Its result
  can't be taken from a crafting grid or made by a smithing upgrade, and only there does it get the red cross. Call a
  vote with the Ban board's new "Ban crafting" switch or `/bans propose craft ...`; operators use
  `/bans admin ban craft ...`. Crafting bans show in amber on the board, with their own announcements, bar and tooltip.
- **Fixed:** a banned item could still be put into a block that takes items (a flower pot, campfire, lectern, jukebox
  or shelf). A chest or door still opens while holding something banned.
- **Gems show their wear**: a worn, cracked or dormant gem's icon has cracks in it, deeper the worse it is.
- Another mod can close the crown to some players (`CrownContest.excludeRole`): they can't inherit or take it, or use gem
  powers. Winter SMP does, for the Honored One.
- Another mod can protect what it builds round the Forging Altar (`AltarProtection.extend`). Winter SMP does, for its ruin.
- **Fixed**: the gem auras could fail to draw on some graphics drivers (a shader variable was named `half`).
- **Winter SMP**, the server's own mod, is now built beside Hypercrown from this repository (`wintersmp/`; its own
  changelog is `wintersmp/CHANGELOG.md`). For it, other mods can add cards to the Tracker Tablet's screen, worked out
  for whoever is looking, and hold their own rituals at the Forging Altar (Winter SMP's Final Verdict is one).
- **The Tracker Tablet, reworked**: its cards are sorted into tabs (Contest, World, Relics and Team), and you choose
  what shows on its radar by pinning up to three cards (the crown and the egg to begin with). The radar now turns with
  you, reaches 256 blocks and points to anything further from its rim, with a legend of what's pinned and how far.
  Held in the offhand, the tablet shows the radar in your hand like a map.
- **Balance pass** (Winter SMP plan, stage 1), each part a server setting:
  - **Forged weapons hit like netherite** and keep one move each: Apocalypse Blade, Void Reaper and Gale Dancer
    8 damage at 1.6 (a sword); The Last Hour and Tectonic Breaker 10 at 1.0 (an axe); Frostmaw 9 at 1.1 (a trident).
    Cut: Meltdown and the fireball on hit, Time Collapse, Frostmaw's ice wave, the Tectonic Breaker's 1.75x smash,
    quake and craters, comets and supernovas (the star does half damage, no craters, 60 s cooldown), the
    Diamondback's Stages III and IV, and the black hole tearing up blocks (its blast 34 to 12, 60 s cooldown). The
    Void Reaper's rifts do half damage, the flame crescent 5, the Gale Dancer's wall slam 6, the Helioscope's ray 3
    to 7 (its flare 11 at the blast and 7 along the ray). The manual describes each as it now is. `forgedWeaponsFullPower` gives all of it back.
  - **Gems are weaker until the Nether**: until someone first goes into the Nether, gem ultimates do half damage
    (`earlyUltimateScale`) and gems, forged weapons and the crown break no blocks. The first trip in tells the
    server. `weakUntilNether` turns it off.
  - **REAP** destroys one totem (the one in hand first; `reap.totems`) and takes 40% of health (was every totem
    and 80%).
  - **One of each netherite armour piece per world** (`uniqueNetheriteArmor`): the smithing table makes one
    netherite helmet, chestplate, leggings and boots, to whoever gets there first; when it is destroyed another
    can be made. The Regalia is apart from this.
- **Forged weapons come from questlines** (`weaponQuests`): the Crown Forge no longer makes them, and no crown
  is needed. On its first start the world builds the **Forging Altar**, an old, dormant stone platform 11 blocks
  across with ten bare pillars (one per gem), on the nearest good land to 0, 0, and makes it the world's spawn.
  Nothing in it can be broken, blown up, burned, pushed or built on (ops in creative can). Drop a catastrophe gem
  near it, even one bound to you: the gem floats to the altar and spins faster and faster for a few seconds (only
  you can take it back, which cancels). Then that weapon's questline begins, its book, "Questline: <weapon>",
  appears over the altar, and the gem floats back to you. The book ticks off three steps: a journey (a Nether
  Fortress, a Stronghold, an Ancient City, Y 300...), a gathering dropped on the platform (32 Blaze Rods, 64
  Diamonds, 3 Totems of Undying...) and a deed (kill the Wither, a Warden, 20 Blazes, win a Raid...). Switching to
  another gem's questline takes two drops within 10 seconds. Then drop the gem, base weapon and catalyst (the book
  is only a guide): a minute-long ritual the server is told of, to a charging hum that rises throughout. The
  offerings rise and circle, the ten pillars wake one by one, each with its gem's ghost and a beam of its colour,
  the offerings merge, lightning strikes as the hammer is heard, and the weapon comes down to the forger while the
  book fades. The forger must stay within 24 blocks, room to fight off anyone trying to stop it (warned past 16);
  dying or going further fails it and gives the items back. The book's second page lists the three forging items,
  which aren't the gathering's. The
  manual's weapon pages and JEI list each questline. `/hypercrown altar` finds the altar; `/hypercrown altar here`
  and `/hypercrown altar place <x y z>` build it there and move spawn to it.
- **The Apocalyptic Ruby's crown moves**, all four:
  - **Backblast** (Z) replaces Crown Nova. Hold to charge, up to 1 s, and let go: a wide jet of fire behind you
    throws you where you look, about 10 blocks from a tap and about 35 at full charge. Whatever the jet catches
    takes 4 to 10 damage and is knocked away. No fall damage from the launch. Cooldown 15 s. Saved Crown Nova
    cooldowns and Hyperswap keys carry over. While it charges, a thruster ring hangs behind your back, turned
    with your look, that everyone near can see: plates lighting one by one, a spinning intake, a few embers spiralling in with trails, each trip on a new path,
    a white-hot core with flames licking back, and a flare when it's full. A ring of 16 segments round the
    crosshair fills with the charge.
  - **Third Law** (X): a narrow jet where you look, and you're thrown the other way a little faster than you were
    going. The faster you were moving, the bigger the blast: about 5 damage at a sprint, up to 36 right after a full
    Backblast or in a fast elytra dive. No fall damage from the throw. Cooldown 30 s. When you use it, the crosshair
    ring fills to how strong it was, orange to white-hot.
  - **Liftoff** (C): look at a creature or block within 48 blocks. A red mark appears on it (following a creature),
    with a red column above that fades toward the top. The blast's reach shows on the ground, lying on the blocks
    over steps and slopes: its edge, and just inside it a ring of eight framed segments that fill with light as the second runs out. Then it explodes:
    14 damage in the middle, half at 5 blocks, and everything in it thrown about 15 blocks up (bosses barely). It
    leaves a small crater, except in protected places. Cooldown 60 s.
  - **ATOMIC** (V), an ultimate, in purple instead of the ruby's red and orange. For 5 s you rise off the ground while
    everything within 32 blocks is dragged toward you, the sky turns purple and everyone within 256 blocks is warned.
    Only killing you stops it. Then a moment of silence and white, and the blast: it kills a player in full netherite
    within 16 blocks and fades out to 64, with solid cover halving it outside the middle. It leaves a glassy crater
    about 24 blocks across (except in protected places, and not before the Nether opens) and a mushroom cloud that
    stands for about a minute, with ash falling. You live, at half a heart, and for 30 s you have no crown moves and
    no healing from the crown. Cooldown 12 hours, in real time.
- **The Apocalyptic Ruby's blast**, ready for its new moves: its own explosion instead of vanilla's. An orange flash,
  a fireball that burns down to smoke, a shockwave racing out along the ground, rising smoke, sparks and a scorch mark.
  It has its own shake (a sharp jolt when the shockwave reaches you, then a short rumble) and a deeper, reworked
  explosion sound. Operators can try it with `/hypercrown fx rubyblast [small|medium|large]`. Liftoff uses it.
- **The Apocalyptic Ruby's jet**, used by Backblast and Third Law: a directional blast that shoots a cone of fire out one way
  from a point, with rings of pressure across it. Where it hits the ground or a wall, the fire splashes out along the
  surface. Try it with `/hypercrown fx rubyjet [small|medium|large] [narrow|wide]` (fired the way you look). Its smoke
  tapers to the point it fired from, where an ember glows for a moment afterwards; a wide jet (for Z) starts from a
  broad base instead.
- A **large** ruby blast leaves a small mushroom cloud: the rising heat pulls the smoke up into a rolling cap, dust is
  drawn up a stem from the ground, and it keeps climbing slowly as it thins over about 12 seconds.
- The ruby's smoke now reacts to the world: it spreads along the ground and ceilings, rolls up and over walls, and
  pours out of holes instead of passing through blocks.
- **Tracker Tablet**: the Hypercrown and Dragon Egg bars no longer show for everyone. Hold a Tracker Tablet (a compass
  and a redstone dust in seven copper ingots) in either hand to see them; the crown's holder still sees their own. Use
  it for a screen saying who holds the crown and where it and the egg roughly are. `contestBarsForEveryone` (off) puts
  the bars back for everyone.
- **Ender Bundle** (an ender pearl in eight leather): die carrying an empty one and everything you carry goes into it,
  and it's all that drops (the crown, the egg, the Regalia, soul shards and bound gems are left out as before). It never
  despawns or burns and floats above the void. Open it to take things out one by one, or press Take all: for its owner,
  everything goes back where it was, armour worn and hotbar in order. Anyone can loot it; it can be used again once
  empty. Without one, things drop as before.
- **`/trade <player>`**: swap one gem for another with another player. They accept from chat within 60 seconds; both
  pick a gem in a shared window and confirm. Both gems must be the same quality. Each is bound to its new owner.
- **Hyper Enchanted Book**, a new artifact in place of Crown Polish: use it to see three enchantments, each one level
  past its usual maximum, and pick one to turn it into that enchanted book. Don't like them? Draw three more for 5
  levels, as often as you want. At an anvil it keeps its level and is never "Too Expensive!". Crown Polishes already
  found still work, but no new ones are handed out.
- **`/deaths`**: your last three deaths, where (click to copy), what killed you and how long ago. Respawning, a line
  says where you died. Operators can use `/deaths <player>`.
- **Tracker Tablet** screen: besides the crown and the egg, cards for the omen running now, fallen stars waiting to be
  found, who has each piece of the Old King's Regalia, and which forged weapons exist, who forged them and who has them.
  The cards scroll.
- **Starter screen**: the gem now sways slowly from side to side and spins only when you switch gems; the orbiting
  squares pass in front of it on the near side; the card outlines no longer overlap at the corners; and it has its own
  ambient music (on the Music slider, the game's music paused while it's open).
- **Starter screen** redone: the gem turns as a 3D model (once round every six seconds), over a backdrop in its colour
  with a glow, slow rays and drifting sparks that shift with the mouse; the gems are cards that glow when hovered and
  slide out when picked, and each gem's moves slide in one after another.
- **Rift Cut** (Void Emerald's ultimate) no longer hits or pulls anyone behind you, and is smaller: 8 wide (was 12)
  and 36 blocks long (was 50).
- **Soul shards**: reclaiming your hearts now takes them back from whoever siphoned them, too.
- **The Second Opinion**: right-clicking it now does nothing at all.
- Scrolling lists (the manual, the starter screen) stop dead at their ends instead of going past and snapping back.
- **Hyperswap Module**: set into the Hypercrown in Crown Powers, it adds a slot to the gem bar after your gems. Its four
  keys hold whichever moves you choose in Crown Powers, from any of the crown's gems (each move once, unlocked moves
  only, and not changeable mid-fight), so you can use moves of different gems without switching. A move keeps one
  cooldown wherever you use it from, and on the slot you wear the aura of the gem whose move you used last. One per
  crown, for good; it goes with the crown. Crafted from a Nether Star, 4 Netherite Ingots, 2 Diamond Blocks and 2 Echo
  Shards. Looks like a USB drive with a gold crown and a rainbow.
- **Zero Hook**:
  - A tap at a close wall no longer sometimes swings you: a hold only counts once the key has been down a moment, and a
    ring by the crosshair fills and flashes when it does.
  - Slams need a fall of more than 5 blocks.
  - Hook the ground well below you off to the side and it takes you all the way down; sneak and slam there, and the ice
    runs on ahead of you in a cone the way you came, reaching further than the ring.
  - In a fight, terrain hooks work again as long as they take you toward a player you're fighting, not away.
  - A long pull along flat ground pulls you flat, then you slide on as on ice (sneak or jump to stop).
  - Catch a creature in the air and the ring blinks: press the key again and hold it, and the hook freezes a moment,
    then reels it in, slowly at first. Look around to swing it (the swing runs out along the chain like a whip, the
    creature following later the further out it is, and thrown further out the faster you swing; too far and the chain snaps, the ring going red as it nears that), and look down to slam it into the
    ground with a burst of ice that hurts more the further out it was (on the slam's cooldown). Let go to let it fly on.
- **The Second Opinion** now does what it says: carried, it saves you from `/kill` and the void too (it used to let both
  through). Saved from the void, you're put back on the last solid ground you stood on, or at your respawn point. It no
  longer tells the whole server, and right-clicking it no longer says anything; the totem's sound stays, now with its
  burst of particles.
- **Bad omens**, off unless the server turns on `omens.badOmens` (each can still be turned off on its own). With all of
  them on, about 3 omens in 10 are bad. Pets and named animals are always spared.
  - *The Glaring Sun* (a Minecraft day): looking at the sun hurts a heart a second, through armour. Glass doesn't help;
    a roof, leaves or rain do.
  - *Powder Kegs* (5 min): animals near you hiss, swell and blow up a moment and a half later, a little weaker than a
    creeper and breaking no blocks. Kill one and it blows up at once.
  - *The Beasts Turn* (5 min): animals within 16 blocks chase the nearest player and hit them for a heart and a half.
  - *Leaden Hour* (3 min): fall damage counts double.
  - *Butterfingers* (3 min): about once a minute, whatever is in your main hand slips out in front of you.

- **The King's Bequest** is harder for one player to gather up:
  - Each player inherits one piece at most, ever (heirs are remembered), and no one carrying a piece inherits another.
  - Pieces with no heir wait for a later Bequest instead of falling as stars near the players.
  - It only comes while at least 2 players who could inherit are online (new setting `omens.bequestMinPlayers`).
  - `/hypercrown regalia reset` also forgets the heirs.
- **Developer Workshop fixes**:
  - Saving no longer sets crown cooldowns to 0. Once a few config backups made the workspace too large for the
    workshop to read, it silently used a built-in list with 0 for 15 abilities (and outdated cooldowns for Blink, Energy
    Beam, Phase Dash, Chain Lightning and Crown Nova), and the next save wrote those into the config. It now reads large
    workspaces, never saves a copy it couldn't read, and a save only changes the cooldowns and switches you edited.
  - Opening a world no longer writes that world's saved workshop cooldowns over the config (which all worlds share).
  - Saving no longer cuts True Orbital's and Whiteout's cooldowns to an hour; cooldowns go up to a day.
  - The Config tab can change numbers and on/off settings again (it refused every one).
  - The dev client's config (`run/config/hypercrown-server.toml`) had its crown cooldowns reset to the defaults.

- **The Old King's Regalia can be trimmed** at a smithing table, broken or mended, like netherite armor (a netherite
  trim is drawn darker, as on netherite). The trims show on the item icons too.

- **Invisibility hides you properly**: no potion swirls rise from an invisible player or creature, and no nametag
  shows over an invisible player, not even to teammates (spectators still see it). Armor and held items still show.
- **Commands in the Crown Manual.** A Commands page in Server Rules explains the commands anyone can use, and operators get
  an Operator Commands chapter, hidden from everyone else, explaining every operator command: the crown and contest,
  forging, players and gems, cooldowns and moves, omens, bans, and developer tools. Click a command to put it in the chat
  box, ready to finish and send.
- **The Dragon Egg can't fall into the void any more.** A placed egg falls like sand, so at an End island's edge, or
  after hitting it sent it over the void, it could drop out of the world and be gone. Now it is caught just below the
  world's floor and floats above the void as a dropped egg, like a thrown one does. The egg tracker also follows it
  while it falls.
- **Neon trims.** A smithing table with a Glow Ink Sac as the template makes a trimmed armor piece's trim glow like
  neon, with a soft bloom around it: Glowstone Dust for a steady glow, an Amethyst Shard to pulse, Blaze Powder to
  flicker, Prismarine Crystals for a wave of light running down the body. An Ink Sac puts the glow out. The tooltip names
  the glow. It shows on worn armor (players, mobs and armor stands); the bloom can be turned off in the client config
  (`trimBloom`) and is off under a shader pack.
- **Prismatic trims.** A new trim material, the Prismatic Shard (crafted from an amethyst shard, prismarine crystals and
  red, yellow, lime and blue dye), gives a trim whose color cycles through the rainbow, flowing down the body. Made to
  glow, it's an RGB neon trim. Its item icons show a fixed rainbow.
- **Neon names.** At an anvil, a Prismatic Shard in the second slot gives any item a rainbow name whose letters bob in a
  wave and glow, like the crown intro's HYPERCROWN; a dye gives a one-colour neon name instead, and an Ink Sac takes it
  off. Type a new name at the same time if you like; renaming later keeps the effect. It moves in the tooltip, above the
  hotbar when you switch to it, over the item when it's dropped, and over an item frame you look at. In chat and death
  messages the name shows as a still rainbow (or its colour).
- **The guns handle like guns.** The Diamondback, Event Horizon and Helioscope now:
  - **Aim:** they raise to your eye when you aim, and the zoom and scope come up with them instead of snapping in.
  - **Hands:** you hold them in both hands.
  - **Movement:** they sway as you turn, bob as you walk and lower when you sprint.
  - **Shooting:** each shot kicks your aim and the camera up over a moment, overshooting before it settles, with a bright
    muzzle flash that tints the screen (and lights up the lens when scoped).
  - **Reload:** the cooldown plays as an automatic reload, a diamond pushed into the Diamondback or a pearl loaded into the Event Horizon.

  The Event Horizon and Helioscope have a gun crosshair that spreads as you move and shoot. Hits show a hit marker, red for a kill.
  Other players see you holding a gun two-handed, aimed or at the ready, with recoil. A gun no longer dips after every shot.
- **The Event Horizon fires Singularity Missiles.** Craft them from an Ender Pearl with a firework rocket behind it and a
  button for a nose, with iron ingots above and below (one per craft, stacks of 16). Each opens the black hole as before.
- **Ender Pearls are the Event Horizon's light round.** Sneak as you fire (or carry no missiles) to fire a pearl: a
  straight shot that bursts for 6 damage, then leaves a small black hole that pulls for 1.5 s and closes, on a 2 s
  cooldown. Your own pearl never hurts you, and one at your feet throws you into the air: a rocket jump.
- **A longer Event Horizon with a scope.** The tube is longer and the launcher smaller in third person, with a scope on
  its upper left that you look through when you aim. Missiles fly smoothly instead of in steps.
- **Black holes bend the screen less the farther they are from its middle**, easing off smoothly as they leave the
  view, and not at all when you're right beside one, which made rocket jumps over a pearl's hole hard to see.
- **The Helioscope is a spyglass, not a gun.** A square of glass in a square gold frame on a handle with a gold collar,
  held in one hand with the arm straight out ahead. Aiming no longer zooms: it brings the glass up before
  your eye, where its frame stands as a diamond with the world outside in shade, and the stored sunlight shows as a
  square bar round the glass. Others see it held at your side and put to your eye like a spyglass. When drawn, it
  spins twice lying almost flat in your hand, like a twirled knife, then stands up into the hold, nearly upright;
  it turns to 45 degrees as you aim.
- **The Helioscope's flare.** Hold left click (from the hip or through the glass) and a four-pointed star charges at
  the glass; once it is full (1 s) all the stored light goes at once (let go sooner and nothing happens). A blast
  where it lands (18 within 4 blocks, with a small crater and fire), then a thick ray that follows your aim while you
  hold on, for as long as the light lasts (up to 3 s at full), burning everything along it for 12 every 0.2 s and
  tunnelling two blocks wide; let go to stop it and keep the light left. All x1.5 in sunlight; 4 s cooldown after.
  From the hip the spyglass comes to the middle of your view at 45 degrees with chevrons in its corners as a sight; in
  third person it is put to the eye. Scoped in, the held ray pauses for it. While it burns a rocket's plume wraps the
  spyglass, curling round its frame, and it sounds like a rocket: spooling up as it charges, a blast as it fires and
  a roar while the ray lasts.
- **The Helioscope's glass is see-through**, with its stored light shown on it as a thin gold bar round the edge.
- **The Helioscope's rays are drawn anew**: a white-hot core in layers going gold, orange and red toward the edge,
  swelling where they leave the glass. The flare's ray is much thicker.
- **Fixed:** a second beam always rose straight up from the Helioscope in third person.
- **A hotter Helioscope ray.** It now does 4 to 12, burns a 3x3 spot about twice as fast, and turns stone to magma
  on the way through. Others see it thicker, with smoke, sparks and a glowing scorch where it lands.
- **Falling into a black hole.** Get close enough to one and it no longer fills your eyes: your view closes to a
  circle of light in the dark, bent and swirled at its rim. A black hole's dark middle also stays inside its rings
  wherever it is on screen.
- **A slimmer Diamondback.** Its two rails now run one above the other with the glowing channel between them, like a
  railgun's, on a narrower body, with the scope set back, the grip raked back and the stock in line with the receiver.
  While it charges, the coils light up on the gun in your hands instead of floating off it (and no longer show the world
  through the gun). Others see only a faint sight line from a charging Diamondback, fading with distance.
- **Diamondback tap shots do 8 damage (was 16).** Four quick taps cost the same four diamonds as a Stage II shot and
  no longer do twice its damage.
- **Style & Cosmetics in the Crown Manual.** A new chapter explains neon trims (with every glow pattern), the Prismatic
  Shard (its recipe and trim) and neon names, each with the block to use. In JEI, the Prismatic Shard and Glow Ink Sac
  have info pages, and the anvil shows the neon name recipes (shard, any dye, ink sac).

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
