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

## The altar's ruin

`honored/AltarRuin`; setting `altarRuin`, on. A new world builds a ruin round the Forging Altar: a stone rotunda 27 blocks
across and 20 high, whose north half still stands, dome and all, while the south has come down. It replaces the Pale
Court, a tower from the `codex/honored-one` branch adapted from a downloaded build whose terms don't clearly allow it.

- **Its look.** Stone bricks, andesite, tuff and cobblestone, as the altar's, with oxidized copper on the cornice and
  round the dome's eye; moss, grass and ivy (leaves, and fully grown cave vines: true vines would spread over all of it).
  No lights. Ten columns stand behind the altar's ten pillars. The altar is untouched, and open to the sky.
- **Its file.** `data/wintersmp/structure/altar_ruin.nbt`, 29 x 33 x 29, written by `tools/structures/altar_ruin.py` (which
  can also draw a rough picture). It can be edited in the game with a structure block instead, but running the tool again
  writes over that. The strips that light up are the only chiseled tuff in it, and must stay so.
- **Where.** The nearest dry, fairly level land to (0, 0) with a dry way in from the south, up to 192 blocks out. The land
  is levelled under it and eased to meet it for 8 blocks round. The world's spawn is dry land 24 blocks outside, facing in.
  A world too shallow for the hidden room (a superflat one) gets the altar alone.
- **Existing worlds.** `/winter ruin confirm` builds it round the altar the world has. It clears 14 blocks round.
- **Protected** as the altar is (`AltarProtection.extend`): survival players can't break it or build in it. If the altar is
  moved, the ruin stays behind, unprotected.
- **Waking.** During a ritual the columns light with the altar's pillars, each in its gem's colour; while the Honored
  One's ceremony gathers, one every 30 seconds. Then they go dark.
- **The hidden room.** Behind the altar, under a heap of fallen dome open only on its far side, a ladder goes down to a
  room beneath the altar. Its stone hums "with an energy older than time", always in the same words, and whoever carries a
  catastrophe gem also feels a pull towards it: the gems' power was the Divine Powers' first. It says nothing of the trials;
  the star does that. The chosen can call the ceremony from it.
- **The book.** *The Beginning* by "A Remnant", on a lectern in that room past the stone, tells how the Host made and unmade realms,
  how their remnants became the Divine Powers, and how the Creator bound that power into the Hypercrown (`AltarRuin.PAGES`).
  A lectern with an older text gets the new one when it is opened. It is the first
  of a trilogy. *The Remnants* and *The Hypercrown* are each in about a third of stronghold library chests, added to the usual
  loot (`data/wintersmp/loot_modifiers`). All three texts are in `docs/wintersmp-lore.md`.

Pictures: `gradlew :wintersmp:runUiShots -PuiShotsOnly=honored`, or `-PuiShotsOnly=ruin -PuiShotsSeed=42` for a world of
real land.

## The Honored One

Stage 3 (`honored/`; settings under `honoredOne`). Once a season, one player with a mace can take on five trials, give
up their gem, and be hunted by the whole server for two days. The trials, the ceremony, the powers and
their look were built by a friend of the server on the `codex/honored-one` branch; on merging, the rules were brought in
line with the plan.

**The star** (`honored/Guide`, `client/GuideStar`). While no one is on the trials or hunted, a player who gets a mace by
any means sees a star in the Overworld, day and night, that no one else sees. The crown's holder doesn't. It hangs 900
blocks above the Divine Shrine, never lower than 13 degrees, so it is a compass: low towards the shrine from far off,
overhead when near. It dims over seven Minecraft days of the player's own time online (2 h 20 min), then goes out, and
returns after three real days if they still have a mace. Looking at it for three seconds says, once each time they play:
"You feel something resonate inside you." "Something lost long ago." Ignoring it costs nothing.

**The shrine** (`honored/DivineShrine`). About 4,000 blocks from spawn, in a random direction. The place is looked for when
the first star appears, a chunk at a time, on dry and fairly level ground. A shrine that exists already stays where it is.
Survival players can't break it. `/winter honored shrine <pos>` sets it by hand.

**The Divine Powers** (`client/DivinePowers`, `DivineVoice`). At the shrine the star goes out and they come down: many voices
in one body of light that never keeps its shape, seen and heard only by that player. They fly as an Allay does, from one
spot near the player to another, and dim when looked at while quiet. Their words type out above the hotbar in their own voice, each line moving the last up (Hypercrown's `client/Dialogue`, which
shows the ceremony's lines and every other message to one player too, those with a click). They set each
trial, then do nothing until it is done. They are there only at the shrine: they come down within 26 blocks of it and rise
away past 40, once they have finished what they were saying. Elsewhere during the trials they only watch
(`client/DivineWatch`): every 5 to 10 minutes, the first 1½ to 3 minutes after leaving the shrine, they hang faintly 34 to
62 blocks ahead for up to 20 seconds, where there is a clear view. They fade once looked at for 2½ seconds or come within 22
blocks of, and never show in a fight, in the arena, or to someone not on the trials. During the hunt they are gone: their strength is in the player.

**The seven** (`client/DivineTongue`). The Divine Powers are a council that seeks balance and speaks as one, but any of
them can come forward: Hate (red), Happiness (gold), Shock (mint), Sorrow (cyan), Honor (blue), Dread (violet) and Love (pink), the colours of
their seven lights, small and round so that the changing lines of the body are what is seen (four-pointed stars were tried, but hid the lines and looked sharp and unfriendly). A line of all of them passes slowly through every colour. A line in `ALONE`, or a word in the ceremony
that has a power's colour, is that one's: its colour with a gleam running along it, its pitch and its pace, while its light
grows and leaves the others. Their letters are Divine Voice (`assets/wintersmp/font`, from `tools/divine_font.py`), a cut
down copy of STIX, a Times design under the SIL Open Font License, whose text is in `META-INF`; there is one size for each GUI
scale so that it stays sharp. They pause after punctuation: longest after an ellipsis, whose dots come one by one, then a
question, a full stop, a comma. In the ceremony the pauses only take what a line's fixed time leaves. The voice is synthesized
(`tools/divine_voice.py`).

**The promise.** They ask for the player's own bound gem and say it won't be returned. Dropping it (Q) within a few blocks of
the shrine offers it; until they have been heard for about five seconds, the gem is refused and stays with its owner. It is
then only held (`honored/Vow`, seen in `client/VowScene`), and nothing is spent:

1. The gem floats above the shrine. The Divine Powers part into the seven, small round lights in a level ring round it.
2. They ask at once, and from 3.6 seconds after the drop the player can let go by sneaking for three seconds. It counts only
   from a press made after being asked. Seven marks under the crosshair fill and the ring closes in.
3. While the player makes up their mind the seven come forward one at a time with a line each (`vow.0` to `vow.6`), 6 seconds apart:
   Shock first, the rest in a new order each time. None starts while the player is letting go, and none has to be waited for.
4. Walking more than 8 blocks away, a fight, losing the mace, leaving the server or a minute without an answer (about 20 seconds
   after the last line) gives back that very gem, and it can be dropped again at once. A world that crashes meanwhile has the
   gem down as owed.
5. Let go, the gem doesn't go quietly. The seven race round it and draw its power out for 6.3 seconds. It cracks by
   itself, leaking light and sparks; it beats, each beat sooner than the last, throwing them back and shaking the view; the world
   darkens round it. Everything stops for three quarters of a second (`HUSH`). It goes off (`BLAST`), in a shell the seven
   only just hold and force together, until they let it out as a beam into the sky (`RELEASE`).
6. They are one again, 19 seconds from the drop at the quickest, and stay over the shrine to speak. Once they have said that
   five trials will show whether it was meant (12 seconds later, `BOOK`), the trials' book falls from them to the player's feet,
   where only that player can pick it up. Then they set the first trial. Someone who has gone more than 12 blocks away just gets it.

The blast is only light and sound: it hurts no one and breaks nothing. The shaking follows Hypercrown's `cameraShake` and fades
with distance, and the white flashes are left out with the game's Hide Lightning Flashes setting.

The gem is drawn with the entities; drawn any later, shader packs such as Bliss take it for glass.

Anyone within 96 blocks sees the lights and the gem, but only the player hears the words. The times are in `VowPayload`, the sounds from
`tools/divine_vow.py`. Letting go gives the gem up for good. The
gem's copies become worthless and the player's gem and crown powers are sealed (`CrownContest.excludeRole`). It isn't a
trade: it is a promise of being worthy. A player who finishes no trial for `idleDays` (7) loses their place and
`/honored abandon` gives it up, both without the gem. Only an operator's `/winter honored release` returns it.
Only one player can be on the trials at a time, and no one is told of them.

**The book** (`honored/TrialBook`). *The Five Trials*, a vanilla written book the server rewrites: the trials done, what the
current one asks for and how much of it is carried, and where the shrine is. A lost one is replaced by using the shrine.
The star stays lit during the trials as the way back.

**The trials.** At most one is finished each real day (`oneTrialADay`, by the server's clock), so it takes five days at
least. Using the shrine with everything carried finishes one.

| Trial | What to do |
| --- | --- |
| I • The Call | Offer 16 amethyst shards, 8 gold ingots and 4 ender pearls. |
| II • Trial of the World | Walk inside a naturally generated structure at least 2,000 blocks horizontally from the shrine in the Overworld. Wait for confirmation. Offer a Heart of the Sea, 8 blaze rods, a ghast tear and Dragon’s Breath. |
| III • Trial of Strength | Use the shrine to enter the arena. Personally defeat five Sentinels, one Guardian and one Champion within ten minutes. The winner returns to the shrine. `/honored leave` forfeits an attempt. A death, disconnect or restart also ends the attempt. |
| IV • Trial of Sacrifice | Offer 16 diamonds, 32 gold ingots, 16 emeralds, 1 netherite ingot, 4 ghast tears and 4 echo shards. |
| V • Final Judgement | Hold a mace and bring all four of your own Divine Fragments to the shrine. The mace stays with you. |

Each of the first four gives a fragment, given back if its owner dies with it. The arena is a dimension of its own
(`divine_arena`) and needs a difficulty above Peaceful.

**The warning.** After the last trial only the player knows, for `warningMinutes` (30). Then the hunt begins by itself,
wherever they are (or the moment they are next on, if they log off to wait it out). To be seen instead, they can call the
**ceremony** within that time: sneak and use the Forging Altar with an empty hand. It gathers everyone for five minutes, then
the powers speak for 50 seconds; players within nine blocks are safe until it ends. `/winter honored cancel` stops one.

**For testing** (operators). `/winter honored nextday` skips the wait for the next trial. `/winter honored awaken` takes the
operator to the altar and begins the awakening ten seconds later, with no trials, gem, warning or gathering; it won't take
the place of someone else on the trials, but does work after a season's hunt is over. `/winter honored end` calls a hunt off
with no winner: no bounty or title, a gem given up comes back, and the trials are free again.

**The hunt.** "One of you has been blessed. 48 hours remain." They leave their team, their name turns gold (a scoreboard
team of their own), the Tracker Tablet shows them to 64 blocks, and the server is told each time they come and go. It
lasts `huntHours` (48) real hours and until they have been online for `onlineHours` (12) of them (alive and not
spectating; standing still counts), whichever is later.

They get the **Solar Reliquary**, a bound 27-slot case holding their gear (gold-trimmed enchanted netherite armour,
Heaven's Mandate, the Eclipse of Heaven shield) and supplies for a few fights: 16 golden apples, 16 ender pearls, 32 wind
charges, a totem, 32 golden carrots, 64 bottles o' enchanting, six healing, two swiftness and a fire resistance splash.
The gear is bound to the hunt (`divineGear`): it can't be dropped, stored outside the Reliquary, framed or bundled, and
it goes back in the Reliquary if they die to something that isn't a player.

The powers are in the player, with nothing to hold. The keys are Hypercrown's Move 1 and Move 4 (their gems are sealed), and
cooldowns show above the hotbar. Divinitas is still in the mod, in the creative menu, but nothing gives it.

- **Z** fires Sunline. Pull a visible enemy toward you or grapple solid terrain. Each charge recovers separately. A miss costs nothing.
- **V** raises Gilded Ward. A frontal melee hit launches the attacker and grants two seconds of Speed I. Firing a chain into a foe during the ward lifts them and prevents jumping for five seconds. Either success consumes the ward and resets its cooldown.
- **Aim down while airborne** and cast a terrain chain to slam on impact. Hold sneak before impact to rebound and refund the charge when available. You can still slam while the rebound recharges. Rebounds carry horizontal momentum. A normal grapple still carries fall risk.
- **Sneak** for Haste II and reversed melee knockback. Release sneak to push normally.

Sunline reaches 56 blocks and has two charges of 10 seconds each; the ward lasts 1.5 seconds, 18 seconds apart; the slam
reaches 5 blocks and its rebound is 30 seconds apart. None of them does damage.

**Killed.** A player's kill ends the hunt. It counts whoever struck the blow, else the last player to hurt them, else the
last player they fought within the combat timer, so a push into lava or the void counts, as do effects that name no one.
Sparring bots, creative players and themselves don't. Someone wearing the crown can do it too. The killer and their
teammates within `bountyRadius` (64) share the `bounty` (4 netherite ingots, 2 enchanted golden apples, 2 totems, 8
diamond blocks, 16 golden apples, 64 bottles o' enchanting), kept for anyone offline. The fallen loses the blessing, the
gear and what is left of the supplies, and picks a team.

**Survived.** They keep one piece of the gear, picked from a shelf (`/honored keep`), get the title
"✦ Honored One" after their name in chat and the tab list for good, and pick a team (`/honored join <team>`). The gem they gave up
doesn't come back either way. The next can start next season.

**Off unless turned on:**

- `gemsBreak`: a dormant gem carried by someone the Honored One kills breaks, and they respawn at once. To mend it, hold
  it with a beacon in the offhand, sneak and use the Forging Altar, and stay within five blocks for five seconds.

The Eclipse of Heaven can be made by anyone: on a black banner, in a loom, a yellow vertical stripe, a yellow diamond, a
black roundel, a white flower charge and a yellow border, then craft it onto a shield.

Checked by GameTests (batch `winter_divine`) and `gradlew :wintersmp:runUiShots -PuiShotsOnly=trials` (the star, a real search for
the shrine, the greeting, the book), `-PuiShotsOnly=vow` (a gem taken back, then given up) and `-PuiShotsOnly=honored` (the ruin,
arena, ceremony, moves, survival and keepsake), in a real client. Not checked with real players: a kill, the balance of a
hunt, the days passing, and Sodium or Iris.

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
| Wind Burst Mace | Wind Burst III | none | king of the hill |
| Density Mace | Density V | 1 minute | the resource race |
| Breach Mace | Breach IV | 1 minute | the Lost Vault |
| The Final Verdict | all three | 20 seconds | the three, at the Forging Altar |

After a smash the mace hits as a plain mace, without its Breach too (Hypercrown's `breachOnlyOnSmash`), until its cooldown is over (shown on the hotbar), set by `maces.*`. They
don't burn, and the tablet's Relics tab says who carries each. No smash takes more than 80% of a fully armoured player's
full health (Hypercrown's `maceSmashCap`), The Final Verdict's included.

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
maces taking Mending only, a smash starting the cooldown and the Wind Burst mace having none; The Final Verdict's rite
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
