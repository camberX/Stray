package dev.stray.client.visual;

/** The player size a render state was given ({x, y, z}, null for normal size). */
public interface PlayerSizeHolder {
	float[] stray$size();

	void stray$setSize(float[] size);
}
