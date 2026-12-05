package com.tanlauncher.tansclient.util;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.nio.file.Path;
import java.util.Optional;

public final class BackgroundImagePicker {
    private BackgroundImagePicker() {}

    public static Optional<Path> chooseImage(Path initialDirectory) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.mallocPointer(3);
            filters.put(MemoryUtil.memAddress(stack.UTF8("*.png")));
            filters.put(MemoryUtil.memAddress(stack.UTF8("*.jpg")));
            filters.put(MemoryUtil.memAddress(stack.UTF8("*.jpeg")));
            filters.flip();

            String selectedPath = TinyFileDialogs.tinyfd_openFileDialog(
                    "Choose a background image",
                    initialDirectory.toAbsolutePath().normalize().toString(),
                    filters,
                    "Image files",
                    false
            );
            return selectedPath == null || selectedPath.isBlank()
                    ? Optional.empty()
                    : Optional.of(Path.of(selectedPath));
        }
    }
}
