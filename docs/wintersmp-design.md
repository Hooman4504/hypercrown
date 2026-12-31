# Winter SMP: design

The Winter SMP server's own mod, beside Hypercrown (`wintersmp/` in this repository, mod id `wintersmp`, shown as
"Winter SMP" until it has a name of its own). It requires Hypercrown at exactly the version it was built with, so a
server always runs a matching pair; it changes Hypercrown only through small hooks Hypercrown offers (cards on the
Tracker Tablet). The plan, and what is still to come in later stages, is the "Winter SMP: progression mod plan" doc.
This covers stage 1's half (teams, the auction, the team stash, the combat timer and the season's schedule) and stage 2
(betrayal windows, the big events, the opening of the End, and the maces with The Final Verdict).

Building: `gradlew build` makes both jars (`build/libs/hypercrown-<version>.jar`, `wintersmp/build/libs/wintersmp-<version>.jar`).
`gradlew :wintersmp:runGameTestServer` runs its GameTests and `gradlew :wintersmp:runUiShots` its screenshots, both with
Hypercrown loaded; `:wintersmp:runClient` and `:wintersmp:runServer` play it. Its runs' folders are `wintersmp/run*`;
the GameTests' and screenshots' `mods` folders hold Vanilla Backport and its Platform library, for the spear.
Settings are per world, in `serverconfig/wintersmp-server.toml`.

## The Honored One • Divinitas playtest

Minecraft 1.21.1 • NeoForge 21.1.264 • Java 21

Use a fresh test world and matching versions on the server and every client. Keep a copy of any existing world before testing. This build adds a dimension and persistent player items.

- Hypercrown 0.10.1-honored.4
- Winter SMP 0.2.0-honored.33
- Vanilla Backport 1.2.2 and its Platform 1.4.2 library, supplied separately

### Pale Court and restoration

New worlds center the court and world spawn at X 0, Z 0. The lawn uses local grass tint, with snow, mycelium or sand in matching biomes. Four stone paths meet at the tower. Existing saved altars are preserved. The tower adapts Trex.x’s *Spawn for hunger games* from Abfielder using the supplied schematic. The central forging platform keeps Hypercrown’s quest checks. The lectern beside the upper shrine tells the story. The 40-block spawn radius allows PvP and protects the court from building, fire, liquids, explosions and pistons. Operators can build and break blocks. A concealed ladder climbs to the lodestone above the court. Visitors get one repeating clue per Minecraft day. The selected winner can sneak-use the upper shrine to call the assembly. The separate trial shrine still handles offerings.

In survival, when the Honored One kills a player, vanilla handles immediate respawn and bed or fallback selection. Already dormant carried gems break. Hold the broken gem in the main hand and one beacon in the offhand. Sneak-use the main Forging Altar and stay within five blocks with both offerings for five seconds. The beacon is spent at completion and restores the original gem to pristine. Cancelling or disconnecting before completion costs nothing.

Pristine Catastrophe gems use their original art. The worn, cracked, dormant and broken states add only a fracture layer. The sacrifice starts at the actual damage tier and previews the next stages, capped at broken. Only the display copy takes those hits.

Enhanced gems are placeholders. Winter SMP disables their focusing recipe and creative listing. Their item IDs stay registered for old saves.

### Eclipse of Heaven

Start with a black banner. In the loom, apply a yellow vertical center stripe, yellow diamond, black roundel, white flower charge (flower banner pattern), then a yellow border. Craft the finished banner with a plain shield. The kit adds Mending and Unbreaking III.

Only fresh Reliquaries receive the seven extra supply boxes. Horizon carries pearls, Banquet food, Second Chances 24 totems and three Second Opinions, Gale breeze rods, Siege minecarts and ranged weapons, Armory backup gear, and Ascension an elytra surrounded by fireworks. Existing vaults keep their inventory.

### Operator setup

For testing after the oath, an operator with Divinitas can run /winter honored skip while the only entrant and outside the arena. This finishes the trials and starts the packing phase. Use /honored awaken at the altar to start the gathering.

1. Choose Normal difficulty or harder for combat testing. The arena cannot start on Peaceful. Leave the crown contest and gem binding enabled. Allow PvP for the post-awakening fight.
2. The upper lodestone is the quest shrine. Existing courts redirect the journal, star and arena return there. An intact generated quartz shrine is removed automatically. Edited buildings stay in place. Worlds without a tower can still use the operator shrine command.
3. After the fifth trial, get the chosen player online in the Overworld with their divine gem and space for gear. They should be out of combat and off any mount. Close any auction. Leave the Forging Altar idle and seven blocks clear above it.
4. Only the chosen player can begin. After "One of you has been blessed" they have 15 minutes to pack. The deadline sends a private reminder. It never forces a teleport or forfeits the role. Start early or later by sneaking and using the gem on the Forging Altar, or choose **Call the assembly** in the journal within four blocks. Stay in the Overworld. The host returns to the center when the speech begins. Operators can stop it with `/winter honored cancel`. The candidate can retry.

### How to enter

The first time you carry a mace each season, you receive a private journal invitation. Keep the mace in your inventory or offhand until you take the oath. Hold your own bound catastrophe gem. Press **J** (rebind in Controls), choose **Take the oath** and confirm **Surrender my gem** to exchange it for gold Divinitas. This is a commitment. The exchange invalidates the surrendered gem and its copies. The winner gives up the gem permanently. Everyone else gets one refund with the same stats and upgrades under a fresh identity when a winner is chosen, on login or when space is available. Other offerings are consumed.

The offering leaves the hotbar once. The early gold projection rises and circles the bearer. Two fractures precede the shatter, the Lionheart cue and a gold impact. The server places one Divinitas in the offhand at tick 231 (11.55 seconds at 20 TPS). A previous offhand item moves to the offering slot or another free slot. When storage is full the grant waits. Progress is saved across restarts. Damage Tilt controls the edge pulse and brief impact flash. Nearby players see and hear the exchange and the Divine Powers speak anonymously to everyone. The same gold gem stays with you through the trials, ceremony and hunt. The gem opens the journal until the hunt starts, then casts Sunline or Gilded Ward. Flow and Silence trims remain gold throughout the ceremony. Earlier gem forms load as Divinitas with their existing quest binding.

Open the journal with J, use the divine gem before the hunt, or right-click the shrine center. Green counts are ready. Orange counts show what you still need. Stand within four blocks of the shrine to submit offerings from your inventory or hotbar. The journal shows a snapshot when opened. Each trial broadcasts its number anonymously.

| Trial | What to do |
| --- | --- |
| I • The Call | Offer 16 amethyst shards, 8 gold ingots and 4 ender pearls. |
| II • Trial of the World | Walk inside a naturally generated structure at least 2,000 blocks horizontally from the shrine in the Overworld. Wait for confirmation. Offer a Heart of the Sea, 8 blaze rods, a ghast tear and Dragon’s Breath. |
| III • Trial of Strength | Select **Enter arena** at the shrine. Personally defeat five Sentinels, one Guardian and one Champion within ten minutes. The winner returns to the shrine. Choose **Forfeit attempt** in the journal to forfeit an attempt. A death, disconnect or restart also ends the attempt. |
| IV • Trial of Sacrifice | Offer 16 diamonds, 32 gold ingots, 16 emeralds, 1 netherite ingot, 4 ghast tears and 4 echo shards. |
| V • Final Judgement | Hold a mace and bring all four of your own Divine Fragments to the shrine. The first successful offering wins. The mace stays with you. |

Each of the first four trials grants one fragment. You can put them in your Ender Chest. The server returns carried fragments on ordinary death. Don't throw them away or leave them in the arena. The mod has no recovery command for discarded fragments. The arena is one shared instance with one fighter at a time. It uses modified zombies with different gear and stats. Normal survival death rules apply to ordinary equipment.

### Awakening and hunt

The anonymous summons gives witnesses five minutes to reach spawn. The courtyard and tower are protected during the gathering and the 50-second speech. Seven gold stars orbit a single white point above the altar. The host rises on “THE HONORED ONE” as the seven stars spread into a ring almost eight blocks wide. The host hovers until the last 1.9 seconds, then descends smoothly. A shockwave ends the scene and PvP resumes immediately. At the end of the speech, the winner receives the Solar Reliquary. Use it in hand to open the portable inventory. It holds the restock boxes and the player’s old equipment. Gold-trimmed armor and a fully enchanted netherite sword equip automatically. Every piece has Protection IV, Unbreaking III and Mending without Thorns. The helmet adds Respiration III and Aqua Affinity, the leggings add Swift Sneak III, and the boots add Feather Falling IV, Depth Strider III and Soul Speed III. The armor follows normal death and drop rules. It is not issued again on respawn. During the hunt only worn netherite gets the gold look, with a particle halo behind the player. When the phrase finishes, team membership ends, the Reliquary appears in hotbar slot nine and the 48-hour clock begins. Existing equipment is preserved. A former leader will need an operator to appoint a replacement.

The new World card on the Tracker Tablet rounds the host’s position to a 64-block grid. The Honored One hunts the crown wearer. Under normal contest rules, the crown falls on a kill and remains available to other players. Killing its wearer does not end the hunt early. The hunt ends after both 48 elapsed hours and 10 hours played by the current holder. Connected time while alive outside spectator mode counts, including AFK time. On death the gem and vault key drop as a pair. The first living survival player without the Crown to reach them claims the remaining kit. Personal shulkers return to their owner. Void deaths transfer directly to the last eligible online attacker still on the combat timer, or return to the holder. The play requirement resets on each handoff. The real-time deadline and move cooldowns stay fixed. The former holder keeps withdrawn gear subject to normal death drops. At completion, Divinitas, the halo and the Reliquary disappear. The final holder receives all remaining stacks as inventory space opens. An operator may put them back on a team. The next Hypercrown season reopens the race.

During the hunt, use `/honored` for controls and release the mouse button between casts. **Parry first, then chain.** Shift + left-click to raise the ward, then right-click a foe through the ring while the ward is active. The window lasts up to 1.5 seconds. The hand holding Divinitas when you fire determines the result. The white chain travels from the right edge of the outer ring to the center in 22 ticks (1.1 seconds). After firing you may move or switch items. The server keeps the original target, hand and any matching counter even if the ward expires in flight. Range and line of sight are checked from the ward.

| Gem hand | On a successful link |
| --- | --- |
| Main hand | Launch the target about ten blocks. If you parry that opponent, the chain sends them up to eight blocks above a fixed golden anchor. Three progressively shorter drops follow before release at five seconds. The entire arc scales with headroom. |
| Offhand | The target cannot jump for two seconds. After one second, the chain pulls them toward you in an arc. If you also parry that target's attack, their wind charges lock for five seconds. |

Another chain hit on a suspended or grounded foe releases them early and pulls them in.

To boost yourself, throw a wind charge through your own unspent ward within 1.5 seconds. The dash travels directly away from the impact at 2.5 blocks per tick (1.75 when weakened). Aim diagonally down for backward and upward movement, or level for horizontal recoil. The charge and ward are spent. Both chain charges remain available, and you gain no counter rewards.

- **Right-click Divinitas** to fire Sunline. The two charges recover separately every eight seconds. Outside a combo, right-click a foe to pull them in or Shift + right-click to pull yourself toward them. Damage scales with distance up to 40 blocks. Armor, Protection and Resistance apply. Aim at terrain within 56 blocks to grapple. Close pulls are slower.
- **Open-air grapples** work in any direction while airborne. From the ground, aim upward to launch into open sky. A level miss from the ground costs no charge. A second airborne grapple redirects the first, retaining part of its sideways momentum.
- **Shift + left-click** with Divinitas in either hand to raise Gilded Ward, even while targeting players, mobs or blocks. While Ward recharges, click again to mine or attack normally. The ward forms a stationary disk 1.5 blocks ahead with a 1.5-block radius. Its animation lasts 3.2 seconds. It intercepts one incoming frontal attack. The frontal parry lasts 1.5 seconds and has a 10-second cooldown. The first successful melee counter reflects incoming damage, including mace smash damage, and applies 25 durability wear subject to Unbreaking. The ward can also redirect arrows, tridents and thrown potions.
- A successful counter heals 2.5 hearts and grants Speed III for eight seconds and Weaving for 15 seconds. With space overhead, a star appears for 12 seconds. Aim up and right-click to spend one chain on that anchor.
- **Slam** by grappling downward while airborne or sneaking during descent. Impact deals up to four hearts before armor within five blocks, decreasing with distance. Wind charges go on cooldown for five seconds within 2.5 blocks. The gold ring expands for 2.8 seconds, then clears while a few sparks linger. Damage applies only at impact. Shift + right-click the ground while airborne to queue a rebound, or hold Shift at impact. Each successful slam restores the charge used for the landing, with or without a rebound. The other charge keeps its own cooldown.
- **Offhand passives** grant half a block of extra melee reach, 70% fall damage reduction and 10% less armor wear on average. Hits extend an already disabled shield by half a second up to two extra seconds per disable. Crouching grants Haste II and reverses melee knockback, including mace hits.

Slam launches nearby visible opponents and starts the combat timer in PvP. Death leaves the deadline unchanged. Environmental deaths keep the holder and powers intact. Heaven’s Mandate uses netherite sword stats. The first 20 lines use the quiet voice. Only the final two commands use the forceful voice. Both use 50 ms samples at their original pitch, with silence between lines. Beacon, breeze, trident and warden cues use the Blocks volume slider. There is no music. Live PvP balance testing is pending. No audio files required for this build.

### What to playtest together

- Enter with two people, leave one offline for Final Judgement, then verify the original gem is returned once. Check the team tablet during the arena and the World card after awakening.
- Check that interrupting and restarting the ceremony keeps teams and items intact. Try a full inventory and a disconnect.
- Fight at the last line. Compare a duel with Andrew to a coordinated three-player attack. Check line of sight behind a wall, cooldowns after reconnect and inheritance with a full backpack.
- Test a crown kill and pedestal pickup with the contest enabled. Confirm another eligible player can recover the crown.
- Check the visuals using your real server modpack. Other protection mods can still prevent PvP. The test client did not have Sodium, Iris or Entity Model Features loaded.

The screenshots use a separate flat world, a creative test player, scripted arena kills and accelerated ceremony checkpoints. They verify the visuals and transitions. They cannot establish PvP balance.

Developer checks use `gradlew :wintersmp:runGameTestServer`, `gradlew :runGameTestServer` and
`gradlew :wintersmp:runUiShots -PuiShotsOnly=honored`. The vanilla game test runner omits custom dimensions.
The screenshot scenario checks the real dimension and validates arena completion, altar start, kit access and chain combos.
When creating a fresh dev profile for screenshots, set `onboardAccessibility:false` in the isolated
`wintersmp/run-uishots/options.txt` if the client stops on first launch. Regenerate the sword and fragment with
`python wintersmp/tools/divinity.py` and Pillow. The gold artwork in `textures/divine/gems/divinitas.png` is the supplied original.

## Teams

Two teams, Red and Blue (operators can rename and recolour them: `/winter team name|color <team> ...`), each with a
leader. A team is a label, not a rule: teammates can still hurt each other. Each team is mirrored in a vanilla
scoreboard team (`wintersmp_red`, friendly fire on), which is what colours members' names over their heads, in the
tab list and in chat, with a "[Red]" tag. What membership gives:

- **Team chat.** `/tc <message>` to your team; `/tc` alone switches your chat to your team until you use it again or
  rejoin. Logged on the server.
- **The team stash.** A **Team Chest** (an ender chest, four chests and four gold ingots) opens its user's team's
  stash: 54 slots shared by the whole team, the same from any Team Chest, like an Ender Chest for a team. Someone on
  no team gets nothing from it. Hard to break (like an ender chest) and drops itself. Saved with the world.
- **Teammates on the Tracker Tablet.** A card with each teammate: roughly where (to `teammateGrid`, 32 blocks) and in
  which dimension, or offline. The leader is starred.

Operators: `/winter team list`, `/winter team join <players> <team>`, `/winter team remove <players>`,
`/winter team leader <team> <player>` (a leader is on their team and not up for auction; the first leader a team has
sets its budget to `defaultBudget`, 1000).

## The player auction

Teams are filled by a live auction in which only the two leaders need to be online. Before it, operators give each
player a value (`/winter auction value <players> <value>`, say 100 to 500 from the tier list; `unlist` takes one off)
and each team a budget (`/winter auction budget <team> <amount>`). `/winter auction open` opens it (both teams must
have leaders) and tells everyone; `/auction` opens its screen for anyone.

- A leader or an operator puts a player up (the screen's list of unsold players, or `/winter auction put <player>`),
  starting at that player's value. One at a time.
- The leaders bid (the screen's buttons: the least they can bid, and 5 and 10 raises more; a typed amount; or
  `/bid <amount>`). The first bid is at least the value; each after beats the last by at least `minRaise` (10). A
  leader can't outbid their own bid.
- The clock runs `bidSeconds` (30); a bid with less than `lateBidSeconds` (15) left puts it back to 15.
- When it runs out, the highest bid wins the player, paid from that team's budget. With no bids, the player goes to
  the smaller team (fewer drafted; on a tie, more money left) for nothing. So does a late joiner nobody bids on.
- Each team fills half of the players up for auction (rounded up) and can't bid once full. A leader can't bid so much
  that what's left wouldn't pay, at the lowest value still unsold, for the places they still have to fill.
- Players can be drafted while offline; they're told on their next join.
- `/winter auction hammer` ends the bidding now, `cancel` drops the player up, `close` closes the auction. A player up
  when the server restarts is dropped (nothing is lost; they can be put up again).

The screen (`client/AuctionScreen`): the player up in the middle with their face, value, the highest bid and a
draining clock; each team down one side with its leader, budget, the most it can bid, places left and who it has
drafted (and for how much). It sizes itself to the window. Everyone watching hears each bid.

## Combat

**The combat timer.** A player who hits or is hit by another player is in combat for `combatSeconds` (180), and every
hit starts it again. Arrows and other projectiles count as their shooter's hits, a tamed pet's as its owner's, and
Hypercrown's gem moves as their user's where the damage names its user, as most do (a few deal plain magic, freezing,
lightning or generic damage, which doesn't count). Creative players' hits don't. Dying ends your timer.
It drives the two below; it is kept in memory, so a restart ends every fight.

**"mb all".** Two players in combat with each other who both say "mb all" in chat (any case, other words round it
allowed) end their fight (`combat/Truce`). When the first says it, the other is told above their hotbar that saying it
too ends the fight. It ends only the fight between those two: fights are kept by opponent, so a friend can't talk you
out of someone else's, and whoever else you were fighting still holds you in combat for what is left of that fight. It
stands while the fight lasts, but hitting them again takes it back (thorns don't), and a new fight needs it said anew.
Team chat doesn't count, as the other side can't see it. Out of every fight, Hypercrown's own memory of it (the escape
lock, and the crown falling when its holder logs out mid-fight) is cleared too.

**Elytra.** In combat an Elytra won't open, and one already gliding closes, with a message (`mixin/PlayerMixin`, on the
client too, from the timer the server sends). Rockets still work, on foot or once the timer has run out.

**The HUD.** Left of the hotbar, past the offhand slot: a crossed-out Elytra with the time left, and, after a lunge, the
spear with its cooldown; each with a bar emptying.

**The spear's Lunge.** Spears and their Lunge enchantment come from Vanilla Backport, left as it is. Its lunge runs on
the server after a jab (`EnchantmentUtils.doPostPiercingAttackEffects`), and `mixin/LungeMixin` asks `combat/Lunge`
first: a lunge starts a `lungeCooldownSeconds` (8) cooldown, and while it runs a jab is only a jab (no dash, no hunger,
no wear), with a message saying when it's ready. Without Vanilla Backport the mixin does nothing.

**The combat log.** No one is punished automatically. When a player in combat leaves, it is recorded, and moderators
read it with `/combatlog` (the last ten, everyone) or `/combatlog <player>` (their last twenty): when, how, against
whom, with how long the fight had left. How they left is told apart by what the server sees:

| How they left | What the mod sees | Recorded as |
|---|---|---|
| The Disconnect button | Their game says so before leaving (`mixin/client/MinecraftMixin`) | left on purpose |
| Closing the game | The same: closing leaves the world first | left on purpose |
| A crash | A crash report newer than the last one their game mentioned, within two minutes of the leave, mentioned on their next join | crashed (excused) |
| The internet cut | The connection times out after about 30 seconds | timed out |
| A kick | The server's reason | was kicked |
| Anything else | The connection just closed | lost connection without a word |

A crash the game catches leaves the world first, so it is recorded as on purpose until the next join's crash report
changes it. The reason a connection closed is read just before the player is logged out
(`mixin/ServerGamePacketListenerMixin`).

## The season

`/winter season start` starts the season and tells everyone. The Nether opens on day `netherDay` (4) and the End on day
`endDay` (8), in real days from the start (day 1 is the day it starts), changeable with `/winter season nether|end <day>`.
Until then portals still light, but nobody and nothing passes through (`EntityTravelToDimensionEvent`), and players in a
portal are told how long is left. The way home is always open. When each opens, everyone is told. The Tracker Tablet
has a Season card: the day, and when the Nether and the End open (or that they are open). `/winter season status`
says the same; `/winter season stop` holds nothing back. Before a season is started nothing is held back.

## Betrayal windows

Every `betrayal.everyDays` (14) days from the season's start, at `betrayal.hour` (20:00, the server's time zone), a
**betrayal window** opens for `betrayal.minutes` (60). Everyone is told `betrayal.warnHours` (24) ahead, and when it opens
and closes. Operators can open one now (`/winter betrayal open [minutes]`), close it, move the next (`/winter betrayal
next <hours>`) or turn the automatic ones off (`betrayal.automatic`); `/winter betrayal status` says when.

While one is open:

- **`/defect`** moves you to the other team. A leader can't. You can't defect twice in a window, nor in the window right
  after one you defected in. Defections a few seconds apart are announced together ("Kestrel and Tallow have left Red
  for Blue"). A defector is a **turncoat** for `betrayal.turncoatHours` (24): a ⚑ after their name in the tab list, and
  a Turncoats card on everyone's tablet.
- **`/offer <player> <diamonds>`**: a leader offers a player on the other team diamonds to defect. They are taken from
  the team's stash at once and held; if the player defects in this window, they are paid; if not, the diamonds go back
  to the stash when it closes (diamonds that don't fit a full stash are lost). An offer of 0 withdraws it. The player is
  told, and it shows on their tablet.
- **`/exile <player>`**: a leader exiles a member, once a window. The exile is teamless, and may `/defect` to the other
  team before the window closes, without being marked a turncoat.

The tablet's Betrayal window card says when the next opens, or that one is open and for how long, any offer made to you,
and if you can't defect in it.

## Big events

Operators schedule one big event at a time, a number of hours ahead: `/winter event koth <hours>` (the ring where the
operator stands), `/winter event race <hours>`, `/winter event vault <hours>`. Everyone is told at once, 60 and 10 minutes
before, and when it starts. Each kind is held once a season (`/winter event again <kind>` allows another). An event
starts only when at least half of each team is online; until then it waits, checking every 10 seconds, and says so.
`/winter event start` starts the scheduled one now; `cancel` and `status` do what they say. The tablet's World tab has
the event's card: what it is, when it starts or that it's waiting or under way, and where (pinnable to the radar).

**Prizes** go to the winning team's players who took part, the one who did most first, shared out in turn; players who
were offline get theirs when they next join. Operators set them by holding an item: `/winter event prize <kind>
add|clear|list`. With none set, each kind gives its named mace while the world hasn't had one: king of the hill the
Wind Burst mace, the race the Density mace, the vault the Breach mace.

- **King of the hill**: a ring of radius `events.kothRadius` (8). Each second that only one team has players in it,
  that team scores a second (and each of them a share). The first team to `events.kothHoldSeconds` (600) wins; after
  `events.kothLimitMinutes` (60) the team ahead wins, or it is a draw. A bar shows both teams' time, and dust marks the
  ring in the holding team's colour (white when contested, grey when empty).
- **The resource race**: the first team whose stash holds everything on the list at once wins (`events.raceItems`, as
  "item count": a heart of the sea, a totem, a trident, a wither skeleton skull, 4 echo shards, a sniffer egg, an
  enchanted golden apple, 4 diamond blocks). The list is announced, and each team's progress shows on the tablet.
  Players count as taking part for each check they are online. After `events.raceLimitHours` (72) it ends unwon.
- **The Lost Vault**: a buried deepslate room with a chest of the prizes and buried-treasure loot, between
  `events.vaultMinDistance` and `vaultMaxDistance` (1000 to 3000) blocks from spawn. Everyone is told roughly where, to
  `events.vaultGrid` (128) blocks, and the tablet shows the area. Whoever opens (or breaks) the chest first wins it for
  their team.

## The opening of the End

On the End's day the End still waits for half of each team to be online (`events.endWaitsForTeams`), then opens for
everyone with an announcement (`/winter end open` opens it now). Damage to the first dragon is counted by team; the
tablet's End card shows each team's share. When it dies, **the team that dealt it more damage in all claims the egg**:
it goes straight to that team's player who dealt the most and is online, and is taken off the portal. With a tie, or
nobody from that team online, it is left on the portal.

## Maces

A plain mace can't be enchanted at all (not on a table, an anvil or with a book). Four **named maces**, one of each a
world, come enchanted and can only take Unbreaking and Mending besides:

| Mace | Enchantment | Smash cooldown | From |
| --- | --- | --- | --- |
| Wind Burst Mace | Wind Burst III | 10 seconds | king of the hill |
| Density Mace | Density V | 45 seconds | the resource race |
| Breach Mace | Breach IV | 45 seconds | the Lost Vault |
| The Final Verdict | all three | 20 seconds | the three, at the Forging Altar |

Each enchanted mace recharges independently. Falling Star and Sunder also use the 45-second timers.
After a smash the mace hits as a plain mace until its cooldown is over (shown on the hotbar), set by `maces.*`. They
don't burn, and the tablet's Relics tab says who carries each.

**The Final Verdict** is made at Hypercrown's Forging Altar, as one of its rites: drop the three named maces and the
Dragon Egg there. The minute-long ritual runs as for a forged weapon, and at the end the maces become The Final Verdict
and **the egg is given back**: it is needed but not used up (only the awakened Hypercrown uses it up). Once a world.

Operators: `/winter mace give <mace> <player>` (only if the world hasn't had it), `/winter mace forget <mace>` (it can
be made again), `/winter mace list`.

## Fair play

Against client mods that show what a player shouldn't see (`fairplay/FairPlay`). All of it is the client's own word: it
stops the mods people install, not an edited client. Nobody is punished; operators read `/cheatlog` (the last ten,
everyone) or `/cheatlog <player>` (their last twenty), and those online are told as it happens.

**The camera lock** (`cameraLock`, on; `client/CameraLock`). After the world is drawn and before the HUD
(`mixin/client/GameRendererMixin`), the game checks where its camera is: within a block of the player, feet to eyes, or 4
more in third person, never past a wall, and looking from the player. If not, the world is blacked out, with a message,
until it is back; after half a second the server is told and records it (once a minute at most). It looks at where the
camera is, not at which mod moved it. The record also names what the camera was, by mod and
class (the Freecam mod's reads "freecam: FreeCamera"). Operators, creative and spectators are left alone, and so is
singleplayer, unless `cameraLockSingleplayer` is on to try it out (then for everyone but spectators).
Hypercrown's `/cam` is a free camera too, so for everyone else its shots are ended (not recorded).

**The mod check** (`blockedMods`). Before joining, in the configuration phase, each game sends its mods' ids and names.
One with a blocked mod is refused, told which to remove, and recorded; operators may join with them. `*` stands for
anything, and - and _ are the same. To start: `*freecam*`, `*xray*`, `tweakeroo` (it has a freecam), `wurst`,
`meteor-client`, `liquidbounce`. Everyone is told of the checks once, the first time they join.

Not covered: x-ray resource packs, and an edited client.

## Code

`WinterData` (everything saved with the world), `team/` (`Teams`, `TeamChat`, `TeamChestBlock`), `auction/Auction`,
`combat/` (`Combat`, `Truce`, `Lunge`, `CombatLog`), `fairplay/FairPlay`, `season/Season`, `betrayal/Betrayal`, `events/` (`EventData`, saved with
the world; `BigEvents`, `Prizes`, `Dragon`), `mace/` (`MaceKind`, `NamedMaceItem`, `Maces`, `FinalVerdictRite`), the
mixins on `MaceItem` (enchanting, smash cooldowns) and `EndDragonFight` (where the egg is placed), `WinterTracker` (the
tablet's cards), `command/WinterCommands` and `StageTwoCommands`, `network/` and `client/` (`WinterClient`, `CombatHud`, `AuctionScreen`, and
`client/dev/WinterShots` for the screenshots). The Team Chest's textures come from `wintersmp/tools/team_chest_textures.py`
(vanilla obsidian, gold bands, the front split red and blue); the maces' from `wintersmp/tools/mace_textures.py` (the
vanilla mace's head recoloured).

GameTests (`WinterTests`): teams' scoreboard colours, tags and friendly fire, moving a leader, the stash shared by a
team and not the other, saved and loaded; team chat only with a team. The auction: no opening without leaders, one at a
time, only leaders bid, the opening price, no outbidding yourself, the minimum raise, the most a team can bid, a late
bid's clock, the highest bid winning and paying, an offline player told later, no bids going to the smaller team, a full
team unable to bid. Combat: a wild creature's hit isn't PvP, a player's starts both timers for three minutes, an Elytra
won't open and one gliding closes, arrows and tamed pets counted as their owners'. "mb all": both must say it, a hit takes it back, a new fight needs it
again, a third player's fight goes on, team chat doesn't count. The lunge against Vanilla Backport's
own code: the first jab lunges and starts the cooldown, the next doesn't, then it does again. The combat log's
readings, a crash excusing a leave and an old one not, the last 20 kept. Fair play: blocked mods
found by id, the camera recorded once a minute, not in creative, and saved. The season: nothing held back without one,
day 3 with both shut, the way home open, day 4's Nether, an operator moving the End (which still waits for the teams),
the tablet's cards, stopping it.

`StageTwoTests`: betrayal windows at the set hour; no defecting without one; an offer needing the diamonds, held from
the stash and paid on defecting; a leader unable to defect; a turncoat marked, and not defecting twice; exiling only
your own, once a window; an exile joining the other team unmarked; the offer not taken going back; no defecting in the
window after. King of the hill: one at a time, the ring on the tablet, scoring only alone in the ring, the win and the
Wind Burst mace kept for an offline winner, once a season. The race: seven of eight not enough, the whole list winning
the Density mace; the vault built with its prize, the Breach mace by default, only its own chest ending it. The End
waiting for the teams; the team with more damage in all (not the player with the most) claiming the egg, given to its
top damager online; nothing counted after. Maces: a plain mace taking no enchantment, one Density mace a world, named
maces taking Mending only, a smash starting the cooldown and Wind Burst recharging independently; The Final Verdict's rite
registered with the altar, needing the egg, made from the three with the egg given back, once a world.

## Not yet verified in play

- The auction with two real leaders bidding at once, and players watching.
- The leave announcement reaching the server before the connection closes (Disconnect, closing the game), and a
  timeout from a real cut connection; a real crash's report on the next join.
- A real Elytra in a real fight (the client's own check), and the lunge's feel with the cooldown.
- Betrayal windows opening on their own at the set hour over real days, and grouped defection messages with real players.
- King of the hill, the race and the vault with both teams playing; the vault's spot on real terrain.
- A real dragon fight with both teams, and the egg's hand-out when it dies.
- A named mace's smash and cooldown in a real fight, and The Final Verdict's ritual with real players.
- The radar on a tablet in the offhand in a real game (seen only in screenshots).
- A dedicated server with both mods and Vanilla Backport.
