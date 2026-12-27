#version 150

in vec4 vertexColor;
in vec3 relPos;
in float worldY;

uniform sampler2D Mask;
uniform sampler2D Rock;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float ClipRadius;
uniform vec2 MaskOrigin;
uniform float MaskSize;
uniform float VertRange;
uniform float Pass;
uniform vec3 SunDir;
uniform float SunShade;
uniform float Saturation;
uniform float Haze;
uniform vec3 HazeColor;
uniform vec3 Tint;
uniform float GameTime;
uniform vec2 WorldXZ;
uniform float Waves;
uniform float Glint;
uniform float Reflect;
uniform float CloudShadows;
uniform vec2 CloudOffset;
uniform float Mist;
uniform float MistTop;
uniform vec3 LodTint;
uniform float Cell;
uniform float Speck;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float vnoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

out vec4 fragColor;

// слой мезы на высоте y, как TileMesh.band: слои по 4 блока, порядок по хешу
vec3 bandColor(float y) {
    uint h = uint(int(floor(y / 4.0))) * 0x9E3779B1u;
    h ^= h >> 15u;
    h *= 0x85EBCA77u;
    h ^= h >> 13u;
    uint i = h % 7u;
    vec3 c = vec3(0.627, 0.341, 0.227);
    if (i == 1u) c = vec3(0.820, 0.698, 0.631);
    else if (i == 2u) c = vec3(0.561, 0.239, 0.180);
    else if (i == 3u) c = vec3(0.529, 0.416, 0.380);
    else if (i == 4u) c = vec3(0.729, 0.522, 0.137);
    else if (i == 5u) c = vec3(0.604, 0.369, 0.267);
    else if (i == 6u) c = vec3(0.302, 0.200, 0.137);
    return c;
}

int maskAt(vec2 xz) {
    ivec2 cell = ivec2(floor((xz - MaskOrigin) / 16.0));
    if (cell.x < 0 || cell.y < 0 || cell.x >= int(MaskSize) || cell.y >= int(MaskSize)) return 0;
    return int(texelFetch(Mask, cell, 0).r * 255.0 + 0.5);
}

void main() {
    float d = length(relPos.xz);
    // нормаль грани (в вершинах нормалей нет)
    vec3 fn = normalize(cross(dFdx(relPos), dFdy(relPos)));
    if (MaskSize > 0.5) {
        // маска по чанкам: где игра уже нарисовала чанк (и по высоте он в её прорисовке), дальний рельеф не нужен;
        // где готов блочный тайл, грубый рельеф под ним не рисуется (Pass 0, грубый, 1, блочный)
        int m = maskAt(relPos.xz);
        // стенка ровно на границе чанка закрывает ступеньку между чанком игры и дальним рельефом:
        // отбрасывается, только если чанки игры с обеих её сторон, иначе вдоль границы просвечивало небо
        if (abs(fn.y) < 0.5) {
            vec2 side = normalize(fn.xz) * 0.5;
            m = maskAt(relPos.xz + side) & maskAt(relPos.xz - side);
        }
        if ((m & 1) != 0 && abs(relPos.y) < VertRange) discard;
        if (Pass > 2.5) {
            // Pass 3 (грубый под блочными): только в клетках блочных тайлов, закрывает щели на их краю,
            // где грубый рельеф снаружи выше блочного и между ними не было стенки
            if ((maskAt(relPos.xz) & 2) == 0) discard;
        } else if (abs(Pass - 1.0) > 0.5 && (m & 2) != 0) discard;
    } else if (length(relPos) < ClipRadius) discard;
    vec3 c = vertexColor.rgb;
    float alpha = vertexColor.a;
    // слои мезы на крутых склонах гладкой сетки: сила в альфе вершины (TileMesh.BAND_ALPHA = 60)
    if (abs(Pass - 2.0) > 0.5 && Cell > 0.5) {
        // пост-режимы: в альфе бока скалы код породы (RockLook.code: стиль гор и сдвиг слоёв), а цвет вершины это
        // яркость грани. Порода по слою в 4 блока берётся из таблицы, как её ставит генератор
        int code = int((1.0 - alpha) * 255.0 + 0.5);
        if (code > 0) {
            code -= 1;
            float yb = floor(worldY - 0.001);
            // вдали слой тоньше пикселя: высота округляется до столбца, иначе склон рябит
            if (Cell > 4.5) yb = floor(yb / Cell) * Cell;
            int band = int(floor((yb + float(code % 13 - 6)) / 4.0)) + 64;
            c *= texelFetch(Rock, ivec2(clamp(band, 0, 255), min(code / 13, 7)), 0).rgb;
        }
        alpha = 1.0;
    } else if (abs(Pass - 2.0) > 0.5) {
        float bw = clamp((1.0 - alpha) * 255.0 / 60.0, 0.0, 1.0);
        if (bw > 0.01) {
            // яркость вершины (отмывка) переносится на слой
            float lum = dot(c, vec3(0.299, 0.587, 0.114)) / 0.45;
            c = mix(c, bandColor(worldY) * clamp(lum, 0.5, 1.15), bw);
        }
        alpha = 1.0;
    }
    // мировые координаты (по модулю, чтобы хватало точности): для волн и теней облаков
    vec2 wp = relPos.xz + WorldXZ;
    // пост-режимы (Cell, размер столбца): пестрота по блокам, у верха по клетке, у бока по клетке и высоте
    if (Cell > 0.5 && Speck > 0.0 && abs(Pass - 2.0) > 0.5) {
        vec2 k;
        if (abs(fn.y) > 0.5) k = floor(wp / Cell);
        else if (abs(fn.x) > 0.5) k = vec2(floor(wp.y / Cell) + 31.0 * floor(wp.x / Cell + 0.5), floor(worldY / Cell) + 17.0);
        else k = vec2(floor(wp.x / Cell) + 57.0 * floor(wp.y / Cell + 0.5), floor(worldY / Cell) + 29.0);
        c *= 1.0 + Speck * 0.14 * (hash(k) - 0.5);
    }
    if (abs(Pass - 2.0) < 0.5) {
        // вода (Pass 2): рябь, отражение неба под острым углом, блик солнца
        vec3 n = vec3(0.0, 1.0, 0.0);
        // бок воды (стена, водопад): своя нормаль к камере, иначе под острым углом он весь отражал бы небо
        bool wall = abs(fn.y) < 0.5;
        if (wall) n = dot(fn, relPos) > 0.0 ? -fn : fn;
        if (Waves > 0.0 && !wall) {
            float t = GameTime;
            n.x = 0.06 * (vnoise(wp / 9.0 + vec2(t * 0.4, t * 0.25)) - 0.5) + 0.04 * (vnoise(wp / 3.5 - vec2(t * 0.7, 0.0)) - 0.5);
            n.z = 0.06 * (vnoise(wp / 9.0 + vec2(13.0 - t * 0.3, t * 0.35)) - 0.5) + 0.04 * (vnoise(wp / 3.5 + vec2(0.0, t * 0.6)) - 0.5);
            n = normalize(n);
        }
        vec3 v = normalize(relPos);
        float fres = pow(1.0 - max(dot(-v, n), 0.0), 4.0) * Reflect;
        c = mix(c, HazeColor, fres);
        alpha = mix(alpha, 1.0, fres);
        float spec = pow(max(dot(reflect(v, n), SunDir), 0.0), 180.0) * Glint;
        c += vec3(1.0, 0.95, 0.82) * spec * 1.5;
        alpha = max(alpha, min(1.0, spec));
    } else if (SunShade > 0.0) {
        vec3 n = fn;
        if (dot(n, relPos) > 0.0) n = -n;
        float lit = 0.55 + 0.6 * max(dot(n, SunDir), 0.0);
        c *= mix(1.0, lit, SunShade);
    }
    c *= ColorModulator.rgb * Tint;
    float grey = dot(c, vec3(0.299, 0.587, 0.114));
    c = max(mix(vec3(grey), c, Saturation), 0.0);
    // тени облаков: крупные пятна плывут по ветру
    if (CloudShadows > 0.0) {
        vec2 cp = (wp + CloudOffset) / 420.0;
        float cl = vnoise(cp) * 0.65 + vnoise(cp * 2.3) * 0.35;
        c *= 1.0 - CloudShadows * 0.45 * smoothstep(0.52, 0.72, cl);
    }
    // туман в низинах: ниже MistTop (от камеры) и не у самого игрока
    if (Mist > 0.0) {
        float low = 1.0 - smoothstep(MistTop - 28.0, MistTop, relPos.y);
        float mk = Mist * low * smoothstep(48.0, 700.0, d) * (0.6 + 0.4 * vnoise(wp / 260.0 + vec2(GameTime * 0.02, 0.0)));
        c = mix(c, mix(HazeColor, vec3(0.92), 0.5), mk * 0.8);
    }
    // туман у края плюс дымка с расстоянием (воздушная перспектива: дальние горы светлее и мягче) цвета неба
    // туман игры бывает ближе края прорисовки, smoothstep с краями наоборот не определён
    float haze = Haze * smoothstep(ClipRadius, max(FogEnd, ClipRadius + 1.0), d);
    c = mix(c, HazeColor, haze);
    // отладка: тайлы раскрашены по уровню детальности
    if (LodTint.r >= 0.0) c = mix(c, LodTint, 0.45);
    float f = smoothstep(FogStart, FogEnd, d) * FogColor.a;
    fragColor = vec4(mix(c, FogColor.rgb, f), alpha);
}
