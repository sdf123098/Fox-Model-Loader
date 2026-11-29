package com.micaftic.morpher.capability.fabric;

import com.micaftic.morpher.capability.ProjectileModelCapability;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.ladysnake.cca.api.v3.component.Component;

public final class ProjectileModelComponent implements Component {

    private static final String DATA_KEY = "Data";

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

    public void readFromNbt(CompoundTag tag, HolderLookup.Provider provider) {
        tag.getCompound("ProjectileModel").ifPresent(nbt -> capability().deserializeNBT(nbt));
    }

    public void writeToNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (isInitialized()) {
            tag.put("ProjectileModel", capability.serializeNBT());
        }
    }

    @Override
    public void writeData(ValueOutput output) {
        if (!isInitialized()) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        writeToNbt(tag, null);
        output.store(DATA_KEY, CompoundTag.CODEC, tag);
    }

    @Override
    public void readData(ValueInput input) {
        input.read(DATA_KEY, CompoundTag.CODEC).ifPresent(tag -> readFromNbt(tag, input.lookup()));
    }
}
