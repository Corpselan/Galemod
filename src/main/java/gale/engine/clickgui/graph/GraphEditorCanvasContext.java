package gale.engine.clickgui.graph;


import gale.engine.clickgui.components.GraphEditorComponent;
import gale.engine.settings.GraphSetting;
import gale.engine.settings.graph.GraphViewport;
public class GraphEditorCanvasContext implements GraphViewport {
   public final GraphSetting graphSetting;
   public final GraphEditorComponent editorComponent;

   @Override
   public double getMaxX(int n, short s, char ch) {
      return this.graphSetting.getMaxX();
   }

   @Override
   public double getMaxY(long l) {
      return this.graphSetting.getMaxY();
   }

   @Override
   public int toScreenX(double d) {
      GraphSetting graphSetting2 = this.graphSetting;
      return GraphEditorComponent.valueXToScreenXAccess(this.editorComponent, graphSetting2, d);
   }

   @Override
   public int toScreenY(double d) {
      GraphSetting graphSetting2 = this.graphSetting;
      return GraphEditorComponent.valueYToScreenYAccess(this.editorComponent, graphSetting2, d);
   }

   @Override
   public double getMinX(long l) {
      return this.graphSetting.getMinX();
   }

   @Override
   public int getCanvasY(long l) {
      return GraphEditorComponent.getCanvasYAccess(this.editorComponent);
   }

   public GraphEditorCanvasContext(GraphEditorComponent graphEditorComponent, GraphSetting graphSetting2) {
      this.editorComponent = graphEditorComponent;
      this.graphSetting = graphSetting2;
   }

   @Override
   public int getCanvasHeight() {
      return 200;
   }

   @Override
   public int getCanvasWidth() {
      return 800;
   }

   @Override
   public int getCanvasX(long l) {
      return GraphEditorComponent.getCanvasXAccess(this.editorComponent);
   }

   @Override
   public double getMinY(long l) {
      return this.graphSetting.getMinY();
   }
}
