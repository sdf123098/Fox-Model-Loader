package com.micaftic.morpher.core.api.network.forge.client;

import com.micaftic.morpher.core.api.network.forge.YSMChannelImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public final class YSMChannelClientImpl {

    private YSMChannelClientImpl() {
    }

    public static void handleClientPayload(FriendlyByteBuf buf, NetworkEvent.Context context) {
        YSMChannelImpl.dispatch(
                buf,
                new ClientPacketContext(
                        Minecraft.getInstance(),
                        context.getNetworkManager()
                )
        );
    }
}
