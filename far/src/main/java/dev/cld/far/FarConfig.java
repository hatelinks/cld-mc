package dev.cld.far;

import net.neoforged.neoforge.common.ModConfigSpec;

// Настройки клиента: config/cld_far-client.toml, в игре, клавиша F7. Разделы идут отдельными экранами.
public final class FarConfig {
    // На Android (Amethyst/Pojav) по умолчанию выключено.
    public static final boolean ANDROID = new java.io.File("/system/build.prop").exists();

    // Готовые наборы настроек. CUSTOM: свои, остальные при выборе выставляют главные настройки разом.
    public enum Preset implements net.neoforged.neoforge.common.TranslatableEnum {
        CUSTOM, LOW, MEDIUM, HIGH, ULTRA, POST_LOW, POST_MEDIUM, POST_HIGH, POST_ULTRA;

        @Override
        public net.minecraft.network.chat.Component getTranslatedName() {
            return net.minecraft.network.chat.Component.translatable("cld_far.preset." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<Preset> PRESET;
    public static final ModConfigSpec.BooleanValue HIDE_UNDERGROUND, HINTS, PAUSE_BUTTON, DEBUG_LOD;
    public static final ModConfigSpec.BooleanValue ENABLED, CLEAR_WATER, SCOPE, PILLARS, PEAKS, NEAR_BLOCKS, BLOCK_SIDES, MESA_BANDS, SKY_HAZE, SUNSET, WEATHER,
            TREES, ICE, SHORE, RIVERS, WAVES, POST_HANG, POST_TEXTURES,
            DISK_CACHE, ADAPTIVE_UPLOADS, LOOK_AHEAD, PAUSE, POST, POST_CANOPY, POST_MERGE, POST_SEEN;
    public static final ModConfigSpec.IntValue DISTANCE, STEP, MOUNTAINS, THREADS, SCOPE_RANGE, PIXEL, BLOCK_SIZE, UPLOADS,
            SAMPLE_CACHE, DISK_CACHE_MB, MAX_VRAM, POST_RADIUS, POST_TREES;
    public static final ModConfigSpec.DoubleValue DETAIL, FOG, SMOOTH, SUN_SHADE, VALLEY_SHADE, COLOR_NOISE, BRIGHTNESS, SATURATION, HAZE,
            GLINT, REFLECT, CLOUD_SHADOWS, MIST, CURVATURE, POST_FALLOFF, POST_TREE_DENSITY, POST_SIDE_SHADE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Основное: включение, дальность, туман").push("general");
        ENABLED = b.comment("Рисовать дальний рельеф").define("enabled", !ANDROID);
        PRESET = b.comment("Готовый набор: LOW, MEDIUM, HIGH, ULTRA и POST_LOW, POST_MEDIUM, POST_HIGH, POST_ULTRA (каждый блок, как в Distant Horizons) выставляют главные настройки разом, CUSTOM, свои").defineEnum("preset", Preset.CUSTOM);
        DISTANCE = b.comment("Дальность, блоков").defineInRange("distance", ANDROID ? 2048 : 8192, 512, 32768);
        FOG = b.comment("Начало тумана, доля дальности").defineInRange("fog", 0.55, 0.0, 0.95);
        b.pop();

        b.comment("Качество рельефа: насколько мелкая сетка").push("quality");
        STEP = b.comment("Шаг сетки у ближнего края, блоков (меньше, подробнее и дольше считать)").defineInRange("step", 8, 2, 64);
        MOUNTAINS = b.comment("Во сколько раз мельче сетка у горных тайлов (1, как у равнин)").defineInRange("mountains", ANDROID ? 1 : 2, 1, 3);
        DETAIL = b.comment("Детальность: тайл делится, пока до него ближе detail x его размер (больше, подробнее вдали)")
                .defineInRange("detail", 2.5, 1.0, 6.0);
        b.pop();

        b.comment("Вид рельефа: форма склонов, скалы, вода").push("look");
        PIXEL = b.comment("Пикселизация: 0, гладкие склоны, 1, плоские грани, 2, ступеньки-блоки").defineInRange("pixel", 2, 0, 2);
        SMOOTH = b.comment("Сглаживание рельефа вдали: 0, как есть (острые пики), 1, мягко и мыльно").defineInRange("smooth", 0.15, 0.0, 1.0);
        PILLARS = b.comment("Каменные столбы и шпили генератора рисуются отдельно, круглыми и на своём месте, а не коробками по сетке")
                .define("pillars", true);
        PEAKS = b.comment("Острые пики: одиночная вершина в режиме блоков сужается ступенями кверху, а не стоит широкой коробкой")
                .define("peaks", true);
        BLOCK_SIDES = b.comment("Бока блоков как в игре: под травой земля, под снегом камень (в режиме блоков и в подзорной трубе)")
                .define("blockSides", true);
        MESA_BANDS = b.comment("Полосы терракоты на обрывах пустошей (мезы), разноцветными слоями по высоте").define("mesaBands", true);
        TREES = b.comment("Леса вдали: кроны бугром над землёй, гуще и выше в джунглях, с прогалинами рядом").define("trees", true);
        b.pop();

        b.comment("Вода: волны, блики, лёд, берега").push("water");
        CLEAR_WATER = b.comment("Прозрачная дальняя вода с дном, как в игре (без резкого среза на стыке с чанками). Выкл, дешевле: непрозрачная вода")
                .define("clearWater", !ANDROID);
        WAVES = b.comment("Волны: дальняя вода чуть рябит и переливается").define("waves", true);
        GLINT = b.comment("Блики солнца на воде (0, выкл)").defineInRange("sunGlint", 0.6, 0.0, 1.0);
        REFLECT = b.comment("Отражение неба: под острым углом вода светлеет цветом неба (0, выкл)").defineInRange("waterReflect", 0.5, 0.0, 1.0);
        ICE = b.comment("Лёд: вода в холодных биомах рисуется сплошным льдом").define("ice", true);
        SHORE = b.comment("Берега: светлая пена у берега, бирюзовое мелководье в тёплых морях").define("shore", true);
        RIVERS = b.comment("Узкие реки видны и вдали, где сетка грубее самой реки (иначе рвутся на куски)").define("rivers", true);
        b.pop();

        b.comment("Свет и цвет: солнце, тени, дымка, погода").push("light");
        SUN_SHADE = b.comment("Освещение от солнца: склоны к солнцу ярче, от него темнее, меняется в течение дня (0, выкл)")
                .defineInRange("sunShade", 0.35, 0.0, 1.0);
        VALLEY_SHADE = b.comment("Затенение впадин: дно долин и ущелий темнее, рельеф объёмнее (0, выкл)").defineInRange("valleyShade", 0.35, 0.0, 1.0);
        COLOR_NOISE = b.comment("Пестрота цвета: соседние клетки чуть разной яркости, как текстуры блоков (0, ровный цвет)")
                .defineInRange("colorNoise", 0.5, 0.0, 1.0);
        BRIGHTNESS = b.comment("Яркость дальнего рельефа (1, как у блоков)").defineInRange("brightness", 1.0, 0.5, 1.5);
        SATURATION = b.comment("Насыщенность цвета (1, как есть, 0, серый)").defineInRange("saturation", 1.0, 0.0, 2.0);
        HAZE = b.comment("Дымка вдали: насколько дальние горы светлеют к горизонту (0, выкл)").defineInRange("haze", 0.3, 0.0, 1.0);
        SKY_HAZE = b.comment("Цвет дымки от неба: днём голубая, на закате тёплая, ночью тёмная").define("skyHaze", true);
        SUNSET = b.comment("Тёплый свет на рассвете и закате").define("sunset", true);
        WEATHER = b.comment("Погода: в дождь и грозу рельеф темнее, а туман ближе").define("weather", true);
        b.pop();

        b.comment("Небо и воздух: тени облаков, туман в долинах, горизонт").push("atmosphere");
        CLOUD_SHADOWS = b.comment("Тени облаков: по дальнему рельефу плывут тёмные пятна (0, выкл)").defineInRange("cloudShadows", 0.3, 0.0, 1.0);
        MIST = b.comment("Туман в низинах: над водой и в долинах вдали белая дымка, гуще утром (0, выкл)").defineInRange("valleyMist", 0.4, 0.0, 1.0);
        CURVATURE = b.comment("Кривизна земли: дальний край чуть уходит вниз за горизонт (0, плоско)").defineInRange("curvature", 0.25, 0.0, 1.0);
        b.pop();

        b.comment("Стык с чанками и блочный рельеф рядом").push("blocks");
        NEAR_BLOCKS = b.comment("Высокие скалы рядом: то, что игра не рисует выше и ниже прорисовки, достраивается блоками, а не грубой сеткой")
                .define("nearBlocks", !ANDROID);
        SCOPE = b.comment("Подзорная труба: в поле зрения рельеф блочный, как обычные чанки").define("spyglass", !ANDROID);
        SCOPE_RANGE = b.comment("Подзорная труба: до какой дальности, блоков").defineInRange("spyglassRange", 1024, 256, 2048);
        BLOCK_SIZE = b.comment("Размер блока у блочного рельефа: 1, как в игре, 2, вдвое крупнее и вчетверо дешевле").defineInRange("blockSize", 1, 1, 2);
        b.pop();

        b.comment("Пост-режимы: каждый блок и каждое дерево, как в Distant Horizons").push("post");
        POST = b.comment("Рельеф столбцами: рядом каждый блок отдельно, дальше блок удваивается. Выкл, старые режимы (сетка с шагом)").define("post", false);
        POST_RADIUS = b.comment("Поблочно до, блоков: ближе рисуется каждый блок, дальше столбцы по 2, 4, 8 блоков").defineInRange("postRadius", 384, 64, 2048);
        POST_FALLOFF = b.comment("Спад детальности: во сколько раз дальше работает каждый следующий размер столбца (2, как в DH; больше, подробнее вдали и тяжелее)")
                .defineInRange("postFalloff", 2.0, 1.5, 3.0);
        POST_TREES = b.comment("Отдельные деревья: 0, нет, 1, там, где столбцы по 1 блоку, 2, и там, где по 2 блока").defineInRange("postTrees", 2, 0, 2);
        POST_TREE_DENSITY = b.comment("Густота деревьев (1, как в обычном лесу)").defineInRange("postTreeDensity", 1.0, 0.0, 2.0);
        POST_CANOPY = b.comment("Лес вдали: за отдельными деревьями столбцы леса поднимаются и красятся листвой").define("postCanopy", true);
        POST_SEEN = b.comment("Запоминать посещённые места: где вы были, вдали рисуются настоящие постройки и деревья (папка cld_far_cache)").define("postSeen", true);
        POST_HANG = b.comment("Висящее в воздухе отдельно: воздушные шары, корабли, кроны и навесы в посещённых местах парят над землёй. Выкл, их не видно (низкие кроны стоят столбцом)")
                .define("postHang", true);
        POST_TEXTURES = b.comment("Цвета из текстур блоков, как в Distant Horizons: посещённые места, трава, листва и скалы цветом настоящих блоков. Выкл, цвета с карты")
                .define("postTextures", true);
        POST_SIDE_SHADE = b.comment("Затенение боков блоков: 1, как у блоков в игре, 0, бока той же яркости, что верх").defineInRange("postSideShade", 1.0, 0.0, 1.0);
        POST_MERGE = b.comment("Склейка граней: одинаковые соседние грани рисуются одним прямоугольником (меньше видеопамяти)").define("postMerge", true);
        b.pop();

        b.comment("Производительность").push("performance");
        THREADS = b.comment("Фоновых потоков для расчёта рельефа (0, по числу ядер)").defineInRange("threads", ANDROID ? 1 : 0, 0, 8);
        PAUSE = b.comment("На паузе и в свёрнутом окне расчёт рельефа ждёт").define("pauseInMenu", true);
        LOOK_AHEAD = b.comment("Сначала считать то, что впереди по взгляду, потом за спиной").define("lookAhead", true);
        ADAPTIVE_UPLOADS = b.comment("При просадке кадров загружать в видеокарту по одному тайлу за кадр").define("adaptiveUploads", true);
        MAX_VRAM = b.comment("Лимит видеопамяти под дальний рельеф, МБ: сверх него выгружается то, что давно не видно")
                .defineInRange("maxVramMb", ANDROID ? 256 : 1024, 64, 8192);
        SAMPLE_CACHE = b.comment("Кэш рельефа в памяти, МБ: с ним смена вида и возврат на место не считают рельеф заново")
                .defineInRange("sampleCacheMb", ANDROID ? 64 : 256, 0, 4096);
        DISK_CACHE = b.comment("Кэш рельефа на диске (папка cld_far_cache): при повторном входе в мир рельеф появляется сразу")
                .define("diskCache", !ANDROID);
        DISK_CACHE_MB = b.comment("Лимит кэша на диске для одного мира, МБ").defineInRange("diskCacheMb", 1024, 64, 65536);
        UPLOADS = b.comment("Сколько готовых тайлов загружать в видеокарту за кадр (больше, быстрее появляется, но возможны рывки)")
                .defineInRange("uploadsPerFrame", 4, 1, 32);
        b.pop();
        b.comment("Удобство и отладка").push("extras");
        HIDE_UNDERGROUND = b.comment("Под землёй (нет неба над головой) дальний рельеф не рисуется: в пещерах он не нужен").define("hideUnderground", true);
        HINTS = b.comment("Подсказка в чате, если сервер не прислал данные для дальнего рельефа").define("hints", true);
        PAUSE_BUTTON = b.comment("Кнопка настроек дальнего рельефа в меню паузы").define("pauseButton", true);
        DEBUG_LOD = b.comment("Отладка: тайлы раскрашены по уровню детальности (зелёный, мелкие, красный, крупные)").define("debugLod", false);
        b.pop();
        SPEC = b.build();
    }

    // Выставить настройки набора и сохранить.
    public static void apply(Preset p) {
        switch (p) {
            case LOW -> set(2048, 16, 1, 1.5, 2, false, false, false, false, 0.0, 0.0, 0.0, 1);
            case MEDIUM -> set(4096, 12, 1, 2.0, 2, true, true, false, true, 0.35, 0.0, 0.3, 1);
            case HIGH -> set(8192, 8, 2, 2.5, 2, true, true, true, true, 0.35, 0.3, 0.4, 1);
            case ULTRA -> set(16384, 6, 3, 3.5, 2, true, true, true, true, 0.35, 0.3, 0.4, 1);
            case POST_LOW -> post(4096, 128, 1, false, 0.0, 0.0);
            case POST_MEDIUM -> post(8192, 256, 1, true, 0.3, 0.3);
            case POST_HIGH -> post(8192, 384, 2, true, 0.3, 0.4);
            case POST_ULTRA -> post(16384, 512, 2, true, 0.3, 0.4);
            default -> { return; }
        }
        // старые наборы выключают столбцы, вид у них прежний
        POST.set(p.ordinal() >= Preset.POST_LOW.ordinal());
        SPEC.save();
    }

    private static void set(int dist, int step, int mountains, double detail, int pixel, boolean water, boolean trees, boolean near, boolean scope,
            double sun, double clouds, double mist, int block) {
        DISTANCE.set(dist);
        STEP.set(step);
        MOUNTAINS.set(mountains);
        DETAIL.set(detail);
        PIXEL.set(pixel);
        CLEAR_WATER.set(water);
        WAVES.set(water);
        TREES.set(trees);
        NEAR_BLOCKS.set(near);
        SCOPE.set(scope);
        SUN_SHADE.set(sun);
        CLOUD_SHADOWS.set(clouds);
        MIST.set(mist);
        BLOCK_SIZE.set(block);
        if (dist >= 16384) SCOPE_RANGE.set(2048);
    }

    // Набор пост-режима: дальность, поблочный радиус, деревья. Остальной вид (вода, свет) общий со старыми режимами.
    private static void post(int dist, int radius, int trees, boolean water, double clouds, double mist) {
        DISTANCE.set(dist);
        POST_RADIUS.set(radius);
        POST_FALLOFF.set(2.0);
        POST_TREES.set(trees);
        POST_TREE_DENSITY.set(1.0);
        POST_CANOPY.set(true);
        POST_MERGE.set(true);
        POST_SEEN.set(true);
        POST_HANG.set(true);
        POST_TEXTURES.set(true);
        POST_SIDE_SHADE.set(1.0);
        BLOCK_SIDES.set(true);
        MESA_BANDS.set(true);
        CLEAR_WATER.set(water);
        WAVES.set(water);
        // свет граней как у блоков игры и в Distant Horizons: без своей тени от солнца стык с чанками не виден
        SUN_SHADE.set(0.0);
        CLOUD_SHADOWS.set(clouds);
        MIST.set(mist);
    }

    private FarConfig() {}
}
