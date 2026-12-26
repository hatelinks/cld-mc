package dev.cld.far.client;

import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

// Цвет блока сверху, как в Distant Horizons: средний цвет текстуры верхней грани и оттенок биома (трава, листва).
// Если текстуру прочитать не вышло, цвет с карты. Только поток игры.
final class BlockLook {
    // цвет текстуры в младших 24 битах, TINT: грань красится оттенком биома
    private static final int TINT = 0x01000000, MISS = 0x02000000;
    private static final Reference2IntOpenHashMap<BlockState> BASE = new Reference2IntOpenHashMap<>();
    private static final RandomSource RND = RandomSource.create(42);

    private BlockLook() {}

    // После перезагрузки ресурсов текстуры другие.
    static synchronized void clear() { BASE.clear(); }

    // Цвет верха блока в мире. textures: брать из текстур, иначе цвет с карты.
    static synchronized int top(BlockState st, BlockAndTintGetter level, BlockPos pos, boolean textures) {
        if (textures) {
            int b = BASE.getOrDefault(st, -1);
            if (b == -1) {
                b = base(st);
                BASE.put(st, b);
            }
            if ((b & MISS) == 0) {
                if ((b & TINT) == 0) return b & 0xFFFFFF;
                int tint = Minecraft.getInstance().getBlockColors().getColor(st, level, pos, 0);
                if (tint == -1) return b & 0xFFFFFF;
                return mul(b, tint);
            }
        }
        MapColor mc = st.getMapColor(level, pos);
        // стекло и подобное без цвета на карте: серый
        return mc == MapColor.NONE ? 0x9A9A9A : scale(mc.col, 0.86);
    }

    // Средний цвет текстуры блока без оттенка; -1, не вышло.
    static synchronized int texture(Block block) {
        int b = base(block.defaultBlockState());
        return (b & MISS) != 0 ? -1 : b & 0xFFFFFF;
    }

    static int texture(String name) {
        return texture(BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(name)));
    }

    // Яркость текстуры от 0 до 1 (у травы и листвы текстура серая, цвет даёт биом); меньше нуля, не вышло.
    static double grey(Block block) {
        int c = texture(block);
        return c < 0 ? -1 : (((c >> 16) & 255) * 0.299 + ((c >> 8) & 255) * 0.587 + (c & 255) * 0.114) / 255.0;
    }

    private static int base(BlockState st) {
        try {
            BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(st);
            TextureAtlasSprite sprite = null;
            boolean tinted = false;
            List<BakedQuad> quads = model.getQuads(st, Direction.UP, RND);
            if (quads.isEmpty()) quads = model.getQuads(st, null, RND);
            if (!quads.isEmpty()) {
                BakedQuad q = quads.get(0);
                sprite = q.getSprite();
                tinted = q.isTinted();
            }
            if (sprite == null) sprite = model.getParticleIcon();
            if (sprite == null) return MISS;
            int c = average(sprite);
            if (c < 0) return MISS;
            // вода и подобное красятся всегда
            if (st.is(Blocks.WATER)) tinted = true;
            return c | (tinted ? TINT : 0);
        } catch (Throwable e) {
            // чужая модель не дала грани или текстура уже закрыта: у этого блока цвет с карты
            return MISS;
        }
    }

    // Среднее по непрозрачным пикселям первого кадра текстуры.
    private static int average(TextureAtlasSprite sprite) {
        NativeImage img = sprite.contents().getOriginalImage();
        int w = sprite.contents().width(), h = sprite.contents().height();
        if (img == null || w <= 0 || h <= 0 || img.getWidth() < w || img.getHeight() < h) return -1;
        long r = 0, g = 0, b = 0, n = 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                // пиксель лежит как ABGR
                int p = img.getPixelRGBA(x, y);
                if ((p >>> 24) < 32) continue;
                r += p & 255;
                g += (p >> 8) & 255;
                b += (p >> 16) & 255;
                n++;
            }
        if (n == 0) return -1;
        return (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    private static int mul(int a, int t) {
        return ((a >> 16) & 255) * ((t >> 16) & 255) / 255 << 16 | ((a >> 8) & 255) * ((t >> 8) & 255) / 255 << 8 | (a & 255) * (t & 255) / 255;
    }

    // с ограничением 255, иначе при k больше 1 канал переползает в соседний
    static int scale(int c, double k) {
        return dev.cld.tcw.gen.MapRender.rgb(((c >> 16) & 255) * k, ((c >> 8) & 255) * k, (c & 255) * k);
    }
}
