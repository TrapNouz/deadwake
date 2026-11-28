# Changelog

Each version here becomes a GitHub release. Pushing to `main` rebuilds the jar for the current
version; raising `version` in `gradle.properties` (with a new section below) starts a new release.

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
