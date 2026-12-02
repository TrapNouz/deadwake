# Zombie Survival Mod: Design Plan

A Project Zomboid-style survival mod for **Fabric, Minecraft 26.3** (Mojang mappings, `net.fabricmc.fabric-loom`, Java 25).

**Core idea:** zombies are everywhere and dangerous in groups, but they are **slow**, so a careful player can still loot, sneak and escape. The world gets harder every day.

All numbers below are starting values. Every one of them goes in the config file so it can be tuned.

---

## 1. Zombies (vanilla zombies, modified)

We keep the **vanilla Zombie** (and Husk/Drowned variants) as the walker. We change its stats and behaviour with attribute modifiers and a few mixins. Three stronger kinds were added later as zombie subclasses (see section 8), so everything below applies to them too.

| Change | How |
|---|---|
| Slower movement (shambling) | Movement-speed attribute modifier applied on `ServerEntityEvents.ENTITY_LOAD` (fixed modifier ID, so it never stacks) |
| Don't burn in daylight | Mixin cancelling `Mob#burnUndead` (config toggle) |
| Lower follow range at day, higher at night | Recomputed every few seconds by a server tick handler |
| Vanilla door breaking removed | Mixin so vanilla `BreakDoorGoal` is never added; our own goal replaces it (see section 3) |
| No reinforcement-spawn chaos early | Vanilla "spawn reinforcements" chance scaled by day tier |

**Speed guide:** a vanilla zombie's speed is about 0.23 (close to a walking player). Real walking speed is about 44 × speed² blocks a second (the stat is applied twice), so small changes matter. We start at **0.21 on day 1** (1.9 b/s, under half a walking player's 4.3) and reach 0.27 by day 30 (3.2 b/s). The cave boost multiplies real speed, so it raises the stat by √2 for 2x.

---

## 2. Spawning: dangerous but lootable

Goals: lots of zombies in the world, **but never 7 on top of you at spawn**.

- **Spawn safe zone:** no zombie spawns within **48 blocks of world spawn during day 1**. The safe zone shrinks each day and is gone by day 4.
- **Per-player soft cap:** a custom spawner counts zombies within 64 blocks of each player. It only adds zombies when below the cap for the current tier.
- **Minimum spawn distance:** at least **24 blocks** from any player, and out of the player's line of sight when possible. Zombies "arrive" instead of popping in beside you.
- **Daylight spawning:** zombies also spawn by day (fewer than at night). The world never feels safe, but daytime is the looting window.
- **Groups, not blobs:** spawns come in small clusters of **1–3** (later tiers: 2–5), spread out so you can pick a path between them.
- Vanilla monster spawning stays on for other mobs. Vanilla zombie spawn weight is reduced so our spawner controls zombie numbers.

---

## 3. Difficulty over days

A world day counter (`level.getDayTime() / 24000`) is stored in a `SavedData`, so it survives restarts and `/time set`, unless a config option makes it follow the clock instead.

| Tier | Days | Speed | Health | Damage | Cap / player | Group size | Bite chance | Notes |
|---|---|---|---|---|---|---|---|---|
| 1 | 1–3 | 0.21 | 20 | 4 | 10 | 1–3 | 6% | Safe zone active |
| 2 | 4–7 | 0.22 | 22 | 4 | 13 | 1–3 | 8% | Small hordes possible |
| 3 | 8–14 | 0.23 | 26 | 5 | 16 | 2–4 | 12% | Night hordes |
| 4 | 15–29 | 0.25 | 30 | 6 | 20 | 2–5 | 15% | Hordes follow noise |
| 5 | 30+ | 0.27 | 34 | 7 | 26 | 3–6 | 20% | Endgame |

- **Hordes:** from tier 2, a random night event spawns a horde of **10–25** zombies at 60–80 blocks out. The horde walks toward the player's last loud noise. This is what makes the door-breaking threshold matter.
- On each day change, a chat or action-bar message reports the tier (for example: *"Day 8. They are getting restless."*).

---

## 4. Door breaking (horde-only, with animation)

**Rule:** a single zombie can't break a wooden door. **About 10 zombies** pushing together can.

### Mechanics
- A custom goal, `HordeBreakDoorGoal`: a zombie whose path to its target is blocked by a closed door walks to it and starts pounding.
- A server-side `DoorDamageTracker` (a `SavedData`) stores `BlockPos → damage` for every door being hit. The lower half of the door is the key, and both halves share the damage.
- About once a second, the tracker counts how many zombies are pounding each door (within 2 blocks and holding the goal):
  - **Fewer than 10 zombies:** the door **holds**. It shakes and makes noise but takes no damage. Old damage slowly heals back.
  - **10 or more zombies:** the door takes damage each second, equal to the number of zombies. More zombies means a faster break.
- **Door HP** (config):

| Door | Min zombies | HP | Break time with 10 |
|---|---|---|---|
| Wooden door | 10 | 200 | ~20 s |
| Wooden trapdoor / fence gate | 6 | 120 | ~20 s |
| Iron door | 20 | 600 | ~30 s with 20 |
| Barricaded door (later phase) | +5 | +300 | slower |

### Animation and effects
Vanilla effects, so no client mod code is needed:
- **While being hit:** `level.destroyBlockProgress(id, pos, stage)` with stage 0–9 from `damage / maxHP`. This shows the **crack overlay growing on the door**, on both halves.
- **Each pound:** the wooden-door-attack sound (`LevelEvent 1019`, the vanilla "zombie banging door" sound), and the attacking zombie swings its arms.
- **Shake (holding phase):** a few small block-dust particles, so players can see the door being tested even when it isn't breaking.
- **When destroyed:** the door-break sound (`LevelEvent 1021`), a burst of block-break particles (`LevelEvent 2001`, using the door's block state), both halves removed, and a few planks or sticks dropped. The zombies then pour through.
- **Stretch goal:** a real wobble or rattle animation on the door model, using a client mixin on the block renderer.

---

## 5. Infection and cure

### Getting infected
Every zombie hit rolls for a wound type:
- **Scratch** (common): 7% infection chance.
- **Laceration** (less common): 25% infection chance. Bleeds.
- **Bite** (the day-tier chance from section 3): **100% infection**.

Armour lowers the wound roll. A full set of leather armour cuts scratches and lacerations a lot and bites a little.

### Stages
Stages are measured in in-game time. One Minecraft day is 20 real minutes.

| Stage | Time after infection | Effects |
|---|---|---|
| 0 Incubating | 0 – 0.5 day | None. The player doesn't know yet (only "you were bitten / scratched"). |
| 1 Fever | 0.5 – 1.5 days | Occasional nausea, hunger drains faster, HUD icon appears |
| 2 Sickness | 1.5 – 2.5 days | Weakness, slowness, no natural regen |
| 3 Terminal | 2.5 – 3 days | Heavy debuffs, blurred vision overlay, slow health drain |
| Death | 3 days | Player dies **and rises as a zombie** wearing their armour and holding their item, with their name on it |

State lives in a Fabric **data attachment** on the player (persistent and synced to the client for the HUD).

### Cure (rarer and harder the later the stage)
- **Disinfectant + bandage** within stage 0 (before the fever starts): cures it. Teaches players to treat wounds fast.
- **Antibiotics** (rare loot, or crafted from rare parts): cures stage 1. Pushes stage 2 back to stage 1.
- **Zombie Cure Serum** (very rare loot, or crafted from a golden apple, fermented spider eye, ghast tear, and a "zombie blood sample" dropped by zombies): cures any stage up to 3. Leaves the player weak for a short time.
- Bandages also stop bleeding from lacerations.

---

## 6. Other systems (from the original plan)

- **Noise:** sprinting, breaking blocks, combat, doors and later firearms emit noise with a radius. Zombies walk to the last noise they heard. Sneaking is near-silent. Hordes are drawn by noise.
- **Survival needs:** a thirst meter (with water purification), fatigue, bleeding, and food spoilage. Each one is togglable.
- **Loot:** abandoned houses, shops, pharmacies (the antibiotics source) and gas stations as world-gen structures with custom loot tables.
- **Base defence:** barricade planks on doors and windows (they add HP and raise the minimum zombie count), plus melee weapons with durability.
- **Config:** a JSON config with every number in this document, plus Mod Menu and a config screen.

- **Caves:** when a player is underground (no sky, 8+ blocks below the surface) the spawner looks for dark cave floor 16–40 blocks away and within 16 blocks up or down. Every second, zombies underground get attribute modifiers (2x speed, 2x damage, 1.5x health); the modifiers are removed when they reach the surface.
- **Wounds:** the hit point comes from the projectile or the attacker's line of sight, and is split into head, arm and body zones. Injuries are a synced data attachment. The client hides the lost model parts, draws blood and stump overlays, and adds a flinch to the hit animation.
- **Death physics:** the server records which way the body falls (away from the killing blow) in a synced attachment and keeps the corpse for 80 ticks. On the client the body is a ragdoll (`client/ragdoll`): 13 Verlet points (a rigid torso of neck, shoulders, hips, chest, back and centre; head, hands and feet on bones) built from the model's pose the frame it dies, kicked away from the blow (strongest at the top) plus some of its own stagger, stepped 4 substeps a tick with 8 constraint passes, collided as spheres against the block collision boxes around it, with friction on contact, and frozen once it has lain still for 12 ticks. Joint limits are minimum distances (head to chest and back, feet to chest and back, feet to the other hip) so necks and hips can't fold the wrong way. Each part is drawn along a frame from its bone and the shoulder line, turned by how much that frame has turned since death, in model space with the body's yaw left out (the renderer's rotation is skipped while a ragdoll poses it). Crawlers keep the old limp fall; with ragdolls off, dying zombies topple as a rigid body pivoting on their feet. Severed parts are a small non-saved `deadwake:body_part` entity with gravity, bounces, friction and client-side tumbling, removed after 20 seconds.

---

## 8. Infected kinds, weapon marks and wandering hordes

### Kinds
`CrawlerZombie`, `RunnerZombie` and `SburgZombie` extend `Zombie`, so tiers, injuries, noise, door pounding and hordes all work on them. Their stats are the day's walker times a per-kind multiplier (`crawler`, `runner`, `sburg` in the config). Speed multipliers are for real speed, so the stat takes the square root.

| Kind | Chance per spawned zombie | Real speed | Health | Damage | Special |
|---|---|---|---|---|---|
| Crawler | 12% from day 1, ramping to 22% over 10 days | 1.35x | 0.6x | 0.8x | 0.7 blocks tall; a hit gives Slowness III for 2 s |
| Runner | 6% from day 3, to 20% over 12 days | 2.4x | 0.75x | 0.9x | Shriek on spotting a target, leap goal |
| Sburg | 2.5% from day 6, to 7% over 20 days; max one per group | 0.75x | 4x | 1.7x | Spit goal: 18-tick heave, then a molten bile projectile (4 damage, sets on fire, lights the ground if mobGriefing) |

In daylight, runner and sburg chances are multiplied by 0.3. Specials never carry gear, never become drowned and never call reinforcements.

**Models and skins** come from `tools/generate_zombie_models.py`. It defines each body as boxes, packs their UVs and paints 2-pixels-per-unit textures with 3D procedural noise (skin, rot, veins, clothes, blood, stumps, the sburg's glowing seams). It writes the model as JSON, which the game loads, so geometry and skin always match. Sounds come from `tools/generate_zombie_sounds.py` (formant-filtered voices, bubbling, retching, splats, a distant horde, a door crash).

### Weapon marks
On each hit to the head or torso, the server traces the blow into the part's box (in the model's own space, undoing the renderer's flip, scale and head turn) and stores a mark: part, face, position on the face, angle and weapon type (axes chop, swords slash, blunt items crush, picks/spears/tridents pierce, arrows hole). Marks are a synced, saved attachment (up to 8).

The client rebuilds a marked box from half-unit voxels, removes the voxels each weapon's profile cuts away (a deep wedge, a long shallow line, a bowl, a narrow shaft) and draws the outside with the model's own skin (texture coordinates taken from the box's polygons) and the walls with layered flesh: skin edge, then bone (the skull on a head), then darker tissue. Skin next to a wound is tinted with blood. The plain box is hidden while it is marked (armour models are untouched).

### Falling doors
A broken door becomes a `FallenDoor` entity: the closed door's two halves, pivoting on the panel's bottom edge away from the zombies that pushed it (needs two clear blocks; otherwise the other way; if neither, the old splinters-and-sticks). The fall is a simulated rigid plank: gravity tips it faster and faster, then it bounces and settles. It is saved settled, and hitting it gives the door back.

### Time of day (3.8)
See section 9.

### Wandering hordes
From day 2, checked every 10 s per player: no chance during a half-day cooldown after the last one, then 0.6 a day, rising by twice that rate per day overdue. A horde of 7–11 (growing by tier) spawns together 40–140 blocks away (uniform distance, any direction). Members share a destination 24–48 blocks on; when the group's middle reaches it, they pick the next, mostly keeping their heading. They keep normal targeting, so they notice players who come near. The player hears a distant horde from its direction and gets a rough direction and distance.

## 9. Smooth days, the daily rhythm, gunfire and the day panel (3.8)

`difficulty/Threat` turns the clock into numbers. The day is `clock / 24000 + 1` with its fraction; the hour is `(clock % 24000) / 1000 + 6`.

- **Smooth days:** every tier field is interpolated between its tier's start day and the next tier's, by the exact day. Night hordes still begin on the first tier with a horde chance. Zombie stats are refreshed every in-game hour. `gradualDays = false` restores the steps.
- **Daily rhythm:** `dailyRhythm` holds the share of the night limit at 06, 09, 12, 15, 18, 21, 00 and 03 (default 40/25/30/45/70/100/100/75%), interpolated linearly. The limit is `nightLimit(day) * share(hour) * (1 + noiseRaisesLimit * alarm)`, rounded. A group may spawn every `spawnIntervalTicks` at night and twice that by day, sliding with the night strength.
- **Night strength** is 0 from 09:00 to 18:00, eases up 18→21, is 1 until 06:00 and eases down 06→09. The night speed and damage modifiers and the runner/sburg daylight factor scale with it; modifiers are refreshed in 1/20 steps.
- **Morning thinning:** every 10 s from 06:00 to 09:00, each eligible zombie (40+ blocks from every player, not seen by any, no target, not persistent, not in a roaming horde) leaves with a chance that removes `morningThinningShare` (70%) of them by 09:00.
- **Wandering hordes** carry their end time (`HORDE_UNTIL`, saved). Until then, `Mob#checkDespawn` is skipped for members. Every 10 s a horde with no player within 160 blocks leaves all at once, and one whose time is up loses its tags and becomes ordinary zombies. One active horde per player.
- **Gunfire:** a mixin on `ServerLevel#playSeededSound` checks every sound's id. A non-vanilla id whose words include a shot word (shoot, shot, fire, gun, rifle, pistol, shotgun, blast...) and no quiet word (reload, dry, click, ambient, inspect...), played within 4 blocks of a player, is a shot. So is a non-vanilla projectile owned by a player whose id isn't an arrow, bolt or thrown thing. A shot is a 48-block noise, raises the alarm of every player in range by 0.12 (the alarm fades by 1 an in-game hour), and turns wandering hordes within 96 blocks toward it. Door pounding raises the alarm too.
- **Day panel:** the server sends each player a `HudState` (tier, current limit, limit ÷ night limit, alarm) once a second when it changes. The client reads the day and time from its own clock, draws the panel (`DayHud`) and plays the new-day announcement: title fades in with its letters drawing together (650 ms), holds, then flies into the panel (900 ms), with a bell toll.

## 10. Walker skins (3.9)

A built-in resource pack, `resourcepacks/walkers` in the jar, is registered through Fabric's `ResourceLoader.registerBuiltinPack` and enabled by default. It holds `assets/deadwake/textures/entity/walker/zombie_N.png` and `husk_N.png`, painted by `tools/generate_walker_skins.py` on vanilla's 64x64 zombie layout at 128x128. The painter uses the same 3D noise and cloth/skin/blood painters as the crawler, runner and sburg.

The client counts the skins present (`WalkerSkins`, recounted when the selected packs change) and picks one per zombie from its UUID. Mixins on `AbstractZombieRenderer#getTextureLocation` and `HuskRenderer#getTextureLocation` swap vanilla's texture when a skin exists. Babies, drowned, zombie villagers and Deadwake's own kinds keep theirs. Severed parts record their zombie's UUID, so they use the same skin. The blood and stump overlays share vanilla's layout, and the weapon-mark mesh samples whatever skin is drawn, so all damage visuals line up.

## 11. Zomboid spawning, the helicopter, horde nights, blood scent, loot and the breacher (3.10)

The player asked for spawning "similar to Project Zomboid". In PZ the map is populated when it loads, by how much is built there; the dead stay put and a cleared area stays clear, apart from a slow respawn into cells nobody has seen for a while. So `spawn/Population` replaces the around-the-player spawner by default:

- **Populated chunks.** Each loaded chunk near a player (within 10 chunks, at most 12 a second per player, never closer than 28 blocks) is filled once and marked with a persistent chunk attachment. Its kind decides the average: a village structure reference makes it a town (2.4 a chunk; half the spots are searched downward from the roof, so some are indoors), any other structure 1.2, open land 0.35, forests 0.15, mountains or anything 50 blocks over sea level 0.1, water 0. One chunk in five also gets a group of 2 to 4 on a dark cave floor. Within 40 blocks of the world spawn it's a quarter as dense.
- **Residents.** Each one carries its home region (a 64x64 area) in a persistent attachment. The despawn mixin skips residents, so they're saved and reloaded with their chunk. Deaths lower their region's count.
- **Regions** (persistent on the overworld): the first population, how many of them are alive, how many are owed back, and when a player was last within 128 blocks of the centre. Every 72 in-game hours, each region unseen for 16 hours is owed `ceil(first population x 10% x growth)`, capped so it never holds more than it started with. They're placed in the region's loaded chunks while players keep their distance.
- **Growth:** 1.0 on day 1 to 1.5 on day 28 (PZ's population start and peak multipliers), for new chunks and respawns.
- Stats, the night boost, kinds, noise, blood scent and wandering hordes work as before. Morning thinning and the old night hordes are part of the old spawner, which stays as `spawnMode: around_player`.

**The helicopter** (`spawn/Helicopter`): PZ's event comes once between day 6 and 9, 9 AM to 7 PM, and drags the dead toward the player. The world picks a day and hour once (persistent). The helicopter starts as far out as the server is running entities (up to 150 blocks), flies in, then circles 26 blocks out and 30 up over the player at 0.7 blocks a tick for 3 minutes, its centre drifting after them. Every 2 seconds it's a loud noise with a 150-block radius, and it turns wandering hordes in range. Then it climbs away and is removed before it reaches unticked chunks. Its model (`tools/generate_helicopter.py`) is an olive-drab utility helicopter built from boxes at half size and drawn at twice, with a spinning four-blade rotor and tail rotor, nose-down pitch and a bank into the turn. Its sound (`tools/generate_helicopter_sound.py`) is a seamless 2-second loop: 17.5 blade slaps a second over a tail-rotor buzz and turbine whine, heard from about 220 blocks.

**Horde nights** are off by default (`hordeNightEvery` 0), as the player chose. **Blood scent** leaves a drop every 2 seconds while bleeding, lacerated or bitten, or below half health; idle zombies within 20 blocks follow the freshest drop. **Loot** is a per-skin list (so a nurse carries medical supplies), rolled only on a player kill. **The breacher** remembers who it was after for 15 seconds after losing sight of them; if it barely moves for two checks while hunting, it smashes a 3 x 4 x 3 hole toward them.

## 12. Voice (4.0)

**Voice:** `client/voice/Microphone` opens the default input line (16 kHz mono) on a background thread and computes the RMS level of each 50 ms chunk in dBFS, smoothed (fast attack, slow release). The buffer is overwritten each time and never kept. The threshold maps -60 to -20 dBFS, and loudness scales from there to a shout at -6 dBFS. While over the threshold, the client sends that loudness four times a second at most. The server (`voice/Voice`) rate-limits it and makes a player noise of 4 to 24 blocks (on a square curve, halved while sneaking).

## 13. Airdrops (4.1)

`airdrop/Airdrops` plans the next drop (a clock time between 09:00 and 17:00, every `airdropEveryDays`, from `airdropFirstDay`) in a persistent attachment on the overworld, with the drops still falling or smoking. A drop picks a dry, open landing spot 120 to 300 blocks from a random player (loading that chunk once), and sends a `AirdropPlane` over the player heading that way. The plane flies straight at 1.4 blocks a tick, 80 up, from as far back as the server is running entities, and is removed before it reaches unticked chunks. If the landing spot is ticking, a `FallingCrate` sinks 60 blocks at 0.15 a tick under its parachute (drawn as an eight-gore dome with rigging lines, rocking). Otherwise the manager lands it when that time is up; a crate left mid-air by a save also lands on time. Landing places a `SupplyCrateBlock` (a 27-slot container block with its own block entity) with the `chests/supply_drop` loot table and a random seed. It makes a 64-block loud noise, turns wandering hordes, spawns a few zombies 8 to 22 blocks round it (residents with zomboid spawning) heading for it, and keeps a column of campfire signal smoke going for 6 minutes (sent as long-distance particles to players within 600 blocks). Models, textures (`tools/generate_airdrop.py`) and sounds (`tools/generate_airdrop_sounds.py`: a seamless four-engine drone built from detuned propeller harmonics and turbine whine over a roar, and a heavy wooden crash) are made from code.

## 14. Starting sidearm (4.2)

`start/StarterKit` gives each player, once per world, a pistol and spare rounds from Timeless and Classics Zero when it is installed. There is no compile dependency: on joining (`ServerPlayConnectionEvents.JOIN`), if the `tacz` mod is loaded and its `tacz:modern_kinetic_gun` and `tacz:ammo` items are registered, it builds them as TaCZ stores them, with `GunId`, `GunFireMode` (`SEMI`), `GunCurrentAmmoCount` and `HasBulletInBarrel` in the gun's custom data and `AmmoId` in the ammo's. Defaults are the Glock 17 with 17 rounds, one chambered, and 34 spare 9mm. A persistent player attachment kept through death (`starter_kit_given`) records it, and is only set once something was given, so adding TaCZ to an existing world still arms players. What doesn't fit in the inventory is dropped at their feet.

## 15. Gradual spawning, the bunker and the rotcap (4.5)

**Gradual spawning** (`spawnMode: "gradual"`, the default) runs in `ZombieSpawner`: a ramp `smoothstep(hours / gradualRampHours)` from the first morning scales both the per-player limit (`Threat.limit` times the ramp, raised by noise) and the arrival rate (`gradualPerHour` times the ramp times the day's night limit over day 1's, times `1 + gradualNightBoost * nightStrength`). Once a second each player accrues `rate / 50` (an in-game hour is 50 s); whole arrivals spawn out of sight, at most `gradualMaxGroup` together, and the account is capped at 1 while the limit is reached. Night hordes need the full ramp and wandering hordes half. A shared `inSafeZone` check (the bunker's radius, or the old first-days radius round the world spawn) guards every placement, cave spawns included.

**The bunker** (`bunker/Bunker`) is built on the first server start of a world (game time under 1200 ticks) under the first dry, solid ground found spiralling out from the world spawn, 10 blocks down where the ground allows: a 9x9x3 room in worn stone brick, a ladder shaft lined with brick up to a concrete hatch house with an iron door and two buttons, bunks, a chest and barrel on `chests/bunker`, lanterns and a fallen one's chain over `shattered_glass` (a thin, non-full block, cutout by its texture's alpha, with an occasional crunch). Its site is a persistent overworld attachment; players get a `bunker_arrived` attachment (kept through death) when first put inside, and are put back after a death with no respawn point. Once a second, hostile mobs inside the room or shaft (two boxes) are moved outside and lose their target; breachers skip its blocks.

**The rotcap** (`RotcapZombie`, kind `ROTCAP`) drops a player target it can't sense: within 4.5 blocks (1.6 sneaking), or a player sprinting or with noise alarm above 0.05. Its follow range is 48. Hits add Slowness III for 1.5 s; death sends spore particles and gives Nausea within 3 blocks with a `rotcapSporeInfectionChance` of infection. Model and skin come from `tools/generate_zombie_models.py` (rotated shelf plates on the head part, so severed heads keep them), sounds from `tools/generate_rotcap_sounds.py` (pulse-train voices through formant filters, a phlegm rattle and gurgles), and its walk from `KindModel.stalk`.

**Compatibility:** `EmfCompat` registers EMF vanilla-model and pause conditions for ragdolling zombies through reflection; `VoiceChatCompat` is a Simple Voice Chat plugin (entrypoint `voicechat`, API compile-only) that decodes each microphone packet, measures its loudness (`Voice.decibels`, `Voice.loudness`) and calls `Voice.heard` on the server thread; the client microphone stays off when the mod is present. Jars in `compat-mods/` join the dev and test runtime.

## 16. A dangerous day 1 and the Realistic preset (4.6)

The gradual ramp is now 0 for `gradualGraceHours` (1), then `gradualStartShare + (1 - gradualStartShare) * smoothstep(t)` over the rest of `gradualRampHours` (48), so day 1 starts at 35% of full strength. `WanderingHordes` spawns a first-night horde once per world (an overworld attachment, `first_night_horde`) between 13000 and 14000 clock ticks on day 1, `firstNightHordeMin`..`Max` strong, 60 to 110 blocks from each survival player, through the same roaming horde code; wandering hordes are no longer gated on the ramp. `realistic` zeroes the sburg and rotcap chances in `ZombieSpawner.pickKind` and stops `BreacherSpawner`.

## 17. Backpacks (4.7)

`backpack/Backpacks` keeps the worn backpack in a persistent player attachment (`back`, an ItemStack, kept through death) and, for everyone to see, its tier in a second one synced to all players (`back_tier`), brought in line with the first once a second. `InventoryMenuMixin` adds a `BackSlot` after every vanilla slot of the player's inventory menu (at 77,44, so no vanilla index moves), backed by a one-slot container that reads and writes the attachment, and handles shift-clicks to and from it; `CreativeSlotMixin` lets the creative inventory's slot packets reach it, and `CreativeInventoryMixin` moves it to 127,20 in the creative inventory tab. Its frame is drawn by `InventoryScreenMixin` and `CreativeInventoryMixin`. The contents live on the item in the vanilla `container` component, so upgrades are data recipes that copy components (`crafting_transmute` with a `material_count`, and `smithing_transform`). The B key sends a payload; the server opens a `BackpackMenu`, a `ChestMenu` of the tier's rows whose slots refuse items that can't go in container items, over a container that writes every change straight back onto the worn stack and stays valid only while that stack is still on the player's back. Clients see a plain chest screen. `PlayerMixin` drops the backpack in `dropEquipment` unless `keepInventory`. `BackpackLayer` draws the pack on players and mannequins from the body's pose, scaled per tier from the back and pushed out over a chestplate, with the shoulder harness unscaled; the model, the five textures, the 3D held model (the same boxes as block-model elements on the same texture), the icons and the slot sprites come from `tools/generate_backpacks.py`.

## 18. The bunker entrance and the apocalypse HUD (4.8)

`Bunker.hatchHouse` builds a 5 by 5 concrete house (3 by 3 inside, its floor at the ladder's top) whose north wall carries the ladder, which reaches a block above the floor. The iron door is in the south wall, three blocks from the ladder, and both buttons are on the wall block east of it (one on each face), the usual vanilla wiring: a button powers the block it's on, which powers the door beside it. Before 4.8 the inside button hung in the middle of a one-block house, touching nothing next to the door. If the ground in front is lower, a landing and stone brick stairs lead down. `Site.entrance()` joins the room and the shaft as the inside that hostile mobs are put out of. On server start, `repairOldEntrance` finds an old-style bunker (an iron door just south of the hatch) and puts a button right beside the door's upper half.

The HUD art (`tools/generate_hud_art.py`) is painted at twice the GUI density: the day panel as one image with a 4-pixel margin for its tape and drips, a 32-pixel steel plate drawn by `HudArt.plate` as fixed corners and rim with a tiled middle, a duct tape strip, a 9-pixel skull, and a white vignette of edge grime, splatters and corner drips. `VignetteHud` draws the vignette after vanilla's misc overlays (under the hotbar), tinted blood red below 40% health with a double-beat pulse and a flash on hurt, and green by infection stage.

## 19. The bunker hatch (4.9)

New bunkers end their shaft under a spruce trapdoor (facing south, top half, like the ladder) in a 3 by 3 gray concrete collar one block above the hatch level; an open trapdoor directly over a ladder with the same facing is climbable in vanilla, so no redstone is involved. `levelGround` flattens the ground out to a block past the wall (filling hollows with dirt and clearing humps), the yard floor is gravel, coarse dirt and cobblestone, and a ring of cobblestone and mossy cobblestone wall three blocks out (two high at the corners, lanterns on the north ones) has a spruce fence gate in the south side; wall and gate states are recomputed from their neighbours after placing. `stepsDown` walks south from the gate and places stone brick stairs wherever the ground falls more than a block. `Site.yard()` replaces the entrance room box for ejection (it also covers a 4.8 entrance room), and `Site.shell()` grows to cover the yard so breachers can't break the wall.

## 7. Build order

| Phase | Deliverable | Status |
|---|---|---|
| 0 | Project scaffold, mod loads in dev | Done |
| 1 | Vanilla zombie tweaks (speed, sun, attributes) + day counter + tier table | Done |
| 2 | Custom spawner: safe zone, caps, distance, groups, daylight spawns | Done |
| 3 | Door breaking: tracker, horde threshold, crack animation, sounds, break effects | Done (wooden and iron doors) |
| 4 | Infection: wounds, stages, HUD, death → zombie | Done |
| 5 | Cures and medical items (bandage, disinfectant, antibiotics, serum) | Done, plus medical chest loot |
| 6 | Hordes + noise system | Done |
| 7 | Loot structures (abandoned houses, pharmacies…) | Not started; medical loot uses vanilla chests for now |
| 8 | Needs (thirst, fatigue), barricades, weapons | Not started |
| 9 | Polish: sounds, advancements, config screen, balance | Not started |
| 10 | Cave zombies (spawning underground, 2x speed and damage) | Done |
| 11 | Visible wounds: blood, flinching, decapitation, severed arms | Done |
| 12 | Physics death fall and flying body parts | Done |
| 13 | Wound HUD with timers, effect and item tooltips, health bars with danger skulls, no baby zombies | Done |
| 14 | Mod Menu entry, icon and in-game settings screen | Done |
| 15 | Glass settings screen: sidebar, search, cards, animated controls | Done |
| 16 | 3D medical items with use animations (first and third person) | Done |
| 17 | Medical item sounds timed to the animations | Done |
| 18 | Two-handed, step-by-step first-person medical animations | Done |
| 19 | Settings clicks that never arrive as events (OneConfig on macOS) are read from the window | Done |
| 20 | Crawlers, runners and sburgs with their own models, skins, animations and sounds | Done |
| 21 | Weapon-shaped wounds carved into heads and torsos | Done |
| 22 | Broken doors fall flat and stay down | Done |
| 23 | Easier days, harder nights; wandering hordes | Done |
| 24 | Smooth days, daily rhythm, morning thinning, lasting hordes | Done |
| 25 | Gunshots from any mod are loud and draw more | Done |
| 26 | Day panel with the new-day announcement and threat meter | Done |
| 27 | Deadwake Walkers: 12 zombie and 4 husk skins, kept per zombie | Done |

Trapdoors and fence gates are not breakable yet; zombies treat them as walls.

### How it's tested
`./gradlew runClientGameTest` starts a real client, creates a world and runs 31 end-to-end checks, taking screenshots along the way:
- tiers, daylight and the spawner rules
- noise
- door breaking
- each wound type and medical item
- milk
- zombie blood
- dying while infected, including that no items are duplicated
- cave spawning and the cave boost
- decapitation (blades only) and severed arms; ragdolls on flat ground and over a ledge
- the death fall and flying body parts
- wound timers, tooltips, health bars and no baby zombies
- the settings screen by real clicks from Mod Menu and the title screen, at several GUI scales, and with click events that never arrive
- crawler, runner and sburg stats, speeds and looks, and the sburg's spit
- weapon marks for each kind of weapon, and that they are saved
- the spawn mix by day and time of day, the night boost, and a wandering horde appearing together and roaming
- broken doors falling away from the horde and staying down
- the smooth day growth, the daily rhythm, morning thinning and lasting wandering hordes
- gunshots from any mod and the day panel

The door threshold was also tested on a dedicated server:
- 10 zombies break a wooden door; 6 can't.
- 22 zombies break an iron door; 12 can't.
