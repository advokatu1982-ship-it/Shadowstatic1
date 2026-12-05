package com.shadowstatic.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, ShadowStaticMod.MODID);

    public static final BooleanProperty LIT = BooleanProperty.create("lit");
    public static final BooleanProperty EXTRACTED = BooleanProperty.create("extracted");

    public static final RegistryObject<Block> EMBEDDED_MONITOR = BLOCKS.register("embedded_monitor",
            () -> new EmbeddedMonitorBlock(BlockBehaviour.Properties.of().strength(4.0f, 12.0f).sound(SoundType.METAL).lightLevel(s -> 9).noOcclusion()));

    public static final RegistryObject<Block> VOID_TERMINAL = BLOCKS.register("void_terminal",
            () -> new Block(BlockBehaviour.Properties.of().strength(6.0f, 20.0f).sound(SoundType.METAL).lightLevel(s -> 11).noOcclusion()) {
                @Override
                public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
                    ItemStack held = player.getItemInHand(hand);
                    if (!level.isClientSide && player instanceof ServerPlayer sp) {
                        if (held.is(ModItems.TV_ACCESS_KEY.get())) {
                            ((ServerLevel) level).sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 45, 0.5, 0.8, 0.5, 0.1);
                            level.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 1.0f, 1.2f);
                            TvBaseBuilder.teleportToTvBase(sp);
                        } else {
                            player.displayClientMessage(Component.literal("§c[ДОСТУП ЗАПРЕЩЁН] §7Требуется Ключ доступа ТВ-менов."), true);
                        }
                    }
                    return InteractionResult.sidedSuccess(level.isClientSide);
                }
            });

    public static final RegistryObject<Block> COMMAND_LECTERN = BLOCKS.register("command_lectern",
            () -> new Block(BlockBehaviour.Properties.of().strength(5.0f, 18.0f).sound(SoundType.METAL).lightLevel(s -> 12).noOcclusion()) {
                @Override
                public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
                    if (!level.isClientSide && player instanceof ServerPlayer sp) {
                        TvBaseBuilder.openLecternConsole(sp, pos);
                        level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0f, 1.3f);
                    }
                    return InteractionResult.sidedSuccess(level.isClientSide);
                }
            });

    public static final RegistryObject<Block> FLICKERING_TV = BLOCKS.register("flickering_tv",
            () -> new FlickeringTvBlock(BlockBehaviour.Properties.of().strength(3.0f, 10.0f).sound(SoundType.GLASS)
                    .lightLevel(s -> s.getValue(LIT) ? 10 : 2).randomTicks()));

    public static final RegistryObject<Block> MEGA_SCREEN_BLOCK = BLOCKS.register("mega_screen_block",
            () -> new Block(BlockBehaviour.Properties.of().strength(-1.0f, 3600000.0f).sound(SoundType.GLASS).lightLevel(s -> 13)));

    public static final RegistryObject<Item> EMBEDDED_MONITOR_ITEM = ModItems.ITEMS.register("embedded_monitor",
            () -> new BlockItem(EMBEDDED_MONITOR.get(), new Item.Properties()));
    public static final RegistryObject<Item> VOID_TERMINAL_ITEM = ModItems.ITEMS.register("void_terminal",
            () -> new BlockItem(VOID_TERMINAL.get(), new Item.Properties()));
    public static final RegistryObject<Item> COMMAND_LECTERN_ITEM = ModItems.ITEMS.register("command_lectern",
            () -> new BlockItem(COMMAND_LECTERN.get(), new Item.Properties()));
    public static final RegistryObject<Item> FLICKERING_TV_ITEM = ModItems.ITEMS.register("flickering_tv",
            () -> new BlockItem(FLICKERING_TV.get(), new Item.Properties()));
    public static final RegistryObject<Item> MEGA_SCREEN_ITEM = ModItems.ITEMS.register("mega_screen_block",
            () -> new BlockItem(MEGA_SCREEN_BLOCK.get(), new Item.Properties()));

    public static class EmbeddedMonitorBlock extends Block {
        public EmbeddedMonitorBlock(Properties props) {
            super(props);
            this.registerDefaultState(this.stateDefinition.any().setValue(EXTRACTED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(EXTRACTED);
        }

        @Override
        public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            if (!level.isClientSide) {
                if (!state.getValue(EXTRACTED)) {
                    level.setBlock(pos, state.setValue(EXTRACTED, true), 2);
                    player.displayClientMessage(Component.literal("§d[МОНИТОР АВАНПОСТА] §7Зона подавления помех активна. Извлечён чип данных."), true);
                    player.getInventory().add(new ItemStack(ModItems.LORE_CHIP.get()));
                    level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 1.0f, 0.7f);
                } else {
                    player.displayClientMessage(Component.literal("§8[МОНИТОР АВАНПОСТА] §7Память уже извлечена. Островок безопасности активен."), true);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    public static class FlickeringTvBlock extends Block {
        public FlickeringTvBlock(Properties props) {
            super(props);
            this.registerDefaultState(this.stateDefinition.any().setValue(LIT, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT);
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            level.setBlock(pos, state.setValue(LIT, !state.getValue(LIT)), 2);
            level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.2, 0.2, 0.2, 0.01);
        }
    }
}
