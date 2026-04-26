package org.valkyrienskies.vs_template.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import reborncore.common.blockentity.MachineBaseBlockEntity;
import reborncore.common.screen.builder.ScreenHandlerBuilder;

import java.util.function.Predicate;

/**
 * RebornCoreの距離チェックがValkyrien Skiesの船上で誤動作する問題を修正する。
 *
 * 原因: RebornCoreの ScreenHandlerBuilder#isUsable は
 *   Vec3d.distanceTo(Vec3d) で距離計算してるため、
 *   VS2がPlayer#distanceToSqr に当ててるMixin(screen_distance_check)を
 *   すり抜けてしまう。結果として船上ではshipyard座標(数千万ブロック先)との
 *   距離が計算されて、毎tick canUse が false → GUIが即閉じる。
 *
 * 解決: VS2のAPI VSGameUtilsKt.squaredDistanceToInclShips を直接呼ぶ。
 * このAPIはプレイヤーが船上にいるかを判定して、適切な座標系で距離を返す。
 */
@Mixin(value = ScreenHandlerBuilder.class, remap = false)
public class MixinRebornScreenHandlerBuilder {

    /**
     * @author Sakuya
     * @reason Make RebornCore's distance check VS2-aware.
     */
    @Overwrite(remap = false)
    private Predicate<Player> isUsable(final MachineBaseBlockEntity blockEntity) {
        return player -> {
            final BlockPos pos = blockEntity.getBlockPos();
            if (blockEntity.getLevel().getBlockEntity(pos) != blockEntity) {
                return false;
            }
            final double distSq = VSGameUtilsKt.squaredDistanceToInclShips(
                    player,
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5
            );
            return distSq < 16.0 * 16.0;
        };
    }
}