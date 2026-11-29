package io.github.trapnouz.deadwake.item;

import io.github.trapnouz.deadwake.infection.InfectionData;
import io.github.trapnouz.deadwake.infection.InfectionManager;
import io.github.trapnouz.deadwake.infection.InfectionStage;
import io.github.trapnouz.deadwake.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;


/**
 * Bandage: stops bleeding, heals a little.
 * Disinfectant: cures an infection only before the fever starts.
 * Antibiotics: cure up to the fever stage; push sickness back to fever; useless when terminal.
 * Zombie Cure Serum: cures any stage, but leaves you weak for a while.
 */
public class MedicalItem extends Item {
	public enum Kind {
		BANDAGE, DISINFECTANT, ANTIBIOTICS, SERUM
	}

	private final Kind kind;

	public MedicalItem(Kind kind, Properties properties) {
		super(properties);
		this.kind = kind;
	}

	/**
	 * Sounds timed to the use animation (the client's MedicalAnimations): each one plays on the tick
	 * its moment happens, from the player's position, so people nearby hear it in 3D. Ticks are
	 * counted from the start of use.
	 */
	private static final java.util.Map<Kind, int[][]> SOUND_CUES = java.util.Map.of(
		// tear the bandage, three turns round the arm, pull it tight
		Kind.BANDAGE, new int[][] {{1, 0}, {9, 1}, {19, 1}, {29, 1}, {37, 2}},
		// open the cap, then pour as the bottle tips over
		Kind.DISINFECTANT, new int[][] {{1, 0}, {12, 1}},
		// shake, then tip back and swallow
		Kind.ANTIBIOTICS, new int[][] {{0, 0}, {14, 1}},
		// two flicks, the needle in and the plunger down, then out
		Kind.SERUM, new int[][] {{11, 0}, {15, 0}, {20, 1}, {44, 2}});

	@Override
	public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int ticksRemaining) {
		if (level.isClientSide()) {
			return;
		}
		int used = stack.getUseDuration(entity) - ticksRemaining;
		for (int[] cue : SOUND_CUES.get(this.kind)) {
			if (cue[0] == used) {
				net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound = soundFor(this.kind, cue[1]);
				float pitch = 0.94F + entity.getRandom().nextFloat() * 0.12F;
				level.playSound(null, entity.getX(), entity.getEyeY() - 0.4, entity.getZ(), sound, net.minecraft.sounds.SoundSource.PLAYERS, 0.9F, pitch);
			}
		}
	}

	private static net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> soundFor(Kind kind, int step) {
		return switch (kind) {
			case BANDAGE -> step == 0 ? ModSounds.BANDAGE_TEAR : step == 1 ? ModSounds.BANDAGE_WRAP : ModSounds.BANDAGE_TIGHTEN;
			case DISINFECTANT -> step == 0 ? ModSounds.DISINFECTANT_UNCAP : ModSounds.DISINFECTANT_POUR;
			case ANTIBIOTICS -> step == 0 ? ModSounds.ANTIBIOTICS_RATTLE : ModSounds.ANTIBIOTICS_SWALLOW;
			case SERUM -> step == 0 ? ModSounds.SERUM_FLICK : step == 1 ? ModSounds.SERUM_INJECT : ModSounds.SERUM_WITHDRAW;
		};
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
		if (entity instanceof ServerPlayer player) {
			this.treat(player);
		}
		return super.finishUsingItem(stack, level, entity);
	}

	private void treat(ServerPlayer player) {
		InfectionData data = InfectionManager.get(player);
		InfectionStage stage = data.stage();
		switch (this.kind) {
			case BANDAGE -> {
				boolean wasBleeding = InfectionManager.stopBleeding(player);
				player.heal(2.0F);
				tell(player, wasBleeding ? "You bandage the wound. The bleeding stops." : "You wrap your wounds.", ChatFormatting.GREEN);
			}
			case DISINFECTANT -> {
				if (stage == InfectionStage.INCUBATING) {
					InfectionManager.cure(player);
					tell(player, "You clean the wound out. It burns, but it worked.", ChatFormatting.GREEN);
				} else if (stage == InfectionStage.HEALTHY) {
					InfectionManager.cleanWound(player);
					tell(player, "You clean your wounds.", ChatFormatting.GRAY);
				} else {
					tell(player, "Too late to clean it. The infection is already inside you.", ChatFormatting.RED);
				}
			}
			case ANTIBIOTICS -> {
				switch (stage) {
					case INCUBATING, FEVER -> {
						InfectionManager.cure(player);
						tell(player, "The fever breaks. You're going to live.", ChatFormatting.GREEN);
					}
					case SICKNESS -> {
						InfectionManager.setBackToFever(player);
						tell(player, "The pills slow it down, but it's not gone.", ChatFormatting.GOLD);
					}
					case TERMINAL -> tell(player, "The pills do nothing. You need something stronger.", ChatFormatting.RED);
					default -> tell(player, "You take the pills. Nothing happens.", ChatFormatting.GRAY);
				}
			}
			case SERUM -> {
				if (stage != InfectionStage.HEALTHY) {
					InfectionManager.cure(player);
					player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 2400, 0));
					player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 200, 0));
					tell(player, "Your veins burn... then the sickness drains away.", ChatFormatting.AQUA);
				} else {
					player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 200, 0));
					tell(player, "You weren't infected. What a waste.", ChatFormatting.GRAY);
				}
			}
		}
	}

	private static void tell(ServerPlayer player, String text, ChatFormatting color) {
		player.sendOverlayMessage(Component.literal(text).withStyle(color));
	}
}
