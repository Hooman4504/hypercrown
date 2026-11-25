# Changelog

Hypercrown's versions, newest first. The version is set by `mod_version` in `gradle.properties` and ends up in
the jar's name (`build/libs/hypercrown-<version>.jar`) and in the game's mod list.

Numbering: `0.x` while the mod is still being built; `1.0.0` when it goes on the server for real. After that, the
middle number goes up for new features and the last one for fixes only.

Versions 0.2.0 to 0.8.0 were filled in afterwards by comparing the builds saved in Downloads
(`hypercrown-2.0-SNAPSHOT.jar` to `hypercrown-8.0-SNAPSHOT.jar`, plus `hypercrown-v6.7.jar`); inside, every one of
them still called itself `1.0-SNAPSHOT`. The dates are when each jar was built.

## Unreleased

- **Pocket Dimension** (Void Emerald, move 3): G opens a 30-second gateway to your own pocket dimension, a 256 × 256
  floor with a black sky, glowing edges and tears in space. Anyone can follow you in; a way out near the middle takes
  each back to where they came in.
- **Shooting Star** (Celestial Sapphire, move 3): 5 minutes of elytra-like flight without an elytra. Sprint is the
  throttle, up to 3.5× elytra speed; breaking the sound barrier booms; crashing at speed leaves a crater and a shockwave.
- The crown contest and Soul Shards name the pocket dimension properly.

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
