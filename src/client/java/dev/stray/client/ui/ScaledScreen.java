package dev.stray.client.ui;

/**
 * Marks a Stray screen that is drawn at {@link MenuScale}'s size instead of the GUI scale. The
 * screen mixins hand it a smaller or bigger width and height, draw it through a pose scale and
 * map the mouse into its units, so the screen itself needs no changes, vanilla widgets and
 * tooltips included.
 */
public interface ScaledScreen {
}
