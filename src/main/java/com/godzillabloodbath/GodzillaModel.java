package com.godzillabloodbath;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Triangle-mesh model baked from the Bedrock poly_mesh geometry (assets/.../models/godzilla.bin). */
final class GodzillaModel {
    static final class Bone {
        String name; int parent; float px, py, pz; int tris; float[] data; // 3 verts * 8 floats (x y z u v nx ny nz) per triangle
    }

    private static Bone[] bones;
    private static boolean failed;

    private GodzillaModel() {}

    static synchronized Bone[] get() {
        if (bones != null || failed) return bones;
        ResourceLocation loc = new ResourceLocation(GodzillaBloodbathMod.MODID, "models/godzilla.bin");
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(loc);
             DataInputStream d = new DataInputStream(new BufferedInputStream(in, 1 << 16))) {
            int n = d.readInt();
            Bone[] out = new Bone[n];
            for (int i = 0; i < n; i++) {
                Bone b = new Bone();
                byte[] nm = new byte[d.readUnsignedShort()];
                d.readFully(nm);
                b.name = new String(nm, java.nio.charset.StandardCharsets.UTF_8);
                b.parent = d.readInt();
                b.px = d.readFloat(); b.py = d.readFloat(); b.pz = d.readFloat();
                b.tris = d.readInt();
                b.data = new float[b.tris * 24];
                for (int k = 0; k < b.data.length; k++) b.data[k] = d.readFloat();
                out[i] = b;
            }
            bones = out;
        } catch (IOException e) {
            failed = true;
            GodzillaBloodbathMod.LOGGER.error("Could not load godzilla.bin", e);
        }
        return bones;
    }

    /** rot: degrees (Bedrock convention), pos: blocks, both [bone][3]. base = current pose-stack matrices. */
    static void render(Matrix4f base, VertexConsumer vc, int light, double[][] rot, double[][] pos) {
        Bone[] bs = get();
        if (bs == null) return;
        Matrix4f[] m = new Matrix4f[bs.length];
        Vector3f v = new Vector3f(), nrm = new Vector3f();
        for (int i = 0; i < bs.length; i++) {
            Bone b = bs[i];
            Matrix4f mi = new Matrix4f(b.parent >= 0 ? m[b.parent] : base);
            mi.translate((float) pos[i][0], (float) pos[i][1], (float) pos[i][2]);
            mi.translate(b.px, b.py, b.pz);
            // Bedrock angle = minus right-handed angle; vertices get Z first, then Y, then X
            mi.rotateX((float) Math.toRadians(-rot[i][0]));
            mi.rotateY((float) Math.toRadians(-rot[i][1]));
            mi.rotateZ((float) Math.toRadians(-rot[i][2]));
            mi.translate(-b.px, -b.py, -b.pz);
            m[i] = mi;
            if (b.tris == 0) continue;
            Matrix3f nm = new Matrix3f(mi);
            float[] a = b.data;
            for (int t = 0; t < b.tris; t++) {
                int o = t * 24;
                for (int k = 0; k < 4; k++) {          // triangle sent as a quad: last vertex repeated
                    int q = o + Math.min(k, 2) * 8;
                    mi.transformPosition(a[q], a[q + 1], a[q + 2], v);
                    nm.transform(a[q + 5], a[q + 6], a[q + 7], nrm);
                    vc.vertex(v.x, v.y, v.z).color(255, 255, 255, 255).uv(a[q + 3], a[q + 4])
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nrm.x, nrm.y, nrm.z).endVertex();
                }
            }
        }
    }
}
