# Honored One handoff

## Winter SMP 0.2.0-honored.13

Minecraft 1.21.1, NeoForge 21.1.264, Java 21. Replace the previous Winter SMP jar. Pair with Hypercrown 0.10.1-honored.1 on both sides. Start a fresh hunt to test the Solar Reliquary. Hunts started in .8 or .9 keep their inventory and play credit. Earlier versions keep legacy equipment and start accruing play credit on upgrade.

- Leave one slot free at awakening. Use the Reliquary in hand to access its single server inventory. It can hold ordinary shulker boxes. Worn gear stays equipped.
- Only an eligible PvP killer inherits Divinitas and the remaining inventory. Items already removed follow normal death rules. Other deaths keep the current holder.
- The hunt requires 48 elapsed hours since awakening and 10 connected hours alive outside spectator mode for the current holder. AFK time counts. A transfer resets only the second clock. At completion leftover stacks are delivered as inventory space opens.
- The Catastrophe gem leaves the hotbar on surrender. Divinitas appears on the gold impact after 215 server ticks. The game prefers the original slot, leaves new items untouched and waits for space when full. Pending delivery survives a restart.
- The oath includes two visible cracks before the old gem shatters, then Divinitas forms in gold sparks and circles the player. The dome opens after the impact frame. The existing heartbeat starts at the shatter, with soft red edge pulses and one brief gold flash at delivery. Set Damage Tilt to zero to disable these overlays. Nearby players see vanilla particles.
- The anonymous oath message types above the hotbar using the supplied normal voice. The local scene follows the recorded cues through the gem exchange, sky fracture and release. Sunline follows moving targets and reels back.
- 20 required server tests passed. Checks include simulated transfers, Crown rejection, both clocks, full inventories and persistence. The client scenario opened the Reliquary, rendered both hand views and exercised combat against a zombie.
- Live multiplayer balance, remote announcement reception and the actual PvP death event still need two-player verification. Try a kill with a full inventory, free two slots and check that the previous holder loses access. The visuals and timing are adaptations.

## Earlier checkpoint

Branch codex/honored-one. Winter SMP 0.2.0-honored.7 with Hypercrown 0.10.1-honored.1, Minecraft 1.21.1, NeoForge 21.1.264 and Java 21. See wintersmp-design.md for setup, dependencies and controls. The local Sunline7-Playtest.zip contains the matching jars. No published release is required.

The last run passed 19 server tests and the client scenario including creative drag, arena return, ceremony, enemy pull, parry and landing combo. Run from the repository root on Windows with a dedicated test profile and the required mods in the run directories.

    .\gradlew.bat :wintersmp:build :wintersmp:runGameTestServer :wintersmp:runUiShots -PuiShotsOnly=honored

Keep the single gold Divinitas and the verified one-time exchange and refund flow. The oath at entry shows the surrendered gem and a gold sky. The winner later triggers the public altar ceremony and 48-hour hunt. The current award equips enchanted gold-trimmed netherite and grants a custom sword. Downward airborne chains slam, sneak adds a lower rebound and charge refund, Shift-use parries, and offhand sneak gives Haste II and melee pull. Human multiplayer balance remains unverified.

## Next work requested, still pending

1. Compare the supplied hypercrown-0.10.0 (4).jar against this branch before changing dependencies. Its filename alone does not establish compatibility. Check NameStyle, ModRegistries.NAME_STYLE and NameGlow for the dye and neon naming system. Confirm synced names on both clients.
2. Make the Divine Powers line global on successful surrender, anonymous, exactly once across dimensions. Keep the visual exchange local. Check DivineEffects.receive and tick for repeated oath bursts and ward cleanup. Align the in-game heartbeat, old gem, break, gold reveal, sky fracture and dialogue to psion.mp4 around 6–30 seconds. Record real playback and check latency. Only use supplied or vanilla effects. No music.
3. Turn the held gem farther sideways in both hands while preserving the gold sprite and GUI. Compare the latest screenshot and the Lunar Client recording ending 145731217.mp4. Preserve the lower rebound and avoid copying server lag.
4. Replace direct equipment grants at final awakening with one owner-only custom shulker with visible effects. Preserve existing worn gear. Give the four gold Flow/Silence pieces individual glowing names, Protection IV, Unbreaking III, Mending, slot-specific max enchants and NO Thorns. Use a fully enchanted vanilla netherite sword. Names and exact kit quantities are open.
5. Research balanced SMP PvP loads. Include nested XP bottle boxes for repairs and finite potion, totem, pearl, breeze rod and cobweb restocks. Suggested design is one server-saved inventory per owner and run with an in-hand menu, allowing ordinary inner shulkers and preventing recursive storage. Avoid global changes to vanilla shulkers. Check creative copies, container clicks, death, full inventory, logout, restart, old saves, hunt end and concurrent access. Replace legacy sword rearm and end reward paths without duplicating loot. Test with two players before tuning.
6. Share screenshots and gameplay video, then push tested changes to this branch. Keep private recordings and local game files out of Git.

## Other ideas, not implemented

Operator-only trial skip, guaranteed shrine by the altar, fragment orbit and Golden Dream sequence. Passive repair and F-key anchor were exploratory. The current shrine may fail to generate. Check J for coordinates. An operator can register a solid Overworld block underfoot with /winter honored shrine ~ ~-1 ~.
