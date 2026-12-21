package com.example.engine

import android.opengl.GLES30
import android.util.Log

/**
 * Ultra-fast, zero-lag GLSL ES 3.0 Pitch-Dark Horror HDR Shader.
 * Everywhere is completely dark — ONLY the player's tactical handheld flashlight illuminates
 * the blood-soaked walls, wet pooled floors, drawers, and lurking monsters.
 */
object Shaders {

  const val WORLD_VERTEX = """#version 300 es
    precision highp float;
    layout(location = 0) in vec3 aPos;
    layout(location = 1) in vec3 aNormal;
    layout(location = 2) in vec2 aUv;

    uniform mat4 uMvp;
    uniform mat4 uModel;

    out vec3 vWorldPos;
    out vec3 vNormal;
    out vec2 vUv;

    void main() {
      vec4 wp = uModel * vec4(aPos, 1.0);
      vWorldPos = wp.xyz;
      vNormal = normalize(mat3(uModel) * aNormal);
      vUv = aUv;
      gl_Position = uMvp * vec4(aPos, 1.0);
    }
  """

  const val WORLD_FRAGMENT = """#version 300 es
    precision highp float;

    in vec3 vWorldPos;
    in vec3 vNormal;
    in vec2 vUv;

    uniform sampler2D uTex;
    uniform vec3 uColorTint;
    uniform float uRoughness;
    uniform float uEmissive;
    uniform float uAlpha;
    uniform int uIsGhost;
    uniform float uTime;

    // Camera & Tactical Handheld Flashlight (ONLY primary light source!)
    uniform vec3 uCamPos;
    uniform vec3 uFlashPos;
    uniform vec3 uFlashDir;
    uniform float uFlashIntensity;

    // Optional sparse emergency lights (0 during pitch-dark mode for max horror & FPS)
    uniform int uPointCount;
    uniform vec3 uPointPos[4];
    uniform vec3 uPointColor[4];
    uniform float uPointIntensity[4];

    // HDR & pitch-dark atmosphere
    uniform float uExposure;
    uniform float uHdrContrast;
    uniform float uScareAmount;
    uniform float uHighlight;
    uniform vec3 uFogColor;
    uniform float uFogDensity;

    out vec4 fragColor;

    // ACES Filmic Tone Mapping for deep velvety blacks and razor-sharp HDR flashlight peaks
    vec3 acesToneMap(vec3 x) {
      return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
    }

    void main() {
      vec4 texSample = texture(uTex, vUv);
      vec3 albedo = texSample.rgb * uColorTint;

      // Crisp micro-normal bump from luminance so blood streaks & cracks gleam under flashlight
      float lum = dot(texSample.rgb, vec3(0.299, 0.587, 0.114));
      vec3 N = normalize(vNormal + vec3(dFdx(lum), dFdy(lum), 0.0) * 0.65 * (1.0 - float(uIsGhost)));
      vec3 V = normalize(uCamPos - vWorldPos);

      if (uIsGhost == 1) {
        // Terrifying pale blood-tinted spectral monster silhouette with hollow rim glow
        float fresnel = pow(1.0 - clamp(abs(dot(N, V)), 0.0, 1.0), 1.5);
        float glitch = 0.68 + 0.32 * sin(uTime * 42.0 + vWorldPos.y * 14.0);
        // Illuminated sharply if player shines flashlight right onto the monster!
        vec3 toF = normalize(uFlashPos - vWorldPos);
        float beamHit = smoothstep(0.75, 0.96, dot(-toF, normalize(uFlashDir))) * uFlashIntensity;
        vec3 col = mix(vec3(0.55, 0.08, 0.07), vec3(0.92, 0.88, 0.84), clamp(fresnel * 0.8 + beamHit * 0.45, 0.0, 1.0));
        vec3 lit = col * (0.45 + fresnel * 2.2 + beamHit * 1.4) * glitch;
        fragColor = vec4(acesToneMap(lit * uExposure), uAlpha * (0.62 + fresnel * 0.38));
        return;
      }

      // Near-total pitch-black ambient (virtually zero light without your flashlight!)
      vec3 lighting = vec3(0.0018, 0.0022, 0.0026);

      // Powerful realistic handheld tactical flashlight cone (inner hotspot + soft outer spill + glossy wet reflection)
      if (uFlashIntensity > 0.01) {
        vec3 toLight = uFlashPos - vWorldPos;
        float dist = length(toLight);
        vec3 L = toLight / max(dist, 0.001);
        float spotCos = dot(-L, normalize(uFlashDir));
        float innerCore = smoothstep(0.89, 0.975, spotCos);
        float midBeam = smoothstep(0.76, 0.92, spotCos) * 0.52;
        float outerSpill = smoothstep(0.58, 0.82, spotCos) * 0.14;
        float atten = 1.0 / (1.0 + 0.065 * dist + 0.052 * dist * dist);
        float diff = max(dot(N, L), 0.0);
        vec3 H = normalize(L + V);
        // Stronger glossy reflection on wet bloody floors & metal drawers
        float specPow = mix(12.0, 84.0, 1.0 - uRoughness);
        float spec = pow(max(dot(N, H), 0.0), specPow) * (1.0 - uRoughness) * 2.1;
        // Slight crisp tungsten-LED warm core with cool edge tint
        vec3 flashColor = mix(vec3(0.86, 0.90, 0.96), vec3(1.0, 0.94, 0.80), innerCore);
        float cone = (innerCore * 1.35 + midBeam + outerSpill) * atten * uFlashIntensity;
        lighting += flashColor * (diff * 3.15 + spec * 1.85) * cone;
      }

      // Ultra-sparse emergency point lights (fast path skips loop entirely when 0!)
      for (int i = 0; i < 4; i++) {
        if (i >= uPointCount) break;
        vec3 toP = uPointPos[i] - vWorldPos;
        float d = length(toP);
        if (d > 8.0) continue;
        vec3 Lp = toP / max(d, 0.001);
        float att = 1.0 / (1.0 + 0.5 * d + 0.35 * d * d);
        lighting += uPointColor[i] * uPointIntensity[i] * att * max(dot(N, Lp), 0.0);
      }

      // Faint self-emissive glint only on exit sign / key glints / monster eyes
      vec3 hdr = albedo * lighting + albedo * uEmissive;

      // Subtle warm amber outline glint when aiming directly at an interactive drawer/door/item
      if (uHighlight > 0.01) {
        float pulse = 0.55 + 0.45 * sin(uTime * 7.0);
        hdr += vec3(0.95, 0.62, 0.16) * uHighlight * 0.24 * pulse;
      }

      // Thick pitch-black darkness swallow beyond flashlight beam distance
      float viewDist = length(uCamPos - vWorldPos);
      float fogFactor = 1.0 - exp(-uFogDensity * viewDist * viewDist * 0.075);
      hdr = mix(hdr, uFogColor, clamp(fogFactor, 0.0, 0.992));

      // ACES HDR Filmic Tone Mapping + deep contrast crush
      vec3 mapped = acesToneMap(hdr * uExposure);
      mapped = pow(mapped, vec3(1.0 / 2.2));
      mapped = mix(mapped, mapped * mapped * (3.0 - 2.0 * mapped), (uHdrContrast - 0.45) * 0.52);

      // Visceral crimson dread tint during monster encounters
      mapped = mix(mapped, mapped * vec3(1.38, 0.66, 0.64), uScareAmount * 0.65);

      fragColor = vec4(mapped, uAlpha);
    }
  """

  const val POST_VERTEX = """#version 300 es
    precision highp float;
    const vec2 POS[3] = vec2[3](
      vec2(-1.0, -1.0),
      vec2( 3.0, -1.0),
      vec2(-1.0,  3.0)
    );
    out vec2 vUv;
    void main() {
      gl_Position = vec4(POS[gl_VertexID], 0.0, 1.0);
      vUv = POS[gl_VertexID] * 0.5 + 0.5;
    }
  """

  const val POST_FRAGMENT = """#version 300 es
    precision highp float;
    in vec2 vUv;
    uniform float uTime;
    uniform float uScare;
    uniform float uSanityLoss;
    uniform float uFlashOn;
    out vec4 fragColor;

    float hash(vec2 p) {
      return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
    }

    void main() {
      vec2 d = vUv - 0.5;
      float r2 = dot(d, d);
      // Heavy claustrophobic horror vignette
      float vig = smoothstep(0.10, 0.66, r2);
      float pulse = 0.08 * uSanityLoss * (0.5 + 0.5 * sin(uTime * 8.2));
      float grain = (hash(vUv * 420.0 + uTime * 31.0) - 0.5) * (0.038 + uScare * 0.16);

      vec3 col = vec3(0.0);
      float alpha = vig * (0.64 + uSanityLoss * 0.22 + uScare * 0.22) + pulse;

      if (uScare > 0.01 || uSanityLoss > 0.30) {
        col = vec3(0.50, 0.03, 0.03) * (uScare * 0.78 + uSanityLoss * 0.24) * vig;
      }
      if (uFlashOn > 0.5) {
        col += vec3(1.0, 0.94, 0.80) * exp(-r2 * 14.0) * 0.028;
      }

      alpha = clamp(alpha + max(grain, 0.0) * 0.30, 0.0, 0.92);
      fragColor = vec4(col + grain * 0.07, alpha);
    }
  """

  fun compileProgram(vertSrc: String, fragSrc: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
    val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    val linkStatus = IntArray(1)
    GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linkStatus, 0)
    if (linkStatus[0] == 0) {
      val log = GLES30.glGetProgramInfoLog(prog)
      GLES30.glDeleteProgram(prog)
      throw RuntimeException("Shader link failed: $log")
    }
    GLES30.glDeleteShader(vs)
    GLES30.glDeleteShader(fs)
    return prog
  }

  private fun compileShader(type: Int, src: String): Int {
    val s = GLES30.glCreateShader(type)
    GLES30.glShaderSource(s, src)
    GLES30.glCompileShader(s)
    val status = IntArray(1)
    GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, status, 0)
    if (status[0] == 0) {
      val log = GLES30.glGetShaderInfoLog(s)
      Log.e("Shaders", "Compile error:\n$log")
      GLES30.glDeleteShader(s)
      throw RuntimeException("Shader compile failed: $log")
    }
    return s
  }
}
