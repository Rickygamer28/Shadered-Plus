package com.example.skyblocks.client;

import java.util.Map;
import org.joml.Matrix4f;

/**
 * The OIIA cat's skeleton (models/complex/oiia_cat_rigged.glb, made by tools/models/oiia_cat/rig.py; skinned by
 * OiiaCatMesh): its bones and where their joints are, and a cat's bones posed from code - each turned about its joint.
 */
final class OiiaCatRig {
    /** The bones and their joints (model units): the same as rig.py's. The back in three (the chest - the root -, the
     * middle of it, the hips), a neck, the head with its jaw (and tongue) and ears, the legs with their paws (the front
     * paws their toes), the tail in six. */
    static final String BODY = "body", SPINE = "spine", HIPS = "hips", NECK = "neck", HEAD = "head", JAW = "jaw", TONGUE = "tongue", EAR_L = "ear_l",
            EAR_R = "ear_r";
    static final float[] SPINE_AT = {0.0F, 18.0F, 2.0F}, HIPS_AT = {0.0F, 17.0F, -8.0F}, NECK_AT = {0.8F, 20.5F, 9.5F}, HEAD_AT = {1.6F, 22.45F, 13.0F},
            JAW_AT = {-0.63F, 21.2F, 22.91F}, TONGUE_AT = {-0.57F, 21.04F, 23.26F}, EAR_L_AT = {4.8F, 33.0F, 19.5F}, EAR_R_AT = {-3.4F, 33.0F, 19.5F};
    /** The face looks a little to one side (its head's turned on the model): its own forward and across (its jaw opens about across). */
    static final float[] FACE_FWD = {-0.48022F, 0.0F, 0.87715F}, FACE_RIGHT = {0.87715F, 0.0F, 0.48022F};
    /** Front left, front right, back left, back right: the legs (at the hip) and their paws (at the knee); the front paws' toes. */
    static final String[] LEGS = {"leg_fl", "leg_fr", "leg_bl", "leg_br"}, PAWS = {"paw_fl", "paw_fr", "paw_bl", "paw_br"}, TOES = {"toe_fl", "toe_fr"};
    static final float[][] LEGS_AT = {{8.10F, 6.20F, 16.90F}, {-5.60F, 6.20F, 17.40F}, {6.00F, 7.60F, -13.60F}, {-7.20F, 7.60F, -15.30F}};
    static final float[][] PAWS_AT = {{8.10F, 2.6F, 16.90F}, {-5.60F, 2.6F, 17.40F}, {6.00F, 3.0F, -13.60F}, {-7.20F, 3.0F, -15.30F}};
    static final float[][] TOES_AT = {{8.10F, 0.6F, 17.6F}, {-5.60F, 0.6F, 18.1F}};
    static final String[] TAIL = {"tail_1", "tail_2", "tail_3", "tail_4", "tail_5", "tail_6"};
    static final float[][] TAIL_AT = {{-0.1F, 22.0F, -22.5F}, {-0.3F, 21.0F, -26.2F}, {-0.4F, 19.6F, -29.9F}, {-0.5F, 17.9F, -33.6F}, {-0.9F, 16.0F, -37.4F},
            {-1.1F, 14.9F, -41.0F}};

    private OiiaCatRig() {}

    /** The bones' matrices for one cat: each, model space at rest -> posed (by the mesh's bone order). */
    static final class Posed {
        private final Map<String, Integer> bones;
        private final Matrix4f[] out;

        Posed(Map<String, Integer> bones) {
            this.bones = bones;
            out = new Matrix4f[bones.size()];
            for (int i = 0; i < out.length; i++) {
                out[i] = new Matrix4f();
            }
        }

        Matrix4f[] matrices() {
            return out;
        }

        /** This bone's matrix. */
        void set(String bone, Matrix4f m) {
            Integer i = bones.get(bone);
            if (i != null && i >= 0 && i < out.length) {
                out[i].set(m);
            }
        }

        /** A turn about a joint: yaw (about y), then pitch (about x), then roll (about z: a tilt), degrees. */
        static Matrix4f turn(float[] at, float yaw, float pitch, float roll) {
            return new Matrix4f().translation(at[0], at[1], at[2]).rotateY(yaw * net.minecraft.util.Mth.DEG_TO_RAD).rotateX(pitch * net.minecraft.util.Mth.DEG_TO_RAD)
                    .rotateZ(roll * net.minecraft.util.Mth.DEG_TO_RAD).translate(-at[0], -at[1], -at[2]);
        }

        /** As turn, into a matrix already there (worked out the same way). */
        static Matrix4f turn(float[] at, float yaw, float pitch, float roll, Matrix4f into) {
            return into.translation(at[0], at[1], at[2]).rotateY(yaw * net.minecraft.util.Mth.DEG_TO_RAD).rotateX(pitch * net.minecraft.util.Mth.DEG_TO_RAD)
                    .rotateZ(roll * net.minecraft.util.Mth.DEG_TO_RAD).translate(-at[0], -at[1], -at[2]);
        }

        static Matrix4f turn(float[] at, float yaw, float pitch, Matrix4f into) {
            return into.translation(at[0], at[1], at[2]).rotateY(yaw * net.minecraft.util.Mth.DEG_TO_RAD).rotateX(pitch * net.minecraft.util.Mth.DEG_TO_RAD)
                    .translate(-at[0], -at[1], -at[2]);
        }

        /** A turn about a joint: yaw (about y), then pitch (about x), degrees. */
        /** A turn about a joint, about an axis (degrees); and scaled along it (a stretch, 1 none). */
        static Matrix4f about(float[] at, float[] axis, float degrees, float[] along, float stretch, Matrix4f into) {
            into.translation(at[0], at[1], at[2]).rotate(degrees * net.minecraft.util.Mth.DEG_TO_RAD, axis[0], axis[1], axis[2]);
            if (stretch != 1.0F) {
                float k = stretch - 1.0F;
                into.mul(new Matrix4f(1 + k * along[0] * along[0], k * along[1] * along[0], k * along[2] * along[0], 0,
                        k * along[0] * along[1], 1 + k * along[1] * along[1], k * along[2] * along[1], 0,
                        k * along[0] * along[2], k * along[1] * along[2], 1 + k * along[2] * along[2], 0, 0, 0, 0, 1));
            }
            return into.translate(-at[0], -at[1], -at[2]);
        }

        /** Scaled about a joint across an axis (not along it): fattened. */
        static Matrix4f across(float[] at, float[] axis, float by, Matrix4f into) {
            float k = by - 1.0F, x = axis[0], y = axis[1], z = axis[2];
            // (I + k (I - a a)): k along everything but the axis
            into.set(1 + k * (1 - x * x), -k * y * x, -k * z * x, 0, -k * x * y, 1 + k * (1 - y * y), -k * z * y, 0, -k * x * z, -k * y * z, 1 + k * (1 - z * z), 0,
                    0, 0, 0, 1);
            return new Matrix4f().translation(at[0], at[1], at[2]).mul(into).translate(-at[0], -at[1], -at[2]);
        }

        /** As turn, then scaled (x, y, z) about the joint too. */
        static Matrix4f turn(float[] at, float yaw, float pitch, float roll, float sx, float sy, float sz, Matrix4f into) {
            return into.translation(at[0], at[1], at[2]).rotateY(yaw * net.minecraft.util.Mth.DEG_TO_RAD).rotateX(pitch * net.minecraft.util.Mth.DEG_TO_RAD)
                    .rotateZ(roll * net.minecraft.util.Mth.DEG_TO_RAD).scale(sx, sy, sz).translate(-at[0], -at[1], -at[2]);
        }

        static Matrix4f turn(float[] at, float yaw, float pitch) {
            return new Matrix4f().translation(at[0], at[1], at[2]).rotateY(yaw * net.minecraft.util.Mth.DEG_TO_RAD).rotateX(pitch * net.minecraft.util.Mth.DEG_TO_RAD)
                    .translate(-at[0], -at[1], -at[2]);
        }
    }
}
