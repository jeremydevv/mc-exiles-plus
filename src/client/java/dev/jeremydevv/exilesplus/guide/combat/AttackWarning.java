package dev.jeremydevv.exilesplus.guide.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.component.CustomModelData;
import org.joml.Matrix4f;

/** Recognize the ground effect carried by an item display, regardless of which mob cast it. */
public final class AttackWarning {
    private final Matrix4f transform = new Matrix4f();
    private boolean active;

    public boolean active() { return active; }

    public void tick(Minecraft client, boolean enabled) {
        active = false;
        var player = client.player;
        if (!enabled || player == null || client.level == null || !player.isAlive() || player.isSpectator()) return;
        // A display's anchor can be 128 blocks below its visible surface. The entity's
        // collision/culling box does not describe the area painted by the server pack.
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof Display.ItemDisplay display) || display.isRemoved()) continue;
            var item = display.itemRenderState();
            if (item == null) continue;
            var stack = item.itemStack();
            var kind = kind(stack.get(DataComponents.ITEM_MODEL));
            var state = display.renderState();
            if (kind == null || state == null) continue;

            // DisplayRenderer applies the billboard rotation, interpolated display transform
            // and item-display half turn, in that order. The indicator item has no pose override.
            var billboard = state.billboardConstraints();
            var camera = client.gameRenderer.mainCamera();
            float yaw = switch (billboard) {
                case VERTICAL, CENTER -> camera.yRot() - 180;
                default -> display.getYRot();
            };
            float pitch = switch (billboard) {
                case HORIZONTAL, CENTER -> -camera.xRot();
                default -> display.getXRot();
            };
            var pose = state.transformation().get(display.calculateInterpolationProgress(1));
            transform.rotationYXZ((float) Math.toRadians(-yaw), (float) Math.toRadians(pitch), 0)
                    .mul(pose.getMatrix()).rotateY((float) Math.PI);
            int light = client.getEntityRenderDispatcher().getPackedLightCoords(display, 1);
            int lightByte = LightCoordsUtil.block(light) * 16 + LightCoordsUtil.sky(light);
            var color = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY).getColor(0);
            if (AreaIndicator.contains(kind, transform, display.getX(), display.getY(), display.getZ(),
                    lightByte, color == null ? 0 : color, client.level.getGameTime(),
                    player.getX(), player.getY(), player.getZ())) {
                active = true;
                return;
            }
        }
    }

    static AreaIndicator.Kind kind(Identifier model) {
        if (model == null || !model.getNamespace().equals("shaderfx")) return null;
        return switch (model.getPath()) {
            case "area_indicator" -> AreaIndicator.Kind.BASE;
            case "area_indicator_step" -> AreaIndicator.Kind.STEP;
            case "area_indicator_wall" -> AreaIndicator.Kind.WALL;
            default -> null;
        };
    }
}
