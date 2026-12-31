/* What is behind everything: a dark room with lights and rays, waves that run out from a blow, and the flat colours of the styles. */
class Room {
  constructor(canvas) {
    const g = this.g = canvas.getContext('webgl', { alpha: false, antialias: false, preserveDrawingBuffer: true }); this.canvas = canvas; this.at = {};
    const p = this.p = g.createProgram(), add = (t, s) => { const x = g.createShader(t); g.shaderSource(x, s); g.compileShader(x); if (!g.getShaderParameter(x, g.COMPILE_STATUS)) throw new Error(g.getShaderInfoLog(x)); g.attachShader(p, x); };
    add(g.VERTEX_SHADER, 'attribute vec2 a; void main() { gl_Position = vec4(a, 0., 1.); }');
    add(g.FRAGMENT_SHADER, `precision highp float;
      uniform vec2 size; uniform float time, rays; uniform vec4 spot[3]; uniform vec3 tint[3]; uniform vec4 wave[4]; uniform vec3 under, over; uniform vec2 flatness; uniform vec4 hole; uniform float flash;
      float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
      float wavy(float x, float s) { float i = floor(x), f = fract(x); f = f * f * (3. - 2. * f); return mix(hash(vec2(i, s)), hash(vec2(i + 1., s)), f); }
      vec3 dark(vec2 p) {
        vec3 c = vec3(.043, .043, .047);
        for (int i = 0; i < 3; i++) { vec2 d = p - spot[i].xy; float q = clamp(1. - length(d) / spot[i].z, 0., 1.); c += tint[i] * spot[i].w * q * q * (1.1 + .9 * q); }
        vec2 d = p - spot[0].xy; float l = length(d) / spot[0].z, a = atan(d.y, d.x) * 5.;
        float r = wavy(a * 1.6 + time * .25, 1.) * wavy(a * 3.7 - time * .4, 2.) + .5 * wavy(a * 9. + time * .6, 3.) * wavy(a * 2.1 - time * .2, 4.);
        // atan jumps at the left, so the rays fade out there.
        r *= smoothstep(0., .5, 3.14159 - abs(atan(d.y, d.x))); return c + tint[0] * rays * r * r * 1.6 * exp(-l * 1.7) * smoothstep(.02, .3, l);
      }
      vec3 plain(vec3 c, vec2 p) { float q = clamp(1. - length(p - vec2(size.x, 0.)) / (size.y * 1.15), 0., 1.); return mix(c, vec3(1.), .20 * q * q); }
      void main() {
        vec2 p = vec2(gl_FragCoord.x, size.y - gl_FragCoord.y);
        vec3 a = flatness.x > .5 ? plain(under, p) : dark(p); float l = length(p - hole.xy);
        if (l < hole.z + 2.) { vec3 b = flatness.y > .5 ? plain(over, p) : dark(p); a = mix(a, b, clamp(hole.z - l + .5, 0., 1.)); a += vec3(1., .9, .8) * hole.w * exp(-abs(l - hole.z) / (size.y * .012)); }
        for (int i = 0; i < 4; i++) { float d = abs(length(p - wave[i].xy) - wave[i].z), w = size.y * .010; a += vec3(1., .42, .26) * wave[i].w * (exp(-d * d / (w * w)) + .35 * exp(-d / (w * 6.))); }
        a += vec3(1., .40, .22) * flash * (.35 + .65 * clamp(1. - length(p - spot[0].xy) / (size.y * 1.1), 0., 1.));
        // A trace of noise, so that the soft light has no steps.
        a += (hash(gl_FragCoord.xy + fract(time) * 61.) - .5) / 110.;
        gl_FragColor = vec4(a, 1.);
      }`);
    g.linkProgram(p); g.useProgram(p); g.bindBuffer(g.ARRAY_BUFFER, g.createBuffer()); g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), g.STATIC_DRAW); g.enableVertexAttribArray(0); g.bindAttribLocation(p, 0, 'a'); g.vertexAttribPointer(g.getAttribLocation(p, 'a'), 2, g.FLOAT, false, 0, 0);
  }
  draw(o) {
    const g = this.g, u = n => this.at[n] ??= g.getUniformLocation(this.p, n), w = this.canvas.width, h = this.canvas.height; g.viewport(0, 0, w, h);
    g.uniform2f(u('size'), w, h); g.uniform1f(u('time'), o.time); g.uniform1f(u('rays'), o.rays); g.uniform4fv(u('spot'), o.spots.flatMap(s => s.slice(0, 4))); g.uniform3fv(u('tint'), o.spots.flatMap(s => s[4])); g.uniform4fv(u('wave'), o.waves.flat());
    g.uniform3fv(u('under'), o.under || [0, 0, 0]); g.uniform3fv(u('over'), o.over || [0, 0, 0]); g.uniform2f(u('flatness'), o.under ? 1 : 0, o.over ? 1 : 0); g.uniform4fv(u('hole'), o.hole); g.uniform1f(u('flash'), o.flash); g.drawArrays(g.TRIANGLES, 0, 3);
  }
}
