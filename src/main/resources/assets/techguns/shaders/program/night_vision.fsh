#version 150

// Techguns night vision device look: green phosphor monochrome with grain, scanlines, flicker and a vignette.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

uniform vec2 OutSize;
// 0..1, wraps every second (20 ticks)
uniform float Time;
// 0 = untouched image, 1 = full effect (fades on switching)
uniform float Intensity;
// 1 = moving grain and flicker, 0 = frozen image
uniform float Animation;

out vec4 fragColor;

const float TAU = 6.2831853;

float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    float time = Time * Animation;
    vec3 original = texture(DiffuseSampler, texCoord).rgb;

    // slight blur against the pixel look of a tube image
    vec3 soft = original * 0.5
            + texture(DiffuseSampler, texCoord + vec2(oneTexel.x, 0.0)).rgb * 0.125
            + texture(DiffuseSampler, texCoord - vec2(oneTexel.x, 0.0)).rgb * 0.125
            + texture(DiffuseSampler, texCoord + vec2(0.0, oneTexel.y)).rgb * 0.125
            + texture(DiffuseSampler, texCoord - vec2(0.0, oneTexel.y)).rgb * 0.125;

    float lum = dot(soft, vec3(0.299, 0.587, 0.114));
    lum = pow(clamp(lum * 1.25, 0.0, 1.0), 0.85);

    // grain, new pattern every frame-ish, stronger in the dark like amplifier noise
    vec2 pixel = floor(texCoord * OutSize);
    float noise = hash(pixel + floor(time * 400.0) * vec2(17.0, 59.0)) - 0.5;
    // frozen grain reads as dirt on the screen, so the static image has much less of it
    float grain = mix(0.3, 1.0, Animation);
    lum += noise * mix(0.09, 0.04, lum) * grain;

    // faint scanlines and a slow brightness flicker (integer frequencies: seamless when Time wraps)
    lum *= 0.97 + 0.03 * sin(texCoord.y * OutSize.y * 1.5);
    lum *= 1.0 + 0.02 * sin(time * TAU * 7.0) + 0.015 * sin(time * TAU * 23.0);

    // soft round vignette
    vec2 centered = (texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    float vignette = 1.0 - smoothstep(0.35, 0.95, length(centered)) * 0.55;
    lum = clamp(lum * vignette, 0.0, 1.0);

    // phosphor ramp: dark green through green to a pale green-white in the highlights
    vec3 nv = mix(vec3(0.01, 0.045, 0.015), vec3(0.30, 0.95, 0.25), smoothstep(0.0, 0.75, lum));
    nv = mix(nv, vec3(0.80, 1.0, 0.75), smoothstep(0.75, 1.0, lum));

    fragColor = vec4(mix(original, nv, clamp(Intensity, 0.0, 1.0)), 1.0);
}
