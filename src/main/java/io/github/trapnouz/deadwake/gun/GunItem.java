package io.github.trapnouz.deadwake.gun;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A firearm. Left click fires, hold right click to aim down the sights, R reloads, I inspects.
 * Firing and reloading happen on the server ({@link GunLogic}); the client animates them.
 */
public class GunItem extends Item {
	private final GunSpec spec;
	private final Supplier<Item> ammo;

	public GunItem(GunSpec spec, Supplier<Item> ammo, Properties properties) {
		super(properties.component(GunComponents.AMMO, 0));
		this.spec = spec;
		this.ammo = ammo;
	}

	public GunSpec spec() {
		return this.spec;
	}

	public Item ammoItem() {
		return this.ammo.get();
	}

	public static int getAmmo(ItemStack stack) {
		return stack.getOrDefault(GunComponents.AMMO, 0);
	}

	public static boolean isReloading(ItemStack stack) {
		return stack.has(GunComponents.RELOAD);
	}

	/** Hold right click to aim down the sights. */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return 72000;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.NONE;
	}

	@Override
	public boolean canDestroyBlock(ItemStack stack, BlockState state, Level level, BlockPos pos, LivingEntity user) {
		return false;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		builder.accept(Component.translatable("item.deadwake.gun.ammo", getAmmo(stack), this.spec.magazine())
			.withStyle(getAmmo(stack) == 0 ? ChatFormatting.RED : ChatFormatting.GRAY));
		builder.accept(Component.translatable(this.ammoItem().getDescriptionId()).withStyle(ChatFormatting.DARK_GRAY));
		String damage = this.spec.pellets() > 1 ? this.spec.pellets() + " × " + format(this.spec.damage()) : format(this.spec.damage());
		builder.accept(Component.translatable(this.spec.automatic() ? "item.deadwake.gun.damage_auto" : "item.deadwake.gun.damage", damage)
			.withStyle(ChatFormatting.DARK_GRAY));
		builder.accept(Component.translatable("item.deadwake.gun.loud", (int) this.spec.noiseRadius()).withStyle(ChatFormatting.DARK_RED));
		builder.accept(Component.translatable("item.deadwake.gun.controls").withStyle(ChatFormatting.DARK_GRAY));
	}

	private static String format(float value) {
		return value == Math.floor(value) ? String.valueOf((int) value) : String.format(Locale.ROOT, "%.1f", value);
	}
}
