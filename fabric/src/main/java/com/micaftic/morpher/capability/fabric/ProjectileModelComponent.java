package com.micaftic.morpher.capability.fabric;

import com.micaftic.morpher.capability.ProjectileModelCapability;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.ladysnake.cca.api.v3.component.Component;

public final class ProjectileModelComponent implements Component {

    private ProjectileModelCapability capability;

    public ProjectileModelCapability capability() {
        if (capability == null) {
            capability = new ProjectileModelCapability();
        }
        return capability;
    }

    public boolean isInitialized() {
        return capability != null && capability.isInitialized();
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (tag.contains("ProjectileModel", Tag.TAG_COMPOUND)) {
            capability().deserializeNBT(tag.getCompound("ProjectileModel"));
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (isInitialized()) {
            tag.put("ProjectileModel", capability.serializeNBT());
        }
    }
}
