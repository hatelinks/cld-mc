package dev.cld.structures;

import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.slf4j.Logger;

// Проверка места для наземной структуры любого мода до того, как она появится.
// Пазловые структуры (деревни и прочее) ставят каждую часть на свою высоту по рельефу, и в горах tcw
// деревня расползается по склону на сотни блоков: дома висят на уступах, земля вокруг в столбах.
// Не ставим структуру, если холм и кратер её не спасут:
// полы частей расходятся больше max_relief, часть висит над обрывом выше max_float или врезана в склон глубже max_relief.
public final class Relief {
    private Relief() {}

    private static final boolean DEBUG = Boolean.getBoolean("cld.reliefDebug");
    private static final Logger LOG = LogUtils.getLogger();

    // null, если место подходит, иначе причина отказа
    public static String reject(Structure s, List<StructurePiece> pieces, Structure.GenerationContext ctx) {
        if (!Terra.enabled || !Terra.reliefCheck || !Terra.eligible(s) || pieces.isEmpty()) return null;
        if (!Terra.ignored.isEmpty()) {
            ResourceLocation id = ctx.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(s);
            if (id != null && Terra.ignored.contains(id.toString())) return null;
        }
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        int min = ctx.heightAccessor().getMinBuildHeight();
        for (StructurePiece piece : pieces) {
            if (!Terra.solid(piece)) continue;
            BoundingBox b = piece.getBoundingBox();
            int floor = b.minY() + (piece instanceof PoolElementStructurePiece pe ? pe.getGroundLevelDelta() : 0);
            int cx = (b.minX() + b.maxX()) >> 1, cz = (b.minZ() + b.maxZ()) >> 1;
            int[][] pts = {{cx, cz}, {b.minX(), b.minZ()}, {b.maxX(), b.minZ()}, {b.minX(), b.maxZ()}, {b.maxX(), b.maxZ()}};
            int minG = Integer.MAX_VALUE, maxG = Integer.MIN_VALUE;
            boolean skip = false;
            for (int i = 0; i < pts.length; i++) {
                int[] g = Terra.ground(ctx.chunkGenerator(), ctx.randomState(), ctx.heightAccessor(), pts[i][0], pts[i][1]);
                // в воде и над пустотой судить не по чему
                if ((i == 0 && g[1] >= 2) || g[0] <= min) { skip = true; break; }
                minG = Math.min(minG, g[0]);
                maxG = Math.max(maxG, g[0]);
            }
            if (skip) continue;
            // нарочно целиком в небе или глубоко под землёй, опора на другой части, подвал
            if (floor - maxG > Terra.maxFloat || minG - b.maxY() > Terra.maxBury) continue;
            if (Terra.onOtherPiece(piece, b, pieces, minG) || Terra.cellar(piece, b, pieces, minG)) continue;
            lo = Math.min(lo, floor);
            hi = Math.max(hi, floor);
            // у одиночных шаблонов бывает свой фундамент до земли (особняк), висеть им можно
            if (piece instanceof PoolElementStructurePiece && floor - minG > Terra.maxFloat) return log(s, b, "висит над обрывом " + (floor - minG));
            if (maxG - floor > Terra.maxRelief) return log(s, b, "врезана в склон на " + (maxG - floor));
            if (hi - lo > Terra.maxRelief) return log(s, b, "перепад полов " + (hi - lo));
        }
        return null;
    }

    private static String log(Structure s, BoundingBox b, String why) {
        if (DEBUG) LOG.info("RELIEF skip {} at {} {}: {}", s, b.minX(), b.minZ(), why);
        return why;
    }
}
