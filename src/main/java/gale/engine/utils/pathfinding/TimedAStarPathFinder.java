package gale.engine.utils.pathfinding;

import gale.engine.Engine;
import gale.engine.utils.AntiSamplerGuard;
import java.util.ArrayList;

public class TimedAStarPathFinder extends AStarPathFinder {
   public int iterations;

   public TimedAStarPathFinder(PathBlockPos pathBlockPos, PathBlockPos pathBlockPos2, boolean flag, boolean flag2, boolean flag3) {
       super(pathBlockPos, pathBlockPos2, flag, flag2, flag3);
   }

   public ArrayList computePathWithTimeout(long l) {
      if (AntiSamplerGuard.isGuardActive(6)) {
         return null;
      } else {
         this.iterations++;
         if (!PathCompat.chunkLoaded(mc.theWorld, this.goalPos.x >> 4, this.goalPos.z >> 4)) {
            return new ArrayList();
         } else {
            long l2 = System.currentTimeMillis();
            int n = this.startPos.x;
            int n2 = this.startPos.y;
            int n3 = this.startPos.z;
            long l3 = AStarPathFinder.packBlockKey(this.startPos.x, this.startPos.y, this.startPos.z);
            this.createAndQueueNode((PathNode)null, n, n2, n3, l3, false);

            while (System.currentTimeMillis() - l2 <= l) {
               if (this.openSet.isEmpty()) {
                  Engine.getInstance().getClass();
                  return new ArrayList();
               }

               PathNode pathNode = (PathNode)this.openSet.poll();
               if (this.closestHeuristic > pathNode.getHCost()) {
                  this.closestHeuristic = pathNode.getHCost();
               }

               if (pathNode.getHCost() < this.goalTolerance) {
                  Engine.getInstance().getClass();
                  ArrayList list = this.reconstructPath(pathNode);
                  if (this.smoothPath) {
                     boolean walkOnWater2 = this.walkOnWater;
                     list = this.simplifyPath(list, this.allowSwimming, walkOnWater2);
                  }

                  return list;
               }

               this.expandNode(pathNode);
            }

            return null;
         }
      }
   }
}
