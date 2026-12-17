package com.micaftic.morpher.core.architectury.event;

/**
 * Local replacement for Architectury's EventFactory.
 */
public class EventFactory {
    public static <T> Event<T> createEventResult() {
        return new Event<>();
    }
}
