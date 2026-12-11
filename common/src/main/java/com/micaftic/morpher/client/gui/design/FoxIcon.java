package com.micaftic.morpher.client.gui.design;

/**
 * Icon atlas for the Fox UI. One cell per icon, 8 columns, generated from the
 * lucide outline set used by the UI design (white strokes, tinted at draw time).
 */
public enum FoxIcon {
    BOX(0, 0),
    USERS(1, 0),
    GLOBE(2, 0),
    SETTINGS(3, 0),
    LOG_OUT(4, 0),
    ARROW_LEFT(5, 0),
    CHEVRON_LEFT(6, 0),
    CHEVRON_RIGHT(7, 0),
    CHEVRON_DOWN(0, 1),
    CHEVRONS_UP_DOWN(1, 1),
    SEARCH(2, 1),
    X(3, 1),
    CHECK(4, 1),
    CIRCLE_CHECK(5, 1),
    CIRCLE_X(6, 1),
    CIRCLE_DOT(7, 1),
    CIRCLE(0, 2),
    CIRCLE_QUESTION_MARK(1, 2),
    CIRCLE_USER_ROUND(2, 2),
    REFRESH_CW(3, 2),
    ROTATE_CCW(4, 2),
    UNDO_2(5, 2),
    STAR(6, 2),
    STAR_OFF(7, 2),
    LAYOUT_GRID(0, 3),
    LIST(1, 3),
    LIST_FILTER(2, 3),
    ROWS_3(3, 3),
    PANELS_TOP_LEFT(4, 3),
    SQUARE(5, 3),
    SQUARE_CHECK(6, 3),
    ELLIPSIS(7, 3),
    FILE_INPUT(0, 4),
    FOLDER(1, 4),
    FOLDER_OPEN(2, 4),
    DOWNLOAD(3, 4),
    UPLOAD(4, 4),
    SAVE(5, 4),
    PENCIL(6, 4),
    TRASH(7, 4),
    PLUS(0, 5),
    EYE(1, 5),
    EYE_OFF(2, 5),
    UNPLUG(3, 5),
    LOCK(4, 5),
    LINK(5, 5),
    EXTERNAL_LINK(6, 5),
    COPY(7, 5),
    CLOCK(0, 6),
    MENU(1, 6),
    MAXIMIZE(2, 6),
    MOVE(3, 6),
    GRIP_VERTICAL(4, 6),
    KEYBOARD(5, 6),
    PLAY(6, 6),
    VOLUME_2(7, 6),
    SLIDERS_HORIZONTAL(0, 7),
    SHIELD_CHECK(1, 7),
    TARGET(2, 7),
    WRENCH(3, 7),
    CPU(4, 7),
    GPU(5, 7),
    SERVER(6, 7),
    GAUGE(7, 7),
    CLOUD(0, 8),
    USER(1, 8),
    MOUSE_POINTER_CLICK(2, 8);

    public static final int ATLAS_WIDTH = 384;
    public static final int ATLAS_HEIGHT = 432;
    public static final int CELL = 48;
    public static final int COLUMNS = 8;

    public final int u;
    public final int v;

    FoxIcon(int column, int row) {
        this.u = column * CELL;
        this.v = row * CELL;
    }
}
