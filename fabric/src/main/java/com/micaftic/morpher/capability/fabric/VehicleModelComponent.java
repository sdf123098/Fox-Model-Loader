package com.micaftic.morpher.capability.fabric;

import com.micaftic.morpher.capability.VehicleModelCapability;
import dev.onyxstudios.cca.api.v3.component.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public final class VehicleModelComponent implements Component {

    private VehicleModelCapability capability;

    public VehicleModelCapability capability() {
        if (capability == null) {
            capability = new VehicleModelCapability();
        }
        return capability;
    }

    public boolean isInitialized() {
        return capability != null && capability.isInitialized();
    }

    @Override
    public void readFromNbt(CompoundTag tag) {
        if (tag.contains("VehicleModel", Tag.TAG_COMPOUND)) {
            capability().deserializeNBT(tag.getCompound("VehicleModel"));
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag) {
        if (isInitialized()) {
            tag.put("VehicleModel", capability.serializeNBT());
        }
    }
}
