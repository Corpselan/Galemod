package gale.engine.mixin.accessor;

import net.minecraft.block.BlockLiquid;
import net.minecraft.util.BlockPos;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A liquid's flow direction (protected in vanilla; ProjectileSimulator pushes projectiles with it). */
@Mixin(BlockLiquid.class)
public interface BlockLiquidAccessor {
   @Invoker("getFlowVector") Vec3 gale$getFlowVector(IBlockAccess world, BlockPos pos);
}
