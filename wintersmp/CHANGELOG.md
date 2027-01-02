# Changelog

Winter SMP's versions, newest first. The version is `winter_version` in the root `gradle.properties`; it is released
with the Hypercrown version it was built with, which it requires.

## 0.2.0-honored.68 - A word from the Crown

- The Crown comments on the captains and each draft pick. Everyone in court sees the same short gold caption and hears the familiar typewriter sound.
- Later arrivals and team switches get a private line. Rejoining the same team or saving the final roster does not repeat the comments.

## 0.2.0-honored.67 - The sky court

- Operators run `/winter auction open` with at least three players in a fresh world. A temporary court appears 56 blocks above spawn, inside a 42-block border shown to attendees. The server returns anyone leaving the island. The ordinary world border stays unchanged.
- Click a name in chat or use `/auction vote <player>`. One editable vote each, no self-votes. The top two online candidates lead, with ties drawn randomly. If fewer than two candidates receive votes, voting continues. Use `/auction` to review the ballot or standings.
- Players come up in random order. Walk to the gold star within 15 seconds or the court brings you up. Each captain starts with $1,000. Opening bids are $50. Each live round has a two-minute limit. Late bids do not extend it. Use `/bid <total>`, right-click gold for the minimum, or emerald for $50 above it. Unbid players join the smaller draft for free.
- After the last sale, everyone returns to spawn for the Crown handout. New arrivals join the smaller roster or a random team on a tie. Reconnecting players keep their team.
- Practice with `/winter auction practice` as an operator. The stand-ins elect you and you vote for the rival. No team or starter changes. Use `/winter auction hammer` to advance a walk or close a round and `/winter auction cancel` to discard the pending draft. A captain disconnect pauses bidding. A server stop cancels the session.

## 0.2.0-honored.66 - Practice auction

- Open `/auction` while the live auction is closed and select Practice. Draft eight simulated players against Glacier. Both sides start with $1,000 and have four places. Each practice round runs for eight seconds, with a short extension for late bids.
- Practice is private to the screen. It uses shared bid and allocation rules without writing to the server. Starting a live auction replaces practice.
- Bid buttons respect team capacity, current leader and spending limits. A new nomination clears the previous typed offer.

## 0.2.0-honored.65 - The Crown speaks

- Closing the auction starts a 38-second address to players within 96 blocks of spawn. The wisp uses the existing dialogue sound and vanilla effects.
- Starter gems circle the Crown before the release. The server waits for the 24-tick flight before handing over each item. Late arrivals receive the flight without replaying the speech.
- Players who disconnect or have a full inventory remain eligible when they return with room.

## 0.2.0-honored.64 - Auction gem handout

- The Hypercrown wisp appears at world spawn during the auction. Closing an open auction starts a four-second handout. Operators running an external draft can use `/winter auction distribute` once.
- Winter replaces the starter screen with one random gem from Hypercrown's enabled starter pool. OFF still disables grants. Late arrivals can return within 96 blocks of spawn with a free slot. Existing grants remain recorded.
- The gem flight is visual only. The server hands over the bound item when the flight starts.

## 0.2.0-honored.63 - Quest books

- Aratix gives The Crimson Oath after the Crown speaks. Its pages track forging, rival kills and the altar. Use `/aratix quest` to recover it.
- Divinitas gives A Star Calls privately after mace discovery and The Five Trials after the oath. Use `/honored book` for a replacement.
- J opens a vanilla book with live progress, directions and clickable actions on the last page.

## 0.2.0-honored.62 - The Crown's wisp

Requires Hypercrown 0.10.1-honored.7. Install this build on the server and clients.

- The global Aratix opening now stages a drifting crowned wisp, orbiting lights and the gem reveal in each viewer's world.
- Quest instructions wait for the opening dialogue. Run `/aratix vision` to replay it privately without joining or resetting the race.

## 0.2.0-honored.61 - Forging Aratix

Requires Hypercrown 0.10.1-honored.7. Update both clients and server for the new HUD protocol.

- Type `mock aratix` in Survival chat. The first invocation shows the Crown to everyone online. Subsequent entrants join privately. Check your ingredients and altar coordinates with `/aratix quest`.
- Sneak and use the Forging Altar with an amethyst shard and 8 redstone dust (offhand). Defeat three distinct opposing Survival players directly, then offer 2 netherite scrap and a ghast tear (offhand). Finish with a nether star and two free slots. Earlier contributions are spent, and only the first finisher gets the pair.
- Right-click the Crimson Reliquary while carrying Aratix. Oath 60 holders receive a physical key when space permits. The key and /aratix kit access the same stock.
- The gem now shows two Bloodsaw charge timers and a Bloodlinking icon. Ground contact continues the dive. The third connection rebounds without starting a fourth attack. Walls and the duration limit still end the rush.
- An existing seal, including one from /aratix give, prevents a new race. Operator reset retires the gem, all quest progress and remaining stock.

## 0.2.0-honored.60 - Aratix combat audio

Requires Hypercrown 0.10.1-honored.7.

- Bloodsaws have separate launch, pierce and ricochet sounds. Spore pulses every 21 ticks while active.
- Bloodlinking cues the ascent, dive, impacts, rebounds and links. The third hit has a heavier finish.
- All cues use vanilla player sounds. Combat values and cooldowns are unchanged.

## 0.2.0-honored.59 — Aratix combat preview

Requires Hypercrown 0.10.1-honored.7. Install the same Winter build on the server and clients.

- Operators can run `/aratix give @s` or name one player. A world can issue one test seal at a time. Ordinary /give copies have no powers. Use a test world. The production quest and cinematic are still undecided.
- Hold Aratix and run `/aratix kit` to withdraw supplies from the Crimson Reliquary. No automatic equipment swap. The kit follows the seal. `/aratix reset` (operator) retires the seal and deletes unused test stock. Items already taken stay in circulation.
- Right-click twice within nine ticks for Spore. Two Bloodsaws recharge independently in 15 seconds and ricochet up to three times each. The eight-second field amplifies enemy damage taken by 60%. Allies are excluded.
- Shift + left-click launches Bloodlinking. Aim with the crosshair, even after swapping to a weapon. Enemy contact rebounds up to twice for three hits total. A miss into terrain ends the dash. Distinct targets within 64 blocks of each other share 50% damage for eight seconds. Cooldown is 45 seconds.
- Hold the gem for the 6.5-heart damage ceiling, Strength extension and gradual armor repair. Automatic crits require the offhand and a charged attack. Maces keep their normal crit rules.
- Ordinary item drop rules apply, including keepInventory. Crown and Divinitas holders cannot use Aratix. Divinitas combat tuning remains at Oath 58.

## 0.2.0-honored.49

- Pair with Hypercrown 0.10.1-honored.7. The rotunda uses its original stone platform. Existing generated ruins replace matching blackstone platform blocks on startup.
- A single smaller rainbow formation accompanies the sacrifice and gold dome. The synergy chain travels from the middle of the first ring with vanilla chain sounds.

## 0.2.0-honored.48

- New worlds use the ruined rotunda and its underground chamber from Vexius. Existing altar locations are preserved.
- The Divine Powers use vanilla gold and white end-rod particles at the shrine, during the vow and in distant appearances.

## 0.2.0-honored.46

- Carry a mace and follow your private star to the distant shrine. Drop your bound gem there. After the prompt, hold Sneak for three seconds or walk away to reclaim it.
- Seven lights converge as the old gem fractures. Their blast shares the existing oath track's Lionheart timing at tick 156. Divinitas appears in the offhand at tick 231 before the gold dome.
- A written trial book supplements the journal. The race, combat, kit and hunt rules are unchanged. Ongoing tower quests retain their destination.
- Install alongside Hypercrown 0.10.1-honored.6.

## 0.2.0-honored.45

- Pair with Hypercrown 0.10.1-honored.6 for the mace smash cap, Breach swap fix, updated gem poses and private dialogue.
- Stronghold library chests can contain lore books. Camera and prize notices use the action bar. Bundles cannot conceal bound gear.
- Retains Oath 44's Divinitas, quest, spawn, combat, kit and hunt progression in place of the alternate Stage 3 rules from 7385684.

## 0.2.0-honored.44

- Slam and rebound require an eight-block drop during the grapple. Each of two refunds recharges independently. The slam rim follows nearby solid surfaces.
- Both rings advance along the cast direction. The smaller ring moves ahead faster. Release attack after casting and left-click through the active ward within three blocks to recoil. Wind charges still work.

## 0.2.0-honored.43

- Both parry rings grow from the same small circle. The outer ring expands faster. Both fade at full size.

## 0.2.0-honored.42

- The parry blocks for 1.5 seconds. The rings split from one outline around a fixed center and remain visible for 3.2 seconds including the fade.
- The white chain travels from the outer ring's right edge to the center in 1.1 seconds. Recharge and wind charge recoil are unchanged.

## 0.2.0-honored.41

- Wind charges hitting your ward dash you directly away from the impact, including horizontal and vertical shots.
- Restored white stars for the slow synergy chain and pull. The chain starts on the outer ring and resolves even if you switch items or walk away. The hook and suspended anchor keep their gold fittings.

## 0.2.0-honored.40

- Fixed missing parry controls and cooldown indicators when joining a hunt without a ceremony on the client.
- The awakening fills the sky with shifting, opaque gold panes and bright seams. Vanilla clouds disappear for the duration of the canopy.
- The three-block-wide ward blocks for one second and remains visible for two. Thread a chain during the active window for a delayed hit.
- Main hand launches a foe. A matching parry throws them up to eight blocks above a nautical anchor, then bounces them on the chain until release at five seconds. Offhand hooks and pulls a foe. A matching parry also locks wind charges for five seconds.
- Throw a wind charge through your own fresh ward to boost away without spending a chain.

## 0.2.0-honored.39

- Reworked the two-stage parry, chain sparks and expanding slam. Fixed Return by Death playback by removing the embedded video stream.
- Shift + left-click to parry, then right-click a foe through the ring within one second. Main-hand Divinitas lifts them. Offhand Divinitas blocks jumping, and a successful parry against that foe also blocks wind charges.
- Outside a combo, right-click a foe to pull them close or Shift + right-click to pull yourself toward them. Grapple open sky while airborne or aim up from the ground.
- Every successful slam restores its own charge, including consecutive rebounds. Use `/honored` during the hunt for controls.

## 0.2.0-honored.7 (local test build)

- Downward airborne chains slam on landing. Sneak to add a lower rebound and refund a charge when ready.
- Extended the tether and its reach. Shift-use raises a larger ward. Adjusted both held gem angles.

## 0.2.0-honored.6 (local test build)

- Added a projection of the surrendered gem, a gold sky and seven Divine Powers to the oath. The audio comes from the supplied clips and Minecraft.
- Changed the shape and shading of held Divinitas. Heaven’s Mandate has a dimensional hilt and a raised ivory blade.
- Gold trims persist from the start of the ceremony. The winner gets one enchanted netherite set without Thorns. Previous equipment moves to inventory.

## 0.2.0-honored.5 (local test build)

- The oath projects gold Divinitas after a verified gem exchange. The projection cannot be picked up.
- Added two chain charges, a ward combo, a diving slam and rebound, and a hotbar cooldown display.
- Sneaking with offhand Divinitas grants Haste II and pulls melee targets. Updated the hand model.
- Added checks for a failed oath, a repeated exchange and duplicate copies in private storage.

## 0.2.0-honored.4 (local test build)

- Added raised facets to Divinitas and changed its hand angle and lighting.
- Added Sunline, Gilded Ward and a crouch landing combo with Divine Pulse. The hunt journal shows cooldowns.
- Expanded the playtest with ability checks and a scripted pull against a zombie.

## 0.2.0-honored.3 (local test build)

- Use one gold Divinitas from the oath through the hunt. Old gem IDs resolve to Divinitas on load.
- Preserve the same gem at awakening. Keep the existing armor trim sequence and unlock Divine Pulse during the hunt.
- Check Creative slot moves against the player's quest. Wait for inventory close, login or respawn to replace missing gems in Creative. Remove duplicate, foreign and expired copies.

## 0.2.0-honored.2 (local test build)

- Added a rebindable quest journal with inventory checks, shrine directions, arena entry and awakening controls. Update both client and server.
- Added a shrine near spawn when the terrain permits, arena progress and an assembly countdown.
- Added depth to the four gems and adjusted their position in hand. Fixed duplicate checks while moving a gem.
- Anchored the host during the speech and added two particle pulses around the altar.

## 0.2.0-honored.1 (local test build)

- Added a five-trial race, a separate Divine Arena, bound gems, four transformation stages and a manual altar event.
- Kept the four supplied PNGs intact. A custom item model draws the gem outlines without rectangular backdrops.
- Restored the speech's line breaks and word colours. Small text types above the hotbar with pitched speech sounds.
- Added a packing reminder, candidate-only altar activation, five-minute summons, orbiting stars, vanilla trim visuals, halo and finale knockback.
- Stabilized the lift and landing. The seven stars fan out around the host before converging.
- Seven stars surround a white light. The quiet voice switches to a stronger one for the final two commands. Both use fixed-pitch excerpts from the supplied clip. The remaining cues use vanilla beacon, breeze, trident and warden events.
- Added the hunt, the tablet card, Heaven’s Mandate, Divine Pulse and a lasting penalty after death.
- Added an isolated screenshot scenario and tests. See the design document for provisional balance values.
- Requires Hypercrown 0.10.1-honored.1. Music and multiplayer balance testing are pending.

## Unreleased (0.1.0)

The first version: stages 1 and 2 of the plan, beside Hypercrown's balance pass.

Stage 2:

- **Betrayal windows**: every 14 days at 20:00 for an hour, announced a day ahead (operators can open, close and move
  them). `/defect` switches to the other team (not leaders, not twice in a window, not in the window after defecting);
  defectors are turncoats for a day (a ⚑ in the tab list, and on the tablet), and defections together are announced
  together. `/offer <player> <diamonds>` pays a player from the stash if they defect to you, the diamonds going back if
  not. `/exile <player>`: once a window, a leader makes a member teamless, free to join the other team.
- **Big events**, scheduled by operators a number of hours ahead, one at a time and each once a season, announced at
  once and an hour and ten minutes before, and started only when half of each team is online: **king of the hill** (hold
  a ring of radius 8 alone for 10 minutes), the **resource race** (the first stash to hold a list of eight hard things)
  and the **Lost Vault** (a buried chest 1000 to 3000 blocks out, shown to 128). Prizes, set by operators, go to the
  winning team's players who took part, kept for any offline; by default the named maces.
- **The opening of the End** waits for half of each team to be online. The team that dealt the first dragon more damage
  in all claims its egg, given to its top damager online.
- **Maces**: plain maces can't be enchanted. Four named maces, one of each a world: the Wind Burst Mace (no smash
  cooldown), the Density and Breach Maces (1 minute each) and **The Final Verdict** (all three, 20 seconds), made from
  the other three at Hypercrown's Forging Altar with the Dragon Egg, which is given back.
- **On the Tracker Tablet**: turncoats, the betrayal window, the event (its place pinnable to the radar), the End's
  damage shares and who has each mace, on the Team, World and Relics tabs.

Stage 1:

- **Teams**: two (Red and Blue to start; operators can rename and recolour them), each with a leader. Members' names
  show their team's colour and a "[Red]" tag over their heads, in the tab list and in chat. Teammates can still hurt
  each other. `/tc <message>` talks to your team; `/tc` alone switches your chat to your team.
- **The Team Chest** (an ender chest, four chests and four gold ingots): opens your team's stash, 54 slots shared by
  the whole team, the same from any Team Chest.
- **The player auction**: operators give each player a value and each leader a budget; leaders bid on players one at a
  time in a screen anyone can watch (`/auction`), or with `/bid`. 30 seconds a player, back to 15 on a late bid; each
  bid beats the last by 10; a team can't bid away what it needs for its remaining places. No bids: the player goes to
  the smaller team. Players drafted while offline are told when they join.
- **The combat timer**: hitting or being hit by another player puts both in combat for 3 minutes. No Elytra in combat
  (one gliding closes); rockets still work. A HUD left of the hotbar shows the time left.
- **"mb all"**: when two players fighting each other both say it in chat, their fight is over and they are out of
  combat. Hitting them again takes it back, and anyone else you are fighting still keeps you in combat.
- **The spear's Lunge** (Vanilla Backport) can be used once every 8 seconds; between, a jab is only a jab.
- **The combat log**: leaving in combat is recorded, not punished. `/combatlog` tells moderators how each left: on
  purpose, a crash (excused, from the crash report on their next join), a timeout, a kick, or the connection just
  closing.
- **No freecam**: when a player's camera leaves them, their world goes black until it is back (third person is fine).
  Not for operators, creative or spectators. Hypercrown's `/cam` is held to the same rule. `cameraLock` turns it off,
  and `cameraLockSingleplayer` lets you try it in your own world.
- **Blocked mods**: players with a freecam, x-ray or cheat mod can't join, and are told which to remove. The list is
  `blockedMods`; operators may join with them. Players are told once that their mods and camera are checked.
- **`/cheatlog`** shows operators who was caught by either. Nobody is punished automatically.
- **The season**: `/winter season start`. The Nether opens on day 4 and the End on day 8 (real days); until then
  portals light but don't take anyone through, and say how long is left. Everyone is told when each opens.
- **On the Tracker Tablet**: your team's card (teammates roughly where, to 32 blocks, or offline) and the season's (the
  day, and when the Nether and End open).
