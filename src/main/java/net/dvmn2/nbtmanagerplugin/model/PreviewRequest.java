package net.dvmn2.nbtmanagerplugin.model;

import java.util.List;

/**
 * A request to render editor text exactly as the server would store it.
 *
 * @param requestId client-chosen id echoed in the reply
 * @param entries   texts to render
 */
public record PreviewRequest(int requestId, List<Entry> entries) {

    /**
     * One text to render.
     *
     * @param kind {@code 0} custom name, {@code 1} item name, {@code 2} lore line
     * @param text MiniMessage text
     */
    public record Entry(int kind, String text) {
    }
}
