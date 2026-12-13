package gale.engine.render;


import gale.engine.utils.render.ShaderRenderPass;
public interface RenderPassTask {
   void execute(ShaderRenderPass shaderRenderPass);
}
