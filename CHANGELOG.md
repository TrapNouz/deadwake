# Changelog

Each version here becomes a GitHub release. Pushing to `main` rebuilds the jar for the current
version; raising `version` in `gradle.properties` (with a new section below) starts a new release.

Versions count 3.1, 3.2 … 3.10, then 4.0, 4.1 … 4.10, then 5.0. Versions before 3.1 used 0.x.y.

## 4.9

- **The bunker's way out pops out of the ground.** The ladder now climbs straight up to a wooden trapdoor in a squat concrete hatch standing a block above levelled ground (an open trapdoor over a ladder climbs like one). A ring of stone wall with a fence gate keeps the dead out of the yard round it, with lanterns on the corner posts, and anything hostile inside is put back out over the wall. Where the yard stands higher than the land, stone steps lead down from the gate. Bunkers built by 4.8 keep their entrance room.
- New companion mod: **[DeadAnimation](https://github.com/TrapNouz/DeadAnimation)**, two-handed first-person animations for axes, pickaxes, shovels and hoes.

## 4.8

- **Fixed: you couldn't get out of the bunker.** Its inside button wasn't wired to the iron door. The entrance is rebuilt as a small concrete room at the top of the ladder, lit by a lantern, with a button beside the door inside and out (the door closes behind you), and steps down when the ground outside is lower. Bunkers in existing worlds get a working button beside their door when the world loads.
- **The HUD looks like the end of the world.** The day panel is a battered steel plate, rusting and scratched, taped on and smeared with dried blood, with *DAY 6* stamped on it, a threat meter of ten warning lights, and a skull in place of the sun or moon when it's deadly or a horde is coming. The new day sputters on like a failing light over a stroke of blood, with how many nights you've survived. The wounds panel and the voice meter are steel plates too.
- **Blood at the edges of your view** when you're down to your last few hearts, beating with your pulse and flashing when you're hit; sickly green as an infection takes hold. Setting: Blood at the Edges.
- README brought up to date, with an overview of everything the mod does.

## 4.7

- **Backpacks.** A survivor's rucksack worn in a new back slot (beside the offhand slot; right of the armour in creative) and opened with B, from the world or your inventory. Five tiers: leather (18 slots), iron (27), gold (36), diamond (45) and netherite (54), each made from the one before at a crafting table (8 iron, 8 gold, 6 diamonds) or, for netherite, the smithing table, with everything inside kept. It shows on your back, bigger for each tier, with a bedroll, zip pocket and canteen; it's dropped full when you die, and spills its contents if burnt (netherite doesn't burn). Airdrop crates sometimes hold one.

## 4.6

- **Day 1 is dangerous again, but survivable.** After a quiet first hour, the dead start at a third of their full strength (about 3 arriving an hour on the first morning, up to 7 around you on the first night) and reach full strength by the third morning (was: almost nobody on day 1, full strength on day 4). Setting: Day 1 Strength.
- **A horde on the first night.** At dusk on day 1, a horde of 6 to 9 roams somewhere 60 to 110 blocks from each player. It doesn't know where you are. Setting: First Night Horde. Wandering hordes no longer wait for the ramp either.
- **Realistic preset.** One switch for only the dead that could plausibly exist: walkers, crawlers and runners, no sburgs, rotcaps or breachers.
- Configs still at the 4.5 default of 72 hours to full strength move to 48.

## 4.5

- **The dead come back hour by hour (new default spawning).** No zombie arrives on the first morning; then they come a few at a time, out of sight, more each hour over the first three days and roughly twice as many at night, up to a limit around you that also rises with the days. Nothing builds up while you're at the limit. Wandering hordes wait until day 2's evening, night hordes until day 4. Settings: Spawning (Gradual, Zomboid or Around you), Full Strength After, Arrivals per Hour. Configs from 4.4 or earlier that were on Zomboid spawning (the old default) move to Gradual; pick Zomboid again in the settings if you want it.
- **You start in an abandoned bunker.** New worlds start you in a concrete room under the ground near spawn, with shattered glass from a fallen light across the floor, cobwebs, bunks, supplies, a ladder up to a hatch with an iron door. No zombie appears within 40 blocks, anything hostile that gets in is put back out, breachers can't break it, and you come back to it when you die without a bed. `/deadwake bunker` builds one in an older world. Setting: Start in a Bunker.
- **New infected: the rotcap.** Taken over by a fungus, its skull split open into shelf-fungus plates: blind beyond a few blocks, but it hears everything; it rushes, grabs and bites hard, and bursts into spores when it dies (nausea, and a chance of infection). From day 4, mostly at night.
- **Fixed: no ragdoll with Entity Model Features / Fresh Animations.** EMF drew dying zombies with its own animation, so they just stood there (most noticeable on gun kills). A dying zombie is now drawn with the plain model so its ragdoll shows; living ones keep their EMF look.
- **Simple Voice Chat:** with it installed, zombies hear what you say over voice chat, and Deadwake no longer opens your microphone itself.
- README: the HUD, spawning and compatibility sections rewritten to match.

## 4.4

- **Fixed: the day panel could disappear with HUD mods.** Deadwake's day panel, condition panel and voice meter were drawn as part of the vanilla status-effects element, so HUD mods that hide or redraw vanilla parts (OneConfig / VanillaHUD and the like) took them away too. They now draw on their own layer, whatever happens to the vanilla HUD (they still hide with F1).
- **Fixed: a warning in the log after dying** ("Received attachment change for unknown target ... deadwake:hud"): the server no longer sends HUD updates to a player on the death screen.

## 4.3

- **Ragdoll deaths.** Dead zombies go down as physics bodies: they collapse away from the killing blow, arms and head flopping loose, necks and hips bending only as far as real ones, and land on whatever is there: over a ledge, down a step, against a wall. Setting: Ragdoll Deaths.
- **Fixed: a hit to the head made the head disappear.** Any killing blow to the head used to take the head off, so a pistol headshot sent it flying. Now only a blade (axe, sword, hoe) beheads; a bullet, an arrow, a club or a fist kills it with its head on, and bullets from gun mods (like TaCZ) leave a bullet hole. A marked head is also never hidden unless its carved version can be drawn.
- **Fixed: the starting ammo filled the inventory.** With TaCZ builds whose ammo doesn't stack yet, every round took its own slot. The spare rounds now come as one pile. (Ammo already given in a world stays as it is.)

## 4.2

- **A sidearm to start with.** With **Timeless and Classics Zero (TaCZ)** installed, the first time you join a world you start with a loaded **Glock 17** (17 rounds, one chambered) and **34 spare 9mm rounds**. Once per player per world, not on every respawn. Without TaCZ nothing changes.
  - Settings: Starting Pistol, Starting Spare Rounds. Another pack's pistol can be set in the config file (`starterGun`, `starterAmmo`, `starterMagazine`).

## 4.1

- **Airdrops.** Every 3 days (from day 2), in daylight, a four-engine cargo plane drones over and drops a supply crate on a parachute, 120 to 300 blocks away; you're told which way and about how far.
  - Close enough (or once you head its way while it is still falling), you see it come down rocking under its canopy; a tall column of smoke rises from it for about six minutes.
  - The new **supply crate** holds medicine, food, iron weapons and armour, a crossbow and arrows, tools and materials.
  - The landing is loud: the dead within 64 blocks come, wandering hordes turn toward it, and a few are already round it when you arrive.
  - Settings: Airdrops, Airdrop Every, Airdrop Distance. New command `/deadwake airdrop`.

## 4.0

- **Your voice draws zombies** (optional, off by default): turn on *Voice Draws Zombies* in the settings and talking out loud makes noise, from a few blocks for a quiet voice to 24 for a shout (half while sneaking). A small meter under the day panel shows how loud you are.
  - Only your microphone's loudness is measured, on your own computer; no sound is recorded or sent.
  - *Voice Threshold* sets how loud you must be; with no microphone it switches itself off and tells you why; a server can turn it off for everyone with *Allow Voice*.

## 3.10

- **Zombies now populate the world like in Project Zomboid** (new default, *Zomboid Spawning*):
  - Every place already has its dead the first time you get near it: villages are packed (2.4 a chunk, inside the houses too), other buildings busy, open land moderate, forests and mountains sparse, water empty, and groups lurk in caves.
  - They stay: they never despawn and are saved with the world. A village you clear stays cleared.
  - Every 72 in-game hours, regions nobody has been near for 16 hours get back up to 10% of their dead.
  - Places you reach later and the ones that come back hold more as the days pass: 1x on day 1, 1.5x by day 28.
  - The older spawner (zombies kept around you, more at night) is still there: turn off *Zomboid Spawning*.
- **The helicopter:** once, between day 6 and day 9, a helicopter circles low over you for about 3 minutes. It doesn't land. Every zombie within 150 blocks heads for it, then it flies off.
- **Horde nights** (optional, off by default): every few days, from 22:00 to 04:00, they come in waves; no sleeping, and the day panel counts down.
- **Blood scent:** bleeding or badly hurt, you leave a trail zombies follow.
- **Zombies drop what they carried**, fitting who they were (a nurse bandages, a farmer seeds...).
- **The breacher** (from day 20, rare, at night): a giant that smashes through walls up to iron to get at you.
- **The day panel's threat meter** shows how many zombies are within 32 blocks of you.
- The older spawner's day 1 is a little busier (13 at night instead of 10).
- New settings for all of it, and new commands `/deadwake population`, `/deadwake helicopter` and `/deadwake summon breacher`.

## 3.9

- **Deadwake Walkers:** regular zombies and husks now look like the people they used to be. 12 zombie skins (an office worker, a builder in a hard hat, a nurse, a police officer, a farmer, a jogger, a teenager, a woman in a summer dress, a soldier, a pensioner, a surgeon, a mechanic) and 4 sun-dried husks (a hiker, a rancher, a mechanic, a tourist), each with its own face, hair, clothes and decay.
- Each zombie keeps its skin for good, and blood, lost limbs, weapon marks and severed heads all match it.
- It's a resource pack built into the mod, on by default: turn it off in Options → Resource Packs. Other packs can add or replace skins.

## 3.8

- **A day panel** in the top-left corner: the day, the time and a threat meter that goes from *Calm* to *Deadly*. Each new day is announced in the middle of the screen with a bell toll, then flies into the panel; a day that starts a harder tier comes up in red.
- **The days get harder little by little.** Zombie numbers, speed, health and damage grow a bit every in-game hour instead of jumping on days 4, 8, 15 and 30.
- **The time of day decides how many are around you.** Quietest from 09:00 to 15:00 (your time to loot), building through the afternoon and evening to the full amount at night, easing off before dawn. The night boost and the runners and sburgs fade in at dusk and out at dawn.
- **Morning thinning:** between 06:00 and 09:00, far-off zombies nobody can see drift away. The ones near you or hunting you stay.
- **Gunshots from any mod are very loud.** Zombies hear them from 48 blocks, nearby wandering hordes turn toward them, and noise raises how many may gather round you for about an hour.
- **Fixed: wandering hordes faded away** before you could meet them. They now roam together for 12 in-game hours, then break up.
- New **Day & Night** settings page: the daily rhythm (8 sliders), night speed and damage, morning thinning, and how much noise draws more.

## 3.7

- **Three new kinds of infected**, each with its own model, skin, animations and voice:
  - **Crawler** (from day 1): lost its legs and drags itself along on its arms, jaw hanging open. It's low, quicker than a walker, fits under one-block gaps, and grabs your ankles so you can barely move.
  - **Runner** (from day 3): recently turned. It shrieks when it spots you, sprints and lunges. Walking won't get you away; sprinting will.
  - **Sburg** (from day 6, rare): a huge, bloated corpse with four times the health. It heaves and spits molten bile that burns you and sets the ground on fire.
  - The stronger the kind, the later and rarer it is. Runners and sburgs mostly come out at night. All the chances are in the settings (new **Infected Kinds** page).
- **Weapons leave marks shaped like the weapon**, carved into the zombie's head or chest: an axe cuts a deep wedge through to the skull, a sword slashes, a mace caves the head in, a pickaxe or spear punches a hole, an arrow a small one.
- **Broken doors fall down.** When a horde breaks a door it comes off its hinges, falls flat into the room away from them, slams down and stays on the floor. Hit it to get the door back.
- **Days to gear up, nights to fear.** Day 1 has far fewer zombies in daylight. After dark, every zombie is quicker and hits harder until dawn.
- **Wandering hordes** (from day 2): a big group sometimes appears together somewhere around you, near or far, and roams the area. They come for you only if they notice you. Never two in half a day, likelier the longer it's been quiet, and you hear them from their direction.
- New commands: `/deadwake summon <crawler|runner|sburg>` and `/deadwake wanderinghorde`.

## 3.6

- **Fixed: the settings screen ignoring clicks** when opened from some mod lists, such as OneConfig's on macOS. The pointer and hover effects worked, but clicking a category, switch, slider or button did nothing.
  - The screen now also watches the mouse button directly. A press that never reaches it as a click is still handled where the pointer is, and sliders follow the pointer while you hold the button.
  - A click that does arrive normally is never counted twice.
  - If a mod reports click positions in another scale than the screen is drawn in, the click falls back to where the pointer is drawn.

## 3.5

- **Using a medical item is now done with both of your hands**, in your own skin and sleeves, step by step:
  - **Antibiotics:** bring the bottle up, twist the cap off with the other hand and flick it away, tip the bottle and shake two pills into your palm, put the bottle down, pills to your mouth.
  - **Disinfectant:** twist the cap off and toss it, hold your forearm out, tip the bottle and pour it over the arm (which flinches at the sting), stand the bottle back up.
  - **Bandage:** hold your forearm out, start the roll at the wrist and wind it round three times working up the arm (the roll shrinks, the wrapping builds up on your arm), then pull it tight.
  - **Zombie Cure Serum:** bring the syringe up, pull the needle cap off and throw it, flick it twice, hold your forearm out, inject, press the plunger down as the serum empties, pull it out.
- The caps you throw away really fly off and tumble out of view. Each step's sound is re-timed to land on it.
- Taking care of yourself takes longer, so the motions have room: bandage 3.5 s, disinfectant 3 s, antibiotics 2.5 s, serum 3.5 s.
- For left-handed players the whole thing is mirrored. With Punchy! installed, Deadwake's hands take over while you use a medical item.

## 3.4

- **Sound for every medical item**, timed to its animation:
  - **Bandage:** the cloth tears, three swishes as it's wound round your arm, then a tug and creak as it's pulled tight.
  - **Disinfectant:** the cap clicks open, then it glugs out onto the wound and fizzes.
  - **Antibiotics:** pills rattle as the bottle is shaken, then a gulp.
  - **Zombie Cure Serum:** two glass ticks as it's flicked, a prick and a squeaking plunger with the serum hissing through, then a click as it's pulled out.
- Each sound has three variations and a slight random pitch, so repeated use doesn't sound copied. Other players hear them from where you stand. The old repeating eat/drink noise is gone.
- Subtitles for all of them. The sounds are made from scratch by `tools/generate_medical_sounds.py`, so there's nothing to credit or license.

## 3.3

- **Works with Punchy!** (first-person animations and visible hands). The 3D medical items show in Punchy!'s hands, and while you use one, Deadwake's own animation plays instead of the item being drawn twice. Punchy! takes over again as soon as you stop. Nothing extra to install; Deadwake still runs the same without Punchy!.
- More reliable automated tests: a zombie in the daylight test could kill the test player now that day-1 zombies are faster, which made later tests fail. The test keeps the player safe, and the test runner now respawns the player if a test ever kills them by accident.

## 3.2

- **3D medical items.** Bandages, disinfectant, antibiotics, the Zombie Cure Serum and zombie blood are real 3D objects in your hand, on the ground and in item frames: a cloth roll with a loose end, an amber bottle with a red-cross label, an orange pill bottle, a syringe with a needle and green serum, and a corked vial of blood. The inventory keeps the flat icons so the hotbar stays easy to read.
- **Each one has its own animation when you use it**, in first person, with matching arm poses in third person:
  - **Bandage:** brought across to your other arm and wound round it three times, then pulled tight. The roll gets smaller as it unwinds.
  - **Disinfectant:** lifted, tipped over and poured on the wound, with drips falling.
  - **Antibiotics:** the bottle is shaken, then tipped back to your mouth.
  - **Zombie Cure Serum:** raised, flicked twice, jabbed in, and the plunger pushes down as the serum empties, then it's pulled out.

## 3.1

The first release with the new version numbers (3.1, 3.2 … 3.10, then 4.0).

- **A new settings screen.** Frosted dark glass over the blurred game, in the style of OneConfig:
  - A sidebar with Deadwake's icon and version, a search box (Ctrl+F) and six categories with icons. A red highlight glides to the one you pick.
  - Every setting is its own card with a short description, a sliding switch or a draggable slider, and tags for settings that need a restart or only change your screen.
  - Changed settings show a reset arrow; "Reset page" resets the whole category.
  - Search finds settings by name or description across every category.
  - Smooth everything: the panel fades and grows in, pages and cards slide in, cards light up under the mouse, switches slide, sliders ease and scrolling glides.
- Still opened from Mod Menu (Mods → Deadwake → settings button), still optional, and nothing else to install.

## 0.2.0

- **Mod Menu support.** Deadwake shows up in Mod Menu (and mod lists that use its API) with its icon, description and links, and has a **settings screen**: zombies, caves, spawning, hordes and doors, wounds and infection, and health bars. Hover over a setting to see what it does. Changes are saved when you close the screen and apply right away in a world you host.
- Mod Menu stays optional: Deadwake runs the same without it, and the settings are still in `config/deadwake.json`. The screen's "Open config folder" button gets you to the rarer settings, like the day-by-day difficulty table.
- Deadwake has an icon.

## 0.1.1

Day 1 is tougher. Zombies were so slow (about 1 block a second) that players geared up under no pressure at all.

- **Day 1–3:** zombie speed 0.15 → **0.21**, nearly twice as fast in real terms (about 1.9 blocks a second instead of 1.0; you walk at 4.3). Damage 3 → **4**, up to **10** zombies near you instead of 8, groups of **1–3** instead of 1–2, bite chance 5% → **6%**. Health and the spawn safe zone are unchanged.
- **Later days** keep climbing: 0.22, 0.23 (vanilla), 0.25, then **0.27** from day 30 (about 3.2 blocks a second).
- **Fixed:** the cave boost made zombies 4x faster instead of 2x, because a mob's real speed goes with the square of its speed stat. Cave zombies now really move twice as fast. Zombies already in caves pick up the fix on their own.
- **Existing worlds** pick up the new numbers automatically. If you edited the tier table in `config/deadwake.json`, your values are kept.

## 0.1.0

First public release, for Fabric on Minecraft 26.3.

### Zombies
- Slow, shambling vanilla zombies that don't burn in daylight.
- Difficulty rises every day across five tiers: speed, health, damage, group size, bite chance and night hordes.
- No baby zombies.

### Spawning
- Fair spawning: a safe zone around world spawn for the first days, spawns 24–56 blocks away and preferably behind you, small spread-out groups and a per-player cap.
- Zombies spawn in dark caves around underground players. Underground they are 2x faster, hit 2x harder and have 1.5x health.

### Doors and noise
- Only a horde can break a door: 10 zombies for a wooden door, 20 for an iron one. The door cracks, splinters and bursts.
- Noise from sprinting, doors, mining, fighting and pounding on doors draws zombies.

### Wounds, infection and treatment
- Scratches, lacerations and bites. Bleeding, and a three-day infection that ends with you rising as a zombie.
- Bandages, disinfectant, antibiotics, a zombie cure serum, and zombie blood. Medical supplies turn up in loot chests.
- A wound panel shows each condition with its countdown and what to do. Effects and medical items explain themselves when you hover over them.

### Combat feel
- Blood where hits land, flinching, and zombies that get bloodier as they lose health.
- A killing blow to the head takes the head off; hard hits can cut off arms.
- Dead zombies topple over with physics, and severed heads and arms fly off, bounce and settle.
- Rusty health bars over mobs with 1–5 danger skulls (glowing eyes on cave-boosted zombies).
