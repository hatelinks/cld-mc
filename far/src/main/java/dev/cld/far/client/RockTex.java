package dev.cld.far.client;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.cld.far.gen.RockLook;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.system.MemoryUtil;

// Текстура пород для шейдера пост-режимов: строка на стиль гор, столбец на слой в 4 блока по высоте.
// По ней шейдер красит бока скал слоями, как их ставит tcw, и бок любой высоты остаётся одним квадом.
final class RockTex {
    private int tex = -1;
    private int[] table, uploaded;

    // Новая таблица (RockLook.table); в видеокарту уйдёт при следующем upload.
    void set(int[] t) { table = t; }

    // Номер текстуры или -1, если таблицы нет. Поток рендера.
    int upload() {
        int[] t = table;
        if (t == null) return -1;
        if (t == uploaded) return tex;
        int w = RockLook.BANDS, h = t.length / w;
        ByteBuffer buf = MemoryUtil.memAlloc(t.length * 4);
        for (int c : t) buf.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) 255);
        buf.flip();
        boolean fresh = tex < 0;
        if (fresh) tex = GlStateManager._genTexture();
        GlStateManager._bindTexture(tex);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
        GlStateManager._bindTexture(0);
        MemoryUtil.memFree(buf);
        uploaded = t;
        return tex;
    }

    void close() {
        if (tex >= 0) GlStateManager._deleteTexture(tex);
        tex = -1;
        table = uploaded = null;
    }
}
