package dev.cld.kingdoms.city;

import dev.cld.kingdoms.world.Nation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

// Готовый дом игрока (ответ 158): город ставит дом в стиле народа там, где стоит игрок.
// Проект дома сделан скиллом minecraft-master-builder (kingdoms/buildings/town), шаблон house_<народ>.nbt, участок 9 на 11.
public final class House {
    private House() {}

    // половина ширины и глубины участка
    public static final int RX = 4, RZ = 5;

    // можно ли ставить: всё пятно на свободной земле поселения и почти ровное. Вернёт высоту пола или минимум мира
    // причина отказа последней проверки: 1 улица или постройка плана, 2 вода, 3 что-то стоит, 4 неровно
    public static int why;

    public static int fit(ServerLevel level, CityPlan plan, int cx, int cz) {
        why = 0;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int dx = -RX - 1; dx <= RX + 1; dx++) {
            for (int dz = -RZ - 1; dz <= RZ + 1; dz++) {
                int wx = cx + dx, wz = cz + dz;
                if (plan != null && plan.kind(plan.toLocalX(wx), plan.toLocalZ(wz)) != CityPlan.NONE) return no(1);
                int y = Stamp.ground(level, wx, wz);
                if (!level.getFluidState(new BlockPos(wx, y, wz)).isEmpty()) return no(2);
                // чужие постройки не сносим: над землёй только воздух, трава и листва
                for (int h = 1; h <= 9; h++) {
                    BlockState st = level.getBlockState(new BlockPos(wx, y + h, wz));
                    if (!st.isAir() && !st.canBeReplaced() && !st.is(net.minecraft.tags.BlockTags.LEAVES) && !st.is(net.minecraft.tags.BlockTags.LOGS)
                            && !st.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK) && !st.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)) return no(3);
                }
                lo = Math.min(lo, y);
                hi = Math.max(hi, y);
            }
        }
        if (hi - lo > 3) return no(4);
        return hi;
    }

    private static int no(int code) {
        why = code;
        return Integer.MIN_VALUE;
    }

    // пол на высоте floor, дверь на юг. Возвращает место в доме у кровати
    public static BlockPos build(ServerLevel level, Nation n, int cx, int floor, int cz) {
        int w = RX * 2 + 1, d = RZ * 2 + 1;
        Landmark.put(level, n, "house", cx - RX, floor, cz - RZ, w, d, 2, cx - RX, cx + RX);
        return new BlockPos(cx, floor + 1, cz - 2);
    }
}
