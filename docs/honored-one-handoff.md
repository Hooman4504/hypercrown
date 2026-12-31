# Honored One handoff

## Winter SMP 0.2.0-honored.40

On awakening the hotbar holds Heaven’s Mandate, Sunbreaker, Falling Star, Sunder, wind charges, pearls, golden apples, water and the Reliquary. The offhand holds Divinitas. The backpack includes a shield, Silk Touch pick, Riptide trident, spear, extra charges and pearls, food, XP, three totems, six splash potions and webs. Fresh hunts start with full reserve boxes. Existing hunts keep their current inventory.

The grounding combo deals the stronger follow-up. A successful main-hand counter suspends the target from a golden anchor for five seconds. In open air the first launch carries their center eight blocks above the anchor. Expect three progressively shorter drops before release. A normal launch has no tether. An offhand link plants a hook and pulls after one second. A second chain releases a tethered target early.

Minecraft 1.21.1, NeoForge 21.1.264, Java 21. Keep Vanilla Backport 1.2.2 and Platform 1.4.2 installed. Pair with Hypercrown 0.10.1-honored.5 on both sides. Start a fresh hunt to test the Solar Reliquary. Hunts started in .8 or .9 keep their inventory and play credit. Earlier versions keep legacy equipment and start accruing play credit on upgrade.

- Update Winter SMP on both client and server together. Auction bids from the screen now include the targeted player. Changing a live price or reducing the budget below a valid bid cancels the lot without charging either team.
- During the hunt, `/honored` shows the controls. Right-click a foe to pull them in or Shift + right-click to pull yourself toward them. Try an upward launch from the ground and a second grapple into open air. A level miss from the ground should leave both timers unchanged.
- Shift + left-click to parry. Fire a chain through the ring at a foe during the first 1.5 seconds. It takes 22 ticks to arrive. With Divinitas in the main hand, check for a roughly ten-block launch or a five-second suspension if that foe hit the ward. In the offhand, check for a two-second jump lock and, after a matching parry, a five-second wind charge cooldown.
- Raise the ward while looking down, then throw a wind charge through it. Expect upward and backward recoil. This consumes the ward without using either grapple charge. The visual lasts 3.2 seconds, including the inactive closing phase.
- Awakening equips armor, sword and tools, puts Divinitas in the offhand and the key in slot nine. Old gear goes into Before the Oath shulkers. Existing non-nestable items stay separate. On death the personal boxes still in the vault return to their owner as space opens.
- Right-click to steer during Elytra flight. Shift and grapple down to leave flight and rebound. Looking down reduces horizontal kick to 10%. Holding Divinitas repairs one durability per equipped item every five seconds.
- During the gathering and speech, the courtyard and tower block damage and new combat tags. In chat, mb all or mb NAME removes your contribution to other players’ combat timers. They must reciprocate to release yours.
- Falling Star and Sunder use 45-second per-stack enchantment timers after a smash. Final Verdict uses 20 seconds and standalone Wind Burst uses 10. The ordinary smash still works. See maces.densityEffectSeconds, breachEffectSeconds, windBurstEffectSeconds and verdictCooldown.
- Sunline movement test: compare level pulls at 8, 20, 40 and 56 blocks. Initial horizontal speeds should be about 1.13, 2.14, 3.21 and 3.77 blocks per tick. An airborne second cast retains 48% of lateral and aligned motion, capped at 3.8 blocks per tick.
- Grapple downward while airborne to slam. Hold Shift at cast or landing to rebound. A stationary drop gives a forward kick along your facing direction. Incoming horizontal velocity adds to it, capped at 3.85 blocks per tick. Try two consecutive slams, one with a rebound and one without. Each landing should restore only the charge used for that slam. The other charge keeps its own cooldown.
- /gift <player> offers your main-hand stack for 30 seconds. Click View gift or use /viewgift <sender> for a timed preview. Accept or use /acceptgift <sender> to receive it in an empty slot. Ordinary vanilla items only, both players online and out of combat.
- After sparring, Shift + Q with either item or use /honored return. At any distance, while both are online and out of combat, the previous bearer can accept with /honored reclaim for 20 seconds. This transfers both items and resets play credit as on succession.
- Any non-void hunt death leaves the gem and key together. The first living survival player without the Crown within 1.5 blocks claims the pair. The world stores their position while unclaimed. Void deaths transfer directly to the last eligible online attacker still on the combat timer, otherwise the owner recovers the pair.
- The hunt requires 48 elapsed hours since awakening and 10 connected hours alive outside spectator mode for the current holder. AFK time counts. A transfer resets only the second clock. At completion leftover stacks are delivered as inventory space opens.
- The offering leaves the hotbar at the beginning. The gold projection rises and circles the bearer before two fractures and the shatter. The real Divinitas arrives in the offhand at tick 231. An occupied offhand moves to the old slot or a free slot. Delivery waits safely when full.
- The ten original Catastrophe sprites are unchanged. Worn, cracked, dormant and broken each add one progressively deeper fracture pattern. The projection starts at the offered tier.
- The Pale Court generates on first altar placement. See the design guide for the daily clues, secret upper shrine and one-beacon restoration.
- The anonymous oath message types above the hotbar using the supplied normal voice. The local scene follows the recorded cues through the gem exchange, sky fracture and release. Sunline feeds gold links from the casting hand, tracks moving targets and flashes at contact before reeling in. Terrain casts travel farther and rebounds keep horizontal momentum. The two charges and enemy pull strength remain unchanged. New kits add seven supply boxes and an Eclipse of Heaven shield.
- Oath 31 and 32 are untested. Oath 30 passed all 28 Winter SMP server tests. Coverage includes kit enchantments, full inventory awakening, personal storage, pair persistence, combat forgiveness, aerial grapples and both combo orders.
- Still verify simultaneous pickups and indirect void kills on a live multiplayer server. The scripted client exercises placement and recovery separately from the actual PvP death event.

## Earlier checkpoint

Branch codex/honored-one. Winter SMP 0.2.0-honored.7 with Hypercrown 0.10.1-honored.2, Minecraft 1.21.1, NeoForge 21.1.264 and Java 21. See wintersmp-design.md for setup, dependencies and controls. The local Sunline7-Playtest.zip contains the matching jars. No published release is required.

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
