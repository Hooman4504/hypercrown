# Changelog

Winter SMP's versions, newest first. The version is `winter_version` in the root `gradle.properties`; it is released
with the Hypercrown version it was built with, which it requires.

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
