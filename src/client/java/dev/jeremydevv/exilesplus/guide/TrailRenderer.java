package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.navigation.TrailLine;
import dev.jeremydevv.exilesplus.navigation.TrailLine.Knot;
import dev.jeremydevv.exilesplus.poi.CollectibleMatch.Spot;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/** Extract one immutable snapshot. A frame never mixes a new direction with an old trail. */
final class TrailRenderer {
    private record Frame(TrailLine line, TrailGeometry.Lead lead, Spot highlight) { }
    private static final Frame EMPTY = new Frame(TrailLine.EMPTY, null, null);
    private final java.util.Map<LevelRenderState, Frame> frames = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private List<Knot> prior = List.of();
    private Knot approach;

    // Level render states are reused. Clear just this frame, preserving the live route and approach.
    void hide(LevelRenderState state) {
        frames.remove(state);
    }

    void extract(LevelRenderState state, float partialTick, TrailLine line, boolean showArrow, Spot highlight) {
        Frame frame = highlight == null ? EMPTY : new Frame(TrailLine.EMPTY, null, highlight);
        var steps = line.knots();
        var player = Minecraft.getInstance().player;
        if (player != null && steps.size() > 1) {
            if (prior != steps && (prior.isEmpty() || !prior.getFirst().equals(steps.getFirst()))) {
                int index = prior.indexOf(steps.getFirst());
                approach = index > 0 ? prior.get(index - 1) : null;
            }
            var at = player.getPosition(partialTick);
            frame = new Frame(line, showArrow ? TrailGeometry.lead(line, approach, at.x, at.z) : null, highlight);
        } else approach = null;
        prior = steps;
        frames.put(state, frame);
    }

    boolean submit(LevelRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        var frame = frames.get(state);
        if (frame == null || frame.line.knots().isEmpty() && frame.highlight == null) return false;
        var eye = state.cameraRenderState.pos;
        collector.submitCustomGeometry(stack, RenderTypes.debugQuads(), (pose, vertices) -> {
            TrailGeometry.Sink sink = (x, y, z, color) -> vertices.addVertex(pose, x, y, z).setColor(color);
            TrailGeometry.draw(sink, frame.line, frame.lead, eye.x, eye.y, eye.z);
            if (frame.highlight != null) CollectibleHighlight.draw(sink, frame.highlight, eye.x, eye.y, eye.z);
        });
        return true;
    }
}
