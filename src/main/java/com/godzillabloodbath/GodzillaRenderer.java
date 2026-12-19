package com.godzillabloodbath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class GodzillaRenderer extends EntityRenderer<GodzillaEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(GodzillaBloodbathMod.MODID, "textures/entity/godzilla.png");
    private static final int BONES = GodzillaAnimations.BONES.length;

    public GodzillaRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(GodzillaEntity e) { return TEXTURE; }

    @Override
    public boolean shouldRender(GodzillaEntity e, Frustum f, double x, double y, double z) { return true; }

    @Override
    public void render(GodzillaEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        double now = e.tickCount + pt;
        double t = now / 20.0;
        double[][] r = new double[BONES][3], p = new double[BONES][3];
        GodzillaAnimations.pose(e.getAnimState(), t, (now - e.animStart) / 20.0, r, p);
        double k = Mth.clamp((now - e.animStart) / 8.0, 0.0, 1.0);       // 0.4 s blend between animations
        if (k < 1.0) {
            double[][] r0 = new double[BONES][3], p0 = new double[BONES][3];
            GodzillaAnimations.pose(e.prevState, t, (now - e.prevAnimStart) / 20.0, r0, p0);
            for (int i = 0; i < BONES; i++) for (int j = 0; j < 3; j++) {
                r[i][j] = Mth.lerp(k, r0[i][j], r[i][j]);
                p[i][j] = Mth.lerp(k, p0[i][j], p[i][j]);
            }
        }

        float bodyYaw = Mth.rotLerp(pt, e.yRotO, e.getYRot());
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        GodzillaModel.render(new Matrix4f(ps.last().pose()), vc, light, r, p);
        ps.popPose();

        if (e.getBeamPhase() == 2) renderBeam(e, pt, ps, buf, now);
    }

    private void renderBeam(GodzillaEntity e, float pt, PoseStack ps, MultiBufferSource buf, double now) {
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        Vec3 mouth = e.mouthPos().subtract(e.getX(), e.getY(), e.getZ());
        Vec3 imp = e.getImpact().subtract(ex, ey, ez);
        Vec3 d = imp.subtract(mouth);
        if (d.lengthSqr() < 1.0) return;
        Vec3 dir = d.normalize();
        Vec3 ref = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = dir.cross(ref).normalize();
        Vec3 v = dir.cross(u).normalize();
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buf.getBuffer(RenderType.lightning());
        double pulse = 1.0 + 0.12 * Math.sin(now * 1.3);
        layer(vc, m, mouth, imp, u, v, 3.6 * pulse, 255, 50, 20, 70);
        layer(vc, m, mouth, imp, u, v, 1.5 * pulse, 255, 210, 170, 190);
    }

    private static void layer(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 u, Vec3 v, double rad, int r, int g, int bl, int al) {
        int seg = 8;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            Vec3 o0 = u.scale(Math.cos(a0) * rad).add(v.scale(Math.sin(a0) * rad));
            Vec3 o1 = u.scale(Math.cos(a1) * rad).add(v.scale(Math.sin(a1) * rad));
            vtx(vc, m, a.add(o0), r, g, bl, al);
            vtx(vc, m, a.add(o1), r, g, bl, al);
            vtx(vc, m, b.add(o1), r, g, bl, al);
            vtx(vc, m, b.add(o0), r, g, bl, al);
        }
    }

    private static void vtx(VertexConsumer vc, Matrix4f m, Vec3 p, int r, int g, int b, int a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();
    }
}
