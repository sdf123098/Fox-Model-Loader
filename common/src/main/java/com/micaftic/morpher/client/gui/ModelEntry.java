package com.micaftic.morpher.client.gui;

/** One row of the local model browser: either a folder node or a model. */
record ModelEntry(String modelId, String title, String subtitle, boolean folder, boolean locked) {
    static ModelEntry folder(String path, String title) {
        return new ModelEntry(path, title, "folder", true, false);
    }

    static ModelEntry model(String modelId, String title, String subtitle, boolean locked) {
        return new ModelEntry(modelId, title, subtitle, false, locked);
    }
}
