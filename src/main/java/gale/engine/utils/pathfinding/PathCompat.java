package gale.engine.utils.pathfinding;

import net.minecraft.block.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BlockPos;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/** What Augustus's pathfinder used from its patched vanilla classes, done with plain 1.8.9 calls. */
final class PathCompat {
   private PathCompat() {
   }

   /** Augustus's Block.hasCollisionBox(): true, except for these blocks you walk through. */
   static boolean hasCollisionBox(Block b) {
      return !(b instanceof BlockAir || b instanceof BlockBanner || b instanceof BlockBush || b instanceof BlockButton
         || b instanceof BlockFire || b instanceof BlockLever || b instanceof BlockLiquid || b instanceof BlockPortal
         || b instanceof BlockRailBase || b instanceof BlockRedstoneWire || b instanceof BlockReed || b instanceof BlockSign
         || b instanceof BlockTorch || b instanceof BlockTripWire || b instanceof BlockTripWireHook);
   }

   static IBlockState state(Chunk chunk, int x, int y, int z) {
      return chunk.getBlockState(new BlockPos(x, y, z));
   }

   static IBlockState state(IBlockAccess world, int x, int y, int z) {
      return world.getBlockState(new BlockPos(x, y, z));
   }

   static Chunk chunk(World world, int x, int z) {
      return world.getChunkFromChunkCoords(x >> 4, z >> 4);
   }

   static boolean chunkLoaded(World world, int chunkX, int chunkZ) {
      return world.getChunkProvider().chunkExists(chunkX, chunkZ);
   }

   static boolean passable(Block block, IBlockAccess world, int x, int y, int z) {
      return block.isPassable(world, new BlockPos(x, y, z));
   }

   static Vec3 cross(Vec3 v, double x, double y, double z) {
      return new Vec3(v.yCoord * z - v.zCoord * y, v.zCoord * x - v.xCoord * z, v.xCoord * y - v.yCoord * x);
   }

   static Vec3 scale(Vec3 v, double d) {
      return new Vec3(v.xCoord * d, v.yCoord * d, v.zCoord * d);
   }
}
