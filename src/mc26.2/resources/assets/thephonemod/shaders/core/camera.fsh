#version 330

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    // the sky has no alpha in the game's picture
    fragColor = vec4(texture(Sampler0, texCoord0).rgb * vertexColor.rgb, 1.0);
}
