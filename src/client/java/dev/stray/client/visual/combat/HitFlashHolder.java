package dev.stray.client.visual.combat;

/** How strong the hit flash is on a render state (0 none, 1 right after the hit). */
public interface HitFlashHolder {
	float stray$hitFlash();

	void stray$setHitFlash(float flash);
}
