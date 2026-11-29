package com.micaftic.morpher.capability.fabric;

import com.micaftic.morpher.capability.VehicleModelCapability;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.ladysnake.cca.api.v3.component.Component;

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
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (tag.contains("VehicleModel", Tag.TAG_COMPOUND)) {
            capability().deserializeNBT(tag.getCompound("VehicleModel"));
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (isInitialized()) {
            tag.put("VehicleModel", capability.serializeNBT());
        }
    }
}
