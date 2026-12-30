#version 460 core

in vec3 outnormals;
in vec3 outposition;

out vec4 outColor;

const vec3 LIGHT_POSITION = vec3(-200, 200, 300);


void main(void) {

    float ambientStrength = 0.2;
    vec3 lightColor = vec3(1, 1, 1);
    vec3 ambient = ambientStrength * lightColor;
    vec3 normal = outnormals;
    vec3 lightDirection = normalize(LIGHT_POSITION - outposition);
    vec3 diffuse = max(dot(normal, lightDirection), 0) * lightColor ;

    vec3 color = normal * 0.5 + 0.5;
    vec3 result = (ambient + diffuse)* vec3(color);
    outColor = vec4(result, 1);
}
