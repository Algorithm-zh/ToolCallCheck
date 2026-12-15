package dev.toolcallcheck;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/** Synthetic fixtures. Music and model3d mirror the parameter shapes linked in the research notes. */
public class Examples {
    public enum ParentAction { KEEP, CLEAR }

    @Tool(description = "Change the parent folder")
    public void update(String id, @ToolParam(required = false) Long parentId) {
        throw new AssertionError();
    }

    @Tool(description = "Keep the current folder or move to root")
    public void explicit(String id, ParentAction action) {
        throw new AssertionError();
    }

    @Tool(description = "Store a numeric identifier")
    public void lossy(double id) { throw new AssertionError(); }

    @Tool(description = "Store an exact identifier")
    public void exact(String id) { throw new AssertionError(); }

    @Tool(description = "Generate music")
    public String music(@ToolParam(description = "音乐风格") String prompt,
                        @ToolParam(description = "歌词文本（可选）") String lyrics,
                        @ToolParam(description = "是否纯音乐，默认 false") Boolean instrumental,
                        ToolContext context) { throw new AssertionError(); }

    @Tool(description = "Generate music")
    public String optionalLyrics(String prompt, @ToolParam(required = false) String lyrics,
                                 Boolean instrumental, ToolContext context) { throw new AssertionError(); }

    @Tool(description = "Generate a 3D model")
    public String model3d(@ToolParam(description = "模型描述") String prompt,
                          @ToolParam(description = "参考图片 URL（可选）") String imageUrl,
                          @ToolParam(description = "模型版本") String model,
                          @ToolParam(description = "纹理") Boolean enableTexture,
                          @ToolParam(description = "PBR 材质") Boolean enablePbr,
                          ToolContext context) { throw new AssertionError(); }
}
