uniform vec3 iteminstancingCamera;
uniform float iteminstancingClock;
uniform float iteminstancingScale;
uniform vec3 iteminstancingCenter;
uniform vec3 iteminstancingHalfSize;
uniform int iteminstancingFlat;
uint iteminstancing_base;
float iteminstancing_float(uint at) { return uintBitsToFloat(iteminstancing_data[iteminstancing_base + at]); }
vec3 iteminstancing_vector(uint at) { return vec3(iteminstancing_float(at), iteminstancing_float(at + 1u), iteminstancing_float(at + 2u)); }
vec4 iteminstancing_quatMultiply(vec4 a, vec4 b) {
    return vec4(a.w * b.xyz + b.w * a.xyz + cross(a.xyz, b.xyz), a.w * b.w - dot(a.xyz, b.xyz));
}
vec3 iteminstancing_rotate(vec4 q, vec3 p) { return p + 2.0 * cross(q.xyz, cross(q.xyz, p) + q.w * p); }
mat3 iteminstancing_matrix(vec4 q) {
    return mat3(iteminstancing_rotate(q, vec3(1,0,0)), iteminstancing_rotate(q, vec3(0,1,0)), iteminstancing_rotate(q, vec3(0,0,1)));
}
void main() {
    vec3 position;
    mat3 rotation;
    mat3 tangentRotation;
    uint light;
#if ITEMINSTANCING_MODE == 0
    iteminstancing_base = uint(gl_InstanceID) * 36u;
    mat4 instance = mat4(vec4(iteminstancing_vector(0u), iteminstancing_float(3u)), vec4(iteminstancing_vector(4u), iteminstancing_float(7u)),
            vec4(iteminstancing_vector(8u), iteminstancing_float(11u)), vec4(iteminstancing_vector(12u), iteminstancing_float(15u)));
    position = (instance * vec4(iris_Position, 1.0)).xyz;
    rotation = mat3(iteminstancing_vector(22u), iteminstancing_vector(25u), iteminstancing_vector(28u));
    tangentRotation = mat3(instance);
    light = uint(iteminstancing_float(20u)) | (uint(iteminstancing_float(21u)) << 16u);
    iteminstancing_iris_UV1 = iris_UV1;
    iteminstancing_iris_Entity = iris_Entity;
#else
    iteminstancing_base = uint(gl_InstanceID) * 10u;
    light = iteminstancing_data[iteminstancing_base + 3u];
#if ITEMINSTANCING_MODE == 3
    float age = iteminstancingClock + iteminstancing_float(4u);
    float phase = iteminstancing_float(5u);
    float angle = age / 20.0 + phase;
    float s = sin(angle), c = cos(angle);
    rotation = mat3(c,0,-s,0,1,0,s,0,c);
    position = rotation * (iris_Position + iteminstancing_vector(6u)) + iteminstancing_vector(0u) - iteminstancingCamera;
    position.y += 0.25 * iteminstancingScale;
    if (iteminstancing_float(9u) != 0.0) position.y += sin(age / 10.0 + phase) * 0.1 + 0.1;
#else
    float phase = iteminstancing_float(5u);
    vec4 yaw = vec4(0, sin(phase * 0.5), 0, cos(phase * 0.5));
    vec4 q = iteminstancingFlat != 0 ? iteminstancing_quatMultiply(yaw, vec4(0.70710678118,0,0,0.70710678118)) : yaw;
    float rate = iteminstancing_float(9u);
    float angle = iteminstancing_float(4u) + rate * fract(iteminstancingClock);
    q = iteminstancing_quatMultiply(q, vec4(0,sin(angle * 0.5),0,cos(angle * 0.5)));
    rotation = iteminstancing_matrix(normalize(q));
    float height = dot(abs(vec3(rotation[0].y, rotation[1].y, rotation[2].y)), iteminstancingHalfSize);
    vec3 copy = iteminstancing_vector(6u);
    bool pile = copy.z < 0.0;
    vec3 spread = rotation * vec3(copy.xy, pile ? copy.z + 1.0 : 0.0);
    spread.y = height + (pile ? abs(spread.y) : copy.z * (height * 2.0 + 0.002)) + 0.002;
    position = rotation * (iris_Position - iteminstancingCenter) + iteminstancing_vector(0u) + spread - iteminstancingCamera;
#endif
    tangentRotation = rotation;
    iteminstancing_iris_UV1 = iris_UV1;
    iteminstancing_iris_Entity = iris_Entity;
#endif
    iteminstancing_iris_Position = position;
    iteminstancing_iris_Normal = normalize(rotation * iris_Normal);
    iteminstancing_at_tangent = vec4(normalize(tangentRotation * at_tangent.xyz), at_tangent.w * sign(determinant(tangentRotation)));
    iteminstancing_iris_UV2 = ITEMINSTANCING_UV2_TYPE(max(vec2(iris_UV2), vec2(light & 65535u, light >> 16u)));
    iteminstancing_original_main();
}
