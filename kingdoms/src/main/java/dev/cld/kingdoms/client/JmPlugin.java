package dev.cld.kingdoms.client;

import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.net.Net;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.SiteType;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.display.MarkerOverlay;
import journeymap.api.v2.client.display.PolygonOverlay;
import journeymap.api.v2.client.event.MappingEvent;
import journeymap.api.v2.client.model.MapImage;
import journeymap.api.v2.client.model.MapPolygon;
import journeymap.api.v2.client.model.ShapeProperties;
import journeymap.api.v2.client.model.TextProperties;
import journeymap.api.v2.common.JourneyMapPlugin;
import journeymap.api.v2.common.event.ClientEventRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

// Значки поселений и границы их земель на карте JourneyMap. Класс грузит сам JourneyMap, без него он не нужен.
@JourneyMapPlugin(apiVersion = "2.0.0")
public final class JmPlugin implements IClientPlugin {
    // цвета наций: северяне, срединные, пустынные
    private static final int[] COLORS = {0x7FC4F0, 0xE2503E, 0xF2A534};
    // размер значка на карте по виду поселения
    private static final int[] SIZES = {26, 22, 20, 16, 18};

    private IClientAPI api;

    @Override
    public String getModId() { return KingdomsMod.NS; }

    @Override
    public void initialize(IClientAPI api) {
        this.api = api;
        KingdomsClient.mapPainter = () -> Minecraft.getInstance().execute(this::paint);
        // в городе десятки жителей: их имена на карте сливаются в кашу, оставляем значок, имя уходит в подсказку
        ClientEventRegistry.ENTITY_RADAR_UPDATE_EVENT.subscribe(KingdomsMod.NS, e -> {
            var w = e.getWrappedEntity();
            var entity = w.getEntityRef() == null ? null : w.getEntityRef().get();
            if (entity == null || !KingdomsClient.ours(entity)) return;
            var name = w.getCustomName();
            if (name == null || name.getString().isEmpty()) return;
            // правитель и должностные лица (их имена цветные) остаются подписанными
            if (name.getString().indexOf('\u00a7') >= 0) return;
            w.setEntityToolTips(List.of(name));
            w.setCustomName("");
        });
        ClientEventRegistry.MAPPING_EVENT.subscribe(KingdomsMod.NS, e -> {
            if (e.getStage() == MappingEvent.Stage.MAPPING_STARTED) paint();
        });
    }

    // проще снять всё и нарисовать заново: поселений в мире полторы сотни, список меняется редко
    private void paint() {
        try {
            api.removeAll(KingdomsMod.NS);
            Net.MapSites map = KingdomsClient.map;
            String group = I18n.get("cld_kingdoms.map.group");
            for (Net.MapSite s : map.sites()) {
                if (s.type() >= 16) {
                    boolean ruin = s.type() != 16;
                    String name = I18n.get("cld_kingdoms.monument." + s.name());
                    MapImage icon = new MapImage(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "textures/map/monument.png"), 32, 32)
                            .setDisplayWidth(18).setDisplayHeight(18).setColor(ruin ? 0xB0B0B0 : COLORS[Math.floorMod(s.nation(), COLORS.length)]).centerAnchors();
                    MarkerOverlay mark = new MarkerOverlay(KingdomsMod.NS, new BlockPos(s.x(), 64, s.z()), icon);
                    mark.setDimension(Level.OVERWORLD).setOverlayGroupName(group).setLabel(name)
                            .setTitle(I18n.get(s.type() == 18 ? "cld_kingdoms.map.monument_cave" : ruin ? "cld_kingdoms.map.monument_ruin" : "cld_kingdoms.map.monument", name, s.kingdom()));
                    mark.setTextProperties(new TextProperties().setColor(0xFFFFFF).setBackgroundColor(0x000000).setBackgroundOpacity(0.5f)
                            .setOffsetY(15).setFontShadow(true).setMinZoom(2));
                    api.show(mark);
                    continue;
                }
                SiteType type = SiteType.values()[Math.floorMod(s.type(), SiteType.values().length)];
                Nation nation = Nation.values()[Math.floorMod(s.nation(), Nation.values().length)];
                int color = COLORS[nation.ordinal()];
                String title = I18n.get("cld_kingdoms.map.title", I18n.get("cld_kingdoms.type." + type.key), s.name(), s.kingdom(),
                        I18n.get("cld_kingdoms.nation." + nation.key));
                // что поселение производит, видно в подсказке значка (ответ 88 анкеты механик)
                if (s.goods() != 0) title += "\n" + KingdomsClient.goods(s.goods());
                if (map.borders() && type != SiteType.RUIN) {
                    ShapeProperties shape = new ShapeProperties().setStrokeColor(color).setStrokeWidth(2f).setStrokeOpacity(0.9f)
                            .setFillColor(color).setFillOpacity(0.07f);
                    PolygonOverlay border = new PolygonOverlay(KingdomsMod.NS, Level.OVERWORLD, shape, s.outline().length >= 6 ? contour(s.outline()) : circle(s.x(), s.z(), s.radius()));
                    border.setOverlayGroupName(group).setTitle(title);
                    api.show(border);
                }
                int size = SIZES[type.ordinal()];
                MapImage icon = new MapImage(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "textures/map/" + type.key + ".png"), 32, 32)
                        .setDisplayWidth(size).setDisplayHeight(size).setColor(type == SiteType.RUIN ? 0xB0B0B0 : color).centerAnchors();
                MarkerOverlay mark = new MarkerOverlay(KingdomsMod.NS, new BlockPos(s.x(), 64, s.z()), icon);
                mark.setDimension(Level.OVERWORLD).setOverlayGroupName(group).setLabel(s.name()).setTitle(title);
                // подпись под значком, у деревень и руин только вблизи
                TextProperties text = new TextProperties().setColor(0xFFFFFF).setBackgroundColor(0x000000).setBackgroundOpacity(0.5f)
                        .setOffsetY(size / 2 + 6).setFontShadow(true);
                if (type == SiteType.VILLAGE || type == SiteType.RUIN) text.setMinZoom(2);
                mark.setTextProperties(text);
                api.show(mark);
            }
            // цели взятых заданий: жёлтый значок поверх значка поселения, в подсказке текст задания
            for (Net.JournalQuest q : KingdomsClient.journal.quests()) {
                MapImage icon = new MapImage(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "textures/map/quest.png"), 32, 32)
                        .setDisplayWidth(12).setDisplayHeight(12).setColor(0xFFD820).setAnchorX(-4).setAnchorY(16);
                MarkerOverlay mark = new MarkerOverlay(KingdomsMod.NS, new BlockPos(q.x(), 64, q.z()), icon);
                mark.setDimension(Level.OVERWORLD).setOverlayGroupName(group).setTitle(q.text().getString());
                api.show(mark);
            }
        } catch (Exception e) {
            KingdomsMod.LOG.warn("map marks failed", e);
        }
    }

    // контур по форме города: пары x, z с сервера, порядок как у круга ниже
    private static MapPolygon contour(int[] xz) {
        List<BlockPos> pts = new ArrayList<>(xz.length / 2);
        for (int i = xz.length / 2 - 1; i >= 0; i--) pts.add(new BlockPos(xz[i * 2], 64, xz[i * 2 + 1]));
        return new MapPolygon(pts);
    }

    // круг по границе земли, точки против часовой стрелки на карте
    private static MapPolygon circle(int x, int z, int r) {
        int n = 48;
        List<BlockPos> pts = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            double a = -2 * Math.PI * i / n;
            pts.add(new BlockPos(x + (int) Math.round(Math.cos(a) * r), 64, z + (int) Math.round(Math.sin(a) * r)));
        }
        return new MapPolygon(pts);
    }
}
