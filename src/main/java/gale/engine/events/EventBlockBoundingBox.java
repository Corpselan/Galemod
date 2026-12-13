package gale.engine.events;

import gale.engine.events.listeners.BlockBoundingBoxListener;
import gale.engine.lib.events.AbstractEvent;
import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;

public class EventBlockBoundingBox extends AbstractEvent {
   public static final int ID = 3;
   private BlockPos blockPos;
   private Block block;
   private AxisAlignedBB boundingBox;

   public AxisAlignedBB getBoundingBox() {
      return this.boundingBox;
   }

   public void setBlock(Block block2) {
      this.block = block2;
   }

   public void setBlockPos(BlockPos pos) {
      this.blockPos = pos;
   }

   public EventBlockBoundingBox(AxisAlignedBB box, Block block2, BlockPos pos) {
      this.boundingBox = box;
      this.block = block2;
      this.blockPos = pos;
   }

   public BlockPos getBlockPos() {
      return this.blockPos;
   }

   @Override
   public void call(Object obj) {
      this.call2((BlockBoundingBoxListener)obj);
   }

   private void reset(AxisAlignedBB box, Block block2, BlockPos pos) {
      this.boundingBox = box;
      this.block = block2;
      this.blockPos = pos;
   }

   public EventBlockBoundingBox() {
   }

   public void setBoundingBox(AxisAlignedBB box) {
      this.boundingBox = box;
   }

   public void call2(BlockBoundingBoxListener listener) {
      listener.onBlockBoundingBox(this);
   }

   public Block getBlock() {
      return this.block;
   }
}
