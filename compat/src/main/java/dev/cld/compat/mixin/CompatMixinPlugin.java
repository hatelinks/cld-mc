package dev.cld.compat.mixin;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Решает, какие правки нужны при этом наборе модов
public class CompatMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOG = LoggerFactory.getLogger("cld_compat");
    private static final String STUB = "getMultiblockOxidizerThrustMultiplier";
    private static final String SNR_CONFIG = "railways-common.mixins.json";
    private static final String SNR_MIXIN = "conductor_possession.PlayerListMixin";

    @Override
    public void onLoad(String mixinPackage) {
        if (modLoaded("railways") && modLoaded("sable")) dropSnrPlayerList();
    }

    // Steam 'n' Rails 1.8.0 ставит WrapOperation в PlayerList.broadcast, а Sable этот метод переписал,
    // и игра падает. Убираем этот миксин из списка конфига до того, как Mixin его прочитает
    // (onLoad всех плагинов идёт раньше, чем разбор списков миксинов). Замена в SablePlayerListConductorMixin.
    private static void dropSnrPlayerList() {
        try {
            for (var c : Mixins.getConfigs()) {
                IMixinConfig cfg = c.getConfig();
                if (!SNR_CONFIG.equals(cfg.getName())) continue;
                Field prepared = cfg.getClass().getDeclaredField("prepared");
                prepared.setAccessible(true);
                if (prepared.getBoolean(cfg)) {
                    LOG.warn("cld_compat: конфиг {} уже разобран, миксин {} не убрать", SNR_CONFIG, SNR_MIXIN);
                    return;
                }
                Field f = cfg.getClass().getDeclaredField("mixinClasses");
                f.setAccessible(true);
                @SuppressWarnings("unchecked")
                List<String> list = (List<String>) f.get(cfg);
                if (list == null || !list.contains(SNR_MIXIN)) {
                    LOG.info("cld_compat: в {} нет {}, заплатка для Sable не нужна", SNR_CONFIG, SNR_MIXIN);
                    return;
                }
                List<String> copy = new ArrayList<>(list);
                copy.remove(SNR_MIXIN);
                f.set(cfg, copy);
                LOG.info("cld_compat: Steam 'n' Rails {} снят (конфликт с Sable в PlayerList.broadcast), вместо него свой", SNR_MIXIN);
                return;
            }
            LOG.warn("cld_compat: конфиг {} не найден", SNR_CONFIG);
        } catch (Throwable t) {
            LOG.warn("cld_compat: не удалось снять миксин Steam 'n' Rails", t);
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(".PropulsionThrusterStubMixin")) {
            // нужна только пока Gadgets & Gizmos стоит вместе со старой Create Propulsion
            boolean gg = modLoaded("createthrusters");
            boolean cp = modLoaded("createpropulsion");
            boolean has = cp && hasMethod(targetClassName, STUB);
            boolean apply = gg && cp && !has;
            LOG.info("cld_compat: заглушка для Gadgets & Gizmos и Create Propulsion {} (gg={}, cp={}, метод уже есть={})",
                    apply ? "включена" : "не нужна", gg, cp, has);
            return apply;
        }
        if (mixinClassName.endsWith(".WntNoSleepMixin")) {
            boolean apply = modLoaded("minecolonytax");
            LOG.info("cld_compat: War 'n Taxes без 5 секунд сна при старте мира {}", apply ? "включено" : "не нужно");
            return apply;
        }
        if (mixinClassName.endsWith(".SablePlayerListConductorMixin")) {
            boolean apply = modLoaded("railways") && modLoaded("sable");
            LOG.info("cld_compat: машинист Steam 'n' Rails вместе с Sable {}", apply ? "включено" : "не нужно");
            return apply;
        }
        if (mixinClassName.endsWith(".MineColoniesRaidFogMixin")) {
            // туман набега вернуть можно ключом -Dcld_compat.raidFog=true
            boolean apply = modLoaded("minecolonies") && !Boolean.getBoolean("cld_compat.raidFog");
            LOG.info("cld_compat: набег MineColonies без тумана мира ({}) {}", targetClassName.substring(targetClassName.lastIndexOf('.') + 1), apply ? "включено" : "не нужно");
            return apply;
        }
        if (mixinClassName.endsWith(".AtmosphericsCaveFogMixin")) {
            boolean apply = modLoaded("atmospherics");
            LOG.info("cld_compat: Atmospherics без цветного тумана в пещерных биомах {}", apply ? "включено" : "не нужно");
            return apply;
        }
        if (mixinClassName.endsWith(".AtmosphericsFogMixin")) return atmos(targetClassName, "getSmoothedFog", "туман биомов");
        if (mixinClassName.endsWith(".AtmosphericsHazeMixin")) return atmos(targetClassName, "renderHaze", "дымка у горизонта");
        if (mixinClassName.endsWith(".AtmosphericsMistMixin")) return atmos(targetClassName, "current", "частицы тумана");
        return true;
    }

    // Туман Atmospherics выключен целиком. Вернуть его можно ключом -Dcld_compat.atmosFog=true
    private static boolean atmos(String targetClassName, String method, String what) {
        if (!modLoaded("atmospherics")) return false;
        if (Boolean.getBoolean("cld_compat.atmosFog")) {
            LOG.info("cld_compat: Atmospherics {} оставлен (ключ cld_compat.atmosFog)", what);
            return false;
        }
        boolean has = hasMethod(targetClassName, method);
        LOG.info("cld_compat: Atmospherics {} {}", what, has ? "выключено" : "не найдено в этой версии мода, проверить заплатку");
        return has;
    }

    private static boolean modLoaded(String id) {
        try {
            return LoadingModList.get().getModFileById(id) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean hasMethod(String className, String name) {
        try {
            ClassNode node = MixinService.getService().getBytecodeProvider().getClassNode(className);
            for (MethodNode m : node.methods) {
                if (m.name.equals(name)) return true;
            }
            return false;
        } catch (Throwable t) {
            // класс не прочитать, значит и чинить нечего
            LOG.warn("cld_compat: не удалось прочитать {}", className, t);
            return true;
        }
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (!mixinClassName.endsWith(".PropulsionThrusterStubMixin")) return;
        // вставляем в начало addThrusterDetails вызов заглушки, его и перехватит Gadgets & Gizmos
        // (вызывается только для подсказки в очках инженера, результат выбрасываем)
        for (MethodNode m : targetClass.methods) {
            if (!m.name.equals("addThrusterDetails")) continue;
            InsnList call = new InsnList();
            call.add(new InsnNode(Opcodes.ICONST_1));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, targetClass.name, STUB, "(I)F", false));
            call.add(new InsnNode(Opcodes.POP));
            m.instructions.insert(call);
            m.maxStack = Math.max(m.maxStack, 1);
            LOG.info("cld_compat: вызов {} добавлен в {}.addThrusterDetails{}", STUB, targetClassName, m.desc);
        }
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
