package com.shadowstatic.mod;

import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;
import java.util.List;
import java.util.function.Consumer;

public class VoidMirrorItem extends Item implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public VoidMirrorItem(Properties props) { super(props); }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && selected && entity instanceof ServerPlayer sp && level.getGameTime() % 10 == 0) {
            if (level.dimension().equals(ShadowStaticMod.TV_VOID_DIM)) {
                int outX = (int) Math.round(sp.getX() * 8.0);
                int outZ = (int) Math.round(sp.getZ() * 8.0);
                sp.displayClientMessage(Component.literal(
                        String.format("§d[ЗЕРКАЛО] Выход в реальность: §fX: %d  |  Z: %d", outX, outZ)), true);
            }
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.dimension().equals(ShadowStaticMod.TV_VOID_DIM)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("§7Отражение пусто... Зеркало работает только внутри Теневого измерения."), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            VoidTeleporterHandler.startTeleportSequence(sp, 4.0, false);
            sp.getCooldowns().addCooldown(this, 160);
            level.playSound(null, sp.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 0.6f);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Показывает координаты выхода в реальный мир (1:8)").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("ПКМ в Теневом мире: Возврат в обычный мир (6 сек)").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle_ctrl", 0, state ->
                state.setAndContinue(RawAnimation.begin().thenLoop("animation.void_mirror.idle"))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private GeoItemRenderer<VoidMirrorItem> renderer;
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    this.renderer = new GeoItemRenderer<>(
                            new DefaultedItemGeoModel<>(new ResourceLocation(ShadowStaticMod.MODID, "void_mirror")));
                }
                return this.renderer;
            }
        });
    }
}
