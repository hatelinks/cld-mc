package dev.cld.kingdomstest.mixin;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerCommonPacketListener;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// У бота нет настоящего клиента и каналы модов не согласованы: без этого MineColonies падает на первом же пакете боту.
@Mixin(value = NetworkRegistry.class, remap = false)
public abstract class CheckPacketMixin {
    @Inject(method = "checkPacket(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/protocol/common/ServerCommonPacketListener;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cld$bot(Packet<?> packet, ServerCommonPacketListener listener, CallbackInfo ci) {
        if (listener.getConnection().channel() instanceof EmbeddedChannel) ci.cancel();
    }
}
