package com.seedfinding.mcbiome.layer.end;

import com.seedfinding.mcbiome.layer.BoolBiomeLayer;
import com.seedfinding.mcbiome.layer.FloatBiomeLayer;
import com.seedfinding.mccore.version.MCVersion;

public class EndHeightLayer extends FloatBiomeLayer {

	public EndHeightLayer(MCVersion version, BoolBiomeLayer parent) {
		super(version, parent);
	}

	@Override
	public float sample(int x, int y, int z) {
		return this.getNoiseValueAt(x, z);
	}

	public float getNoiseValueAt(int x, int z) {
		int scaledX = x / 2;
		int scaledZ = z / 2;
		int oddX = x % 2; // that is 1 (old SizeX)
		int oddZ = z % 2; // that is 1 (old SizeZ)
		float height;

		// we introduce the bug from 1.14 https://bugs.mojang.com/browse/MC-159283
		if(this.getVersion().isNewerOrEqualTo(MCVersion.v1_14)) {
			height = 100.0F - (float)Math.sqrt((float)(x * x + z * z)) * 8.0F;
		} else {
			height = 100.0F - (float)Math.sqrt((float)x * (float)x + (float)z * (float)z) * 8.0F;
		}

		height = clamp(height);
		if (height == 80.0F || Float.isNaN(height))
			return height;

		BoolBiomeLayer islands = this.getParent(BoolBiomeLayer.class);
		for(int rx = -12; rx <= 12; ++rx) {
			int smoothX = oddX - rx * 2;
			for(int rz = -12; rz <= 12; ++rz) {
				int smoothZ = oddZ - rz * 2;
				int distanceSquared = smoothX * smoothX + smoothZ * smoothZ;
				// Even at the minimum elevation of 9, more distant islands clamp to -100.
				if (distanceSquared * 81 >= 200 * 200)
					continue;

				long shiftedX = scaledX + rx; // this is under 32 bits since the max is 15M+12 at max
				long shiftedZ = scaledZ + rz;
				if (shiftedX * shiftedX + shiftedZ * shiftedZ > 4096L && islands.get((int)shiftedX, 0, (int)shiftedZ)) {
					float elevation = (Math.abs((float)shiftedX) * 3439.0F + Math.abs((float)shiftedZ) * 147.0F) % 13.0F + 9.0F;
					float noise = 100.0F - (float)Math.sqrt(distanceSquared) * elevation;
					noise = clamp(noise);
					height = Math.max(height, noise);
					if (height == 80.0F)
						return height;
				}
			}
		}

		return height;
	}

	protected static float clamp(float value) {
		if(value < -100.0F) return -100.0F;
		return Math.min(value, 80.0F);
	}

}
