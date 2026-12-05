package com.shadowstatic.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public class VoidOutpostGenerator {
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;
        if (!(event.player instanceof ServerPlayer sp)) return;
        if (!sp.level().dimension().equals(ShadowStaticMod.TV_VOID_DIM)) return;
        if (sp.tickCount % 300 != 150) return;

        int px = (int) Math.floor(sp.getX());
        int pz = (int) Math.floor(sp.getZ());
        if (Math.abs(px) > 8000 || Math.abs(pz) > 8000) return;

        int sectorX = Math.floorDiv(px, 128) * 128 + 64;
        int sectorZ = Math.floorDiv(pz, 128) * 128 + 64;
        ServerLevel level = sp.serverLevel();
        BlockPos monPos = new BlockPos(sectorX, 6, sectorZ);

        if (!level.getBlockState(monPos).is(ModBlocks.EMBEDDED_MONITOR.get())) {
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if ((dx + dz) % 2 == 0) {
                        level.setBlock(new BlockPos(sectorX + dx, 5, sectorZ + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 2);
                    }
                }
            }
            for (int y = 6; y <= 9; y++) {
                level.setBlock(new BlockPos(sectorX - 3, y, sectorZ - 3), Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState(), 2);
                level.setBlock(new BlockPos(sectorX + 3, y, sectorZ - 3), Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState(), 2);
            }
            level.setBlock(monPos, ModBlocks.EMBEDDED_MONITOR.get().defaultBlockState(), 2);
            level.setBlock(new BlockPos(sectorX + 2, 6, sectorZ - 2), ModBlocks.VOID_TERMINAL.get().defaultBlockState(), 2);

            BlockPos chestPos = new BlockPos(sectorX - 2, 6, sectorZ - 2);
            level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 2);
            BlockEntity be = level.getBlockEntity(chestPos);
            if (be instanceof ChestBlockEntity chest) {
                chest.setItem(13, new ItemStack(ModItems.TV_ACCESS_KEY.get(), 1));
                chest.setItem(11, new ItemStack(ModItems.LORE_CHIP.get(), 2));
            }
        }
    }
}
