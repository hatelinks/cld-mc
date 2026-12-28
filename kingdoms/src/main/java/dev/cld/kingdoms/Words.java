package dev.cld.kingdoms;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

// Слова после числа в нужном падеже: 1 изумруд, 2 изумруда, 5 изумрудов
public final class Words {
    private Words() {}

    private static String form(int n) {
        int a = Math.abs(n) % 100, b = a % 10;
        if (a >= 11 && a <= 14) return "many";
        if (b == 1) return "one";
        if (b >= 2 && b <= 4) return "few";
        return "many";
    }

    public static MutableComponent emeralds(int n) {
        return Component.translatable("cld_kingdoms.n.emerald." + form(n), n);
    }

    // число без лишней дробной части: 30 вместо 30.0, 7.5 как есть
    public static String num(double v) {
        double r = Math.round(v * 10) / 10.0;
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r);
    }
}
