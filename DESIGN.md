# Zombie Survival Mod: Design Plan

A Project Zomboid-style survival mod for **Fabric, Minecraft 26.3** (Mojang mappings, `net.fabricmc.fabric-loom`, Java 25).

**Core idea:** zombies are everywhere and dangerous in groups, but they are **slow**, so a careful player can still loot, sneak and escape. The world gets harder every day.

All numbers below are starting values. Every one of them goes in the config file so it can be tuned.

---

## 1. Zombies (vanilla zombies, modified)

We keep the **vanilla Zombie** (and Husk/Drowned variants). We change its stats and behaviour with attribute modifiers and a few mixins. We don't add a new mob.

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
- **Death physics:** the server records which way the body falls (away from the killing blow) in a synced attachment and keeps the corpse for 80 ticks. The client replaces vanilla's sideways flip with a simulated rigid body pivoting on its feet (gravity, impact, bounce) and poses the limbs as it falls. Severed parts are a small non-saved `deadwake:body_part` entity with gravity, bounces, friction and client-side tumbling, removed after 20 seconds.

---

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

Trapdoors and fence gates are not breakable yet; zombies treat them as walls.

### How it's tested
`./gradlew runClientGameTest` starts a real client, creates a world and runs 24 end-to-end checks, taking screenshots along the way:
- tiers, daylight and the spawner rules
- noise
- door breaking
- each wound type and medical item
- milk
- zombie blood
- dying while infected, including that no items are duplicated
- cave spawning and the cave boost
- decapitation and severed arms
- the death fall and flying body parts
- wound timers, tooltips, health bars and no baby zombies
- the settings screen by real clicks from Mod Menu and the title screen, at several GUI scales, and with click events that never arrive

The door threshold was also tested on a dedicated server:
- 10 zombies break a wooden door; 6 can't.
- 22 zombies break an iron door; 12 can't.
