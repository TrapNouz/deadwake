# Deadwake

A Project Zomboid-style zombie survival mod for **Fabric, Minecraft 26.3**.

You wake up in an abandoned bunker. Outside, the dead are already about, and more come every hour, a horde on the first night: slow but everywhere, harder every day, and only a real horde can break down your door. A single bite can kill you three days later. The full design and roadmap are in [DESIGN.md](DESIGN.md).

> **Made with [Claude](https://claude.ai) and tested by [TrapNouz](https://github.com/TrapNouz).**

[![Build and test](https://github.com/TrapNouz/deadwake/actions/workflows/build.yml/badge.svg)](https://github.com/TrapNouz/deadwake/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/TrapNouz/deadwake)](https://github.com/TrapNouz/deadwake/releases/latest)

## Download

Get the jar from the [latest release](https://github.com/TrapNouz/deadwake/releases/latest) and put it in your `mods` folder with **Fabric Loader 0.20.1+** and **Fabric API** for **Minecraft 26.3**. It needs **Java 25**. Install it on the server and on every client (the client part draws the wounds, health bars and HUD). [Mod Menu](https://modrinth.com/mod/modmenu) is optional and adds an in-game settings screen.

What changed in each version is in [CHANGELOG.md](CHANGELOG.md).

## Features

### At a glance
- **You start in an abandoned bunker**, climbing out through a trapdoor hatch in a walled yard: a safe zone nothing gets into ([more](#you-start-in-an-abandoned-bunker)).
- **The dead come back hour by hour:** dangerous from day 1, a horde on the first night, harder every day ([more](#the-dead-come-back-hour-by-hour-default-spawning)).
- **Six kinds of infected:** walkers that were people, crawlers, runners, the blind rotcap, the bile-spitting sburg and the wall-breaking breacher ([more](#infected-kinds)).
- **Wounds and infection:** scratches, lacerations and bites, bleeding, fever, and a bite that kills you three days later unless you treat it ([more](#wounds-and-infection)).
- **Noise matters:** gunshots, sprinting, breaking blocks and even your voice draw them in ([more](#noise)).
- **Backpacks** worn in their own slot, from leather to netherite ([more](#backpacks)).
- **Events:** wandering hordes, airdrops, the helicopter ([more](#wandering-hordes)).
- **A survivor's HUD:** a battered steel day panel with a threat meter, a wounds panel, and blood at the edges of your view when you're close to dying ([more](#the-hud)).
- **Gore and physics:** ragdoll deaths, severed heads and arms, weapon-shaped wounds ([more](#zombies-show-their-wounds)).

### Zombies
- **Slow vanilla zombies.** Day 1 zombies have 0.21 speed, about 1.9 blocks a second (vanilla zombies are 0.23, about 2.3). You walk at 4.3, so you can get away, but they keep coming. By day 30 they reach 0.27, about 3.2 blocks a second.
- **No burning in daylight.** Day is still dangerous; it's just the best time to scavenge. You can turn burning back on in the config.
- **No baby zombies.** Any zombie that would be a baby (spawned, summoned or loaded from an old save) is an adult.

### Walkers that were people (the Deadwake Walkers pack)
Regular zombies and husks don't all look the same any more. A resource pack built into the mod, **Deadwake Walkers** (on by default), gives them realistic skins, each someone they used to be:

- **Zombies (12):** an office worker in a shirt and tie, a builder in a hard hat and hi-vis vest, a nurse, a police officer, a farmer in overalls, a jogger, a teenager in a hoodie, a woman in a summer dress, a soldier in camo with a helmet, a pensioner in a cardigan, a surgeon and a mechanic.
- **Husks (4):** sun-dried and leathery: a hiker with a backpack, a rancher, a mechanic in oily coveralls and a tourist.
- Each has its own face (milky, bloodshot or missing eyes, lipless teeth, a torn cheek...), hair or headwear, clothes, and state of rot.

Every zombie keeps its skin for good (it's picked from the zombie's own ID). The skins use vanilla's layout, so blood, lost limbs, weapon marks and severed heads all match the zombie that wore them.

Turn the pack off under **Options → Resource Packs** to go back to vanilla zombies. Other packs can add or replace skins: put `zombie_1.png`, `zombie_2.png`... (and `husk_1.png`...) in `assets/deadwake/textures/entity/walker/`, counting up from 1.

![Every walker](docs/screenshots/walkers_lineup.png)
![Office worker, builder, nurse, police officer](docs/screenshots/walkers_close.png)
![Farmer, jogger, teenager, summer dress](docs/screenshots/walkers_close_2.png)
![Husks](docs/screenshots/walkers_husks.png)
![An axe mark, a lost head, a crushed skull and a lost arm, all in their own skins](docs/screenshots/walkers_damaged.png)

### Infected kinds
[Watch and listen (15 s video)](docs/media/infected_kinds.mp4): the new kinds charging, a sburg's spit, axe, sword and mace marks, and a door coming down.

Not every corpse is a slow walker. Stronger kinds come later and are rarer; runners and sburgs mostly come out at night.

| Kind | From | How common | Speed | Health | Damage | What it does |
|---|---|---|---|---|---|---|
| **Walker** | day 1 | most of them | 1x | 1x | 1x | The ordinary dead (vanilla zombies and husks, slowed down) |
| **Crawler** | day 1 | 12%, up to 22% by day 11 | 1.35x | 0.6x | 0.8x | Lost its legs and drags itself along on its arms. It keeps low, fits under one-block gaps, and grabs your ankles: a hit slows you right down for 2 seconds. |
| **Runner** | day 3 | 6%, up to 20% by day 15 | 2.4x | 0.75x | 0.9x | Recently turned. It shrieks when it spots you, sprints flat out and lunges the last few blocks. A walking player can't outrun it; sprinting can. |
| **Breacher** | day 20 | rare, at night | 0.7x | 15x | 3x | A hulking giant. When a wall stands between it and you, it raises both fists and smashes a hole 3 wide, 4 high and 3 deep through anything up to iron (needs the mobGriefing rule). Its blows throw everything near them. It roars when it spots you. |
| **Rotcap** | day 4 | 3%, up to 8% by day 20 | 1.6x | 1.6x | 2.2x | Taken over by a fungus: its skull has split open into layered shelf-fungus plates and it's **blind**. It can't see you past about 4 blocks (1.6 if you sneak), but it **hears** everything: gunfire, sprinting, breaking blocks, your voice. Once it has you it rushes, grabs (you're slowed while it holds on) and bites hard. When it dies it **bursts in spores**: anyone right next to it is sickened (nausea) and may be infected (25%). It croaks and rattles; it rasps when it finds you. |
| **Sburg** | day 6 | 2.5%, up to 7% by day 26; one per group at most | 0.75x | 4x | 1.7x | A huge, bloated corpse. It's hard to knock back and very hard to kill. From 4 to 16 blocks away it heaves and spits a glob of molten bile that burns you and sets the ground alight. |

Speeds are real movement speed compared with the day's walker (a runner on day 1 does about 4.6 blocks a second). In daylight, runners, rotcaps and sburgs are a third as common. Each kind has its own model, skin, animations and voice, and they all bleed, lose limbs, carry weapon marks and break doors like any zombie.

![Walker, crawler, runner and sburg](docs/screenshots/kinds_lineup.png)
![Crawling, sprinting and lumbering after a villager](docs/screenshots/kinds_moving.png)
![A sburg heaving up a spit](docs/screenshots/kinds_sburg_heave.png)
![A rotcap](docs/screenshots/rotcap.png)

### Health bars
- Mobs within 24 blocks have a rusty, blood-filled health bar. Damage you just dealt shows as a pale chunk that drains away.
- Skulls beside the bar show how dangerous the mob is (1–5). For zombies this is the current day tier, and a zombie with the cave boost has skulls with **glowing red eyes**.
- Passive animals only get a bar once they're hurt. All of this can be changed in the config.

![Health bars](docs/screenshots/health_bars.png)

### Caves are worse
- Zombies spawn in dark caves around you when you are underground (8+ blocks below the surface, no sky above), 16–40 blocks away and within 16 blocks up or down.
- **Underground, zombies are 2x faster, hit 2x harder and have 1.5x health.** The boost goes away if they follow you back to the surface.

### Zombies show their wounds
- Every hit sprays blood where it landed. A hit to the head makes the zombie stagger.
- **A killing blow to the head with a blade (axe, sword, hoe) takes the head off.** The helmet falls off, and sometimes the head drops (25%). A bullet, an arrow, a club or a fist to the head kills it with its head on: the wound shows where it went in.
- **Hard hits to an arm (5+ damage, like a sword or axe) can cut it off.** The arm drops whatever it was holding, and the zombie hits 35% weaker for each lost arm.
- Zombies flinch when hit and get bloodier as they lose health (three blood levels).
- **Dead zombies go down as ragdolls.** The body collapses away from the killing blow with real physics: arms and head flop loose, the neck and hips only bend as far as real ones, and it lands on whatever is there, over a ledge, down a step, against a wall, sliding to a stop. It lies there for 4 seconds. (Turn *Ragdoll Deaths* off for the simpler topple.)
- **Weapons leave marks shaped like the weapon**, carved into the head or torso where the hit landed:
  - an **axe** cuts a deep wedge, showing the skin, then the skull, then what's inside;
  - a **sword** leaves long, shallow slashes;
  - a **mace**, shovel or other blunt item caves the surface in;
  - a **pickaxe**, spear or trident punches a narrow, deep hole, and an **arrow** or a **bullet** from a gun mod a small one.

  The skin around each wound is stained with blood. A zombie keeps up to 8 marks; they're saved with the world.
- **Severed heads and arms fly off with physics.** They tumble through the air leaving a blood trail, bounce off the ground and walls, settle flat, and sink away after 20 seconds.

![Shot in the head: going over backwards, head still on](docs/screenshots/ragdoll_headshot_falling.png)
![Lying where it fell](docs/screenshots/ragdoll_headshot.png)
![Knocked off a step: going over the edge](docs/screenshots/ragdoll_ledge_falling.png)
![Slumped against the wall below](docs/screenshots/ragdoll_ledge.png)

![Falling](docs/screenshots/death_falling.png)
![Hitting the ground while the head bounces away](docs/screenshots/death_landed.png)
![The body and the head at rest](docs/screenshots/death_corpse.png)

![Axe, sword, mace, pickaxe, arrow and sword marks](docs/screenshots/weapon_wounds.png)

![A zombie losing its head](docs/screenshots/zombie_decapitated.png)
![Both arms cut off, badly hurt](docs/screenshots/zombie_armless.png)

### You start in an abandoned bunker
A new world starts you in an **abandoned bunker** under the ground near spawn: a concrete room left in a hurry. One light has come down and its **glass lies shattered across the floor** (it crunches underfoot), there are cobwebs in the corners, two bunks, a supply chest and a barrel (food, torches, planks, a bandage or two, maybe a stone axe), a crafting table and a furnace.

**Getting out:** the ladder climbs straight up to a **wooden trapdoor** in a squat concrete hatch that stands a block proud of the ground. Open it and keep climbing: an open trapdoor over a ladder climbs like one, and you step out onto the hatch. Around it the ground is levelled and a **ring of stone wall** keeps the dead out of the yard; you come and go by the **fence gate** on the south side (zombies can't jump the wall or open the gate). Where the yard stands higher than the land around it, stone steps lead down from the gate.

- **It's a safe zone.** No zombie appears within 40 blocks of it, and anything hostile that gets inside (the room, the ladder or the walled yard) is put back out over the wall. Not even a breacher can break its walls.
- **You come back to it** when you die without a bed or respawn anchor of your own. Sleep in one of its bunks to make it your spawn properly.
- **Bunkers from before 4.8** had a button inside that wasn't wired to the door, so you couldn't get out. Load the world with 4.8 or later and a working button appears right beside the door, inside. Bunkers built by 4.8 keep their entrance room; new ones get the hatch and yard.
- Worlds made before 4.5 (or with *Start in a Bunker* off) don't get one; an op can build one with `/deadwake bunker` (it becomes the world spawn).

![Inside the bunker](docs/screenshots/bunker_inside.png)
![Looking up the ladder at the open trapdoor](docs/screenshots/bunker_entrance.png)
![The hatch in its walled yard](docs/screenshots/bunker_hatch.png)

### The dead come back hour by hour (default spawning)
You get **one quiet hour** at the start (50 real seconds) to look round the bunker. Then the dead come, a few at a time, each one out of sight (behind you, 24 to 64 blocks away) and never inside the bunker's safe zone. **Day 1 is already dangerous:** they start at a third of their full strength and climb to full strength by the third morning, then keep rising with the days. At night roughly twice as many come.

About how many arrive each in-game hour (an in-game hour is 50 real seconds), and the most that may be around you at once:

| Day | 09:00 | 12:00 | 18:00 | 00:00 |
|---|---|---|---|---|
| 1 | 2.9 an hour, 2 | 3.0 an hour, 2 | 3.7 an hour, 5 | 9.2 an hour, 7 |
| 2 | 6.3, 4 | 6.9, 4 | 8.0, 10 | 18, 14 |
| 3 | 9.3, 5 | 9.4, 6 | 9.5, 12 | 19, 16 |
| 4 | 10, 6 | 10, 6 | 10, 13 | 20, 17 |
| 10 | 12, 7 | 12, 8 | 13, 16 | 25, 21 |
| 30 | 18, 11 | 18, 12 | 18, 24 | 37, 30 |

- **The first night has a horde.** At dusk on day 1 (19:00), a horde of 6 to 9 appears somewhere 60 to 110 blocks from you and roams. It doesn't know where you are: stay quiet and out of its way, or it finds you. Hear it coming and you'll be told which way it is. It happens once per world.
- **Nothing builds up while you're at the limit**, so clearing an area buys you a breather. Noise (gunfire especially) raises the limit for a while.
- **Wandering hordes** roam from day 2, night hordes come for you from day 4.
- In the settings: **Day 1 Strength** (35%; 0% for an empty start), **First Night Horde**, **Full Strength After** (48 in-game hours) and **Arrivals per Hour** (8). Or pick another way under **Spawning**: *Zomboid* (below) or *Around you* (the older spawner).

### Realistic (optional)
Turn on **Realistic** in the settings for only the dead that could plausibly exist: walkers, crawlers (legless corpses dragging themselves) and runners (the freshly turned). No sburgs, rotcaps or breachers. Everything else (spawning, infection, noise, hordes) stays the same.

### A world already full of the dead (Zomboid spawning, optional)
[Watch and listen (13 s video)](docs/media/zomboid_helicopter.mp4): a populated village, then the helicopter drawing them in.

With **Spawning** set to *Zomboid*, zombies don't appear around you as you go. **Every place already has its dead** when you first get near it, and they stay there.

- **Where they are depends on what's there.** Per chunk (16x16 blocks), on day 1, on average:

  | Place | Zombies per chunk |
  |---|---|
  | Villages | 2.4 (indoors too) |
  | Other buildings (outposts, ruins, temples...) | 1.2 |
  | Plains, deserts and other open land | 0.35 |
  | Forests, taigas, jungles | 0.15 |
  | Mountains and hills | 0.1 |
  | Oceans and rivers | none |
  | Caves | a group of 2 to 4 under one chunk in 5 |

  In the tests, a village held 2.7 a chunk against 0.4 on the plains around it. Towns are where the loot is, and where the dead are.
- **They're placed out of your way:** never within 28 blocks of a player, and the area round the world spawn has a quarter as many, so a new world isn't a death trap.
- **They stay.** They never despawn, they're saved with the world, and a village you clear stays cleared. Come back days later and the ones you left are still there (or have wandered).
- **A few come back.** Every 72 in-game hours, each 64x64 region nobody has been near for 16 hours gets back up to 10% of the dead it started with, never more than it had.
- **The dead grow in number:** places you reach later, and the ones that come back, hold 1x the day-1 numbers on day 1, rising to 1.5x on day 28.
- **They drift and listen.** Idle zombies wander, follow noise and blood, and wandering hordes still roam.
- **Night is still worse:** zombies move 12% faster and hit 20% harder after dark (fading in from 18:00, out from 06:00).

These are Project Zomboid's own population defaults: towns dense and the wilds sparse, a 1.0x start growing to 1.5x, and respawn every 72 hours into areas unseen for 16 hours at 10%.

`/deadwake population` shows your region's numbers. Set **Spawning** to *Zomboid* in the settings (or `"spawnMode": "zomboid"`) for this; *Gradual* (`"gradual"`) is the default and *Around you* (`"around_player"`) the older spawner, which keeps a set number around you from day 1.

![A village on day 1](docs/screenshots/zomboid_village.png)

### The helicopter
Once per world, on a day between **6 and 9**, some time between 09:00 and 19:00, you hear it before you see it: **a helicopter comes in low and circles over you** for about 3 minutes. It doesn't land and it doesn't help. Every zombie within **150 blocks** hears it and heads for where it's circling, and wandering hordes in range turn toward it. Then it flies off and leaves you with them.

It follows you slowly if you run. Its rotor carries about 200 blocks. Turn it off with **The Helicopter** in the settings; `/deadwake helicopter` sends it now.

![The helicopter](docs/screenshots/helicopter.png)
![Every zombie around came to it](docs/screenshots/helicopter_converge.png)

### Horde nights (optional)
Off by default. Set **Horde Night Every** to a number of days (7 is a good start) and on those nights, from 22:00 to 04:00, they come for you in waves: 10 at a time the first time, 30 in all, more each horde night after. You can't sleep through it, the day panel counts down to it, and from the third one a breacher may come too.

### Blood scent
A bleeding player (or one badly hurt, below half health) leaves a trail of blood drops. Idle zombies up to 20 blocks away pick up a fresh trail and follow it to you. Bandage up and it stops.

### What they carried
Zombies killed by a player sometimes drop what they had on them when they turned, fitting who they were: a nurse or surgeon bandages and disinfectant, a police officer or soldier arrows, a builder or mechanic iron nuggets, a farmer seeds and vegetables, a tourist gold nuggets. At most three things, and often nothing. A breacher always carries iron, and sometimes gold or a diamond.

### The HUD
Everything Deadwake shows you looks scavenged: battered steel plates, rusting and scratched, screwed on at the corners, held with duct tape and smeared with dried blood.

**The day panel** (top left) shows the **day** (*DAY 6*), the **time** and a **threat meter**: a row of ten warning lights and a word, *CALM*, *UNEASY*, *DANGER* or *DEADLY*. When it's deadly out there, or a horde is coming for you, the sun or moon turns into a **skull**. What the meter measures depends on the spawning:

- **Gradual (default):** how many zombies may be around you right now compared with that day's full night. It starts low on day 1 and fills as the dead come back over the first two days, and each evening as night falls.
- **Zomboid:** how many zombies are actually within 32 blocks of you (full at 16).
- **Around you:** like Gradual, but from full strength on day 1.

The lights pulse while gunfire or other noise has stirred them up, and the last one burns red when noise has pushed it past a normal night. A horde night replaces the word with a countdown of the horde.

**A new day** is announced: a bell tolls and **DAY 7** sputters on in the middle of the screen like a failing light, over a stroke of blood, with how many nights you've survived and the day's line under it; then it shrinks and flies into the panel. A day that starts a harder tier comes up in red.

**The wounds panel** (left) lists what's wrong with you, with countdowns and what to do (see *Wounds and infection*).

**Blood at the edges:** when you're down to your last few hearts, blood creeps in from the edges of the screen, beating with your pulse, and a hit makes it flash. As an infection takes hold the edges turn a sickly green, stronger with each stage.

All of it draws on its own layer, so HUD mods that hide or redraw parts of the vanilla HUD (OneConfig, VanillaHUD, EvergreenHUD...) don't take it with them, and it hides with F1 like the rest of the HUD. Settings: **Day Panel**, **New Day Announcement** and **Blood at the Edges**.

![The panel at night, deadly](docs/screenshots/hud_day_night.png)
![A new day](docs/screenshots/hud_new_day.png)
![The wounds panel](docs/screenshots/hud_conditions.png)
![Close to dying](docs/screenshots/hud_blood.png)

### Difficulty that rises by day
The tier table gives the numbers on each tier's first day. **In between, everything grows smoothly**, a little every in-game hour: day 6 is halfway between day 4 and day 8, not stuck at day 4's numbers. (Turn off *Gradual Days* for the old steps.)

| Tier | Days | Speed | Health | Damage | Max near you | Group size | Bite chance | Night horde |
|---|---|---|---|---|---|---|---|---|
| 1 | 1–3 | 0.21 | 20 | 4 | 13 | 1–3 | 6% | none |
| 2 | 4–7 | 0.22 | 22 | 4 | 16 | 2–3 | 8% | 15%, 10–14 zombies |
| 3 | 8–14 | 0.23 | 26 | 5 | 19 | 2–4 | 12% | 25%, 12–18 zombies |
| 4 | 15–29 | 0.25 | 30 | 6 | 23 | 2–5 | 15% | 35%, 14–22 zombies |
| 5 | 30+ | 0.27 | 34 | 7 | 30 | 3–6 | 20% | 50%, 16–25 zombies |

"Max near you" is the night limit: with gradual spawning it's reached once the dead are fully back (the third morning), with the older spawner from day 1. Group size and night hordes are for the older spawner. Speed, health, damage and bites count in every mode.

Speed is the zombie's speed stat: 0.21 is about 1.9 blocks a second and 0.27 about 3.2. You walk at 4.3 and sprint at 5.6.

Zombies already out in the world keep up as the numbers change.

### The time of day
(With gradual and *around you* spawning; gradual scales it down over the first two days, see above.) The day is for gearing up; dusk is when it turns. The time of day sets **how many zombies may be around you**, as a share of that day's night limit, sliding smoothly between these marks:

| Time | 06:00 | 09:00 | 12:00 | 15:00 | 18:00 | 21:00 | 00:00 | 03:00 |
|---|---|---|---|---|---|---|---|---|
| Share | 45% | **35%** | **40%** | 55% | 80% | 100% | 100% | 80% |

Which comes to, at most, around you at once:

| Day | 06:00 | 09:00 | 12:00 | 15:00 | 18:00 | 21:00 | 00:00 | 03:00 |
|---|---|---|---|---|---|---|---|---|
| 1 | 6 | 5 | 5 | 7 | 11 | 14 | 14 | 11 |
| 10 | 9 | 7 | 8 | 11 | 16 | 21 | 21 | 17 |

By day 30 it's 30 at night.

- It's a ceiling: below it, a new group can arrive every 10 seconds by day and every 5 at night, so evenings build up instead of filling at once. Zombies already there don't vanish when it drops.
- **Night is harder:** every zombie really moves 12% faster and hits 20% harder. It fades in from 18:00 to 21:00 and out from 06:00 to 09:00. Runners and sburgs follow the same fade: only 30% as common in full daylight.
- **Morning thinning:** between 06:00 and 09:00, the night's stragglers drift off. Zombies 40+ blocks from everyone, that nobody can see and that aren't hunting anyone may leave; about 70% of them are gone by 09:00. Ones near you or after you stay.

### Fair spawning (gradual and around-you spawning)
- No zombie ever appears within 40 blocks of the bunker. Without one, none spawn within 32 blocks of world spawn on day 1 and 16 on day 2.
- Zombies spawn 24–64 blocks away with gradual spawning (20–56 with *around you*), preferably behind you, in small spread-out groups.
- They only spawn on natural ground (grass, dirt, sand, stone, snow and so on), never on your roof or floors. Out of the sky's view they need darkness, so lit tunnels and rooms stay clear.
- Each player has a limit on nearby zombies (within 64 blocks), set by the day and the time of day (see above), and raised by noise.
- Husks spawn in deserts. Vanilla zombie spawning is replaced by this spawner.

### Wandering hordes
From day 2, now and then a big group of the dead (7 or more, growing with the days) appears together somewhere around you, anywhere from 40 to 140 blocks away. It roams the area as one group, drifting from place to place. It doesn't know where you are; it comes for you only if it gets close enough to notice you.

- **Fair odds:** about 0.6 a day on average, never two within half a day of each other, and the longer it has been quiet, the likelier the next one.
- **You hear them coming:** a swell of distant groans from their direction, and a message like *"A horde is moving not far, to the north-east..."*
- **It lasts:** a horde roams together for 12 in-game hours (10 real minutes) without fading away, then breaks up into ordinary zombies. Only one at a time near each player.
- **Gunfire pulls it in:** a shot within 96 blocks of a wandering horde turns it toward the sound.

With the older spawner, night hordes are separate: from day 4 one may come straight for you at nightfall.

### Airdrops
Every 3 days (from day 2), some time between 09:00 and 17:00, you hear the deep drone of a four-engine cargo plane. It flies over you and drops a **supply crate on a parachute** somewhere 120 to 300 blocks out. A message tells you roughly where: *"A supply drop is coming down to the north-east, about 230 blocks away. Watch for the smoke."*

- **Close enough, you watch it come down**, rocking under its canopy. Further out it lands all the same.
- **A tall column of smoke** rises from the crate for about six minutes, so you can find it from far away.
- **The supply crate** opens like a chest: medicine (bandages, disinfectant, antibiotics, rarely a cure serum), food, iron weapons and armour, a crossbow and arrows, tools, torches and building materials.
- **But the landing is loud.** The dead within 64 blocks head for it, wandering hordes nearby turn toward it, and a few (more as the days pass) are already round the crate when you get there.
- Settings: **Airdrops** on or off, **Airdrop Every** (days) and **Airdrop Distance**. `/deadwake airdrop` sends one now.

![The cargo plane overhead](docs/screenshots/airdrop_plane.png)
![The crate coming down on its parachute](docs/screenshots/airdrop_parachute.png)
![Landed, smoking, and the dead already there](docs/screenshots/airdrop_crate.png)

### A sidearm to start with (with TaCZ)

If **[Timeless and Classics Zero (TaCZ)](https://github.com/FiVE0016/TACZ-updated-fixed)** is installed, the first time you join a world you start with a **loaded Glock 17** (17 in the magazine, one in the chamber) and **34 spare 9mm rounds**, two more magazines. It's once per player per world: dying doesn't hand you another. Every shot is loud (see Noise), so it's for getting out of trouble, not for clearing the street. Without TaCZ nothing is given; add TaCZ to a world later and anyone who hasn't had their pistol gets it when they next join.

Turn it off or change the spare rounds in the settings (*Starting Pistol*, *Starting Spare Rounds*). To start with another gun pack's pistol, set `starterGun` and `starterAmmo` in `config/deadwake.json` to its TaCZ ids (for example `tacz:m1911` with `tacz:45acp`, and `starterMagazine` 7).

### Backpacks
A survivor's rucksack, worn on your back in **its own slot**, beside the offhand slot in your inventory (in the creative inventory, right of the armour). Whatever's in it goes where the backpack goes.

- **Put it on** by right-clicking with it, shift-clicking it in your inventory, or dropping it in the back slot. Right-clicking with another backpack swaps them.
- **Open it with B** (change it in Controls → Inventory, *Open Backpack*), out in the world or straight from your inventory screen. It opens like a chest of its size.
- **Five tiers**, each a bigger pack on your back:

| Backpack | Slots | Made from |
|---|---|---|
| Leather | 18 (2 rows) | 6 leather, 2 string and a chest at a crafting table |
| Iron | 27 (3 rows) | the leather backpack and 8 iron ingots |
| Gold | 36 (4 rows) | the iron backpack and 8 gold ingots |
| Diamond | 45 (5 rows) | the gold backpack and 6 diamonds |
| Netherite | 54 (6 rows) | the diamond backpack, a netherite ingot and a netherite upgrade template at a smithing table; it doesn't burn |

- **Upgrading keeps everything inside.** No backpack goes in another, or in a shulker box or bundle.
- **It's yours to lose.** When you die it falls with the rest of your things, full (unless the world keeps inventories). A backpack burnt in lava or fire spills what it held, like a shulker box; netherite doesn't burn.
- Airdrop crates sometimes hold a leather or iron backpack.
- Everyone sees it on your back: a leather daypack, olive canvas with steel-riveted trim, tan with gold trim, teal ripstop with diamond trim, or black with netherite trim, each with a bedroll strapped on top, a zip pocket, a mesh side pocket and a canteen. A cape is hidden while you wear one.

![All five backpacks](docs/screenshots/backpack_lineup.png)
![Close up](docs/screenshots/backpack_close.png)
![The back slot](docs/screenshots/backpack_slot.png)
![Opened with B](docs/screenshots/backpack_open.png)

### Your voice draws zombies (optional)
Turn on **Voice Draws Zombies** in the settings and talking out loud makes noise like anything else: a quiet voice carries a few blocks, a shout 24. Sneaking halves it. A small meter under the day panel shows how loud you are.

- **Nothing you say leaves your computer.** The game reads your microphone's level about 20 times a second and sends only that one number to the server, at most a few times a second, while you're making noise. No sound is recorded or sent.
- **Voice Threshold** sets how loud you have to be (raise it if a fan or your keyboard sets it off).
- With no microphone, or no permission to use it, it switches itself off and tells you why.
- A server can turn voices off for everyone with **Allow Voice**.
- **With [Simple Voice Chat](https://modrinth.com/plugin/simple-voice-chat) installed**, Deadwake doesn't open your microphone at all: what you say over voice chat (by push-to-talk or voice activation) is what the dead hear, for every player. The server measures only how loud each packet is. Turn it off with `"voiceChatDrawsZombies": false`.

![The voice meter](docs/screenshots/voice_meter.png)

### Doors only fall to a horde
- **Fewer than 10 zombies can't break a wooden door.** It shakes and splinters, but holds, and heals over time.
- **10 or more zombies:** a crack overlay grows across both halves of the door. Then it bursts off its hinges and **falls flat into the room**, away from the horde: it tips over faster and faster, slams down with a bounce and a cloud of splinters, and stays on the floor. Hit it to pick the door back up.
- **Iron doors need 20 zombies** and take longer.
- Zombies that reach a door stay on it, and nearby zombies join in, but only if what they're hunting is on the other side.
- The banging carries: zombies up to 24 blocks away come to see what the noise is.

![Door cracking under a horde](docs/screenshots/door_cracking.png)
![The door coming down](docs/screenshots/door_falling.png)
![Down, and the horde walks in](docs/screenshots/door_broken.png)

### Noise
Idle zombies walk over to investigate noises. Sneaking halves the noise you make.

**Gunshots from any mod's guns are very loud.** Deadwake recognises them without knowing the mod: a shot sound from a mod (*rifle.shoot*, *gunshot*, *pistol_fire*... but not reloads or dry clicks), or a bullet entity fired by a player. Every idle zombie within 48 blocks comes to look, a nearby wandering horde turns toward it, and **noise raises the limit of zombies around you** by up to 50% for about an in-game hour (the meter pulses red). Shooting solves the problem in front of you, but brings the next one.

| Noise | Heard from |
|---|---|
| Sprinting | 12 blocks |
| Opening or closing a door, trapdoor or gate | 10 blocks |
| Breaking a block | 14 blocks |
| Fighting | 16 blocks |
| Zombies pounding on a door | 24 blocks |
| **Gunshots (any mod)** | **48 blocks** |
| **Your voice** (if turned on) | **4 to 24 blocks** |

### Wounds and infection
Each zombie hit can leave a wound. Armour lowers the odds.
- **Scratch:** 7% chance of infection.
- **Laceration:** you bleed for 45 seconds (about 4½ hearts if untreated); 25% chance of infection.
- **Bite:** you bleed for 30 seconds, and you are **always infected**.

While you bleed, and once the infection reaches sickness, you don't regenerate health naturally.

Every wound shows as an effect with a timer, and a panel on the left of the screen lists what you have, its countdown and what to do:
- **Scratched / Lacerated / Bitten:** the wound stays open for half a day (10 minutes). While it's open, disinfectant can still clean it.
- **Bleeding:** counts down until it stops on its own.
- **Infected:** counts down until the next stage, or until death when terminal.

Hover over an effect in your inventory for a full explanation. Medical items explain what they treat when you hover over them.

![Wound panel](docs/screenshots/hud_conditions.png)
![Effect explanation](docs/screenshots/hud_effect_tooltip.png)
![Medical item tooltip](docs/screenshots/hud_item_tooltip.png)

The infection runs on in-game time (one Minecraft day is 20 real minutes):

| Stage | Starts after | Symptoms |
|---|---|---|
| Incubating | right away | None, and no icon. You won't know unless you were bitten. |
| Fever | ½ day | Infected icon, hunger, nausea spells |
| Sickness | 1½ days | Weakness, slowness |
| Terminal | 2½ days | Heavy debuffs, darkness, health draining |
| Death | 3 days | You die and **rise as a zombie** wearing your armour and holding your weapon, with your name over its head |

Milk doesn't cure it.

![Infected icon](docs/screenshots/infected_icon.png)
![Infected player risen as a zombie](docs/screenshots/risen_zombie.png)

### Treatment
| Item | Recipe | Effect |
|---|---|---|
| Bandage | 2 paper + string (makes 2), or white wool (makes 3) | Stops bleeding, heals 1 heart |
| Disinfectant | glass bottle + red mushroom + sugar | Cures an infection **only before the fever starts** |
| Antibiotics | fermented spider eye + glistering melon + brown mushroom + paper | Cures incubation and fever. Pushes sickness back to fever. Useless when terminal. |
| Zombie Cure Serum | golden apple + fermented spider eye + ghast tear + zombie blood + glass bottle | Cures any stage, then leaves you weak for 2 minutes |
| Zombie Blood Sample | dropped by zombies you kill (8%) | Serum ingredient |

![Items](docs/screenshots/items.png)

The medical items are 3D, and you use them with both hands, step by step: you twist the cap off the pill bottle, flick it away and shake the pills into your palm; uncap the disinfectant and pour it over your forearm; wind the bandage round your arm three times and pull it tight; pull the needle cap off the syringe, flick it, inject and press the plunger.

![Using antibiotics, disinfectant, a bandage and the serum with both hands](docs/screenshots/medical_animations.png)

Each one has its own sounds, timed to the animation: the bandage tears, swishes round your arm and is pulled tight; the disinfectant cap clicks open and the liquid glugs and fizzes on the wound; the pills rattle before you swallow; the syringe is flicked, pricks, and its plunger squeaks down. [Watch and listen (17 s video)](docs/media/medical_items.mp4).

Medical supplies also turn up in village houses, temples, dungeons, mineshafts, shipwrecks, igloos, outposts, pyramids, jungle temples, strongholds and ancient cities.

## Compatibility

Deadwake is built to sit in a modpack. These are tested together with it in the game tests (with their jars in `compat-mods/`, see *Building and testing*) or built against their code:

- **Simple Voice Chat:** zombies hear what you say over voice chat; Deadwake's own microphone stands aside so it isn't opened twice. (Tested: its plugin loads and the voice checks pass with it installed.)
- **Entity Model Features, Entity Texture Features and Fresh Animations** (or any EMF pack): living zombies keep their EMF looks and animations; a dying zombie is drawn with the plain model so its **ragdoll** shows (before 4.5 an EMF-animated zombie just stood there when killed, which is why gun kills seemed to skip the ragdoll). (Tested with Fresh Animations.)
- **Gun mods** (TaCZ and others): their gunshots are recognised without knowing the mod, are very loud, and pull hordes in; their bullets leave bullet holes and don't take heads off.
- **Mod Menu** (optional): adds the settings screen.
- **Resource packs:** Deadwake's walker skins are a built-in pack you can turn off or replace (see "Walkers that were people").
- **Timeless and Classics Zero (TaCZ)** (guns, optional): you start with a loaded pistol and spare rounds, and its gunshots are as loud as any other gun's.
- **HUD mods** (OneConfig, VanillaHUD, EvergreenHUD...): Deadwake's day panel draws on its own layer, so it stays even when they hide or redraw the vanilla HUD.
- **Accessory and inventory mods** (Trinkets, Accessories, inventory sorters): the back slot is Deadwake's own, added after every vanilla slot and not part of the player's inventory, so it doesn't take another mod's slot or get sorted into.
- **Punchy!** (first-person animations): works together. The 3D medical items show in Punchy!'s hands, and Deadwake's use animations play while you use them.
- **[DeadAnimation](https://github.com/TrapNouz/DeadAnimation)** (companion mod, client side): heavy two-handed first-person animations for axes, pickaxes, shovels and hoes. It animates only tools, so Deadwake's medical, gun and melee animations are untouched.

## Settings

Every number lives in `config/deadwake.json`. With [Mod Menu](https://modrinth.com/mod/modmenu) installed (optional), open **Mods → Deadwake →** the settings button to change the main ones in game. Hover over a setting to see what it does. Changes are saved when you close the screen and apply right away in a world you host. On a server, the server's own config file is what counts. After editing the file by hand, use `/deadwake reload`. Changes to vanilla spawn replacement and medical loot need a restart.

The settings screen is frosted glass in the style of OneConfig: categories and search on the left, a card for every setting with a short description, sliding switches, draggable sliders and a reset arrow on anything you've changed. It works from any mod list that uses Mod Menu's API, including OneConfig's, even where that list keeps click events to itself.

![Deadwake settings](docs/screenshots/modmenu_settings.png)
![Sliders and reset](docs/screenshots/modmenu_slider.png)
![Search](docs/screenshots/modmenu_search.png)
![Deadwake in Mod Menu](docs/screenshots/modmenu_list.png)

## Commands

| Command | Who | What it does |
|---|---|---|
| `/deadwake` | everyone | Shows the day, tier and current settings |
| `/deadwake status` | everyone | Shows your bleeding and infection state |
| `/deadwake horde [size]` | op | Spawns a horde near you that hunts you |
| `/deadwake wanderinghorde` | op | Starts a wandering horde somewhere around you |
| `/deadwake summon <crawler\|runner\|rotcap\|sburg\|breacher>` | op | Summons one in front of you |
| `/deadwake bunker` | op | Builds an abandoned bunker here and makes it the world spawn (for older worlds) |
| `/deadwake population` | everyone | Your region's dead: how many it started with, how many are left, how many are near you |
| `/deadwake helicopter` | op | Sends the helicopter over you now |
| `/deadwake airdrop` | op | Sends a cargo plane over you to drop a supply crate |
| `/deadwake testdoor [zombies] [iron]` | op | Builds a hut with a villager behind a door and spawns zombies outside |
| `/deadwake infect <incubating\|fever\|sickness\|terminal\|dying>` | op | Infects you at that stage (for testing) |
| `/deadwake bleed` | op | Makes you bleed (for testing) |
| `/deadwake cure` | op | Cures infection and bleeding |
| `/deadwake reload` | op | Reloads `config/deadwake.json` |

## Building and testing

Requires **Java 25**.

```
./gradlew build              # jar in build/libs/
./gradlew runClient          # play in a dev client
./gradlew runClientGameTest  # automated end-to-end tests in a real client
```

The automated tests create a world and check:
- day tiers
- daylight
- the spawner rules
- noise
- horde door breaking, with screenshots
- wounds and bleeding
- each medical item, used with a real right-click
- milk not curing the infection
- zombie blood drops, recipes and loot
- dying while infected, including that no items are duplicated
- cave spawning and the cave boost
- decapitation only by blades (a fist or an arrow to the head leaves it on, with a hole), and cutting off arms, with screenshots
- ragdolls: lying flat, thrown away from the blow and holding together on open ground, and going over a ledge to the floor below
- the death fall and flying body parts, with screenshots
- wound timers, tooltips, health bars and no baby zombies, with screenshots
- the Mod Menu entry and settings screen, with screenshots
- crawlers, runners and sburgs: their stats, speeds, looks and the sburg's spit, with screenshots
- weapon marks for an axe, sword, mace, pickaxe and arrow, with close-ups
- which kinds spawn on which days and times of day, the night boost, and wandering hordes appearing together and roaming
- broken doors falling away from the horde and staying down
- the smooth growth between tier days, the daily rhythm for day 1 and day 10, and the night boost fading in at dusk
- morning thinning (only far, unseen, idle zombies) and wandering hordes that don't fade away and then break up
- the starting pistol: nothing without TaCZ, and the gun and ammo built the way TaCZ reads them, the spare rounds in one slot even when the ammo doesn't stack
- gradual spawning: a quiet first hour, then they arrive out of the way, up to the limit, more at night; the first night's horde; Realistic leaves out the monster kinds
- the bunker: shattered glass, bunks, a ladder up to a trapdoor that opens and climbs like a ladder, the hatch above levelled ground, the wall and gate round it, a walkable way out of the gate, zombies put out of the yard, an old bunker's door repaired, the safe zone, walls a breacher can't break
- backpacks: every recipe, each upgrade keeping the contents, wearing one by right-click and shift-click, opening it with the key, nothing but ordinary items going in, the back slot in the survival and creative inventories, and dropping it full on death, with screenshots of every tier
- the rotcap: tougher and harder-biting, blind to a quiet player, found by a loud noise, bursting into spores
- ragdolls from a shot 30 blocks away (like a gun)
- gun sounds and bullets from any mod being recognised, heard 40 blocks away, and raising the limit
- the day panel, the new day announcement and the blood at the screen's edges, with screenshots
- the walker skins: every variant worn by the zombie its ID picks, with weapon marks, blood, a lost arm and a severed head in its own skin

To run the tests on a machine with no display, use Xvfb and set `DEADWAKE_HEADLESS_TEST=1` and `LIBGL_ALWAYS_SOFTWARE=1`.

To try Deadwake with other mods, put their jars in a `compat-mods/` folder (it isn't committed): they load in the dev client and in the game tests. `DEADWAKE_TEST_PACK=/path/to/pack.zip` turns a resource pack on for the tests (for example Fresh Animations), and `DEADWAKE_TEST_ONLY="ragdoll"` runs only the checks whose names contain that text.

## Releases

Releases are automatic. Every push to `main` is built and tested in a real game client by GitHub Actions; if everything passes, the jar is attached to the release for the version in `gradle.properties`.
- To ship fixes for the current version, just push to `main`: the release's jar is replaced.
- To start a new version, raise `version` in `gradle.properties` and add a section for it at the top of `CHANGELOG.md`. The next push to `main` creates that release, with the changelog section as its notes.

**Version numbers** go up by one each release, from `.1` to `.10`, then the first number goes up: 3.1, 3.2, 3.3 … 3.9, 3.10, then 4.0, 4.1 … 4.10, then 5.0, and so on. The release step refuses any other format. (Releases before 3.1 used the older 0.x.y numbers.)

## Contributing

Issues and pull requests are welcome. Please run `./gradlew build runClientGameTest` before opening a pull request; the same checks run on every pull request.

## Research

The Zomboid spawning follows Project Zomboid's population settings and its helicopter event:
- [PZwiki: Helicopter](https://pzwiki.net/wiki/Helicopter): one visit on day 6 to 9, between 9 AM and 7 PM, drawing the dead from all around.
- [All sandbox settings](https://wiki.indifferentbroccoli.com/ProjectZomboid/AllSandboxSettings): population start and peak multipliers, peak day, and respawn hours, unseen hours and multiplier.
- [Zombie respawn guide](https://www.bisecthosting.com/blog/project-zomboid-zombies-respawn-time) and [zombie spawning guide](https://www.gameskinny.com/tips/project-zomboid-zombie-spawning-how-to-adjust-spawns/): respawn every 72 hours into cells unseen for 16 hours, at 10%.

## Credits

- **Code, art and tests:** made with [Claude](https://claude.ai), Anthropic's AI, through Claude Code.
- **Idea, direction and playtesting:** [TrapNouz](https://github.com/TrapNouz), who plays every version in game and reports what to fix.

## License

Deadwake is open source under the [MIT License](LICENSE).

