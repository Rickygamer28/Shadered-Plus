#version 150

// The OIIA cat, posed here on the graphics card: the game's own cut-out entity shader (rendertype_entity_cutout_no_cull)
// with the skinning OiiaCatMesh used to do on the CPU put in front - each vertex moved by its bones (blended by its
// weights), then by the cat's pose; lit, fogged and tinted (hurt) just as the game's entities are. Its mesh is uploaded
// once; only the bones and the pose change.

#moj_import <light.glsl>
#moj_import <fog.glsl>

in vec3 Position;
in vec4 Joints;     // (its four bones' numbers, as bytes)
in vec2 UV0;
in ivec2 Weights01; // (its four weights, out of 32767)
in ivec2 Weights23;
in vec3 Normal;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

uniform mat4 PoseMat;     // (the cat's place and turn: what the CPU put on every vertex)
uniform mat3 PoseNormal;
uniform ivec2 LightUV;    // (the light where it is)
uniform ivec2 OverlayUV;  // (red when hurt)
uniform int BoneCount;
uniform mat4 Bones[32];   // (each bone: model space at rest -> posed)

out float vertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec2 texCoord0;

void main() {
    ivec4 joint = ivec4(Joints * 255.0 + 0.5);
    vec4 weight = vec4(vec2(Weights01), vec2(Weights23)) / 32767.0;
    vec3 p = vec3(0.0);
    vec3 n = vec3(0.0);
    float total = 0.0;
    for (int k = 0; k < 4; k++) {
        float w = weight[k];
        if (w > 0.0) {
            mat4 b = joint[k] < BoneCount ? Bones[joint[k]] : mat4(1.0);
            p += w * (b * vec4(Position, 1.0)).xyz;
            n += w * (mat3(b) * Normal);
            total += w;
        }
    }
    if (total < 0.01) {
        p = Position;
        n = Normal;
    } else {
        p /= total;
    }
    vec3 posed = (PoseMat * vec4(p, 1.0)).xyz;
    vec3 nor = PoseNormal * n;
    float len = length(nor);
    if (len > 1.0e-6) {
        nor /= len;
    }

    gl_Position = ProjMat * ModelViewMat * vec4(posed, 1.0);

    vertexDistance = fog_distance(posed, FogShape);
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, nor, vec4(1.0));
    lightMapColor = texelFetch(Sampler2, LightUV / 16, 0);
    overlayColor = texelFetch(Sampler1, OverlayUV, 0);
    texCoord0 = UV0;
}
